package com.nexio.pixiv.data

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.R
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

/** 评论一页：`hasNext` 来自接口；`closed` 表示作者已关闭这篇作品的评论区。 */
data class CommentsPage(
    val items: List<WorkComment>,
    val hasNext: Boolean,
    val closed: Boolean = false,
)

/** 表情贴纸一套（系列名 + 贴纸 id 列表）。 */
internal data class StampSeries(val slug: String, val name: String, val stamps: List<String>)

/** 评论操作失败。`needLogin` 表示要先在应用内用网页登录过 pixiv 网页版。 */
internal class CommentFailure(message: String, val needLogin: Boolean = false) : Exception(message)

/**
 * 作品评论区：查看（只读）与发表评论 / 回复 / 贴纸 / 删除自己的评论。
 *
 * 官方 App API 的 `v1/illust/comments` 需要账号令牌，网页端换成了：
 * - 读：`/ajax/illusts/comments/roots` 与 `/ajax/illusts/comments/replies`（小说是 `/ajax/novels/...`），
 *   不带 Cookie 也能读到公开评论；
 * - 写：`POST /rpc/post_comment.php`（小说 `/novel/rpc/post_comment.php`，form 表单
 *   `type=comment|stamp`、`illust_id|novel_id`、`author_user_id`、`comment|stamp_id`、可选 `parent_id`），
 *   删：`POST /rpc_delete_comment.php`（`i_id`、`del_id`）。写操作必须带应用内 WebView 的网页登录 Cookie，
 *   外加三个头：`x-csrf-token`（pixiv 网页 HTML 里 `"api":{"token":"…"}`，带缓存）、`x-user-id`、`x-pixiv-next: 1`。
 */
internal object CommentsApi {
    private const val WEB = PixivWeb.BASE
    const val MAX_LENGTH = 140
    private val NEED_WEB_LOGIN: String get() = I18n.t(R.string.web_login_for_comments)
    private const val STAMP_URL = "$WEB/touch/ajax/user/self/status"

    @Volatile
    private var stampCache: List<StampSeries>? = null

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

    /** 发表文字评论；带 [parentId] 就是回复某条评论。 */
    suspend fun post(novel: Boolean, id: Long, text: String, parentId: Long? = null) {
        require(id > 0L)
        val body = text.trim()
        if (body.isEmpty()) throw CommentFailure(I18n.t(R.string.comment_cant_be_empty))
        if (body.codePointCount(0, body.length) > MAX_LENGTH) {
            throw CommentFailure(I18n.quantity(R.plurals.comment_max_length, MAX_LENGTH))
        }
        val path = if (novel) "/novel/rpc/post_comment.php" else "/rpc/post_comment.php"
        sendForm(path, workUrl(novel, id)) { uid -> commentFields(novel, id, uid, body, parentId) }
    }

    /** 发一个表情贴纸评论；带 [parentId] 就是回复某条评论的贴纸。 */
    suspend fun postStamp(novel: Boolean, id: Long, stampId: String, parentId: Long? = null) {
        require(id > 0L && stampId.isNotBlank())
        val path = if (novel) "/novel/rpc/post_comment.php" else "/rpc/post_comment.php"
        sendForm(path, workUrl(novel, id)) { uid -> stampFields(novel, id, uid, stampId, parentId) }
    }

    /** 删除自己发的评论（`i_id` 是作品 id，`del_id` 是评论 id）。 */
    suspend fun delete(novel: Boolean, workId: Long, commentId: Long) {
        require(workId > 0L && commentId > 0L)
        val path = if (novel) "/novel/rpc_delete_comment.php" else "/rpc_delete_comment.php"
        sendForm(path, workUrl(novel, workId)) { deleteFields(workId, commentId) }
    }

