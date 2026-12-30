package com.nexio.pixiv.data

import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** 原图经 ShaftImg 双 CDN 下载的结果；404 表示路径合法但该扩展名原图不存在。 */
internal enum class ShaftDownloadResult { DONE, NOT_FOUND, UNAVAILABLE }

/**
 * 原图双 CDN 自适应分片下载（接入指南第 5 节）。
 *
 * 先向主节点发不带 Range 的 GET，再按文件大小与 `X-Shaft-Edge-Cache`：
 * - < 256KiB / 不支持 Range：单流；
 * - 256KiB–2MiB：2 路延迟并发（350ms 未过半才向伴生节点要后半段）；
 * - ≥ 2MiB 且边缘命中：4 路并发（首片复用主连接，其余 3 片交替发 edge / cdn）；
 * - ≥ 2MiB 且冷未命中：降为 2 路，避免冷缓存时同时回源 4 次。
 *
 * 分片先写进临时文件，校验总长度与图片魔数后再交给调用方发布到相册。
 */
internal object ShaftImgDownloader {
    private const val DUAL_DELAY_MS = 350L
    private const val RETRY_DELAY_MS = 120L

    internal class NotFound : IOException("HTTP 404")

    /** 已在分片层完成重试与 `gate` 记账的失败，外层不再把伴生节点故障误算到主节点头上。 */
    private class SliceIOException(cause: IOException) : IOException(cause.message, cause)

    private enum class AttemptOutcome { DONE, NOT_FOUND, RETRY_OTHER_HOST, UNAVAILABLE }

    suspend fun download(
        url: String,
        tempDir: File,
        onCall: (Call) -> Unit,
        onProgress: (Long, Long) -> Unit,
        checkActive: () -> Unit,
        publish: suspend (File) -> Unit,
    ): ShaftDownloadResult = download(
        url = url,
        tempDir = tempDir,
        onCall = onCall,
        onProgress = onProgress,
        checkActive = checkActive,
        publish = publish,
        client = ShaftImg.downloadClient(),
        gate = ShaftImg.gate,
        dualDelayMs = DUAL_DELAY_MS,
        retryDelayMs = RETRY_DELAY_MS,
    )

