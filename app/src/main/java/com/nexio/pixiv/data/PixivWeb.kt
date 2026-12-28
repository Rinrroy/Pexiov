package com.nexio.pixiv.data

import com.nexio.pixiv.R
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * pixiv 网页版登录态（WebView CookieManager 里的 `www.pixiv.net` Cookie）与网页接口的小工具。
 *
 * 官方 App API 不开放的写操作（点赞、评论 / 回复 / 贴纸 / 删除、网页「浏览设置」里的年龄限制、云端追更）
 * 都要走网页接口：`Cookie` 之外还要三个头 —— `x-csrf-token`（pixiv 网页 HTML 里
 * `"api":{"token":"…"}`，带 20 分钟缓存）、`x-user-id`、`x-pixiv-next: 1`。
 * 网页登录态只在「应用内登录」（WebView 打开 accounts.pixiv.net）后才有；浏览器登录 /
 * Refresh Token 登录只拿到 App 令牌，不会种下网页 Cookie。
 */
internal object PixivWeb {
    const val BASE = "https://www.pixiv.net"
    const val HOME = "$BASE/"
    internal const val UA =
        "Mozilla/5.0 (Linux; Android 15; 23127PN0CC) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"
    private const val STATUS_URL = "$BASE/touch/ajax/user/self/status"
    private val freshRequest = CacheControl.Builder().noCache().noStore().build()
    private const val CSRF_TTL_MS = 20 * 60 * 1000L
    private val NEED_WEB_LOGIN: String get() = I18n.t(R.string.web_login_required)
    private val CSRF_REGEX = Regex("\\\\\"api\\\\\":\\{\\\\\"token\\\\\":\\\\\"([0-9a-f]{16,64})\\\\\"")

    private class WebAuth(val uid: Long, val token: String, val createdAt: Long)

    @Volatile
    private var cachedAuth: WebAuth? = null

    private val authLock = Mutex()

    /** 网页登录态状态变更（成功换过令牌 / 登录完成）时自增，界面可拿它当刷新信号。 */
    var loginEpoch by mutableIntStateOf(0)
        internal set

    /** 网页版登录态检查结果（账号页显示用）。 */
    sealed interface WebLoginState {
        /** 没有网页 Cookie（从没在应用内登录过，或 Cookie 被清）。 */
        data object None : WebLoginState
        /** 服务端明确表示未登录。 */
        data object Expired : WebLoginState
        /** 无法确认身份时禁止写入，但不把网络或响应错误当成过期。 */
        data object Unavailable : WebLoginState
        /** 网页登录的是另一个账号。 */
        data class Mismatch(val webUid: Long) : WebLoginState
        /** 有效且与当前账号一致。 */
        data object Ok : WebLoginState
    }

    fun cookie(): String? = WatchlistApi.webCookie()

    /** 网页登录态是否可用（账号页显示用；不发写请求）。 */
    suspend fun loginState(): WebLoginState = withContext(Dispatchers.IO) {
        val c = cookie() ?: return@withContext WebLoginState.None
        checkWebLogin(c, AuthManager.userId)
    }

    private suspend fun checkWebLogin(cookie: String, uid: Long): WebLoginState = try {
        val body = getText(STATUS_URL, HOME, cookie, accept = "application/json")
        parseLoginState(body, uid)
    } catch (failure: CommentFailure) {
        if (failure.needLogin) WebLoginState.Expired else WebLoginState.Unavailable
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        WebLoginState.Unavailable
    }

    internal fun parseLoginState(body: String, uid: Long): WebLoginState {
        val root = parseObject(body) ?: return WebLoginState.Unavailable
        if (root.get("error")?.takeIf { it.isJsonPrimitive }?.asBoolean == true) {
            val message = root.get("message")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
            return if (webFailureMessage(200, message).second) WebLoginState.Expired else WebLoginState.Unavailable
        }
        val status = root.get("body")?.takeIf { it.isJsonObject }?.asJsonObject
            ?.get("user_status")?.takeIf { it.isJsonObject }?.asJsonObject ?: return WebLoginState.Unavailable
        val loggedIn = status.get("is_logged_in")?.takeIf { it.isJsonPrimitive }?.asString
        if (loggedIn == "false" || loggedIn == "0") return WebLoginState.Expired
        val webUid = status.get("user_id")?.takeIf { it.isJsonPrimitive }?.asString?.toLongOrNull()
        return when {
            webUid == 0L -> WebLoginState.Expired
            webUid == null || webUid < 0L -> WebLoginState.Unavailable
            uid > 0L && webUid != uid -> WebLoginState.Mismatch(webUid)
            else -> WebLoginState.Ok
        }
    }

