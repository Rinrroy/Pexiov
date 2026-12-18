package com.nexio.pixiv.data

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** 把排行图片存进系统相册（Pictures/NexioPixiv）。API 29+ 分区存储，无需权限。 */
object ImageSaver {

    suspend fun saveToGallery(
        context: Context,
        url: String,
        fileName: String,
        subDir: String = "",
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", PixivRepository.UA)
                    .header("Referer", "https://www.pixiv.net/")
                    .build()
                val bytes = AppHttp.client.newCall(request).execute().use { response ->
                    check(response.isSuccessful) { "HTTP ${response.code}" }
                    response.body?.bytes() ?: error("空响应")
                }

                val resolver = context.contentResolver
                // MIME 必须跟扩展名对上：对不上时 MediaStore 会自作主张再补一个后缀
                // （原图是 png 时出现过 `xxx_p0.png.jpg`），文件名就脏了。
                val mime = when (fileName.substringAfterLast('.', "").lowercase()) {
                    "png" -> "image/png"
                    "gif" -> "image/gif"
                    "webp" -> "image/webp"
                    else -> "image/jpeg"
                }
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, mime)
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        listOfNotNull("Pictures/NexioPixiv", subDir.takeIf { it.isNotBlank() })
                            .joinToString("/"),
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: error("MediaStore 插入失败")
                try {
                    resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("无法写入")
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (t: Throwable) {
                    resolver.delete(uri, null, null)
                    throw t
                }
                Unit
            }
        }

    /**
     * 保存**原图**：依次尝试 [candidates] 里的地址（原图扩展名不确定），第一个成功的就留下。
     * 文件名后缀按命中的扩展名走。
     */
    suspend fun saveOriginal(
        context: Context,
        candidates: List<String>,
        fileNameBase: String,
        subDir: String = "",
    ): Result<Unit> {
        if (candidates.isEmpty()) return Result.failure(IllegalStateException("没有可用的原图地址"))
        var last: Throwable? = null
        for (url in candidates) {
            val ext = PixivOriginal.guessedExtension(url)
            val result = saveToGallery(context, url, "$fileNameBase.$ext", subDir)
            if (result.isSuccess) return result
            last = result.exceptionOrNull()
        }
        return Result.failure(last ?: IllegalStateException("原图下载失败"))
    }
}
