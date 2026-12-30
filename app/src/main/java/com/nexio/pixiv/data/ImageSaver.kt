package com.nexio.pixiv.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore.Images.Media
import androidx.core.net.toUri
import com.nexio.pixiv.R
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request

/** 把原图流式写进系统相册，只有完整写入后才公开。 */
object ImageSaver {
    suspend fun saveToGallery(
        context: Context,
        url: String,
        fileName: String,
        subDir: String = "",
    ): Result<Unit> = save(context, listOf(url), subDir, { fileName })

    suspend fun saveOriginal(
        context: Context,
        candidates: List<String>,
        fileNameBase: String,
        subDir: String = "",
        onCall: (Call) -> Unit = {},
        onPending: suspend (String) -> Unit = {},
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ): Result<Unit> = save(
        context,
        candidates,
        subDir,
        { "$fileNameBase.${PixivOriginal.guessedExtension(it.substringBefore('?'))}" },
        onCall,
        onPending,
        onProgress,
    )

    /**
     * 把 pixiv 动图（ugoira）按原帧延迟编码成动画 GIF，写进系统相册（image/gif）。
     *
     * 先在缓存目录里编码成临时文件（确认有字节再拷给相册），失败会删掉未发布的 MediaStore 行。
     */
    suspend fun saveUgoiraGif(
        context: Context,
        illustId: Long,
        fileNameBase: String,
        subDir: String = "",
        onPending: suspend (String) -> Unit = {},
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(Media.DISPLAY_NAME, "$fileNameBase.gif")
                put(Media.MIME_TYPE, "image/gif")
                put(Media.RELATIVE_PATH, listOf("Pictures/NexioPixiv", subDir).filter { it.isNotBlank() }.joinToString("/"))
                put(Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(Media.EXTERNAL_CONTENT_URI, values) ?: error(downloadKey(R.string.gallery_create_failed))
            try {
                onPending(uri.toString())
                val temp = File(context.cacheDir, "ugoira-gif-$illustId-${System.nanoTime()}.tmp")
                val total: Long
                try {
                    // 逐像素改 alpha、调色板量化和 LZW 是纯 CPU 活：限并发跑在 Default 上，不再挤占 IO/网络线程池。
                    val encodeContext = Dispatchers.Default.limitedParallelism(2)
                    withUgoira(context, illustId) { decoder ->
                        require(decoder.frames.isNotEmpty()) { downloadKey(R.string.ugoira_has_no_usable_frames) }
                        val first = decoder.decode(0, cacheFrame = false)
                        val width = first.width
                        val height = first.height
                        val pixels = IntArray(width * height)
                        FileOutputStream(temp).buffered().use { fileOut ->
                            GifEncoder(width, height, fileOut).use { encoder ->
                                for (index in decoder.frames.indices) {
                                    currentCoroutineContext().ensureActive()
                                    // 导出顺序读一次，像素复制后立即释放这张专用位图。
                                    val frame = if (index == 0) first else decoder.decode(index, cacheFrame = false)
                                    try {
                                        check(frame.width == width && frame.height == height) { downloadKey(R.string.ugoira_frame_size) }
                                        frame.getPixels(pixels, 0, width, 0, 0, width, height)
                                    } finally {
                                        frame.recycle()
                                    }
                                    withContext(encodeContext) {
                                        // GIF 没有透明度：Alpha 一律铺满
                                        for (i in pixels.indices) pixels[i] = pixels[i] or 0xFF000000.toInt()
                                        encoder.addFrame(pixels, decoder.frames[index].delayMs)
                                    }
                                    onProgress(temp.length(), -1L)
                                }
                            }
                        }
                    }
                    total = temp.length()
                    check(total > 0L) { downloadKey(R.string.ugoira_encoding_empty) }
                    val output = resolver.openOutputStream(uri) ?: error(downloadKey(R.string.couldnt_write_gallery))
                    output.use { out ->
                        FileInputStream(temp).use { input ->
                            val buffer = ByteArray(64 * 1024)
                            var written = 0L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val count = input.read(buffer)
                                if (count < 0) break
                                out.write(buffer, 0, count)
                                written += count
                                onProgress(written, total)
                            }
                            check(written == total) { downloadKey(R.string.gallery_write_incomplete) }
                        }
                    }
                } finally {
                    if (temp.exists()) temp.delete()
                }
                currentCoroutineContext().ensureActive()
                val publish = ContentValues().apply { put(Media.IS_PENDING, 0) }
                check(resolver.update(uri, publish, null, null) == 1) { downloadKey(R.string.gallery_publish_failed) }
            } catch (failure: Throwable) {
                runCatching { resolver.delete(uri, null, null) }.exceptionOrNull()?.let(failure::addSuppressed)
                throw failure
            }
            Result.success(Unit)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }

