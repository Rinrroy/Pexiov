package com.nexio.pixiv.data

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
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
    private const val WEB = "https://www.pixiv.net"
    private const val HOME = "$WEB/"
    private const val STATUS_URL = "$WEB/touch/ajax/user/self/status"
    private const val CSRF_TTL_MS = 20 * 60 * 1000L
    const val MAX_LENGTH = 140
    private const val NEED_WEB_LOGIN = "要先用应用内网页登录过 pixiv 才能发评论喵（我的 → 登录）"
    private const val WEB_UA =
        "Mozilla/5.0 (Linux; Android 15; 23127PN0CC) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"
    private val CSRF_REGEX = Regex("\\\\\"api\\\\\":\\{\\\\\"token\\\\\":\\\\\"([0-9a-f]{16,64})\\\\\"")

    @Volatile
    private var csrf: String? = null

    @Volatile
    private var csrfUid: Long = 0L

    @Volatile
    private var csrfAt: Long = 0L

    @Volatile
    private var stampCache: List<StampSeries>? = null

    private val authLock = Mutex()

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
        if (body.isEmpty()) throw CommentFailure("评论内容不能为空喵")
        if (body.codePointCount(0, body.length) > MAX_LENGTH) {
            throw CommentFailure("评论最多 $MAX_LENGTH 个字喵")
        }
        val path = if (novel) "/novel/rpc/post_comment.php" else "/rpc/post_comment.php"
        sendForm(path, workUrl(novel, id)) { uid ->
            formOf(commentFields(novel, id, uid, body, parentId))
        }
    }

    /** 发一个表情贴纸评论；带 [parentId] 就是回复某条评论的贴纸。 */
    suspend fun postStamp(novel: Boolean, id: Long, stampId: String, parentId: Long? = null) {
        require(id > 0L && stampId.isNotBlank())
        val path = if (novel) "/novel/rpc/post_comment.php" else "/rpc/post_comment.php"
        sendForm(path, workUrl(novel, id)) { uid ->
            formOf(stampFields(novel, id, uid, stampId, parentId))
        }
    }

    /** 删除自己发的评论（`i_id` 是作品 id，`del_id` 是评论 id）。 */
    suspend fun delete(novel: Boolean, workId: Long, commentId: Long) {
        require(workId > 0L && commentId > 0L)
        val path = if (novel) "/novel/rpc_delete_comment.php" else "/rpc_delete_comment.php"
        sendForm(path, workUrl(novel, workId)) { formOf(deleteFields(workId, commentId)) }
    }

    /** 表情贴纸清单（当前账号可用的 4 套，每套 10 个）；需要网页登录态。 */
    suspend fun stampSeries(force: Boolean = false): List<StampSeries> = withContext(Dispatchers.IO) {
        val cached = stampCache
        if (!force && cached != null) return@withContext cached
        val cookie = WatchlistApi.webCookie() ?: throw CommentFailure(NEED_WEB_LOGIN, needLogin = true)
        val raw = runCatching { httpGet(STATUS_URL, HOME, cookie, accept = "application/json") }
            .getOrElse { throw CommentFailure("贴纸清单没读到，晚点再试喵") }
        val list = parseStampSeries(raw)
        if (list.isEmpty()) throw CommentFailure("没读到贴纸清单，重新用网页登录一次试试喵", needLogin = true)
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

    private fun formOf(fields: List<Pair<String, String>>): FormBody = FormBody.Builder().apply {
        fields.forEach { (key, value) -> add(key, value) }
    }.build()

    // ── 写操作：认证 + 提交 ────────────────────────────────

    /**
     * 写操作的认证信息：网页登录 Cookie（调用方另带）+ csrf 令牌 + 网页登录的账号 UID。
     * 缓存 20 分钟；[force] 时强制重新取（比如服务端说登录态过期）。
     */
    private suspend fun ensureAuth(force: Boolean): Pair<String, Long> = withContext(Dispatchers.IO) {
        val uid = AuthManager.userId
        if (!AuthManager.isLoggedIn || uid <= 0L) throw CommentFailure("先登录 pixiv 账号喵", needLogin = true)
        val cookie = WatchlistApi.webCookie() ?: throw CommentFailure(NEED_WEB_LOGIN, needLogin = true)
        val cached = csrf
        if (!force && cached != null && csrfUid == uid && System.currentTimeMillis() - csrfAt < CSRF_TTL_MS) {
            return@withContext cached to uid
        }
        authLock.withLock {
            val again = csrf
            if (!force && again != null && csrfUid == uid && System.currentTimeMillis() - csrfAt < CSRF_TTL_MS) {
                return@withLock again to uid
            }
            val html = runCatching { httpGet(HOME, HOME, cookie) }.getOrElse {
                throw CommentFailure("连不上 pixiv 网页版，晚点再试喵")
            }
            val token = parseCsrfToken(html)
                ?: throw CommentFailure("网页登录态失效了，到「我的」重新用网页登录一次喵", needLogin = true)
            val status = runCatching { httpGet(STATUS_URL, HOME, cookie, accept = "application/json") }
                .getOrDefault("")
            val webUser = parseWebUid(status)
            if (webUser <= 0L) {
                throw CommentFailure("网页登录态失效了，到「我的」重新用网页登录一次喵", needLogin = true)
            }
            if (webUser != uid) {
                throw CommentFailure(
                    "应用内网页登录的是另一个账号（UID $webUser），先把网页登录换回当前账号喵",
                    needLogin = true,
                )
            }
            csrf = token
            csrfUid = uid
            csrfAt = System.currentTimeMillis()
            token to uid
        }
    }

    /**
     * 发一个表单到 pixiv 网页 RPC。成功（HTTP 成功且 `error` 不为 true）直接返回；
     * 认证类失败（登录态过期 / csrf 过期）自动强制刷新认证重试一次。
     */
    private suspend fun sendForm(
        path: String,
        referer: String,
        form: (uid: Long) -> FormBody,
    ): Unit = withContext(Dispatchers.IO) {
        var force = false
        for (attempt in 0 until 2) {
            currentCoroutineContext().ensureActive()
            val (token, uid) = ensureAuth(force)
            val cookie = WatchlistApi.webCookie() ?: throw CommentFailure(NEED_WEB_LOGIN, needLogin = true)
            val request = Request.Builder()
                .url("$WEB$path")
                .header("User-Agent", WEB_UA)
                .header("Referer", referer)
                .header("Origin", WEB)
                .header("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
                .header("Accept", "application/json")
                .header("Accept-Language", I18n.locale.toLanguageTag())
                .header("Cookie", cookie)
                .header("x-csrf-token", token)
                .header("x-user-id", uid.toString())
                .header("x-pixiv-next", "1")
                .post(form(uid))
                .build()
            val failure: CommentFailure? = AppHttp.client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = runCatching { JsonParser.parseString(raw).asJsonObject }.getOrNull()
                val error = json?.get("error")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
                val message = json?.get("message")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
                // 成功必须是 JSON 且 error=false：防止被 CDN / 验证页的 200 HTML 当成功
                if (json != null && !error && response.isSuccessful) {
                    null
                } else if (json == null && response.isSuccessful) {
                    CommentFailure("pixiv 返回了看不懂的内容，评论可能没发出去喵")
                } else {
                    val (text, needLogin) = commentFailureMessage(response.code, message)
                    CommentFailure(text, needLogin)
                }
            }
            if (failure == null) return@withContext
            if (failure.needLogin && attempt == 0) {
                // 登录态 / 令牌可能过期：强制刷新后重试一次
                csrf = null
                force = true
                continue
            }
            throw failure
        }
    }

    private fun httpGet(
        url: String,
        referer: String,
        cookie: String,
        accept: String = "text/html,application/xhtml+xml",
    ): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", WEB_UA)
            .header("Referer", referer)
            .header("Accept", accept)
            .header("Accept-Language", I18n.locale.toLanguageTag())
            .header("Cookie", cookie)
            .build()
        AppHttp.client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            return response.body?.string().orEmpty()
        }
    }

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

    // ── 解析（纯逻辑，可单测） ─────────────────────────────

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

    /** 从 pixiv 网页 HTML 的 SSR 状态里取 csrf 令牌（`\"api\":{\"token\":\"…\"}`）。 */
    internal fun parseCsrfToken(html: String): String? =
        CSRF_REGEX.find(html)?.groupValues?.getOrNull(1)

    /** `/touch/ajax/user/self/status` 里的登录账号 UID（0 = 没登录 / 解析失败）。 */
    internal fun parseWebUid(body: String): Long {
        val root = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull() ?: return 0L
        val status = root.get("body")?.takeIf { it.isJsonObject }?.asJsonObject
            ?.get("user_status")?.takeIf { it.isJsonObject }?.asJsonObject ?: return 0L
        return status.get("user_id")?.takeIf { it.isJsonPrimitive }?.asString?.toLongOrNull() ?: 0L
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
            StampSeries(slug = obj.str("slug"), name = name.ifBlank { "贴纸" }, stamps = stamps)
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
        if (code == 429) return "评论发得太快了，歇一会儿再试喵" to false
        if (
            msg.contains("再ログイン") || msg.contains("重新登录") || msg.contains("請重新登入") ||
            msg.contains("ログインしてください") || lower.contains("logged in") || lower.contains("login")
        ) {
            return "网页登录态过期了，到「我的」重新用网页登录一次喵" to true
        }
        if (msg.contains("コメント本文") || msg.contains("入力してください")) return "评论内容不能为空喵" to false
        if (code == 404) return "作品不存在或已被删除喵" to false
        if (code == 400 || code == 403) {
            return (msg.ifBlank { "评论没发出去（HTTP $code），可能被限制了喵" }) to false
        }
        return (msg.ifBlank { "评论操作失败（HTTP $code）喵" }) to false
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
