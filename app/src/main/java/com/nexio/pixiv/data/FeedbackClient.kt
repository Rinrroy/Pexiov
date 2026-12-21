package com.nexio.pixiv.data

import android.os.Build
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.BuildConfig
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
 * 地址直连 VPS 的 NAT 端口（自签 CA 已在 network_security_config 里信任），
 * 因为 pexiov.cc.cd 走 Cloudflare 在国内网络会被间歇重置。
 */
object FeedbackClient {

    /** 反馈接口根地址：VPS 103.236.70.241:23533 的 nginx TLS 反代 → 本机 8011。 */
    internal const val BASE_URL = "https://103.236.70.241:23533/api/feedback"

    /** 与服务端 `MAX_*` 保持一致。 */
    const val MAX_TITLE_LENGTH = 80
    const val MAX_CONTENT_LENGTH = 2000
    const val MAX_EMAIL_LENGTH = 120

    /** 开发进度分页大小：首屏 10 条，触底继续追加。 */
    const val ROADMAP_PAGE_SIZE = 10

    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val EMAIL_PATTERN = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

    /** 本机匿名设备标识；第一次用到时生成并落盘。 */
    internal fun deviceId(): String {
        val prefs = AppSettings.prefs()
        prefs.getString(PrefsKeys.FEEDBACK_DEVICE_ID, null)?.takeIf { it.isNotBlank() }?.let { return it }
        val id = UUID.randomUUID().toString()
        prefs.edit().putString(PrefsKeys.FEEDBACK_DEVICE_ID, id).apply()
        return id
    }

    /** 表单底部那行「版本 · 系统 · 机型」。 */
    internal fun deviceSummary(): String {
        val os = if (Build.VERSION.RELEASE.isNullOrBlank()) "Android" else "Android ${Build.VERSION.RELEASE}"
        return listOf("v${BuildConfig.VERSION_NAME}", os, Build.MODEL.orEmpty())
            .filter { it.isNotBlank() && it != "v" }
            .joinToString(" · ")
    }

    /** 提交一条反馈，成功返回服务端单号。 */
    suspend fun submit(
        kind: FeedbackKind,
        title: String,
        content: String,
        email: String = "",
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = content.trim()
            if (trimmed.length < 5) throw IllegalArgumentException(I18n.t("反馈内容太短了喵，至少写 5 个字"))
            val mail = email.trim()
            if (mail.isNotEmpty() && !EMAIL_PATTERN.matches(mail)) {
                throw IllegalArgumentException(I18n.t("邮箱格式看起来不对喵"))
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
                        ?: I18n.t("提交失败（HTTP %d）").format(resp.third),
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
            if (id.isBlank()) throw IllegalArgumentException(I18n.t("缺少反馈编号喵"))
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
                throw IllegalStateException(I18n.t("删除失败喵"))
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
                    ?: I18n.t("服务器开小差了（HTTP %d）").format(resp.third),
            )
        }
        return json ?: throw IllegalStateException(I18n.t("返回数据无法解析喵"))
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
        if (error is IOException) throw IllegalStateException(I18n.t("连不上反馈服务器喵，检查下网络再试试"), error)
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
