package com.nexio.pixiv.data

import android.os.Build
import androidx.core.content.edit
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.BuildConfig
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** 反馈类型：`wire` 是服务端字段值。 */
enum class FeedbackKind(val wire: String) {
    Bug("bug"),
    Feature("feature"),
    ;

    companion object {
        fun fromWire(value: String): FeedbackKind = if (value == "feature") Feature else Bug
    }
}

/** 时间线一条：每次改状态都会追加，用户在「我的反馈」里看到推进过程。 */
data class FeedbackTimelineEntry(
    val status: String,
    val note: String,
    val version: String,
    val at: String,
)

/** 反馈附件元数据（图片或压缩包）。 */
data class FeedbackAttachmentInfo(
    val name: String,
    val mime: String,
    val kind: String,
    val size: Int,
)

/** 待提交的附件：内存里的原始字节；[kind] 为 `image`、`archive` 或 `file`。 */
data class FeedbackDraftAttachment(
    val name: String,
    val mime: String,
    val kind: String,
    val bytes: ByteArray,
)

/** 反馈附件规则（纯逻辑，可 JVM 单测）：分类、大小上限、文件名清洗。 */
internal object FeedbackAttachments {
    const val KIND_IMAGE = "image"
    const val KIND_ARCHIVE = "archive"
    const val KIND_FILE = "file"

    const val MAX_COUNT = 5
    const val MAX_IMAGE_BYTES = 6 * 1024 * 1024
    const val MAX_ARCHIVE_BYTES = 15 * 1024 * 1024
    const val MAX_TOTAL_BYTES = 20 * 1024 * 1024

    private val imageExts = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")
    private val archiveExts = setOf("zip", "7z", "rar", "tar", "gz", "tgz", "bz2", "xz")
    private val archiveMimes = setOf(
        "application/zip",
        "application/x-zip-compressed",
        "application/x-7z-compressed",
        "application/x-rar-compressed",
        "application/vnd.rar",
        "application/gzip",
        "application/x-gzip",
        "application/x-tar",
        "application/x-bzip2",
        "application/x-xz",
    )

    fun extension(name: String): String = name.substringAfterLast('.', "").lowercase()

    /** 按 MIME 与扩展名判断附件类型；图片 / 压缩包之外都归到普通文件，完全没有线索才返回 null。 */
    fun kindOf(mime: String?, name: String): String? {
        val m = mime?.lowercase()?.substringBefore(';')?.trim().orEmpty()
        val ext = extension(name)
        if (m.startsWith("image/") || ext in imageExts) return KIND_IMAGE
        if (m in archiveMimes || ext in archiveExts) return KIND_ARCHIVE
        if (m.isNotEmpty() || ext.isNotEmpty() || name.isNotBlank()) return KIND_FILE
        return null
    }

    fun maxBytes(kind: String): Int = if (kind == KIND_IMAGE) MAX_IMAGE_BYTES else MAX_ARCHIVE_BYTES

    /** 超出限制时返回提示文案，否则 null。 */
    fun validate(existing: List<FeedbackDraftAttachment>, incomingCount: Int, incomingBytes: Long): String? {
        if (existing.size + incomingCount > MAX_COUNT) return t(R.string.add_up_attachments, MAX_COUNT)
        if (incomingBytes > MAX_TOTAL_BYTES) return t(R.string.attachments_exceed_20_mb_total)
        val total = existing.sumOf { it.bytes.size.toLong() } + incomingBytes
        if (total > MAX_TOTAL_BYTES) return t(R.string.attachments_exceed_20_mb_total)
        return null
    }

    /** 服务端文件名只留安全的字母数字和 . _ - 和中文，长度压到 80 以内。 */
    fun safeName(raw: String): String {
        val cleaned = raw.map { ch ->
            if (ch.isLetterOrDigit() || ch == '.' || ch == '_' || ch == '-') ch else '_'
        }.joinToString("").trim('.', '_')
        return (cleaned.ifBlank { "attachment" }).take(80)
    }
}

