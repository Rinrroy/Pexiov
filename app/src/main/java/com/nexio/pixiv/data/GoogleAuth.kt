package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.google.gson.JsonParser
import com.nexio.pixiv.BuildConfig
import java.io.IOException
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * 谷歌账号授权状态（只用于「保存到谷歌云盘」）。
 *
 * 走 OAuth 2.0 授权码 + PKCE：Android 类型客户端没有 client secret，
 * 回调是 Google 固定给的 com.googleusercontent.apps.<前缀>:/oauth2redirect，
 * 由系统交给 [com.nexio.pixiv.MainActivity]，换令牌不经过任何服务器。
 */
sealed interface GoogleAuthState {
    /** 安装包里没有内置 OAuth 客户端 ID（本地构建没配 GOOGLE_DRIVE_CLIENT_ID）。 */
    data object Unconfigured : GoogleAuthState

    data object Disconnected : GoogleAuthState

    /** 等用户在浏览器里完成授权。 */
    data object Connecting : GoogleAuthState

    data class Connected(val email: String) : GoogleAuthState

    data class Failed(val message: String) : GoogleAuthState
}

/** 谷歌 OAuth 的纯规则（不碰 Android API，单测直接覆盖）。 */
internal object GoogleOAuth {
    const val AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
    const val TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
    const val USERINFO_ENDPOINT = "https://www.googleapis.com/oauth2/v3/userinfo"
    const val REVOKE_ENDPOINT = "https://oauth2.googleapis.com/revoke"
    const val SCOPE = "openid email https://www.googleapis.com/auth/drive.file"
    const val REDIRECT_PATH = "/oauth2redirect"

    /** 客户端回调 scheme：com.googleusercontent.apps.<client id 去掉 .apps.googleusercontent.com>。 */
    fun redirectScheme(clientId: String): String {
        val prefix = clientId.trim().substringBefore(".apps.googleusercontent.com")
        return if (prefix.isBlank()) "" else "com.googleusercontent.apps.$prefix"
    }

    fun redirectUri(clientId: String): String {
        val scheme = redirectScheme(clientId)
        return if (scheme.isBlank()) "" else "$scheme:$REDIRECT_PATH"
    }