    private suspend fun save(
        context: Context,
        candidates: List<String>,
        subDir: String,
        name: (String) -> String,
        onCall: (Call) -> Unit = {},
        onPending: suspend (String) -> Unit = {},
        onProgress: (Long, Long) -> Unit = { _, _ -> },
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            var reason = downloadKey(R.string.no_original_image_url_available)
            for (url in candidates) {
                ensureActive()
                if (ShaftImg.eligibleUrl(url)) {
                    when (tryShaftSave(context, url, subDir, name(url), onCall, onPending, onProgress)) {
                        ShaftDownloadResult.DONE -> {
                            PixivOriginal.recordHit(url)
                            return@withContext Result.success(Unit)
                        }
                        ShaftDownloadResult.NOT_FOUND -> {
                            reason = "HTTP 404"
                            continue
                        }
                        ShaftDownloadResult.UNAVAILABLE -> Unit
                    }
                }
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", PixivRepository.UA)
                    .header("Referer", "https://www.pixiv.net/")
                    .build()
                val call = AppHttp.client.newCall(request)
                onCall(call)
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        reason = "HTTP ${response.code}"
                        // 扩展名错误会返回 403/404。限流、网络或存储出错不继续请求其他格式。
                        if (response.code == 403 || response.code == 404) return@use
                        error(reason)
                    }
                    val body = response.body ?: error(downloadKey(R.string.empty_response))
                    val fileName = name(url)
                    val mime = when (fileName.substringAfterLast('.', "").lowercase()) {
                        "png" -> "image/png"
                        "gif" -> "image/gif"
                        "webp" -> "image/webp"
                        else -> "image/jpeg"
                    }
                    val values = ContentValues().apply {
                        put(Media.DISPLAY_NAME, fileName)
                        put(Media.MIME_TYPE, mime)
                        put(Media.RELATIVE_PATH, listOf("Pictures/NexioPixiv", subDir).filter { it.isNotBlank() }.joinToString("/"))
                        put(Media.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(Media.EXTERNAL_CONTENT_URI, values) ?: error(downloadKey(R.string.gallery_create_failed))
                    try {
                        onPending(uri.toString())
                        val job = currentCoroutineContext()
                        val output = resolver.openOutputStream(uri) ?: error(downloadKey(R.string.couldnt_write_gallery))
                        output.use {
                            copyImage(body.byteStream(), it, body.contentLength()) { bytes, total ->
                                job.ensureActive()
                                check(!call.isCanceled()) { downloadKey(R.string.paused) }
                                onProgress(bytes, total)
                            }
                        }
                        job.ensureActive()
                        check(!call.isCanceled()) { downloadKey(R.string.paused) }
                        val publish = ContentValues().apply { put(Media.IS_PENDING, 0) }
                        check(resolver.update(uri, publish, null, null) == 1) { downloadKey(R.string.gallery_publish_failed) }
                    } catch (failure: Throwable) {
                        runCatching { resolver.delete(uri, null, null) }.exceptionOrNull()?.let(failure::addSuppressed)
                        throw failure
                    }
                    PixivOriginal.recordHit(url)
                    return@withContext Result.success(Unit)
                }
            }
            Result.failure(IllegalStateException(reason))
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            Result.failure(failure)
        }
    }

    /**
     * 走 ShaftImg 双 CDN 保存一张原图。
     *
     * 先把原图完整下进临时文件并校验魔数，成功后再建 MediaStore 行发布，避免 404 猜扩展名
     * 或 CDN 回退时反复插删相册行与落盘队列，也避免本地写盘失败被误判成 CDN 故障。
     */
    private suspend fun tryShaftSave(
        context: Context,
        url: String,
        subDir: String,
        fileName: String,
        onCall: (Call) -> Unit,
        onPending: suspend (String) -> Unit,
        onProgress: (Long, Long) -> Unit,
    ): ShaftDownloadResult {
        val job = currentCoroutineContext()
        return ShaftImgDownloader.download(
            url = url,
            tempDir = context.cacheDir,
            onCall = onCall,
            onProgress = onProgress,
            checkActive = { job.ensureActive() },
            publish = { temp ->
                publishFileToGallery(context, temp, subDir, fileName, onPending)
            },
        )
    }

    /** 把已校验完整的本地临时文件写入并公开到系统相册；失败时清理未公开的 MediaStore 行。 */
    private suspend fun publishFileToGallery(
        context: Context,
        file: File,
        subDir: String,
        fileName: String,
        onPending: suspend (String) -> Unit,
    ) {
        val resolver = context.contentResolver
        val mime = when (fileName.substringAfterLast('.', "").lowercase()) {
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
        val values = ContentValues().apply {
            put(Media.DISPLAY_NAME, fileName)
            put(Media.MIME_TYPE, mime)
            put(Media.RELATIVE_PATH, listOf("Pictures/NexioPixiv", subDir).filter { it.isNotBlank() }.joinToString("/"))
            put(Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(Media.EXTERNAL_CONTENT_URI, values) ?: error(downloadKey(R.string.gallery_create_failed))
        try {
            onPending(uri.toString())
            val job = currentCoroutineContext()
            val total = file.length()
            val output = resolver.openOutputStream(uri) ?: error(downloadKey(R.string.couldnt_write_gallery))
            output.use { out ->
                FileInputStream(file).use { input ->
                    val buffer = ByteArray(64 * 1024)
                    var copied = 0L
                    while (true) {
                        job.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        out.write(buffer, 0, count)
                        copied += count
                    }
                    check(copied == total) { downloadKey(R.string.gallery_write_incomplete) }
                }
            }
            job.ensureActive()
            val publish = ContentValues().apply { put(Media.IS_PENDING, 0) }
            check(resolver.update(uri, publish, null, null) == 1) { downloadKey(R.string.gallery_publish_failed) }
        } catch (failure: Throwable) {
            runCatching { resolver.delete(uri, null, null) }.exceptionOrNull()?.let(failure::addSuppressed)
            throw failure
        }
    }

    /** 在相册发布后、队列落盘前被杀进程时，识别已发布项。只清理自己未完成的记录。 */
    internal fun recover(context: Context, pendingUri: String): Boolean {
        val uri = pendingUri.toUri()
        val id = requireNotNull(uri.lastPathSegment?.toLongOrNull())
        require(uri == Uri.withAppendedPath(Media.EXTERNAL_CONTENT_URI, id.toString()))
        val resolver = context.contentResolver
        val columns = arrayOf(Media.IS_PENDING, Media.OWNER_PACKAGE_NAME)
        val cursor = resolver.query(uri, columns, null, null, null) ?: error(downloadKey(R.string.couldnt_read_gallery))
        cursor.use {
            if (!it.moveToFirst() || it.getString(1) != context.packageName) return false
            if (it.getInt(0) == 0) return true
        }
        check(resolver.delete(uri, null, null) == 1) { downloadKey(R.string.couldnt_remove_partial_image) }
        return false
    }

    /**
     * 移除没在下载的失败 / 等待页时，顺手把它留下的未完成相册行删掉。
     * 只删自己还没发布的（IS_PENDING = 1）；已经发布的图不动，没有这一行也不管。
     */
    internal fun cancelPending(context: Context, pendingUri: String) {
        val uri = pendingUri.toUri()
        val id = uri.lastPathSegment?.toLongOrNull() ?: return
        if (uri != Uri.withAppendedPath(Media.EXTERNAL_CONTENT_URI, id.toString())) return
        val resolver = context.contentResolver
        val cursor = resolver.query(uri, arrayOf(Media.IS_PENDING, Media.OWNER_PACKAGE_NAME), null, null, null) ?: return
        cursor.use {
            if (!it.moveToFirst() || it.getString(1) != context.packageName) return
            if (it.getInt(0) != 1) return
        }
        resolver.delete(uri, null, null)
    }
}

/** 拒绝空、截断或被网关替换成 HTML 的响应。未知长度也可展示已下载字节数。 */
internal fun copyImage(input: InputStream, output: OutputStream, length: Long, progress: (Long, Long) -> Unit) {
    val source = input.buffered()
    source.mark(12)
    val head = ByteArray(12)
    var offset = 0
    while (offset < head.size) {
        val count = source.read(head, offset, head.size - offset)
        check(count > 0) { downloadKey(R.string.incomplete_image) }
        offset += count
    }
    source.reset()
    val signature = head.toString(Charsets.ISO_8859_1)
    check(
        signature.startsWith("\u00ff\u00d8\u00ff") || signature.startsWith("\u0089PNG\r\n\u001a\n") ||
            signature.startsWith("GIF87a") || signature.startsWith("GIF89a") ||
            (signature.startsWith("RIFF") && signature.endsWith("WEBP")),
    ) { downloadKey(R.string.server_didnt_return_image) }
    val buffer = ByteArray(64 * 1024)
    var bytes = 0L
    while (true) {
        val count = source.read(buffer)
        if (count < 0) break
        output.write(buffer, 0, count)
        bytes += count
        progress(bytes, length)
    }
    check(length < 0L || bytes == length) { downloadKey(R.string.incomplete_image) }
}