    internal suspend fun download(
        url: String,
        tempDir: File,
        onCall: (Call) -> Unit,
        onProgress: (Long, Long) -> Unit,
        checkActive: () -> Unit,
        publish: suspend (File) -> Unit,
        client: OkHttpClient,
        gate: ShaftImg.Gate,
        dualDelayMs: Long = DUAL_DELAY_MS,
        retryDelayMs: Long = RETRY_DELAY_MS,
    ): ShaftDownloadResult = withContext(Dispatchers.IO) {
        val original = url.toHttpUrlOrNull() ?: return@withContext ShaftDownloadResult.UNAVAILABLE
        if (!ShaftImg.isOriginal(original)) return@withContext ShaftDownloadResult.UNAVAILABLE
        val firstSecondary = gate.preferred() ?: return@withContext ShaftDownloadResult.UNAVAILABLE
        val hosts = if (firstSecondary) listOf(true, false) else listOf(false, true)
        val temp = File.createTempFile("shaftimg-", ".tmp", tempDir)
        val calls = ConcurrentHashMap.newKeySet<Call>()
        val expectedCancel = ConcurrentHashMap.newKeySet<Call>()
        val progress = AtomicLong(0)

        fun isUnexpectedCancel(): Boolean = calls.any { it.isCanceled() && !expectedCancel.contains(it) }

        fun cancelExpected(call: Call) {
            if (!call.isCanceled()) {
                expectedCancel += call
                call.cancel()
            }
        }

        fun cancelAllExpected() {
            calls.forEach(::cancelExpected)
        }

        fun ensureNotPaused() {
            checkActive()
            if (isUnexpectedCancel()) {
                calls.forEach(Call::cancel)
                throw CancellationException("paused")
            }
        }

        // 协程被外部暂停/取消时立刻取消全部并发中的 OkHttp Call，避免剩余分片继续阻塞到 readTimeout。
        val cancelHook = currentCoroutineContext().job.invokeOnCompletion { cause ->
            if (cause is CancellationException) calls.forEach(Call::cancel)
        }

        try {
            var completed = false
            for (mainSecondary in hosts) {
                ensureNotPaused()
                if (!gate.available(mainSecondary)) continue
                calls.clear()
                expectedCancel.clear()
                progress.set(0L)
                RandomAccessFile(temp, "rw").use { it.setLength(0L) }

                val outcome = try {
                    fetch(
                        client = client,
                        gate = gate,
                        original = original,
                        mainSecondary = mainSecondary,
                        temp = temp,
                        calls = calls,
                        expectedCancel = expectedCancel,
                        progress = progress,
                        onProgress = onProgress,
                        ensureNotPaused = ::ensureNotPaused,
                        cancelExpected = ::cancelExpected,
                        cancelAllExpected = ::cancelAllExpected,
                        onCall = onCall,
                        dualDelayMs = dualDelayMs,
                        retryDelayMs = retryDelayMs,
                    )
                } catch (cancel: CancellationException) {
                    calls.forEach(Call::cancel)
                    throw cancel
                } catch (_: NotFound) {
                    gate.success(mainSecondary)
                    AttemptOutcome.NOT_FOUND
                } catch (error: SliceIOException) {
                    if (isUnexpectedCancel()) {
                        calls.forEach(Call::cancel)
                        throw CancellationException("paused", error)
                    }
                    AttemptOutcome.UNAVAILABLE
                } catch (error: IOException) {
                    if (isUnexpectedCancel()) {
                        calls.forEach(Call::cancel)
                        throw CancellationException("paused", error)
                    }
                    gate.failure(mainSecondary)
                    AttemptOutcome.UNAVAILABLE
                } finally {
                    cancelAllExpected()
                }

                when (outcome) {
                    AttemptOutcome.DONE -> {
                        ensureNotPaused()
                        if (!validImage(temp)) {
                            gate.failure(mainSecondary)
                            return@withContext ShaftDownloadResult.UNAVAILABLE
                        }
                        gate.success(mainSecondary)
                        completed = true
                        break
                    }
                    AttemptOutcome.NOT_FOUND -> return@withContext ShaftDownloadResult.NOT_FOUND
                    AttemptOutcome.RETRY_OTHER_HOST -> continue
                    AttemptOutcome.UNAVAILABLE -> return@withContext ShaftDownloadResult.UNAVAILABLE
                }
            }
            if (!completed) return@withContext ShaftDownloadResult.UNAVAILABLE

            // 下载与校验全部完成后再建 MediaStore 行并发布；本地写盘失败不误算到 CDN，也不再重下原图。
            ensureNotPaused()
            publish(temp)
            ShaftDownloadResult.DONE
        } finally {
            cancelHook.dispose()
            cancelAllExpected()
            temp.delete()
        }
    }

