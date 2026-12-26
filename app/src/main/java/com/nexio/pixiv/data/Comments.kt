package com.nexio.pixiv.data

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request

/** 一条作品评论（插画 / 小说共用；回复项带 `replyToName`）。 */
data class WorkComment(
    val id: Long,
    val userId: Long,
    val userName: String,
    val avatarUrl: String,
    val text: String,
    val date: String,
    val hasReplies: Boolean,
    val replyToName: String? = null,
    /** 表情贴纸评论的贴纸 id（如 "203"）；有值时正文为空，界面画贴纸图。 */
    val stampId: String? = null,
)

/** 评论一页：`hasNext` 来自接口；回复列表也复用这个结构。 */
data class CommentsPage(val items: List<WorkComment>, val hasNext: Boolean)

/**
 * 作品评论区（只读查看）。
 *
 * 官方 App API 的 `v1/illust/comments` 需要账号令牌，网页端换成了
 * `/ajax/illusts/comments/roots` 与 `/ajax/illusts/comments/replies`（小说是 `/ajax/novels/...`），
 * 带 WebView 的网页 Cookie 更稳，不带 Cookie 也能读到公开评论。
 */
internal object CommentsApi {
    private const val WEB = "https://www.pixiv.net"
    private const val WEB_UA =
        "Mozilla/5.0 (Linux; Android 15; 23127PN0CC) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"

    fun workUrl(novel: Boolean, id: Long): String =
        if (novel) "$WEB/novel/show.php?id=$id" else "$WEB/artworks/$id"

    fun rootsUrl(novel: Boolean, id: Long, offset: Int, limit: Int = 30): String {
        val kind = if (novel) "novels" else "illusts"
        val key = if (novel) "novel_id" else "illust_id"
        return "$WEB/ajax/$kind/comments/roots?$key=$id&offset=$offset&limit=$limit" +
            "&lang=${I18n.locale.toLanguageTag()}"
    }

    fun repliesUrl(novel: Boolean, commentId: Long, page: Int = 1): String {
        val kind = if (novel) "novels" else "illusts"
        return "$WEB/ajax/$kind/comments/replies?comment_id=$commentId&page=$page"
    }

    /** 表情贴纸图（pixiv 公开 CDN，`_s` 小图）。 */
    fun stampUrl(stampId: String): String =
        "https://s.pximg.net/common/images/stamp/generated-stamps/${stampId}_s.jpg"

    /** 一页顶层评论。 */
    suspend fun roots(novel: Boolean, id: Long, offset: Int, limit: Int = 30): CommentsPage =
        fetch(rootsUrl(novel, id, offset, limit), workUrl(novel, id))

    /** 某条评论下的一页回复（`page` 从 1 起）。 */
    suspend fun replies(novel: Boolean, commentId: Long, page: Int = 1): CommentsPage =
        fetch(repliesUrl(novel, commentId, page), "$WEB/")

    private suspend fun fetch(url: String, referer: String): CommentsPage = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", WEB_UA)
            .header("Referer", referer)
            .header("Accept", "application/json")
            .header("Accept-Language", I18n.locale.toLanguageTag())
        WatchlistApi.webCookie()?.let { builder.header("Cookie", it) }
        AppHttp.client.newCall(builder.build()).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            parseComments(response.body?.string().orEmpty())
        }
    }

    internal fun parseComments(body: String): CommentsPage {
        val root = JsonParser.parseString(body).asJsonObject
        if (root.get("error")?.takeIf { it.isJsonPrimitive }?.asBoolean == true) error("comments error")
        val payload = root.get("body")?.takeIf { it.isJsonObject }?.asJsonObject
            ?: return CommentsPage(emptyList(), false)
        val array = payload.get("comments")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return CommentsPage(emptyList(), false)
        val items = array.mapNotNull { element ->
            element.takeIf { it.isJsonObject }?.asJsonObject?.let { comment(it) }
        }
        val hasNext = payload.get("hasNext")?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false
        return CommentsPage(items, hasNext)
    }

    private fun JsonObject.str(name: String): String =
        get(name)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()

    private fun comment(obj: JsonObject): WorkComment? {
        val id = obj.str("id").trim().toLongOrNull()?.takeIf { it > 0L } ?: return null
        val deleted = obj.get("isDeletedUser")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
        val name = obj.str("userName").ifBlank { if (deleted) "已注销用户" else "匿名用户" }
        val replyTo = obj.str("replyToUserName").takeIf { it.isNotBlank() }
        // 表情贴纸评论没有正文，只有一个 stampId；界面画贴纸图，不靠文字占位
        val stamp = obj.str("stampId").takeIf { it.isNotBlank() }
        return WorkComment(
            id = id,
            userId = obj.str("userId").toLongOrNull() ?: 0L,
            userName = name,
            avatarUrl = obj.str("img"),
            text = obj.str("comment"),
            date = obj.str("commentDate"),
            hasReplies = obj.get("hasReplies")?.takeIf { it.isJsonPrimitive }?.asBoolean == true,
            replyToName = replyTo,
            stampId = stamp,
        )
    }
}
