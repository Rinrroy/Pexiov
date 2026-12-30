package com.nexio.pixiv.data

import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

/** 原图经 ShaftImg 双 CDN 下载的结果；404 表示路径合法但该扩展名原图不存在。 */
internal enum class ShaftDownloadResult { DONE, NOT_FOUND, UNAVAILABLE }

/**
 * 原图双 CDN 自适应分片下载（接入指南第 5 节）。
 *
 * 先向主节点发不带 Range 的 GET，再按文件大小与 `X-Shaft-Edge-Cache`：
 * - < 256KiB / 不支持 Range：单流；
 * - 256KiB–2MiB：2 路延迟并发（350ms 未过半才向 edge 要后半段）；
 * - ≥ 2MiB 且边缘命中：4 路并发（首片复用主连接，其余 3 片交替发 edge / cdn）；
 * - ≥ 2MiB 且冷未命中：降为 2 路，避免冷缓存时同时回源 4 次。
 *
 * 分片先写进临时文件，校验总长度与图片魔数后再交给调用方写相册。
 */
internal object ShaftImgDownloader {
    private const val DUAL_DELAY_MS = 350L

    private val client by lazy { ShaftImg.downloadClient() }

    internal class NotFound : IOException("HTTP 404")

    suspend fun download(
        url: String,
        output: OutputStream,
        tempDir: File,
        onCall: (Call) -> Unit,
        onProgress: (Long, Long) -> Unit,
        checkActive: () -> Unit,
    ): ShaftDownloadResult = withContext(Dispatchers.IO) {
        val original = url.toHttpUrlOrNull() ?: return@withContext ShaftDownloadResult.UNAVAILABLE
        if (!ShaftImg.isOriginal(original)) return@withContext ShaftDownloadResult.UNAVAILABLE
        val mainSecondary = when {
            ShaftImg.gate.available(false) -> false
            ShaftImg.gate.available(true) -> true
            else -> return@withContext ShaftDownloadResult.UNAVAILABLE
        }
        val temp = File.createTempFile("shaftimg-", ".tmp", tempDir)
        val calls = ConcurrentHashMap.newKeySet<Call>()
        val expectedCancel = ConcurrentHashMap.newKeySet<Call>()
        val progress = AtomicLong(0)
        fun ensureNotPaused() {
            checkActive()
            if (calls.any { it.isCanceled() && !expectedCancel.contains(it) }) throw CancellationException("paused")
        }

        try {
            val result = fetch(
                original = original,
                mainSecondary = mainSecondary,
                temp = temp,
                calls = calls,
                expectedCancel = expectedCancel,
                progress = progress,
                onProgress = onProgress,
                ensureNotPaused = ::ensureNotPaused,
                onCall = onCall,
            )
            if (result != ShaftDownloadResult.DONE) {
                if (result == ShaftDownloadResult.UNAVAILABLE) ShaftImg.gate.failure(mainSecondary)
                return@withContext result
            }
            ensureNotPaused()
            if (!validImage(temp)) {
                ShaftImg.gate.failure(mainSecondary)
                return@withContext ShaftDownloadResult.UNAVAILABLE
            }
            val total = temp.length()
            FileInputStream(temp).use { input ->
                val buffer = ByteArray(64 * 1024)
                var copied = 0L
                while (true) {
                    ensureNotPaused()
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                    copied += count
                    onProgress(copied, total)
                }
                check(copied == total) { "incomplete image" }
            }
            ShaftImg.gate.success(mainSecondary)
            ShaftDownloadResult.DONE
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: NotFound) {
            ShaftImg.gate.success(mainSecondary)
            ShaftDownloadResult.NOT_FOUND
        } catch (error: IOException) {
            if (calls.any { it.isCanceled() && !expectedCancel.contains(it) }) {
                throw CancellationException("paused", error)
            }
            ShaftImg.gate.failure(mainSecondary)
            ShaftDownloadResult.UNAVAILABLE
        } finally {
            temp.delete()
        }
    }