    /** 发主请求（不带 Range）并读完；分片策略在内部决定。 */
    private suspend fun fetch(
        client: OkHttpClient,
        gate: ShaftImg.Gate,
        original: HttpUrl,
        mainSecondary: Boolean,
        temp: File,
        calls: MutableSet<Call>,
        expectedCancel: MutableSet<Call>,
        progress: AtomicLong,
        onProgress: (Long, Long) -> Unit,
        ensureNotPaused: () -> Unit,
        cancelExpected: (Call) -> Unit,
        cancelAllExpected: () -> Unit,
        onCall: (Call) -> Unit,
        dualDelayMs: Long,
        retryDelayMs: Long,
    ): AttemptOutcome = coroutineScope {
        val mainUrl = ShaftImg.toCdn(original, mainSecondary) ?: return@coroutineScope AttemptOutcome.UNAVAILABLE
        val request = ShaftImg.headers(
            Request.Builder()
                .url(mainUrl)
                .header("User-Agent", PixivRepository.UA)
                .header("Accept", "image/*"),
        ).build()
        val call = client.newCall(request)
        calls += call
        onCall(call)
        ensureNotPaused()
        val response = try {
            call.execute()
        } catch (error: IOException) {
            if (call.isCanceled() && !expectedCancel.contains(call)) throw CancellationException("paused", error)
            gate.failure(mainSecondary)
            return@coroutineScope AttemptOutcome.RETRY_OTHER_HOST
        }
        response.use { resp ->
            when {
                resp.code == 404 -> {
                    gate.success(mainSecondary)
                    return@coroutineScope AttemptOutcome.NOT_FOUND
                }
                resp.code == 429 -> {
                    gate.quotaLimited()
                    return@coroutineScope AttemptOutcome.UNAVAILABLE
                }
                resp.code == 403 -> {
                    gate.failure(mainSecondary)
                    return@coroutineScope AttemptOutcome.UNAVAILABLE
                }
                resp.code != 200 || !ShaftImg.isValidImageResponse(resp) -> {
                    gate.failure(mainSecondary)
                    return@coroutineScope AttemptOutcome.RETRY_OTHER_HOST
                }
            }
            val body = resp.body ?: run {
                gate.failure(mainSecondary)
                return@coroutineScope AttemptOutcome.RETRY_OTHER_HOST
            }
            val encoding = resp.header("Content-Encoding")?.trim()
            val isIdentity = encoding.isNullOrEmpty() || encoding.equals("identity", ignoreCase = true)
            val total = if (isIdentity) {
                body.contentLength().takeIf { it > 0 } ?: resp.header("Content-Length")?.toLongOrNull() ?: -1L
            } else {
                -1L
            }
            val acceptRanges = isIdentity && resp.header("Accept-Ranges").equals("bytes", ignoreCase = true)
            val cache = resp.header("X-Shaft-Edge-Cache")
            val etag = resp.header("ETag")
            val lastModified = resp.header("Last-Modified")
            val stream = body.byteStream()
            val plan = if (total <= 0) ShaftImg.Plan.SINGLE else ShaftImg.plan(total, acceptRanges, cache)
            if (plan == ShaftImg.Plan.SINGLE) {
                stream.use { input ->
                    writeSequential(input, call, expectedCancel, temp, total, progress, onProgress, ensureNotPaused)
                }
                return@coroutineScope AttemptOutcome.DONE
            }
            if (plan == ShaftImg.Plan.QUAD) {
                downloadQuad(
                    client = client,
                    gate = gate,
                    original = original,
                    mainSecondary = mainSecondary,
                    temp = temp,
                    stream = stream,
                    mainCall = call,
                    total = total,
                    etag = etag,
                    lastModified = lastModified,
                    calls = calls,
                    expectedCancel = expectedCancel,
                    progress = progress,
                    onProgress = onProgress,
                    ensureNotPaused = ensureNotPaused,
                    cancelExpected = cancelExpected,
                    cancelAllExpected = cancelAllExpected,
                    onCall = onCall,
                    retryDelayMs = retryDelayMs,
                )
            } else {
                downloadDual(
                    client = client,
                    gate = gate,
                    original = original,
                    mainSecondary = mainSecondary,
                    temp = temp,
                    stream = stream,
                    mainCall = call,
                    total = total,
                    etag = etag,
                    lastModified = lastModified,
                    calls = calls,
                    expectedCancel = expectedCancel,
                    progress = progress,
                    onProgress = onProgress,
                    ensureNotPaused = ensureNotPaused,
                    cancelExpected = cancelExpected,
                    cancelAllExpected = cancelAllExpected,
                    onCall = onCall,
                    dualDelayMs = dualDelayMs,
                    retryDelayMs = retryDelayMs,
                )
            }
            AttemptOutcome.DONE
        }
    }