/** 一条反馈（不含 device_id / email）。 */
data class FeedbackRecord(
    val id: String,
    val kind: FeedbackKind,
    val title: String,
    val content: String,
    val status: String,
    val statusNote: String,
    val version: String,
    val createdAt: String,
    val updatedAt: String,
    val timeline: List<FeedbackTimelineEntry>,
    val attachments: List<FeedbackAttachmentInfo> = emptyList(),
)

/** 一条对外开发进度。 */
data class RoadmapRecord(
    val id: String,
    val kind: FeedbackKind,
    val title: String,
    val summary: String,
    val status: String,
    val statusNote: String,
    val version: String,
    val updatedAt: String,
)

/** 开发进度分页结果；[hasMore] 为 false 表示已拉完。 */
data class RoadmapPage(
    val records: List<RoadmapRecord>,
    val hasMore: Boolean = false,
)

/**
 * 应用内反馈的数据层：HTTP 走 [AppHttp]，接口与 VPS 上的 `/opt/pexiov-feedback/server.py` 对应。
 *
 * 身份是匿名 device_id（本机随机 UUID）+ 自填邮箱；设备与系统信息由客户端自动附带，用户不用填。
 * 地址走 pexiov.top（Cloudflare 隧道转发到后端，不暴露 VPS IP），
 * 因为 pexiov.cc.cd 走 Cloudflare 在国内网络会被间歇重置。
 */
object FeedbackClient {

    /** 反馈接口根地址：https://pexiov.top 经 Cloudflare 隧道 → 后端 8011。 */
    internal const val BASE_URL = "https://pexiov.top/api/feedback"

    /** 与服务端 `MAX_*` 保持一致。 */
    const val MAX_TITLE_LENGTH = 80
    const val MAX_CONTENT_LENGTH = 2000
    const val MAX_EMAIL_LENGTH = 120

    /** 与服务端保持一致：最多 5 个附件，单张图片 6MB、单个压缩包 15MB、合计 20MB。 */
    const val MAX_ATTACHMENTS = FeedbackAttachments.MAX_COUNT
    const val MAX_IMAGE_BYTES = FeedbackAttachments.MAX_IMAGE_BYTES
    const val MAX_ARCHIVE_BYTES = FeedbackAttachments.MAX_ARCHIVE_BYTES
    const val MAX_TOTAL_ATTACHMENT_BYTES = FeedbackAttachments.MAX_TOTAL_BYTES

    /** 开发进度分页大小：首屏 10 条，触底继续追加。 */
    const val ROADMAP_PAGE_SIZE = 10

    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val EMAIL_PATTERN = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

    /** 本机匿名设备标识；第一次用到时生成并落盘。 */
    internal fun deviceId(): String {
        val prefs = AppSettings.prefs()
        prefs.getString(PrefsKeys.FEEDBACK_DEVICE_ID, null)?.takeIf { it.isNotBlank() }?.let { return it }
        val id = UUID.randomUUID().toString()
        prefs.edit { putString(PrefsKeys.FEEDBACK_DEVICE_ID, id) }
        return id
    }

    /** 表单底部那行「版本 · 系统 · 机型」。 */
    internal fun deviceSummary(): String {
        val os = if (Build.VERSION.RELEASE.isNullOrBlank()) "Android" else "Android ${Build.VERSION.RELEASE}"
        return listOf("v${BuildConfig.VERSION_NAME}", os, Build.MODEL.orEmpty())
            .filter { it.isNotBlank() && it != "v" }
            .joinToString(" · ")
    }