    fun base64Url(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    /** PKCE S256：BASE64URL(SHA-256(verifier))。 */
    fun challenge(verifier: String): String =
        base64Url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))

    /** 43 个字符的 URL-safe verifier（RFC 7636 要求 43–128）。 */
    fun newVerifier(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return base64Url(bytes)
    }

    fun newState(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(24)
        random.nextBytes(bytes)
        return base64Url(bytes)
    }

    private fun enc(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    /**
     * 浏览器授权地址。
     *
     * access_type=offline + prompt=consent：保证谷歌一定发 refresh_token（不然第二次授权不会再发）。
     */
    fun buildAuthUrl(clientId: String, redirectUri: String, state: String, codeChallenge: String): String =
        AUTH_ENDPOINT + "?" + listOf(
            "client_id" to clientId,
            "redirect_uri" to redirectUri,
            "response_type" to "code",
            "scope" to SCOPE,
            "code_challenge" to codeChallenge,
            "code_challenge_method" to "S256",
            "access_type" to "offline",
            "prompt" to "consent",
            "include_granted_scopes" to "true",
            "state" to state,
        ).joinToString("&") { (key, value) -> "$key=${enc(value)}" }

    sealed interface Redirect {
        data class Code(val code: String, val state: String) : Redirect

        data class Failed(val message: String) : Redirect

        data object None : Redirect
    }

    /** 解析回调 URL（com.googleusercontent.apps.xxx:/oauth2redirect?code=…&state=…）。 */
    fun parseRedirect(url: String, redirectUri: String): Redirect {
        if (redirectUri.isBlank()) return Redirect.None
        if (!url.startsWith(redirectUri, ignoreCase = true)) return Redirect.None
        val rest = url.substring(redirectUri.length)
        val query = when {
            rest.startsWith("?") -> rest.substring(1)
            rest.startsWith("/?") -> rest.substring(2)
            rest.isEmpty() || rest.startsWith("/") || rest.startsWith("#") -> ""
            else -> return Redirect.None
        }
        val params = query.substringBefore('#').split('&').mapNotNull { pair ->
            val index = pair.indexOf('=')
            if (index <= 0) return@mapNotNull null
            val key = decode(pair.substring(0, index)) ?: return@mapNotNull null
            val value = decode(pair.substring(index + 1)) ?: return@mapNotNull null
            key to value
        }.toMap()
        val error = params["error"]?.takeIf { it.isNotBlank() }
        if (error != null) {
            return Redirect.Failed(oauthErrorMessage(error, params["error_description"]))
        }
        val code = params["code"]?.takeIf { it.isNotBlank() } ?: return Redirect.Failed("谷歌没有返回授权码，请重试喵")
        return Redirect.Code(code = code, state = params["state"].orEmpty())
    }

    private fun decode(raw: String): String? = runCatching { URLDecoder.decode(raw, Charsets.UTF_8.name()) }.getOrNull()

    fun codeExchangeForm(code: String, clientId: String, redirectUri: String, codeVerifier: String): String =
        listOf(
            "code" to code,
            "client_id" to clientId,
            "redirect_uri" to redirectUri,
            "grant_type" to "authorization_code",
            "code_verifier" to codeVerifier,
        ).joinToString("&") { (key, value) -> "$key=${enc(value)}" }

    fun refreshForm(refreshToken: String, clientId: String): String =
        listOf(
            "client_id" to clientId,
            "refresh_token" to refreshToken,
            "grant_type" to "refresh_token",
        ).joinToString("&") { (key, value) -> "$key=${enc(value)}" }

    data class TokenPayload(val accessToken: String, val refreshToken: String?, val expiresInSeconds: Long)

    fun parseToken(json: String): TokenPayload? = runCatching {
        val root = JsonParser.parseString(json).asJsonObject
        val access = root.get("access_token")?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
            ?: return null
        val refresh = root.get("refresh_token")?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
        val expires = root.get("expires_in")?.takeIf { it.isJsonPrimitive }?.asString?.toLongOrNull() ?: 3600L
        TokenPayload(access, refresh, expires.coerceAtLeast(60L))
    }.getOrNull()

    /** OAuth 错误响应里的 error 字段（invalid_grant / invalid_client …）。 */
    fun tokenErrorCode(json: String): String? = runCatching {
        JsonParser.parseString(json).asJsonObject.get("error")?.takeIf { it.isJsonPrimitive }?.asString
    }.getOrNull()

    fun oauthErrorMessage(error: String, description: String? = null): String = when (error) {
        "access_denied" -> "在浏览器里取消了谷歌授权喵"
        "invalid_grant" -> "谷歌授权已过期或被撤销，请重新连接喵"
        "invalid_client" -> "谷歌登录配置不对（OAuth 客户端 ID 或签名指纹不匹配）喵"
        "invalid_request", "redirect_uri_mismatch" -> "谷歌登录回调地址不匹配，检查 OAuth 客户端配置喵"
        else -> buildString {
            append("谷歌授权失败（").append(error).append("）")
            if (!description.isNullOrBlank()) append("：").append(description.take(120))
            append(" 喵")
        }
    }

    fun parseUserEmail(json: String): String? = runCatching {
        JsonParser.parseString(json).asJsonObject.get("email")?.takeIf { it.isJsonPrimitive }?.asString?.takeIf {
            it.isNotBlank()
        }
    }.getOrNull()
}

/** 谷歌账号连接与令牌管理。令牌只加密存在本机，只请求 drive.file 范围内的权限。 */
object GoogleAuth {
    private const val REFRESH_MARGIN_MS = 90_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tokenMutex = Mutex()
    private val stateFlow = MutableStateFlow<GoogleAuthState>(GoogleAuthState.Unconfigured)
    val state: StateFlow<GoogleAuthState> = stateFlow.asStateFlow()

