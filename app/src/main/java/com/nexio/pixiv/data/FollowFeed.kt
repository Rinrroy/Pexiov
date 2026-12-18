package com.nexio.pixiv.data

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.data.PixivParsers.obj
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

internal data class FeedEntry(val work: Illust, val avatarUrl: String)

internal data class FeedPage(val entries: List<FeedEntry>, val nextOffset: Int?) {
    fun append(page: FeedPage) = FeedPage((entries + page.entries).distinctBy { it.work.id }, page.nextOffset)
}

/** 动态和新作提醒共用接口。只在发请求时读取当前账号的令牌和网络模式。 */
internal object FollowFeed {
    private const val ENDPOINT = "https://app-api.pixiv.net/v2/illust/follow"

    val owner: Long get() = if (AuthManager.isLoggedIn) AuthManager.userId else 0L

    suspend fun load(account: Long, offset: Int = 0): FeedPage = withContext(Dispatchers.IO) {
        check(account > 0 && account == owner)
        val token = checkNotNull(AuthManager.accessToken())
        currentCoroutineContext().ensureActive()
        check(account == owner)
        val request = Request.Builder()
            .url(url(offset))
            .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
            .header("Accept-Language", I18n.locale.toLanguageTag())
            .header("Authorization", "Bearer $token")
            .build()
        val client = AppHttp.client.newBuilder().followRedirects(false).build()
        val body = client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            checkNotNull(response.body).string()
        }
        currentCoroutineContext().ensureActive()
        check(account == owner)
        parse(body, offset)
    }

    fun url(offset: Int): String {
        require(offset >= 0)
        return "$ENDPOINT?restrict=all" + if (offset > 0) "&offset=$offset" else ""
    }

    /** 不保存或跟随服务端 URL。限定原始站点、路径、查询项和单调递增的十进制偏移。 */
    private fun nextOffset(raw: String, offset: Int): Int? {
        if (!raw.startsWith("$ENDPOINT?") || '%' in raw) return null
        val next = raw.toHttpUrlOrNull() ?: return null
        if (next.toString() != raw || next.fragment != null || next.queryParameter("restrict") != "all") return null
        val filter = next.queryParameter("filter")
        if (filter != null && filter != "for_android" && filter != "for_ios") return null
        if (next.querySize != (if (filter == null) 2 else 3)) return null
        val digits = next.queryParameter("offset") ?: return null
        if (digits.any { it !in '0'..'9' }) return null
        return digits.toIntOrNull()?.takeIf { it > offset }
    }

    fun parse(body: String, offset: Int = 0): FeedPage {
        val root = JsonParser.parseString(body).asJsonObject
        val items = root.get("illusts")?.takeIf { it.isJsonArray }?.asJsonArray ?: error("Missing illusts")
        var hidden = false
        val entries = items.mapNotNull { item ->
            val obj = item.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            if (obj.hidden() || obj.obj("user")?.hidden() == true) {
                hidden = true
                return@mapNotNull null
            }
            runCatching { entry(obj) }.getOrNull()
        }.distinctBy { it.work.id }
        check(items.size() == 0 || hidden || entries.isNotEmpty()) { "Invalid feed data" }
        val next = if (items.size() > 0) nextOffset(root.text("next_url"), offset) else null
        return FeedPage(entries, next)
    }

    private fun JsonObject.text(name: String) = get(name)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()

    private fun JsonObject.hidden(): Boolean =
        text("visible").lowercase() in listOf("false", "0") || text("is_muted").lowercase() in listOf("true", "1")

    private fun JsonObject.image(vararg sizes: String): String? = sizes.firstNotNullOfOrNull { key ->
        val url = text(key).toHttpUrlOrNull() ?: return@firstNotNullOfOrNull null
        url.takeIf {
            it.isHttps && it.port == 443 && (it.host == "i.pximg.net" || it.host == "s.pximg.net") &&
                it.username.isEmpty() && it.password.isEmpty()
        }?.toString()
    }

    private fun entry(obj: JsonObject): FeedEntry? {
        val user = obj.obj("user") ?: return null
        val thumb = obj.obj("image_urls")?.image("medium", "large", "square_medium") ?: return null
        val work = PixivParsers.parseAppIllust(obj, 0)
        if (work.id <= 0 || work.userId <= 0) return null
        return FeedEntry(
            work = work.copy(
                userName = work.userName.ifBlank { "UID ${work.userId}" },
                thumbUrl = thumb,
                createDate = obj.text("create_date"),
                aiType = obj.text("illust_ai_type").toIntOrNull() ?: work.aiType,
                pageCount = obj.text("page_count").toIntOrNull()?.coerceAtLeast(1) ?: work.pageCount,
                type = when (obj.text("type")) {
                    "manga" -> 1
                    "ugoira" -> 2
                    else -> work.type
                },
            ),
            avatarUrl = user.obj("profile_image_urls")?.image("medium", "px_170x170").orEmpty(),
        )
    }
}
