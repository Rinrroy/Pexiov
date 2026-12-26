package com.nexio.pixiv.data

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.io.InputStream
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source

/** 谷歌云盘上传失败（消息直接给界面显示）。 */
internal class GoogleDriveException(
    message: String,
    val needReconnect: Boolean = false,
    val retryable: Boolean = false,
) : Exception(message)

/** Drive v3 的纯规则：地址、查询语句、元数据、multipart 组装与错误映射（单测直接覆盖）。 */
internal object GoogleDriveApi {
    const val FILES_URL = "https://www.googleapis.com/drive/v3/files"
    const val UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
    const val FOLDER_MIME = "application/vnd.google-apps.folder"
    const val ROOT_FOLDER = "Pexiov"
    const val SIMPLE_UPLOAD_LIMIT = 5L * 1024 * 1024

    private fun enc(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    /** Drive 查询语句里的单引号/反斜杠要转义，不然目录名带 ' 就 400。 */
    fun escapeQuery(value: String): String = value.replace("\\", "\\\\").replace("'", "\\'")

    fun folderQuery(name: String, parentId: String): String =
        "name = '${escapeQuery(name)}' and mimeType = '$FOLDER_MIME' and trashed = false and '$parentId' in parents"

    fun folderListUrl(name: String, parentId: String): String =
        "$FILES_URL?q=${enc(folderQuery(name, parentId))}&fields=${enc("files(id,name)")}&spaces=drive&pageSize=10"

    fun folderCreateUrl(): String = "$FILES_URL?fields=${enc("id,name")}"

    fun multipartUploadUrl(): String = "$UPLOAD_URL?uploadType=multipart&fields=${enc("id,name,size")}"

    fun resumableUploadUrl(): String = "$UPLOAD_URL?uploadType=resumable&fields=${enc("id,name,size")}"

    /** 文件/目录元数据 JSON：名字、父目录、MIME。 */
    fun metadataJson(name: String, mimeType: String, parentId: String): String = JsonObject().apply {
        addProperty("name", name)
        addProperty("mimeType", mimeType)
        add("parents", com.google.gson.JsonArray().apply { add(parentId) })
    }.toString()

    fun parseFolderId(json: String): String? = runCatching {
        val files = JsonParser.parseString(json).asJsonObject.getAsJsonArray("files")
        files?.firstOrNull()?.asJsonObject?.get("id")?.takeIf { it.isJsonPrimitive }?.asString
    }.getOrNull()

    fun parseFileId(json: String): String? = runCatching {
        JsonParser.parseString(json).asJsonObject.get("id")?.takeIf { it.isJsonPrimitive }?.asString?.takeIf {
            it.isNotBlank()
        }
    }.getOrNull()

    fun folderCacheDecode(json: String?): MutableMap<String, String> {
        if (json.isNullOrBlank()) return mutableMapOf()
        return runCatching {
            val obj = JsonParser.parseString(json).asJsonObject
            obj.entrySet().mapNotNull { (key, value) ->
                if (key.isNotBlank() && value.isJsonPrimitive) key to value.asString else null
            }.toMap().toMutableMap()
        }.getOrDefault(mutableMapOf())
    }

    fun folderCacheEncode(map: Map<String, String>): String = JsonObject().apply {
        map.forEach { (key, value) -> addProperty(key, value) }
    }.toString()

    /** multipart/related 的头部（元数据 + 媒体类型）。 */
    fun multipartHeader(boundary: String, metadataJson: String, mimeType: String): String =
        "--$boundary\r\n" +
            "Content-Type: application/json; charset=UTF-8\r\n\r\n" +
            metadataJson + "\r\n" +
            "--$boundary\r\n" +
            "Content-Type: $mimeType\r\n\r\n"

    fun multipartFooter(boundary: String): String = "\r\n--$boundary--\r\n"

    fun newBoundary(): String = "pexiov-" + UUID.randomUUID().toString().replace("-", "")
}

/** 上传失败原因 → 界面文案 / 能否重连或重试。 */
internal data class DriveFailure(
    val message: String,
    val needReconnect: Boolean = false,
    val retryable: Boolean = false,
    val folderMissing: Boolean = false,
)

internal fun driveFailure(status: Int, body: String): DriveFailure {
    val reason = runCatching {
        val error = JsonParser.parseString(body).asJsonObject.getAsJsonObject("error")
        val reasons = error?.getAsJsonArray("errors")
        val first = reasons?.firstOrNull()?.asJsonObject?.get("reason")?.takeIf { it.isJsonPrimitive }?.asString
        first ?: error?.get("status")?.takeIf { it.isJsonPrimitive }?.asString
    }.getOrNull()
    val detail = runCatching {
        JsonParser.parseString(body).asJsonObject.getAsJsonObject("error")?.get("message")?.asString
    }.getOrNull()
    return when {
        status == 401 -> DriveFailure("谷歌授权失效了，请重新连接云盘喵", needReconnect = true)
        status == 403 && reason in setOf("rateLimitExceeded", "userRateLimitExceeded") ->
            DriveFailure("谷歌云盘请求太频繁，稍后重试喵", retryable = true)
        status == 403 && reason == "storageQuotaExceeded" -> DriveFailure("谷歌云端硬盘空间不够了喵")
        status == 404 -> DriveFailure("云盘目录不见了，重试一次喵", folderMissing = true)
        status == 429 -> DriveFailure("谷歌云盘限流了，稍后重试喵", retryable = true)
        status in 500..599 -> DriveFailure("谷歌云盘暂时打瞌睡了（HTTP $status），稍后重试喵", retryable = true)
        else -> DriveFailure(
            "谷歌云盘上传失败（HTTP $status）" + detail?.takeIf { it.isNotBlank() }?.let { "：${it.take(80)}" }.orEmpty() + " 喵",
        )
    }
}

/**
 * 谷歌云盘上传（只操作本应用在云盘里创建的目录与文件，scope = drive.file）。
 *
 * 小文件走 multipart 一次传完；超过 5 MB 走 resumable（先拿会话地址，再流式 PUT）。
 * 目录固定在「我的云端硬盘 / Pexiov / <类型>」，目录 id 缓存在本机，删掉了会自动重建。
 */
internal object GoogleDrive {
    private class TokenExpired : Exception()

