package com.nexio.pixiv.data

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** 把排行图片存进系统相册（Pictures/NexioPixiv）。API 29+ 分区存储，无需权限。 */
object ImageSaver {

    suspend fun saveToGallery(context: Context, url: String, fileName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val client = OkHttpClient()
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", PixivRepository.UA)
                    .header("Referer", "https://www.pixiv.net/")
                    .build()
                val bytes = client.newCall(request).execute().use { response ->
                    check(response.isSuccessful) { "HTTP ${response.code}" }
                    response.body?.bytes() ?: error("空响应")
                }

                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/NexioPixiv")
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
}
