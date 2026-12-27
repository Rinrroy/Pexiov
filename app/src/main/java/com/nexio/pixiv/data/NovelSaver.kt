package com.nexio.pixiv.data

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 把小说正文存成 txt（Download/NexioPixiv），API 29+ 分区存储，无需权限。 */
object NovelSaver {

    suspend fun saveText(
        context: Context,
        fileName: String,
        text: String,
        subDir: String = "",
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "text/plain")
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
                        out.write(text.toByteArray(Charsets.UTF_8))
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