    private var prefs: SharedPreferences? = null

    @Volatile
    private var cachedAccess: String = ""

    @Volatile
    private var cachedExpiresAt: Long = 0L

    private val clientId: String get() = BuildConfig.GOOGLE_DRIVE_CLIENT_ID.trim()

    val isConfigured: Boolean get() = clientId.isNotBlank()

    val redirectUri: String get() = GoogleOAuth.redirectUri(clientId)

    /** 进程启动时调用：载入已连接的账号状态。 */
    @Synchronized
    fun init(context: Context) {
        val app = context.applicationContext
        if (prefs != null) return
        prefs = app.getSharedPreferences(PrefsKeys.FILE_GOOGLE_DRIVE, Context.MODE_PRIVATE)
        stateFlow.value = when {
            !isConfigured -> GoogleAuthState.Unconfigured
            hasRefreshToken() -> GoogleAuthState.Connected(prefs?.getString(PrefsKeys.GOOGLE_EMAIL, null).orEmpty())
            else -> GoogleAuthState.Disconnected
        }
    }

    val isConnected: Boolean get() = stateFlow.value is GoogleAuthState.Connected

    private fun hasRefreshToken(): Boolean {
        val stored = prefs?.getString(PrefsKeys.GOOGLE_REFRESH_TOKEN, null).orEmpty()
        return stored.isNotEmpty() && SecurePrefs.decrypt(stored).isNotEmpty()
    }

    private fun storedRefreshToken(): String =
        SecurePrefs.decrypt(prefs?.getString(PrefsKeys.GOOGLE_REFRESH_TOKEN, null).orEmpty())

    /** 在外部浏览器里打开谷歌授权页。 */
    fun authorize(context: Context) {
        init(context)
        if (!isConfigured) {
            stateFlow.value = GoogleAuthState.Unconfigured
            return
        }
        val p = prefs ?: return
        val verifier = GoogleOAuth.newVerifier()
        val state = GoogleOAuth.newState()
        p.edit()
            .putString(PrefsKeys.GOOGLE_PENDING_STATE, state)
            .putString(PrefsKeys.GOOGLE_PENDING_VERIFIER, SecurePrefs.encrypt(verifier))
            .apply()
        val url = GoogleOAuth.buildAuthUrl(clientId, redirectUri, state, GoogleOAuth.challenge(verifier))
        stateFlow.value = GoogleAuthState.Connecting
        if (!ExternalOpen.openBrowser(context.applicationContext, url)) {
            stateFlow.value = GoogleAuthState.Failed("没找到可用的浏览器，先把默认浏览器装好再来喵")
        }
    }

    /** 这个回调是不是谷歌授权跳回来的。 */
    fun handlesRedirect(uri: Uri?): Boolean {
        if (uri == null || !isConfigured) return false
        val scheme = uri.scheme.orEmpty()
        return scheme.isNotEmpty() && scheme.equals(GoogleOAuth.redirectScheme(clientId), ignoreCase = true)
    }

    /** MainActivity 收到浏览器回调后调用；换令牌与拉邮箱在后台完成，结果看 [state]。 */
    fun handleRedirect(context: Context, uri: Uri) {
        init(context)
        val p = prefs ?: return
        val redirect = GoogleOAuth.parseRedirect(uri.toString(), redirectUri)
        when (redirect) {
            is GoogleOAuth.Redirect.None -> Unit
            is GoogleOAuth.Redirect.Failed -> {
                clearPending()
                stateFlow.value = if (hasRefreshToken()) {
                    GoogleAuthState.Connected(p.getString(PrefsKeys.GOOGLE_EMAIL, null).orEmpty())
                } else {
                    GoogleAuthState.Failed(redirect.message)
                }
            }
            is GoogleOAuth.Redirect.Code -> {
                val expected = p.getString(PrefsKeys.GOOGLE_PENDING_STATE, null).orEmpty()
                val verifier = SecurePrefs.decrypt(p.getString(PrefsKeys.GOOGLE_PENDING_VERIFIER, null).orEmpty())
                clearPending()
                if (verifier.isBlank() || expected.isBlank() || expected != redirect.state) {
                    stateFlow.value = GoogleAuthState.Failed("谷歌授权校验没对上，请重新点一次连接喵")
                    return
                }
                stateFlow.value = GoogleAuthState.Connecting
                scope.launch { exchangeCode(redirect.code, verifier) }
            }
        }
    }