    /** 先确认网页账号与应用账号一致。无效响应不等于登录过期。 */
    private suspend fun ensureAuth(uid: Long, cookie: String, force: Boolean, loginMessage: String): String = authLock.withLock {
        val cached = cachedAuth
        if (!force && cached != null && cached.uid == uid && System.currentTimeMillis() - cached.createdAt in 0 until CSRF_TTL_MS) {
            return@withLock cached.token
        }
        when (val state = checkWebLogin(cookie, uid)) {
            WebLoginState.Ok -> Unit
            WebLoginState.Unavailable -> throw CommentFailure(I18n.t(R.string.local_ui_0053))
            WebLoginState.None, WebLoginState.Expired -> throw CommentFailure(loginMessage, needLogin = true)
            is WebLoginState.Mismatch -> throw CommentFailure(
                I18n.t(R.string.app_web_sign_belongs_different).format(state.webUid),
                needLogin = true,
            )
        }
        val html = try {
            getText(HOME, HOME, cookie)
        } catch (failure: CommentFailure) {
            throw CommentFailure(loginMessage, needLogin = true)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            throw CommentFailure(I18n.t(R.string.pixiv_web_unavailable))
        }
        val token = parseCsrfToken(html) ?: throw CommentFailure(I18n.t(R.string.local_ui_0070))
        cachedAuth = WebAuth(uid, token, System.currentTimeMillis())
        token
    }

    /** 忘掉缓存的 csrf（登录态换了 / 服务端说登录过期时用）。 */
    fun invalidateAuth() {
        cachedAuth = null
    }