    /** 2 路延迟并发：主连接先读；350ms 时还没过半才按可用节点向伴生域名（或退化回主域名）要后半段。 */
    private suspend fun downloadDual(
        client: OkHttpClient,
        gate: ShaftImg.Gate,
        original: HttpUrl,
        mainSecondary: Boolean,
        temp: File,
        stream: InputStream,
        mainCall: Call,
        total: Long,
        etag: String?,
        lastModified: String?,
        calls: MutableSet<Call>,
        expectedCancel: MutableSet<Call>,
        progress: AtomicLong,
        onProgress: (Long, Long) -> Unit,
        ensureNotPaused: () -> Unit,
        cancelExpected: (Call) -> Unit,
        cancelAllExpected: () -> Unit,
        onCall: (Call) -> Unit,
        dualDelayMs: Long,
        retryDelayMs: Long,
    ) = coroutineScope {
        val mid = total / 2
        val handoffLock = Any()
        var mainPosition = 0L
        var tailStarted = false
        var mainFinished = false

        val preferredTailSecondary = !mainSecondary
        val mainCanceledBySlice = AtomicBoolean(false)
        val tail = async(Dispatchers.IO) {
            delay(dualDelayMs)
            val tailHost = synchronized(handoffLock) {
                if (mainFinished || mainPosition >= mid) {
                    null
                } else {
                    val host = gate.pickHost(preferredTailSecondary)
                    if (host != null) tailStarted = true
                    host
                }
            } ?: return@async
            try {
                downloadRange(
                    client = client,
                    gate = gate,
                    original = original,
                    secondary = tailHost,
                    start = mid,
                    end = total - 1,
                    total = total,
                    etag = etag,
                    lastModified = lastModified,
                    temp = temp,
                    calls = calls,
                    expectedCancel = expectedCancel,
                    progress = progress,
                    onProgress = onProgress,
                    ensureNotPaused = ensureNotPaused,
                    onCall = onCall,
                    retryDelayMs = retryDelayMs,
                )
            } catch (error: Throwable) {
                if (error !is CancellationException) {
                    mainCanceledBySlice.set(true)
                    cancelExpected(mainCall)
                }
                throw error
            }
        }

        var mainFailure: IOException? = null
        try {
            RandomAccessFile(temp, "rw").use { raf ->
                raf.seek(0)
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    ensureNotPaused()
                    val remaining = synchronized(handoffLock) {
                        val target = if (tailStarted) mid else total
                        target - mainPosition
                    }
                    if (remaining <= 0L) break
                    val want = minOf(buffer.size.toLong(), remaining).toInt()
                    val count = stream.read(buffer, 0, want)
                    if (count < 0) {
                        val reachedMid = synchronized(handoffLock) { tailStarted && mainPosition >= mid }
                        if (reachedMid) break
                        throw IOException("short image")
                    }
                    val (writeOffset, keep) = synchronized(handoffLock) {
                        val target = if (tailStarted) mid else total
                        val allowed = minOf(count.toLong(), (target - mainPosition).coerceAtLeast(0L)).toInt()
                        val offset = mainPosition
                        mainPosition += allowed
                        offset to allowed
                    }
                    if (keep > 0) {
                        raf.seek(writeOffset)
                        raf.write(buffer, 0, keep)
                        onProgress(progress.addAndGet(keep.toLong()).coerceAtMost(total), total)
                    }
                    val done = synchronized(handoffLock) {
                        val target = if (tailStarted) mid else total
                        mainPosition >= target
                    }
                    if (done) break
                }
            }
        } catch (error: IOException) {
            if (mainCall.isCanceled() && !expectedCancel.contains(mainCall)) {
                throw CancellationException("paused", error)
            }
            mainFailure = error
        } finally {
            val shouldCancelMain = synchronized(handoffLock) {
                mainFinished = true
                tailStarted
            }
            if (shouldCancelMain) cancelExpected(mainCall)
            try {
                stream.close()
            } catch (_: IOException) {
            }
        }