    private fun clearPending() {
        prefs?.edit()
            ?.remove(PrefsKeys.GOOGLE_PENDING_STATE)
            ?.remove(PrefsKeys.GOOGLE_PENDING_VERIFIER)
            ?.apply()
    }

    private suspend fun exchangeCode(code: String, verifier: String) {
        val p = prefs ?: return
        try {
            val form = GoogleOAuth.codeExchangeForm(code, clientId, redirectUri, verifier)
            val (status, body) = withContext(Dispatchers.IO) { postForm(GoogleOAuth.TOKEN_ENDPOINT, form) }
            if (status !in 200..299) {
                val error = GoogleOAuth.tokenErrorCode(body)
                val message = if (error != null) {
                    GoogleOAuth.oauthErrorMessage(error)
                } else {
                    "换谷歌令牌失败（HTTP $status），稍后再试喵"
                }
                stateFlow.value = GoogleAuthState.Failed(message)
                return
            }
            val token = GoogleOAuth.parseToken(body)
            if (token == null) {
                stateFlow.value = GoogleAuthState.Failed("谷歌返回的令牌看不懂，稍后再试喵")
                return
            }
            val refresh = token.refreshToken ?: storedRefreshToken().takeIf { it.isNotBlank() }
            if (refresh == null) {
                stateFlow.value = GoogleAuthState.Failed("谷歌没发长期令牌，请重新连接并在授权页点允许喵")
                return
            }
            saveTokens(token.accessToken, refresh, token.expiresInSeconds)
            val email = fetchEmail(token.accessToken).orEmpty()
            p.edit().putString(PrefsKeys.GOOGLE_EMAIL, email).apply()
            p.edit().remove(PrefsKeys.GOOGLE_FOLDERS).apply()
            stateFlow.value = GoogleAuthState.Connected(email)
        } catch (error: IOException) {
            stateFlow.value = GoogleAuthState.Failed("连不上谷歌，检查网络或代理后再试喵")
        } catch (_: Exception) {
            stateFlow.value = GoogleAuthState.Failed("谷歌授权失败，稍后再试喵")
        }
    }

    private fun saveTokens(access: String, refresh: String, expiresInSeconds: Long) {
        val p = prefs ?: return
        val expiresAt = System.currentTimeMillis() + expiresInSeconds * 1000L
        cachedAccess = access
        cachedExpiresAt = expiresAt
        p.edit()
            .putString(PrefsKeys.GOOGLE_REFRESH_TOKEN, SecurePrefs.encrypt(refresh))
            .putString(PrefsKeys.GOOGLE_ACCESS_TOKEN, SecurePrefs.encrypt(access))
            .putLong(PrefsKeys.GOOGLE_ACCESS_EXPIRES_AT, expiresAt)
            .apply()
    }