    suspend fun getText(
        url: String,
        referer: String,
        cookie: String,
        accept: String = "text/html,application/xhtml+xml",
    ): String = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val request = Request.Builder()
            .url(url)
            .cacheControl(freshRequest)
            .header("User-Agent", UA)
            .header("Referer", referer)
            .header("Accept", accept)
            .header("Accept-Language", I18n.locale.toLanguageTag())
            .header("Cookie", cookie)
            .build()
        AppHttp.client.newCall(request).execute().use { response ->
            if (response.code == 401) throw CommentFailure(NEED_WEB_LOGIN, needLogin = true)
            check(response.isSuccessful) { "HTTP ${response.code}" }
            response.body?.string().orEmpty()
        }
    }

    /**
     * 提交一个网页表单（`application/x-www-form-urlencoded`，评论 / 删除这类 `/rpc/post_comment.php` 这类）。
     *
     * 成功条件：HTTP 成功且响应 JSON `error` 不为 true。认证类失败（登录过期 / csrf 过期）会强刷认证重试一次。
     *
     * @param mapFailure 把失败翻译成（给用户看的话, 是否需要重新网页登录）。
     * @param fields 按 uid 生成表单字段。
     */
    suspend fun postForm(
        path: String,
        referer: String,
        mapFailure: (code: Int, message: String) -> Pair<String, Boolean>,
        fields: (uid: Long) -> List<Pair<String, String>>,
    ) {
        submit(path, referer, mapFailure) { uid ->
            FormBody.Builder().apply { fields(uid).forEach { (k, v) -> add(k, v) } }.build()
        }
    }

    /** 提交一个 JSON 请求体（`/ajax/settings/...` 这类网页设置接口）。 */
    suspend fun postJson(
        path: String,
        referer: String,
        mapFailure: (code: Int, message: String) -> Pair<String, Boolean>,
        body: (uid: Long) -> String,
    ) {
        submit(path, referer, mapFailure) { uid ->
            body(uid).toRequestBody("application/json; charset=utf-8".toMediaType())
        }
    }

    /** 只有服务端明确确认本次新增时，详情页才增加点赞数。 */
    suspend fun likeArtwork(id: Long): Boolean {
        require(id > 0)
        val loginMessage = I18n.t(R.string.local_ui_0108)
        val result = submit(
            path = "/ajax/illusts/like",
            referer = "$BASE/artworks/$id",
            loginMessage = loginMessage,
            mapFailure = { code, message ->
                val failure = webFailureMessage(code, message)
                when {
                    failure.second -> loginMessage to true
                    code == 422 -> I18n.t(R.string.local_ui_0090) to false
                    else -> failure
                }
            },
        ) {
            """{"illust_id":"$id"}""".toRequestBody("application/json; charset=utf-8".toMediaType())
        }
        return artworkLikeAdded(result)
    }

    internal fun artworkLikeAdded(result: JsonObject): Boolean {
        val alreadyLiked = result.get("body")?.takeIf { it.isJsonObject }?.asJsonObject?.get("is_liked")
        if (alreadyLiked == null || !alreadyLiked.isJsonPrimitive || !alreadyLiked.asJsonPrimitive.isBoolean) {
            throw CommentFailure(I18n.t(R.string.pixiv_unknown_response))
        }
        return !alreadyLiked.asBoolean
    }

    private suspend fun submit(
        path: String,
        referer: String,
        mapFailure: (code: Int, message: String) -> Pair<String, Boolean>,
        loginMessage: String = NEED_WEB_LOGIN,
        payload: (uid: Long) -> okhttp3.RequestBody,
    ): JsonObject = withContext(Dispatchers.IO) {
        val uid = AuthManager.userId
        if (!AuthManager.isLoggedIn || uid <= 0L) throw CommentFailure(I18n.t(R.string.please_sign_pixiv_first), needLogin = true)
        for (attempt in 0 until 2) {
            currentCoroutineContext().ensureActive()
            val c = cookie() ?: throw CommentFailure(loginMessage, needLogin = true)
            val token = ensureAuth(uid, c, force = attempt > 0, loginMessage = loginMessage)
            if (!AuthManager.isLoggedIn || AuthManager.userId != uid || cookie() != c) {
                invalidateAuth()
                throw CommentFailure(I18n.t(R.string.local_ui_0053))
            }
            val body = payload(uid)
            val request = Request.Builder()
                .url("$BASE$path")
                .header("User-Agent", UA)
                .header("Referer", referer)
                .header("Origin", BASE)
                .header("Accept", "application/json")
                .header("Accept-Language", I18n.locale.toLanguageTag())
                .header("Cookie", c)
                .header("x-csrf-token", token)
                .header("x-user-id", uid.toString())
                .header("x-pixiv-next", "1")
                .post(body)
                .build()
            val failure = AppHttp.client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = runCatching { JsonParser.parseString(raw).asJsonObject }.getOrNull()
                val error = json?.get("error")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
                val message = json?.get("message")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
                when {
                    // 成功必须是 JSON 且 error=false：防止被 CDN / 验证页的 200 HTML 当成功
                    json != null && !error && response.isSuccessful -> return@withContext json
                    json == null && response.isSuccessful -> CommentFailure(I18n.t(R.string.pixiv_unknown_response))
                    else -> {
                        val (text, needLogin) = mapFailure(response.code, message)
                        CommentFailure(text, needLogin)
                    }
                }
            }
            if (failure.needLogin && attempt == 0) {
                // 登录态 / 令牌可能过期：强制刷新后重试一次
                invalidateAuth()
                continue
            }
            throw failure
        }
        error("No response")
    }

    /** 从 pixiv 网页 HTML 的 SSR 状态里取 csrf 令牌（`\"api\":{\"token\":\"…\"}`）。 */
    internal fun parseCsrfToken(html: String): String? =
        CSRF_REGEX.find(html)?.groupValues?.getOrNull(1)

    /** 把网页写接口的失败翻译成给用户看的话：文案 to 是否需要重新网页登录。 */
    internal fun webFailureMessage(code: Int, message: String): Pair<String, Boolean> {
        val msg = message.trim()
        val lower = msg.lowercase()
        if (code == 401) return NEED_WEB_LOGIN to true
        if (code == 429) return I18n.t(R.string.too_many_actions_wait_moment) to false
        if (
            msg.contains("再ログイン") || msg.contains("重新登录") || msg.contains("請重新登入") ||
            msg.contains("ログインしてください") || lower.contains("logged in") || lower.contains("login")
        ) {
            return I18n.t(R.string.web_session_expired) to true
        }
        if (code == 422) return I18n.t(R.string.settings_sync_rejected) to false
        if (code == 404) return I18n.t(R.string.work_not_found) to false
        if (code == 400 || code == 403) {
            return (msg.ifBlank { I18n.t(R.string.action_didnt_go_through_http).format(code) }) to false
        }
        return (msg.ifBlank { I18n.t(R.string.action_failed_http).format(code) }) to false
    }

    /** 读一个 JSON 响应的顶层字段（测试 / 解析用）。 */
    internal fun parseObject(body: String): JsonObject? =
        runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull()
}