    private class Retryable(val failure: DriveFailure) : Exception(failure.message)

    private val folderMutex = Mutex()

    /** 上传一个文件，返回云盘文件 id。 */
    suspend fun upload(
        name: String,
        mimeType: String,
        size: Long,
        open: () -> InputStream,
        folders: List<String>,
    ): String = withContext(Dispatchers.IO) {
        uploadOnce(name, mimeType, size, open, folders)
    }

    private suspend fun uploadOnce(
        name: String,
        mimeType: String,
        size: Long,
        open: () -> InputStream,
        folders: List<String>,
    ): String {
        var token = GoogleAuth.accessToken() ?: throw GoogleDriveException("谷歌云盘还没有连接喵", needReconnect = true)
        var refreshedOnce = false
        var delayedOnce = false
        var folderReset = false
        while (true) {
            try {
                val folderId = resolveFolder(folders, token)
                return if (size <= GoogleDriveApi.SIMPLE_UPLOAD_LIMIT) {
                    uploadMultipart(name, mimeType, folderId, size, open, token)
                } else {
                    uploadResumable(name, mimeType, folderId, size, open, token)
                }
            } catch (_: TokenExpired) {
                if (refreshedOnce) {
                    throw GoogleDriveException("谷歌授权失效了，请重新连接云盘喵", needReconnect = true)
                }
                refreshedOnce = true
                GoogleAuth.invalidateAccessToken()
                token = GoogleAuth.accessToken()
                    ?: throw GoogleDriveException("谷歌授权失效了，请重新连接云盘喵", needReconnect = true)
            } catch (retry: Retryable) {
                if (retry.failure.folderMissing && !folderReset) {
                    folderReset = true
                    clearFolderCache()
                    continue
                }
                if (retry.failure.retryable && !delayedOnce) {
                    delayedOnce = true
                    delay(1500L)
                    continue
                }
                throw GoogleDriveException(retry.failure.message, retry.failure.needReconnect, retry.failure.retryable)
            } catch (error: IOException) {
                throw GoogleDriveException("连不上谷歌，检查网络或代理喵", retryable = true)
            }
        }
    }

    private fun httpClient() = AppHttp.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    /** 上传路径：Pexiov / [子目录…]。返回最末级目录 id。 */
    private suspend fun resolveFolder(folders: List<String>, token: String): String = folderMutex.withLock {
        val parts = (listOf(GoogleDriveApi.ROOT_FOLDER) + folders).map { cleanFolder(it) }.filter { it.isNotBlank() }
        val cache = GoogleDriveApi.folderCacheDecode(GoogleAuth.folderCache())
        var parent = "root"
        var path = ""
        for (part in parts) {
            path = if (path.isEmpty()) part else "$path/$part"
            val cached = cache[path]
            if (cached != null) {
                parent = cached
                continue
            }
            val id = findFolder(part, parent, token) ?: createFolder(part, parent, token)
            cache[path] = id
            GoogleAuth.saveFolderCache(GoogleDriveApi.folderCacheEncode(cache))
            parent = id
        }
        parent
    }

