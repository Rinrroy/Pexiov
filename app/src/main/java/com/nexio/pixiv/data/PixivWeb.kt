package com.nexio.pixiv.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * pixiv 网页版登录态（WebView CookieManager 里的 `www.pixiv.net` Cookie）与网页接口的小工具。
 *
 * 官方 App API 不开放的写操作（评论 / 回复 / 贴纸 / 删除、网页「浏览设置」里的年龄限制、云端追更）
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
    private const val CSRF_TTL_MS = 20 * 60 * 1000L
    private val NEED_WEB_LOGIN: String get() = I18n.t(R.string.web_login_required)
    private val CSRF_REGEX = Regex("\\\\\"api\\\\\":\\{\\\\\"token\\\\\":\\\\\"([0-9a-f]{16,64})\\\\\"")

    @Volatile
    private var csrf: String? = null

    @Volatile
    private var csrfUid: Long = 0L

    @Volatile
    private var csrfAt: Long = 0L

    private val authLock = Mutex()

    /** 网页登录态状态变更（成功换过令牌 / 登录完成）时自增，界面可拿它当刷新信号。 */
    var loginEpoch by mutableIntStateOf(0)
        internal set

    /** 网页版登录态检查结果（账号页显示用）。 */
    sealed interface WebLoginState {
        /** 没有网页 Cookie（从没在应用内登录过，或 Cookie 被清）。 */
        data object None : WebLoginState
        /** 有 Cookie 但读不到网页账号（过期 / 失效）。 */
        data object Expired : WebLoginState
        /** 网页登录的是另一个账号。 */
        data class Mismatch(val webUid: Long) : WebLoginState
        /** 有效且与当前账号一致。 */
        data object Ok : WebLoginState
    }

    fun cookie(): String? = WatchlistApi.webCookie()

    /** 网页登录态是否可用（账号页显示用；不发写请求）。 */
    suspend fun loginState(): WebLoginState = withContext(Dispatchers.IO) {
        val c = cookie() ?: return@withContext WebLoginState.None
        val uid = AuthManager.userId
        val body = runCatching { getText(STATUS_URL, HOME, c, accept = "application/json") }.getOrNull()
        val webUid = body?.let(::parseWebUid) ?: 0L
        when {
            webUid <= 0L -> WebLoginState.Expired
            uid > 0L && webUid != uid -> WebLoginState.Mismatch(webUid)
            else -> WebLoginState.Ok
        }
    }

    /** 一次写操作的认证信息：csrf 令牌 + 网页登录的账号 UID（网页账号应与 App 当前账号一致）。 */
    suspend fun ensureAuth(force: Boolean = false): Pair<String, Long> = withContext(Dispatchers.IO) {
        val uid = AuthManager.userId
        if (!AuthManager.isLoggedIn || uid <= 0L) throw CommentFailure(I18n.t(R.string.please_sign_pixiv_first), needLogin = true)
        val c = cookie() ?: throw CommentFailure(NEED_WEB_LOGIN, needLogin = true)
        val cached = csrf
        if (!force && cached != null && csrfUid == uid && System.currentTimeMillis() - csrfAt < CSRF_TTL_MS) {
            return@withContext cached to uid
        }
        authLock.withLock {
            val again = csrf
            if (!force && again != null && csrfUid == uid && System.currentTimeMillis() - csrfAt < CSRF_TTL_MS) {
                return@withLock again to uid
            }
            val html = runCatching { getText(HOME, HOME, c) }.getOrElse {
                throw CommentFailure(I18n.t(R.string.pixiv_web_unavailable))
            }
            val token = parseCsrfToken(html)
                ?: throw CommentFailure(I18n.t(R.string.web_login_expired), needLogin = true)
            val status = runCatching { getText(STATUS_URL, HOME, c, accept = "application/json") }.getOrDefault("")
            val webUser = parseWebUid(status)
            if (webUser <= 0L) {
                throw CommentFailure(I18n.t(R.string.web_login_expired), needLogin = true)
            }
            if (webUser != uid) {
                throw CommentFailure(
                    I18n.t(R.string.app_web_sign_belongs_different, webUser),
                    needLogin = true,
                )
            }
            csrf = token
            csrfUid = uid
            csrfAt = System.currentTimeMillis()
            token to uid
        }
    }

    /** 忘掉缓存的 csrf（登录态换了 / 服务端说登录过期时用）。 */
    fun invalidateAuth() {
        csrf = null
        csrfUid = 0L
        csrfAt = 0L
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
            .header("User-Agent", UA)
            .header("Referer", referer)
            .header("Accept", accept)
            .header("Accept-Language", I18n.locale.toLanguageTag())
            .header("Cookie", cookie)
            .build()
        AppHttp.client.newCall(request).execute().use { response ->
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
    ) = submit(path, referer, mapFailure) { uid ->
        FormBody.Builder().apply { fields(uid).forEach { (k, v) -> add(k, v) } }.build()
    }

    /** 提交一个 JSON 请求体（`/ajax/settings/...` 这类网页设置接口）。 */
    suspend fun postJson(
        path: String,
        referer: String,
        mapFailure: (code: Int, message: String) -> Pair<String, Boolean>,
        body: (uid: Long) -> String,
    ) = submit(path, referer, mapFailure) { uid ->
        body(uid).toRequestBody("application/json; charset=utf-8".toMediaType())
    }

    private suspend fun submit(
        path: String,
        referer: String,
        mapFailure: (code: Int, message: String) -> Pair<String, Boolean>,
        payload: (uid: Long) -> okhttp3.RequestBody,
    ): Unit = withContext(Dispatchers.IO) {
        var force = false
        for (attempt in 0 until 2) {
            currentCoroutineContext().ensureActive()
            val (token, uid) = ensureAuth(force)
            val c = cookie() ?: throw CommentFailure(NEED_WEB_LOGIN, needLogin = true)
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
            val failure: CommentFailure? = AppHttp.client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val json = runCatching { JsonParser.parseString(raw).asJsonObject }.getOrNull()
                val error = json?.get("error")?.takeIf { it.isJsonPrimitive }?.asBoolean == true
                val message = json?.get("message")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
                when {
                    // 成功必须是 JSON 且 error=false：防止被 CDN / 验证页的 200 HTML 当成功
                    json != null && !error && response.isSuccessful -> null
                    json == null && response.isSuccessful -> CommentFailure(I18n.t(R.string.pixiv_unknown_response))
                    else -> {
                        val (text, needLogin) = mapFailure(response.code, message)
                        CommentFailure(text, needLogin)
                    }
                }
            }
            if (failure == null) return@withContext
            if (failure.needLogin && attempt == 0) {
                // 登录态 / 令牌可能过期：强制刷新后重试一次
                invalidateAuth()
                force = true
                continue
            }
            throw failure
        }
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

    /** 把网页写接口的失败翻译成给用户看的话：文案 to 是否需要重新网页登录。 */
    internal fun webFailureMessage(code: Int, message: String): Pair<String, Boolean> {
        val msg = message.trim()
        val lower = msg.lowercase()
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
            return (msg.ifBlank { I18n.t(R.string.action_didnt_go_through_http, code) }) to false
        }
        return (msg.ifBlank { I18n.t(R.string.action_failed_http, code) }) to false
    }

    /** 读一个 JSON 响应的顶层字段（测试 / 解析用）。 */
    internal fun parseObject(body: String): JsonObject? =
        runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull()
}