    /** 发主请求（不带 Range）并读完；分片策略在内部决定。 */
    private suspend fun fetch(
        original: HttpUrl,
        mainSecondary: Boolean,
        temp: File,
        calls: MutableSet<Call>,
        expectedCancel: MutableSet<Call>,
        progress: AtomicLong,
        onProgress: (Long, Long) -> Unit,
        ensureNotPaused: () -> Unit,
        onCall: (Call) -> Unit,
    ): ShaftDownloadResult = coroutineScope {
        val mainUrl = ShaftImg.toCdn(original, mainSecondary) ?: return@coroutineScope ShaftDownloadResult.UNAVAILABLE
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
            if (call.isCanceled()) throw CancellationException("paused", error)
            return@coroutineScope ShaftDownloadResult.UNAVAILABLE
        }
        response.use { resp ->
            when {
                resp.code == 404 -> return@coroutineScope ShaftDownloadResult.NOT_FOUND
                resp.code != 200 || !resp.isSuccessful -> return@coroutineScope ShaftDownloadResult.UNAVAILABLE
            }
            val body = resp.body ?: return@coroutineScope ShaftDownloadResult.UNAVAILABLE
            val total = body.contentLength().takeIf { it > 0 } ?: resp.header("Content-Length")?.toLongOrNull() ?: -1L
            val acceptRanges = resp.header("Accept-Ranges").equals("bytes", ignoreCase = true)
            val cache = resp.header("X-Shaft-Edge-Cache")
            val etag = resp.header("ETag")
            val lastModified = resp.header("Last-Modified")
            val stream = body.byteStream()
            val plan = if (total <= 0) ShaftImg.Plan.SINGLE else ShaftImg.plan(total, acceptRanges, cache)
            if (plan == ShaftImg.Plan.SINGLE) {
                stream.use { input ->
                    writeSequential(input, temp, total, progress, onProgress, ensureNotPaused)
                }
                return@coroutineScope ShaftDownloadResult.DONE
            }
            if (plan == ShaftImg.Plan.QUAD) {
                downloadQuad(
                    original, temp, stream, call, total, etag, lastModified, calls, expectedCancel,
                    progress, onProgress, ensureNotPaused, onCall,
                )
            } else {
                downloadDual(
                    original, temp, stream, call, total, etag, lastModified, calls, expectedCancel,
                    progress, onProgress, ensureNotPaused, onCall,
                )
            }
        }
    }

    /** 2 路延迟并发：主连接先读；350ms 时还没过半才向 edge 要后半段。 */
    private suspend fun downloadDual(
        original: HttpUrl,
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
        onCall: (Call) -> Unit,
    ): ShaftDownloadResult = coroutineScope {
        val mid = total / 2
        val mainBytes = AtomicLong(0)
        val edgeStarted = AtomicBoolean(false)
        val mainFinished = AtomicBoolean(false)
        val edge = async(Dispatchers.IO) {
            delay(DUAL_DELAY_MS)
            if (mainFinished.get() || mainBytes.get() >= mid) return@async
            edgeStarted.set(true)
            downloadRange(
                original, true, mid, total - 1, total, etag, lastModified, temp,
                calls, expectedCancel, progress, onProgress, ensureNotPaused, onCall,
            )
        }

        var mainFailure: IOException? = null
        try {
            RandomAccessFile(temp, "rw").use { raf ->
                raf.seek(0)
                val buffer = ByteArray(64 * 1024)
                var position = 0L
                while (position < total) {
                    ensureNotPaused()
                    if (edgeStarted.get() && position >= mid) break
                    val want = minOf(buffer.size.toLong(), total - position).toInt()
                    val count = stream.read(buffer, 0, want)
                    if (count < 0) {
                        if (edgeStarted.get() && position >= mid) break
                        throw IOException("short image")
                    }
                    var keep = count
                    if (edgeStarted.get() && position + keep > mid) keep = (mid - position).toInt()
                    raf.seek(position)
                    raf.write(buffer, 0, keep)
                    position += keep
                    mainBytes.set(position)
                    progress.addAndGet(keep.toLong())
                    onProgress(progress.get(), total)
                    if (position >= total) break
                }
            }
        } catch (error: IOException) {
            mainFailure = error
        } finally {
            mainFinished.set(true)
            if (edgeStarted.get()) {
                expectedCancel += mainCall
                mainCall.cancel()
            }
            try {
                stream.close()
            } catch (_: IOException) {
            }
        }
        if (!edgeStarted.get()) {
            edge.cancel()
        } else {
            val edgeFailure = try {
                edge.await()
                null
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                error as? IOException ?: IOException(error)
            }
            if (mainFailure != null) {
                if (edgeFailure != null) mainFailure.addSuppressed(edgeFailure)
                throw mainFailure
            }
            if (edgeFailure != null) throw edgeFailure
        }
        if (mainFailure != null) throw mainFailure
        check(temp.length() == total) { "incomplete image" }
        ShaftDownloadResult.DONE
    }

    /** 4 路并发：首片复用主连接，其余 3 片立即按 1/2/3 交替发往 edge / cdn / edge。 */
    private suspend fun downloadQuad(
        original: HttpUrl,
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
        onCall: (Call) -> Unit,
    ): ShaftDownloadResult = coroutineScope {
        val ranges = ShaftImg.slices(total)
        val first = ranges[0]
        val jobs = (1 until ranges.size).map { index ->
            val range = ranges[index]
            val secondary = index % 2 == 1
            async(Dispatchers.IO) {
                val hostSecondary = when {
                    ShaftImg.gate.available(secondary) -> secondary
                    ShaftImg.gate.available(!secondary) -> !secondary
                    else -> throw IOException("shaftimg cooling")
                }
                downloadRange(
                    original, hostSecondary, range.first, range.last, total, etag, lastModified, temp,
                    calls, expectedCancel, progress, onProgress, ensureNotPaused, onCall,
                )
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
                    progress.addAndGet(count.toLong())
                    onProgress(progress.get(), total)
                }
                check(position == limit) { "short first slice" }
            }
        } catch (error: IOException) {
            mainFailure = error
        } finally {
            expectedCancel += mainCall
            mainCall.cancel()
            try {
                stream.close()
            } catch (_: IOException) {
            }
        }
        val rangeFailure = try {
            jobs.awaitAll()
            null
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            error as? IOException ?: IOException(error)
        }
        if (mainFailure != null) {
            if (rangeFailure != null) mainFailure.addSuppressed(rangeFailure)
            throw mainFailure
        }
        if (rangeFailure != null) throw rangeFailure
        check(temp.length() == total) { "incomplete image" }
        ShaftDownloadResult.DONE
    }

    private fun writeSequential(
        input: InputStream,
        file: File,
        total: Long,
        progress: AtomicLong,
        onProgress: (Long, Long) -> Unit,
        ensureNotPaused: () -> Unit,
    ) {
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
                progress.addAndGet(count.toLong())
                onProgress(progress.get(), if (total > 0) total else position)
            }
            if (total > 0) check(position == total) { "incomplete image" } else check(position > 0) { "empty image" }
        }
    }

    /** 下载一个 `Range: bytes=start-end` 分片，写到临时文件对应偏移；失败从断点续传最多 2 次。 */
    private suspend fun downloadRange(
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
    ) {
        var next = start
        var attempt = 0
        while (next <= end) {
            currentCoroutineContext().ensureActive()
            ensureNotPaused()
            val hostSecondary = if (attempt >= 2) false else secondary
            val url = ShaftImg.toCdn(original, hostSecondary) ?: throw IOException("not eligible")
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
            try {
                call.execute().use { resp ->
                    if (resp.code == 404) throw NotFound()
                    if (resp.code != 206) throw IOException("HTTP ${resp.code}")
                    val parsed = parseContentRange(resp.header("Content-Range").orEmpty())
                        ?: throw IOException("bad Content-Range")
                    check(parsed.first == next && parsed.second == end && parsed.third == total) {
                        "Content-Range mismatch"
                    }
                    val responseEtag = resp.header("ETag")
                    if (etag != null && responseEtag != null && responseEtag != etag) throw IOException("ETag mismatch")
                    val responseModified = resp.header("Last-Modified")
                    if (etag == null && lastModified != null && responseModified != null && responseModified != lastModified) {
                        throw IOException("Last-Modified mismatch")
                    }
                    val body = resp.body ?: throw IOException("empty body")
                    var position = next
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
                                progress.addAndGet(count.toLong())
                                onProgress(progress.get(), total)
                            }
                        }
                    }
                    if (position <= end) throw IOException("short range")
                    next = position
                    attempt = 0
                    ShaftImg.gate.success(hostSecondary)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: IOException) {
                if (call.isCanceled() && !expectedCancel.contains(call)) throw CancellationException("paused", error)
                if (error is NotFound) throw error
                ShaftImg.gate.failure(hostSecondary)
                attempt++
                if (attempt >= 3) throw error
                delay(120L)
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