    private fun cleanFolder(raw: String): String = raw.trim().replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_").take(60)

    private fun clearFolderCache() {
        GoogleAuth.saveFolderCache("")
    }

    private fun findFolder(name: String, parentId: String, token: String): String? {
        val request = Request.Builder()
            .url(GoogleDriveApi.folderListUrl(name, parentId))
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        httpClient().newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            check(response.code, body)
            return GoogleDriveApi.parseFolderId(body)
        }
    }

    private fun createFolder(name: String, parentId: String, token: String): String {
        val metadata = GoogleDriveApi.metadataJson(name, GoogleDriveApi.FOLDER_MIME, parentId)
        val request = Request.Builder()
            .url(GoogleDriveApi.folderCreateUrl())
            .header("Authorization", "Bearer $token")
            .post(metadata.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .build()
        httpClient().newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            check(response.code, body)
            return GoogleDriveApi.parseFileId(body) ?: throw Retryable(driveFailure(response.code, body))
        }
    }

    private fun uploadMultipart(
        name: String,
        mimeType: String,
        parentId: String,
        size: Long,
        open: () -> InputStream,
        token: String,
    ): String {
        val boundary = GoogleDriveApi.newBoundary()
        val metadata = GoogleDriveApi.metadataJson(name, mimeType, parentId)
        val body = MultipartUploadBody(boundary, metadata, mimeType, size, open)
        val request = Request.Builder()
            .url(GoogleDriveApi.multipartUploadUrl())
            .header("Authorization", "Bearer $token")
            .post(body)
            .build()
        httpClient().newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            check(response.code, text)
            return GoogleDriveApi.parseFileId(text) ?: throw IOException("谷歌云盘响应里没有文件 id")
        }
    }

    private fun uploadResumable(
        name: String,
        mimeType: String,
        parentId: String,
        size: Long,
        open: () -> InputStream,
        token: String,
    ): String {
        val metadata = GoogleDriveApi.metadataJson(name, mimeType, parentId)
        val start = Request.Builder()
            .url(GoogleDriveApi.resumableUploadUrl())
            .header("Authorization", "Bearer $token")
            .header("X-Upload-Content-Type", mimeType)
            .header("X-Upload-Content-Length", size.toString())
            .post(metadata.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .build()
        val location = httpClient().newCall(start).execute().use { response ->
            val text = response.body?.string().orEmpty()
            check(response.code, text)
            response.header("Location") ?: throw IOException("谷歌云盘没有返回上传地址")
        }
        val put = Request.Builder()
            .url(location)
            .header("Authorization", "Bearer $token")
            .put(StreamUploadBody(mimeType.toMediaType(), size, open))
            .build()
        httpClient().newCall(put).execute().use { response ->
            val text = response.body?.string().orEmpty()
            check(response.code, text)
            return GoogleDriveApi.parseFileId(text) ?: throw IOException("谷歌云盘响应里没有文件 id")
        }
    }

    /** 非 2xx 统一抛出：401 让上层刷新令牌，其余映射成可读原因。 */
    private fun check(status: Int, body: String) {
        if (status in 200..299) return
        if (status == 401) throw TokenExpired()
        throw Retryable(driveFailure(status, body))
    }

    private class MultipartUploadBody(
        private val boundary: String,
        private val metadata: String,
        private val mimeType: String,
        private val size: Long,
        private val open: () -> InputStream,
    ) : RequestBody() {
        private val header = GoogleDriveApi.multipartHeader(boundary, metadata, mimeType).toByteArray(Charsets.UTF_8)
        private val footer = GoogleDriveApi.multipartFooter(boundary).toByteArray(Charsets.UTF_8)

        override fun contentType(): MediaType = "multipart/related; boundary=$boundary".toMediaType()

        override fun contentLength(): Long = if (size < 0) -1L else header.size + size + footer.size

        override fun writeTo(sink: BufferedSink) {
            sink.write(header)
            open().source().use { source -> sink.writeAll(source) }
            sink.write(footer)
        }
    }

    private class StreamUploadBody(
        private val type: MediaType,
        private val length: Long,
        private val open: () -> InputStream,
    ) : RequestBody() {
        override fun contentType(): MediaType = type

        override fun contentLength(): Long = length

        override fun writeTo(sink: BufferedSink) {
            open().source().use { source -> sink.writeAll(source) }
        }
    }
}
