package com.nexio.pixiv.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** 下载、解压和播放共享同一个 IO 协程作用域。取消、失败和正常退出都会关闭文件。 */
internal suspend fun withUgoira(context: Context, id: Long, play: suspend (UgoiraDecoder) -> Unit) =
    withContext(Dispatchers.IO) {
        val client = AppHttp.client.newBuilder()
            .followRedirects(false)
            .callTimeout(90, TimeUnit.SECONDS)
            .build()
        val metadata = client.metadata(id)
        UgoiraArchive.use(context.cacheDir) { file ->
            val archive = client.read(UgoiraRequests.archive(metadata), UgoiraZipLimit) {
                UgoiraArchive.unpack(it, metadata, file)
            }
            val decoder = UgoiraDecoder(metadata.frames, archive)
            try {
                play(decoder)
            } finally {
                decoder.clear()
            }
        }
    }

private suspend fun OkHttpClient.metadata(id: Long): UgoiraMetadata {
    suspend fun fetch(token: String?) = read(UgoiraRequests.metadata(id, token), 512 * 1024L) {
        UgoiraMetadata.parse(it.readBytes().decodeToString())
    }
    try {
        AuthManager.accessToken()?.takeIf { it.isNotBlank() }?.let { return fetch(it) }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        currentCoroutineContext().ensureActive()
    }
    return fetch(null)
}

private suspend fun <T> OkHttpClient.read(request: Request, limit: Long, block: suspend (InputStream) -> T): T =
    coroutineScope {
        ensureActive()
        val call = newCall(request)
        // execute/read 阻塞期间也能取消网络，解压与关闭文件始终由当前协程串行完成。
        val watcher = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                call.cancel()
            }
        }
        try {
            call.execute().use { response ->
                check(response.isSuccessful) { "HTTP ${response.code}" }
                val body = checkNotNull(response.body)
                require(body.contentLength() <= limit)
                block(UgoiraLimitedInput(body.byteStream(), limit))
            }
        } finally {
            watcher.cancel()
        }
    }

internal class UgoiraDecoder(val frames: List<UgoiraFrame>, private val archive: UgoiraArchive) {
    private val cache = UgoiraFrameCache<Bitmap>(48 * 1024 * 1024) { it.allocationByteCount }
    private val samples = ConcurrentHashMap<String, Int>()

    fun decode(index: Int, cacheFrame: Boolean = true): Bitmap {
        val name = frames[index].file
        if (cacheFrame) cache.get(name)?.let { return it }
        val bitmap = archive.read(name) { bytes, length ->
            // 同名帧在匿名归档中的内容固定，首次校验格式和尺寸后可复用采样参数。
            val sample = samples.computeIfAbsent(name) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, length, bounds)
                require(bounds.outMimeType in FrameFormats)
                ugoiraSampleSize(bounds.outWidth, bounds.outHeight)
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, length, options))
        }
        require(bitmap.allocationByteCount <= 6 * 1024 * 1024)
        if (cacheFrame) cache.put(name, bitmap)
        return bitmap
    }

    // 渲染线程可能仍在使用上一帧，不能强行 recycle。
    fun clear() {
        cache.clear()
        archive.clearBuffers()
    }
}

private val FrameFormats = setOf("image/jpeg", "image/png", "image/webp")

/** 循环顺序扫描一旦超过 LRU 容量，每一帧都会在复用前被逐出。固定保留能放下的帧，余下的按需解码。 */
internal class UgoiraFrameCache<T : Any>(private val maxBytes: Int, private val sizeOf: (T) -> Int) {
    private val frames = HashMap<String, T>()
    private var bytes = 0

    @Synchronized
    fun get(name: String): T? = frames[name]

    @Synchronized
    fun put(name: String, frame: T) {
        val size = sizeOf(frame)
        if (size > maxBytes - bytes || name in frames) return
        frames[name] = frame
        bytes += size
    }

    @Synchronized
    fun clear() {
        frames.clear()
        bytes = 0
    }
}