        val started = synchronized(handoffLock) { tailStarted }
        if (!started) {
            tail.cancel()
        } else {
            if (mainFailure != null && !mainCanceledBySlice.get()) {
                tail.cancel()
                cancelAllExpected()
            }
            val tailFailure = try {
                tail.await()
                null
            } catch (cancel: CancellationException) {
                if (mainFailure == null) throw cancel
                null
            } catch (error: Exception) {
                error as? IOException ?: IOException(error)
            }
            if (tailFailure != null) {
                // 如果主连接是因为尾片失败被我们主动取消的，保留尾片真实异常，不把锅扣给主节点。
                if (mainFailure != null && !mainCanceledBySlice.get()) {
                    mainFailure.addSuppressed(tailFailure)
                    throw mainFailure
                }
                throw tailFailure
            }
        }
        if (mainFailure != null) throw mainFailure
        if (temp.length() != total) throw IOException("incomplete image")
    }

    /** 4 路并发：首片复用主连接，其余 3 片立即按 1/2/3 交替发往伴生 / 主节点；伴生冷却时自动退化到可用节点。 */
    private suspend fun downloadQuad(
        client: OkHttpClient,
        gate: ShaftImg.Gate,
        original: HttpUrl,
        mainSecondary: Boolean,
        temp: File,
        stream: InputStream,
        mainCall: Call,
        total: Long,
        etag: String?,
        lastModified: String?,
        calls: MutableSet<Call>,
        expectedCancel: MutableSet<Call>,
        progress: AtomicLong,
        onProgress: (Long, Long) -> Unit,
        ensureNotPaused: () -> Unit,
        cancelExpected: (Call) -> Unit,
        cancelAllExpected: () -> Unit,
        onCall: (Call) -> Unit,
        retryDelayMs: Long,
    ) = coroutineScope {
        val ranges = ShaftImg.slices(total)
        val first = ranges[0]
        val mainCanceledBySlice = AtomicBoolean(false)
        val jobs = (1 until ranges.size).map { index ->
            val range = ranges[index]
            val preferredSecondary = if (mainSecondary) index % 2 == 0 else index % 2 == 1
            async(Dispatchers.IO) {
                val hostSecondary = gate.pickHost(preferredSecondary)
                    ?: throw SliceIOException(IOException("shaftimg cooling"))
                try {
                    downloadRange(
                        client = client,
                        gate = gate,
                        original = original,
                        secondary = hostSecondary,
                        start = range.first,
                        end = range.last,
                        total = total,
                        etag = etag,
                        lastModified = lastModified,
                        temp = temp,
                        calls = calls,
                        expectedCancel = expectedCancel,
                        progress = progress,
                        onProgress = onProgress,
                        ensureNotPaused = ensureNotPaused,
                        onCall = onCall,
                        retryDelayMs = retryDelayMs,
                    )
                } catch (error: Throwable) {
                    if (error !is CancellationException) {
                        mainCanceledBySlice.set(true)
                        cancelExpected(mainCall)
                    }
                    throw error
                }
            }
        }
        var mainFailure: IOException? = null
        try {
            RandomAccessFile(temp, "rw").use { raf ->
                raf.seek(0)
                val buffer = ByteArray(64 * 1024)
                var position = 0L
                val limit = first.last + 1
                while (position < limit) {
                    ensureNotPaused()
                    val count = stream.read(buffer, 0, minOf(buffer.size.toLong(), limit - position).toInt())
                    if (count < 0) break
                    raf.seek(position)
                    raf.write(buffer, 0, count)
                    position += count
                    onProgress(progress.addAndGet(count.toLong()).coerceAtMost(total), total)
                }
                if (position != limit) throw IOException("short first slice")
            }
        } catch (error: IOException) {
            if (mainCall.isCanceled() && !expectedCancel.contains(mainCall)) {
                throw CancellationException("paused", error)
            }
            mainFailure = error
        } finally {
            cancelExpected(mainCall)
            try {
                stream.close()
            } catch (_: IOException) {
            }
        }
        if (mainFailure != null && !mainCanceledBySlice.get()) {
            jobs.forEach { it.cancel() }
            cancelAllExpected()
            throw mainFailure
        }
        val rangeFailure = try {
            jobs.awaitAll()
            null
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            error as? IOException ?: IOException(error)
        }
        if (rangeFailure != null) throw rangeFailure
        if (mainFailure != null) throw mainFailure
        if (temp.length() != total) throw IOException("incomplete image")
    }

    private fun writeSequential(
        input: InputStream,
        call: Call,
        expectedCancel: Set<Call>,
        file: File,
        total: Long,
        progress: AtomicLong,
        onProgress: (Long, Long) -> Unit,
        ensureNotPaused: () -> Unit,
    ) {
        try {
            RandomAccessFile(file, "rw").use { raf ->
                raf.seek(0)
                val buffer = ByteArray(64 * 1024)
                var position = 0L
                while (true) {
                    ensureNotPaused()
                    val count = input.read(buffer)
                    if (count < 0) break
                    raf.write(buffer, 0, count)
                    position += count
                    val current = progress.addAndGet(count.toLong())
                    val reportedTotal = if (total > 0) total else position
                    onProgress(current.coerceAtMost(reportedTotal), reportedTotal)
                }
                if (total > 0) {
                    if (position != total) throw IOException("incomplete image")
                } else if (position <= 0) {
                    throw IOException("empty image")
                }
            }
        } catch (error: IOException) {
            if (call.isCanceled() && !expectedCancel.contains(call)) {
                throw CancellationException("paused", error)
            }
            throw error
        }
    }

    /** 下载一个 `Range: bytes=start-end` 分片，写到临时文件对应偏移；失败从已写入断点续传最多 2 次。 */
    private suspend fun downloadRange(
        client: OkHttpClient,
        gate: ShaftImg.Gate,
        original: HttpUrl,
        secondary: Boolean,
        start: Long,
        end: Long,
        total: Long,
        etag: String?,
        lastModified: String?,
        temp: File,
        calls: MutableSet<Call>,
        expectedCancel: MutableSet<Call>,
        progress: AtomicLong,
        onProgress: (Long, Long) -> Unit,
        ensureNotPaused: () -> Unit,
        onCall: (Call) -> Unit,
        retryDelayMs: Long,
    ) {
        var next = start
        var currentSecondary = secondary
        var attempt = 0
        while (next <= end) {
            currentCoroutineContext().ensureActive()
            ensureNotPaused()
            val url = ShaftImg.toCdn(original, currentSecondary)
                ?: throw SliceIOException(IOException("not eligible"))
            val request = ShaftImg.headers(
                Request.Builder()
                    .url(url)
                    .header("User-Agent", PixivRepository.UA)
                    .header("Accept", "image/*")
                    .header("Range", "bytes=$next-$end"),
            ).build()
            val call = client.newCall(request)
            calls += call
            onCall(call)
            var position = next
            try {
                call.execute().use { resp ->
                    if (resp.code == 404) throw NotFound()
                    if (resp.code == 429) {
                        gate.quotaLimited()
                        throw SliceIOException(IOException("HTTP 429"))
                    }
                    if (resp.code == 403) {
                        gate.failure(currentSecondary)
                        throw SliceIOException(IOException("HTTP 403"))
                    }
                    if (resp.code != 206) throw IOException("HTTP ${resp.code}")
                    val encoding = resp.header("Content-Encoding")?.trim()
                    if (!encoding.isNullOrEmpty() && !encoding.equals("identity", ignoreCase = true)) {
                        throw IOException("unexpected Content-Encoding: $encoding")
                    }
                    val parsed = parseContentRange(resp.header("Content-Range").orEmpty())
                        ?: throw IOException("bad Content-Range")
                    if (parsed.first != next || parsed.second != end || parsed.third != total) {
                        throw IOException("Content-Range mismatch")
                    }
                    val responseEtag = resp.header("ETag")
                    if (etag != null && responseEtag != null && responseEtag != etag) throw IOException("ETag mismatch")
                    val responseModified = resp.header("Last-Modified")
                    if (etag == null && lastModified != null && responseModified != null && responseModified != lastModified) {
                        throw IOException("Last-Modified mismatch")
                    }
                    val body = resp.body ?: throw IOException("empty body")
                    RandomAccessFile(temp, "rw").use { raf ->
                        body.byteStream().use { input ->
                            val buffer = ByteArray(64 * 1024)
                            while (position <= end) {
                                ensureNotPaused()
                                val want = minOf(buffer.size.toLong(), end - position + 1).toInt()
                                val count = input.read(buffer, 0, want)
                                if (count < 0) break
                                raf.seek(position)
                                raf.write(buffer, 0, count)
                                position += count
                                onProgress(progress.addAndGet(count.toLong()).coerceAtMost(total), total)
                            }
                        }
                    }
                    if (position <= end) throw IOException("short range")
                    next = position
                    attempt = 0
                    gate.success(currentSecondary)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: NotFound) {
                throw error
            } catch (error: SliceIOException) {
                throw error
            } catch (error: IOException) {
                if (call.isCanceled() && !expectedCancel.contains(call)) throw CancellationException("paused", error)
                // 推进断点偏移：重试只续传剩余字节，避免重复下载与重复累加进度。
                next = position
                gate.failure(currentSecondary)
                attempt++
                if (attempt >= 3) throw SliceIOException(error)
                currentSecondary = gate.pickRetryHost(currentSecondary) ?: throw SliceIOException(error)
                delay(retryDelayMs)
            }
        }
    }

    /** `bytes 740805-1481609/1481610` → (start, end, total)。 */
    internal fun parseContentRange(value: String): Triple<Long, Long, Long>? {
        val match = Regex("""bytes\s+(\d+)-(\d+)/(\d+)""").matchEntire(value.trim()) ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].toLongOrNull() ?: return null
        val total = match.groupValues[3].toLongOrNull() ?: return null
        if (start > end || end >= total) return null
        return Triple(start, end, total)
    }

    internal fun validImage(file: File): Boolean {
        if (!file.isFile || file.length() < 12) return false
        val head = ByteArray(12)
        FileInputStream(file).use { input ->
            var offset = 0
            while (offset < head.size) {
                val count = input.read(head, offset, head.size - offset)
                if (count <= 0) return false
                offset += count
            }
        }
        val signature = head.toString(Charsets.ISO_8859_1)
        return signature.startsWith("\u00ff\u00d8\u00ff") || signature.startsWith("\u0089PNG\r\n\u001a\n") ||
            signature.startsWith("GIF87a") || signature.startsWith("GIF89a") ||
            (signature.startsWith("RIFF") && signature.endsWith("WEBP"))
    }
}
