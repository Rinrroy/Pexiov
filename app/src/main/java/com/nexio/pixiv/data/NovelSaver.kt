package com.nexio.pixiv.data

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** 把小说正文存成 txt（Download/NexioPixiv），API 29+ 分区存储，无需权限。 */
object NovelSaver {

    suspend fun saveText(
        context: Context,
        fileName: String,
        text: String,
        subDir: String = "",
    ): Result<Unit> = saveBytes(context, fileName, "text/plain", text.toByteArray(Charsets.UTF_8), subDir)

    /**
     * 小说导出成 EPUB（文字 + 内嵌插图）：先取插图（失败的单张跳过），再交给 [NovelEpub] 打包。
     * 需要调用方先拿到带正文与 [Novel.embeddedImages] 的详情。
     */
    suspend fun saveEpub(
        context: Context,
        novel: Novel,
        subDir: String = "",
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val images = HashMap<String, EpubImage>()
                novel.embeddedImages.forEach { (key, image) ->
                    val url = image.originalUrl.ifBlank { image.displayUrl }
                    if (url.isBlank()) return@forEach
                    val fetched = fetchImage(url) ?: return@forEach
                    val (ext, mime) = imageKind(url, fetched.first)
                    val safeKey = key.replace(Regex("[^A-Za-z0-9_-]"), "_")
                    images[key] = EpubImage("$safeKey.$ext", mime, fetched.second)
                }
                val bytes = NovelEpub.build(novel, images)
                saveBytes(context, "pixiv_novel_${novel.id}.epub", "application/epub+zip", bytes, subDir)
                    .getOrThrow()
            }
        }

    private fun fetchImage(url: String): Pair<String, ByteArray>? = runCatching {
        val request = Request.Builder().url(url).header("Referer", "https://www.pixiv.net/").build()
        AppHttp.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            val type = response.header("Content-Type").orEmpty()
            val bytes = response.body?.bytes() ?: return@use null
            if (bytes.isEmpty() || bytes.size > MAX_EPUB_IMAGE_BYTES) return@use null
            type to bytes
        }
    }.getOrNull()

    private fun imageKind(url: String, contentType: String): Pair<String, String> {
        val clean = contentType.substringBefore(';').trim().lowercase()
        when (clean) {
            "image/jpeg", "image/jpg" -> return "jpg" to "image/jpeg"
            "image/png" -> return "png" to "image/png"
            "image/gif" -> return "gif" to "image/gif"
            "image/webp" -> return "webp" to "image/webp"
        }
        val path = url.substringBefore('?').substringBefore('#').lowercase()
        return when {
            path.endsWith(".png") -> "png" to "image/png"
            path.endsWith(".gif") -> "gif" to "image/gif"
            path.endsWith(".webp") -> "webp" to "image/webp"
            else -> "jpg" to "image/jpeg"
        }
    }

    private const val MAX_EPUB_IMAGE_BYTES = 24 * 1024 * 1024

    /** 把任意字节存成下载文件（Download/NexioPixiv），API 29+ 分区存储，无需权限。 */
    suspend fun saveBytes(
        context: Context,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        subDir: String = "",
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, mimeType)
                    put(
                        MediaStore.Downloads.RELATIVE_PATH,
                        listOfNotNull("Download/NexioPixiv", subDir.takeIf { it.isNotBlank() })
                            .joinToString("/"),
                    )
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    ?: error(t(R.string.couldnt_create_media_entry))
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        out.write(bytes)
                    } ?: error(t(R.string.couldnt_write_file))
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (t: Throwable) {
                    resolver.delete(uri, null, null)
                    throw t
                }
                Unit
            }
        }
}