    /** 表情贴纸清单（当前账号可用的 4 套，每套 10 个）；需要网页登录态。 */
    suspend fun stampSeries(force: Boolean = false): List<StampSeries> = withContext(Dispatchers.IO) {
        val cached = stampCache
        if (!force && cached != null) return@withContext cached
        val cookie = PixivWeb.cookie() ?: throw CommentFailure(NEED_WEB_LOGIN, needLogin = true)
        val raw = runCatching { PixivWeb.getText(STAMP_URL, PixivWeb.HOME, cookie, accept = "application/json") }
            .getOrElse { throw CommentFailure(I18n.t(R.string.local_ui_0113)) }
        val list = parseStampSeries(raw)
        if (list.isEmpty()) throw CommentFailure(I18n.t(R.string.sticker_list_error), needLogin = true)
        stampCache = list
        list
    }

    // ── 请求体字段（纯逻辑，可单测） ─────────────────────────

    internal fun commentFields(
        novel: Boolean,
        id: Long,
        uid: Long,
        text: String,
        parentId: Long?,
    ): List<Pair<String, String>> = buildList {
        add("type" to "comment")
        add((if (novel) "novel_id" else "illust_id") to id.toString())
        add("author_user_id" to uid.toString())
        add("comment" to text)
        if (parentId != null) add("parent_id" to parentId.toString())
    }

    internal fun stampFields(
        novel: Boolean,
        id: Long,
        uid: Long,
        stampId: String,
        parentId: Long?,
    ): List<Pair<String, String>> = buildList {
        add("type" to "stamp")
        add((if (novel) "novel_id" else "illust_id") to id.toString())
        add("author_user_id" to uid.toString())
        add("stamp_id" to stampId)
        if (parentId != null) add("parent_id" to parentId.toString())
    }

    internal fun deleteFields(workId: Long, commentId: Long): List<Pair<String, String>> = listOf(
        "i_id" to workId.toString(),
        "del_id" to commentId.toString(),
    )

    // ── 写操作：认证 + 提交 ────────────────────────────────

    /** 发一个表单到 pixiv 网页 RPC；认证 / 失败处理见 [PixivWeb.postForm]。 */
    private suspend fun sendForm(
        path: String,
        referer: String,
        fields: (uid: Long) -> List<Pair<String, String>>,
    ) = PixivWeb.postForm(path, referer, ::commentFailureMessage, fields)