    private fun fetchEmail(accessToken: String): String? = runCatching {
        val request = Request.Builder()
            .url(GoogleOAuth.USERINFO_ENDPOINT)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        httpClient().newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use null
            GoogleOAuth.parseUserEmail(response.body?.string().orEmpty())
        }
    }.getOrNull()

    /**
     * 取一个能用的 access token（过期会自动用 refresh token 换新）。
     *
     * @return null = 没连接或授权已失效（state 会变成 Disconnected / Failed）；
     *         网络错误等抛 IOException，由调用方提示。
     */
    suspend fun accessToken(): String? = tokenMutex.withLock {
        val p = prefs ?: return@withLock null
        if (!isConfigured) return@withLock null
        if (cachedAccess.isEmpty()) {
            cachedAccess = SecurePrefs.decrypt(p.getString(PrefsKeys.GOOGLE_ACCESS_TOKEN, null).orEmpty())
            cachedExpiresAt = p.getLong(PrefsKeys.GOOGLE_ACCESS_EXPIRES_AT, 0L)
        }
        val now = System.currentTimeMillis()
        if (cachedAccess.isNotEmpty() && now < cachedExpiresAt - REFRESH_MARGIN_MS) return@withLock cachedAccess
        val refresh = storedRefreshToken()
        if (refresh.isEmpty()) {
            forgetSession(GoogleAuthState.Disconnected)
            return@withLock null
        }
        val (status, body) = withContext(Dispatchers.IO) {
            postForm(GoogleOAuth.TOKEN_ENDPOINT, GoogleOAuth.refreshForm(refresh, clientId))
        }
        if (status in 200..299) {
            val token = GoogleOAuth.parseToken(body)
            if (token != null) {
                saveTokens(token.accessToken, token.refreshToken ?: refresh, token.expiresInSeconds)
                return@withLock token.accessToken
            }
            throw IOException("谷歌令牌响应异常")
        }
        val error = GoogleOAuth.tokenErrorCode(body)
        if (status == 400 && (error == "invalid_grant" || error == "unauthorized_client")) {
            forgetSession(GoogleAuthState.Failed("谷歌授权已失效，请在设置里重新连接云盘喵"))
            return@withLock null
        }
        if (status == 401 && error == "invalid_client") {
            forgetSession(GoogleAuthState.Failed("谷歌登录配置不对（OAuth 客户端 ID 或签名指纹不匹配）喵"))
            return@withLock null
        }
        throw IOException("谷歌令牌刷新失败（HTTP $status）")
    }

    /** 401 时让缓存的 access token 失效，下一次会强制刷新。 */
    suspend fun invalidateAccessToken() = tokenMutex.withLock {
        cachedAccess = ""
        cachedExpiresAt = 0L
        prefs?.edit()?.remove(PrefsKeys.GOOGLE_ACCESS_TOKEN)?.remove(PrefsKeys.GOOGLE_ACCESS_EXPIRES_AT)?.apply()
    }

    /** 断开谷歌云盘连接：尽力撤销令牌，然后清空本机保存的一切。 */
    fun disconnect() {
        val p = prefs ?: return
        val refresh = storedRefreshToken()
        forgetSession(GoogleAuthState.Disconnected)
        if (refresh.isNotBlank()) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) { postForm(GoogleOAuth.REVOKE_ENDPOINT, "token=${enc(refresh)}") }
                }
            }
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())

    private fun forgetSession(next: GoogleAuthState) {
        val p = prefs
        cachedAccess = ""
        cachedExpiresAt = 0L
        p?.edit()
            ?.remove(PrefsKeys.GOOGLE_REFRESH_TOKEN)
            ?.remove(PrefsKeys.GOOGLE_ACCESS_TOKEN)
            ?.remove(PrefsKeys.GOOGLE_ACCESS_EXPIRES_AT)
            ?.remove(PrefsKeys.GOOGLE_EMAIL)
            ?.remove(PrefsKeys.GOOGLE_PENDING_STATE)
            ?.remove(PrefsKeys.GOOGLE_PENDING_VERIFIER)
            ?.remove(PrefsKeys.GOOGLE_FOLDERS)
            ?.apply()
        stateFlow.value = next
    }

    internal fun folderCache(): String = prefs?.getString(PrefsKeys.GOOGLE_FOLDERS, null).orEmpty()

    internal fun saveFolderCache(json: String) {
        prefs?.edit()?.putString(PrefsKeys.GOOGLE_FOLDERS, json)?.apply()
    }

    private fun postForm(url: String, form: String): Pair<Int, String> {
        val request = Request.Builder()
            .url(url)
            .post(form.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()
        return httpClient().newCall(request).execute().use { response ->
            response.code to response.body?.string().orEmpty()
        }
    }

    private fun httpClient() = AppHttp.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
}