    /** 提交一条反馈，成功返回服务端单号。[attachments] 为可选图片 / 压缩包（走 JSON base64 一并上传）。 */
    suspend fun submit(
        kind: FeedbackKind,
        title: String,
        content: String,
        email: String = "",
        attachments: List<FeedbackDraftAttachment> = emptyList(),
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = content.trim()
            if (trimmed.length < 5) throw IllegalArgumentException(t(R.string.please_write_at_least_5))
            val mail = email.trim()
            if (mail.isNotEmpty() && !EMAIL_PATTERN.matches(mail)) {
                throw IllegalArgumentException(t(R.string.that_email_doesnt_look_right))
            }
            FeedbackAttachments.validate(
                existing = emptyList(),
                incomingCount = attachments.size,
                incomingBytes = attachments.sumOf { it.bytes.size.toLong() },
            )?.let { throw IllegalArgumentException(it) }
            attachments.forEach { a ->
                if (a.bytes.isEmpty()) throw IllegalArgumentException(t(R.string.attachment_empty_filename, a.name))
                if (a.bytes.size > FeedbackAttachments.maxBytes(a.kind)) {
                    throw IllegalArgumentException(
                        t(if (a.kind == FeedbackAttachments.KIND_IMAGE) R.string.image_too_large else R.string.file_too_large),
                    )
                }
            }
            val payload = JsonObject().apply {
                addProperty("device_id", deviceId())
                addProperty("type", kind.wire)
                addProperty("title", title.trim().take(MAX_TITLE_LENGTH))
                addProperty("content", trimmed.take(MAX_CONTENT_LENGTH))
                addProperty("email", mail.take(MAX_EMAIL_LENGTH))
                addProperty("app_version", BuildConfig.VERSION_NAME)
                addProperty("platform", "Android")
                addProperty("os_version", Build.VERSION.RELEASE.orEmpty())
                addProperty("device_model", Build.MODEL.orEmpty())
                addProperty("locale", I18n.locale.toLanguageTag())
                if (attachments.isNotEmpty()) {
                    val array = com.google.gson.JsonArray()
                    attachments.forEach { a ->
                        array.add(
                            JsonObject().apply {
                                addProperty("name", FeedbackAttachments.safeName(a.name))
                                addProperty("mime", a.mime.ifBlank { "application/octet-stream" })
                                addProperty("kind", a.kind)
                                addProperty("data", java.util.Base64.getEncoder().encodeToString(a.bytes))
                            },
                        )
                    }
                    add("attachments", array)
                }
            }
            val request = Request.Builder()
                .url(BASE_URL)
                .post(AppJson.gson.toJson(payload).toRequestBody(JSON))
                .build()
            val resp = execute(request)
            val json = parseObject(resp.first)
            if (!resp.second) {
                throw IllegalStateException(
                    json?.stringOrEmpty("error")?.ifBlank { null }
                        ?: t(R.string.submit_failed_http, resp.third),
                )
            }
            json?.stringOrEmpty("id").orEmpty()
        }.friendly()
    }

    /** 查这台设备提交过的反馈，从新到旧。 */
    suspend fun fetchMine(limit: Int = 100): Result<List<FeedbackRecord>> = withContext(Dispatchers.IO) {
        runCatching {
            val url = "$BASE_URL/mine?device_id=${encodeQuery(deviceId())}&limit=$limit"
            val resp = execute(Request.Builder().url(url).get().build())
            val json = parseOrThrow(resp)
            json.get("records")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { item ->
                item.takeIf { it.isJsonObject }?.asJsonObject?.toFeedbackRecord()
            }.orEmpty()
        }.friendly()
    }

    /** 删除自己提交的一条反馈：服务端按 device_id 校验归属，别人的删不掉。 */
    suspend fun deleteMine(id: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (id.isBlank()) throw IllegalArgumentException(t(R.string.missing_feedback_id))
            val payload = JsonObject().apply {
                addProperty("device_id", deviceId())
                addProperty("id", id)
            }
            val request = Request.Builder()
                .url("$BASE_URL/delete")
                .post(AppJson.gson.toJson(payload).toRequestBody(JSON))
                .build()
            val json = parseOrThrow(execute(request))
            if (json.get("ok")?.takeIf { it.isJsonPrimitive }?.asBoolean != true) {
                throw IllegalStateException(t(R.string.delete_failed))
            }
        }.friendly()
    }

    /** 公开的开发进度列表（只读，分页）。 */
    suspend fun fetchRoadmap(
        offset: Int = 0,
        limit: Int = ROADMAP_PAGE_SIZE,
        kind: FeedbackKind? = null,
    ): Result<RoadmapPage> = withContext(Dispatchers.IO) {
        runCatching {
            val url = buildString {
                append(BASE_URL).append("/roadmap?limit=").append(limit).append("&offset=").append(offset)
                if (kind != null) append("&type=").append(kind.wire)
            }
            val json = parseOrThrow(execute(Request.Builder().url(url).get().build()))
            val records = json.get("records")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { item ->
                item.takeIf { it.isJsonObject }?.asJsonObject?.toRoadmapRecord()
            }.orEmpty()
            val hasMore = json.get("has_more")?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false
            RoadmapPage(records, hasMore)
        }.friendly()
    }

    /** 执行请求：返回（正文, 是否 2xx, 状态码）。 */
    private fun execute(request: Request): Triple<String, Boolean, Int> {
        AppHttp.client.newCall(request).execute().use { response ->
            return Triple(response.body?.string().orEmpty(), response.isSuccessful, response.code)
        }
    }

    /** HTTP 非 2xx 统一转成可展示文案：优先用服务端的 `error` 字段。 */
    private fun parseOrThrow(resp: Triple<String, Boolean, Int>): JsonObject {
        val json = parseObject(resp.first)
        if (!resp.second) {
            throw IllegalStateException(
                json?.stringOrEmpty("error")?.ifBlank { null }
                    ?: t(R.string.server_error_http, resp.third),
            )
        }
        return json ?: throw IllegalStateException(t(R.string.malformed_response))
    }

    private fun parseObject(text: String): JsonObject? = runCatching {
        JsonParser.parseString(text).takeIf { it.isJsonObject }?.asJsonObject
    }.getOrNull()

    private fun JsonObject.stringOrEmpty(key: String): String =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()

    private fun JsonObject.toFeedbackRecord(): FeedbackRecord {
        val timeline = get("timeline")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { entry ->
            entry.takeIf { it.isJsonObject }?.asJsonObject?.let { obj ->
                FeedbackTimelineEntry(
                    status = obj.stringOrEmpty("status"),
                    note = obj.stringOrEmpty("note"),
                    version = obj.stringOrEmpty("version"),
                    at = obj.stringOrEmpty("at"),
                )
            }
        }.orEmpty()
        val attachments = get("attachments")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { item ->
            item.takeIf { it.isJsonObject }?.asJsonObject?.let { obj ->
                FeedbackAttachmentInfo(
                    name = obj.stringOrEmpty("name"),
                    mime = obj.stringOrEmpty("mime"),
                    kind = obj.stringOrEmpty("kind"),
                    size = obj.get("size")?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asInt }.getOrNull() } ?: 0,
                )
            }
        }.orEmpty()
        return FeedbackRecord(
            id = stringOrEmpty("id"),
            kind = FeedbackKind.fromWire(stringOrEmpty("type")),
            title = stringOrEmpty("title"),
            content = stringOrEmpty("content"),
            status = stringOrEmpty("status"),
            statusNote = stringOrEmpty("status_note"),
            version = stringOrEmpty("version"),
            createdAt = stringOrEmpty("created_at"),
            updatedAt = stringOrEmpty("updated_at"),
            timeline = timeline,
            attachments = attachments,
        )
    }

    private fun JsonObject.toRoadmapRecord(): RoadmapRecord = RoadmapRecord(
        id = stringOrEmpty("id"),
        kind = FeedbackKind.fromWire(stringOrEmpty("type")),
        title = stringOrEmpty("title"),
        summary = stringOrEmpty("summary"),
        status = stringOrEmpty("status"),
        statusNote = stringOrEmpty("status_note"),
        version = stringOrEmpty("version"),
        updatedAt = stringOrEmpty("updated_at"),
    )

    /** 网络层失败（连不上 / 超时）换成一句能直接给用户看的话。 */
    private fun <T> Result<T>.friendly(): Result<T> = recoverCatching { error ->
        if (error is IOException) throw IllegalStateException(t(R.string.cant_reach_feedback_server_check), error)
        throw error
    }

    /** 最小 percent-encode：device_id 是 UUID，只需转义极少数字符。 */
    private fun encodeQuery(raw: String): String = buildString {
        for (ch in raw) {
            val code = ch.code
            val safe = code in 'a'.code..'z'.code || code in 'A'.code..'Z'.code ||
                code in '0'.code..'9'.code || ch == '-' || ch == '_' || ch == '.' || ch == '~'
            if (safe || code > 127) append(ch) else append('%').append("%02X".format(code))
        }
    }
}
