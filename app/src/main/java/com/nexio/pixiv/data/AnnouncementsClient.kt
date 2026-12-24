package com.nexio.pixiv.data

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** 一条应用公告：控制台下发，客户端启动时拉取，确认一次后不再弹。 */
data class Announcement(
    val id: String,
    val title: String,
    val content: String,
    val updatedAt: String = "",
)

/**
 * 公告数据层：与 VPS 上的 `/opt/pexiov-feedback/server.py` 对应（`GET /api/announcements`）。
 * 和反馈/捐赠同一台 VPS（自签 CA 已在 network_security_config 里信任），只读。
 */
object AnnouncementsClient {
    internal const val BASE_URL = "https://103.236.70.241:23533/api/announcements"

    /** 拉取当前启用的公告；失败返回空列表（公告弹窗静默跳过，不打扰使用）。 */
    suspend fun fetch(): List<Announcement> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(BASE_URL)
                .header("Accept", "application/json")
                .build()
            AppHttp.client.newCall(request).execute().use { response ->
                check(response.isSuccessful) { "HTTP ${response.code}" }
                parse(response.body?.string().orEmpty())
            }
        }.getOrDefault(emptyList())
    }

    /** 纯解析：`{"records":[{id,title,content,updated_at}]}`；坏数据返回空表，不抛异常。 */
    internal fun parse(body: String): List<Announcement> {
        val root = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() ?: return emptyList()
        val records = root.get("records")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return records.mapNotNull { element ->
            val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            fun str(key: String) = obj.get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
            val id = str("id").trim()
            val title = str("title").trim()
            val content = str("content").trim()
            if (id.isEmpty() || (title.isEmpty() && content.isEmpty())) {
                null
            } else {
                Announcement(id = id, title = title, content = content, updatedAt = str("updated_at"))
            }
        }.distinctBy { it.id }
    }
}

/** 已确认（点过「知道了」）的公告 id：每条公告只弹一次，存在 app_settings 里。 */
object AnnouncementStore {
    fun seen(): Set<String> =
        AppSettings.prefs().getStringSet(PrefsKeys.ANNOUNCEMENT_SEEN, emptySet()).orEmpty().toSet()

    fun markSeen(id: String) {
        val next = seen() + id
        AppSettings.prefs().edit().putStringSet(PrefsKeys.ANNOUNCEMENT_SEEN, next).apply()
    }
}