    private suspend fun fetch(url: String, referer: String): CommentsPage = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", PixivWeb.UA)
            .header("Referer", referer)
            .header("Accept", "application/json")
            .header("Accept-Language", I18n.locale.toLanguageTag())
        WatchlistApi.webCookie()?.let { builder.header("Cookie", it) }
        AppHttp.client.newCall(builder.build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                if (isCommentsClosedBody(body)) return@withContext CommentsPage(emptyList(), hasNext = false, closed = true)
                error("HTTP ${response.code}")
            }
            parseComments(body)
        }
    }

    // ── 解析（纯逻辑，可单测） ─────────────────────────────

    internal fun parseComments(body: String): CommentsPage {
        val root = JsonParser.parseString(body).asJsonObject
        val message = root.get("message")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
        val payload = root.get("body")?.takeIf { it.isJsonObject }?.asJsonObject
        val closed = looksLikeCommentsClosedMessage(message) || hasClosedFlag(root, payload)
        if (root.get("error")?.takeIf { it.isJsonPrimitive }?.asBoolean == true) {
            if (closed) return CommentsPage(emptyList(), hasNext = false, closed = true)
            error("comments error")
        }
        val array = payload?.get("comments")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return CommentsPage(emptyList(), hasNext = false, closed = closed)
        val items = array.mapNotNull { element ->
            element.takeIf { it.isJsonObject }?.asJsonObject?.let { comment(it) }
        }
        val hasNext = payload.get("hasNext")?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false
        return CommentsPage(items, hasNext, closed = closed && items.isEmpty())
    }

    /** 评论接口把「评论区已关闭」报成 error / 非 2xx 时，按关闭态而不是加载失败处理。 */
    internal fun isCommentsClosedBody(body: String): Boolean {
        val root = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() ?: return false
        val message = root.get("message")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
        val payload = root.get("body")?.takeIf { it.isJsonObject }?.asJsonObject
        return looksLikeCommentsClosedMessage(message) || hasClosedFlag(root, payload)
    }

    private fun looksLikeCommentsClosedMessage(message: String): Boolean {
        val text = message.trim()
        if (text.isEmpty()) return false
        val lower = text.lowercase()
        val ja = text.contains("コメント") && (
            text.contains("締め切") || text.contains("受け付け") || text.contains("オフ") ||
                text.contains("終了") || text.contains("制限") || text.contains("できません") ||
                text.contains("閉じ")
            )
        val zh = text.contains("评论") && (
            text.contains("关闭") || text.contains("關閉") || text.contains("不接受") ||
                text.contains("截止") || text.contains("停止") || text.contains("禁用")
            )
        val en = lower.contains("comment") && (
            lower.contains("closed") || lower.contains("disabled") || lower.contains("not accept") ||
                lower.contains("turned off") || lower.contains("are off") || lower.contains("is off")
            )
        return ja || zh || en
    }

    private fun hasClosedFlag(root: JsonObject, payload: JsonObject?): Boolean {
        val keys = listOf(
            "isCommentsClosed",
            "commentsClosed",
            "isCommentClosed",
            "commentClosed",
            "isCommentsDisabled",
            "commentsDisabled",
            "isCommentDisabled",
            "commentDisabled",
        )
        return keys.any { key ->
            root.get(key)?.let { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean && it.asBoolean } == true ||
                payload?.get(key)?.let { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean && it.asBoolean } == true
        }
    }

    /** 贴纸清单：`body.user_status.stamp_series[] = {slug, name, stamps[]}`。 */
    internal fun parseStampSeries(body: String): List<StampSeries> {
        val root = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() ?: return emptyList()
        val array = root.get("body")?.takeIf { it.isJsonObject }?.asJsonObject
            ?.get("user_status")?.takeIf { it.isJsonObject }?.asJsonObject
            ?.get("stamp_series")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return array.mapNotNull { element ->
            val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val name = obj.str("name")
            val stamps = obj.get("stamps")?.takeIf { it.isJsonArray }?.asJsonArray
                ?.mapNotNull { item -> item.takeIf { it.isJsonPrimitive }?.asString?.takeIf { s -> s.isNotBlank() } }
                .orEmpty()
            if (stamps.isEmpty()) return@mapNotNull null
            StampSeries(slug = obj.str("slug"), name = name.ifBlank { I18n.t(R.string.sticker) }, stamps = stamps)
        }
    }

    /**
     * 把写评论接口的失败翻译成给用户看的话。
     *
     * @return 提示文案 to 是否需要网页登录（true 时界面给「去网页登录」入口）。
     */
    internal fun commentFailureMessage(code: Int, message: String): Pair<String, Boolean> {
        val msg = message.trim()
        val lower = msg.lowercase()
        if (looksLikeCommentsClosedMessage(msg)) return I18n.t(R.string.comments_closed) to false
        if (code == 429) return I18n.t(R.string.youre_commenting_too_fast_wait) to false
        if (
            msg.contains("再ログイン") || msg.contains("重新登录") || msg.contains("請重新登入") ||
            msg.contains("ログインしてください") || lower.contains("logged in") || lower.contains("login")
        ) {
            return I18n.t(R.string.web_session_expired) to true
        }
        if (msg.contains("コメント本文") || msg.contains("入力してください")) return I18n.t(R.string.comment_cant_be_empty) to false
        if (code == 404) return I18n.t(R.string.work_not_found) to false
        if (code == 400 || code == 403) {
            return (msg.ifBlank { I18n.t(R.string.comment_didnt_post_http_may).format(code) }) to false
        }
        return (msg.ifBlank { I18n.t(R.string.comment_action_failed_http).format(code) }) to false
    }

    private fun JsonObject.str(name: String): String =
        get(name)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()

    private fun comment(obj: JsonObject): WorkComment? {
        val id = obj.str("id").trim().toLongOrNull()?.takeIf { it > 0L } ?: return null
        val deleted = obj.get("isDeletedUser")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
        val name = obj.str("userName").ifBlank { if (deleted) I18n.t(R.string.deleted_user) else I18n.t(R.string.anonymous_user) }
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
