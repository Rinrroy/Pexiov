package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.JsonParser
import com.nexio.pixiv.BuildConfig
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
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
 * 走 OAuth 2.0 授权码 + PKCE：用「桌面应用（Desktop app）」类型的 OAuth 客户端，
 * 浏览器授权完跳回本机回环地址 http://127.0.0.1:<随机端口>/（Google 官方文档里
 * 桌面客户端的推荐回调方式），由应用里临时开的本地 HTTP 监听收下 code，再换令牌；
 * 不经过任何服务器。Android 类型的客户端 Google 已不再允许自定义 scheme / 回环回调。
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

    /** 桌面客户端固定的回环回调地址：路径用根路径。 */
    fun loopbackRedirect(port: Int): String = "http://127.0.0.1:$port/"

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

    sealed interface Callback {
        data class Code(val code: String, val state: String) : Callback

        data class Failed(val message: String) : Callback

        data object None : Callback
    }

    private fun parseQuery(query: String): Callback {
        val params = query.substringBefore('#').split('&').mapNotNull { pair ->
            val index = pair.indexOf('=')
            if (index <= 0) return@mapNotNull null
            val key = decode(pair.substring(0, index)) ?: return@mapNotNull null
            val value = decode(pair.substring(index + 1)) ?: return@mapNotNull null
            key to value
        }.toMap()
        val error = params["error"]?.takeIf { it.isNotBlank() }
        if (error != null) {
            return Callback.Failed(oauthErrorMessage(error, params["error_description"]))
        }
        val code = params["code"]?.takeIf { it.isNotBlank() } ?: return Callback.Failed("谷歌没有返回授权码，请重试喵")
        return Callback.Code(code = code, state = params["state"].orEmpty())
    }

    /** 解析浏览器发到回环监听的那一行请求（`GET /?code=…&state=… HTTP/1.1`）。 */
    fun parseLoopbackRequest(requestLine: String): Callback {
        val parts = requestLine.trim().split(' ')
        if (parts.size < 2 || parts[0] != "GET") return Callback.None
        val target = parts[1]
        val queryStart = target.indexOf('?')
        if (queryStart < 0) return Callback.None
        val path = target.substring(0, queryStart)
        if (path != "/") return Callback.None
        return parseQuery(target.substring(queryStart + 1))
    }

    private fun decode(raw: String): String? = runCatching { URLDecoder.decode(raw, Charsets.UTF_8.name()) }.getOrNull()

    fun codeExchangeForm(
        code: String,
        clientId: String,
        redirectUri: String,
        codeVerifier: String,
        clientSecret: String = "",
    ): String = buildList {
        add("code" to code)
        add("client_id" to clientId)
        if (clientSecret.isNotBlank()) add("client_secret" to clientSecret)
        add("redirect_uri" to redirectUri)
        add("grant_type" to "authorization_code")
        add("code_verifier" to codeVerifier)
    }.joinToString("&") { (key, value) -> "$key=${enc(value)}" }

    fun refreshForm(refreshToken: String, clientId: String, clientSecret: String = ""): String = buildList {
        add("client_id" to clientId)
        if (clientSecret.isNotBlank()) add("client_secret" to clientSecret)
        add("refresh_token" to refreshToken)
        add("grant_type" to "refresh_token")
    }.joinToString("&") { (key, value) -> "$key=${enc(value)}" }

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
        "invalid_client" -> "谷歌登录配置不对（OAuth 客户端 ID 或密钥不匹配）喵"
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
    private const val AUTH_TIMEOUT_MS = 300_000L
    private const val CALLBACK_HTML = "<!doctype html><html><head><meta charset=\"utf-8\">" +
        "<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>Pexiov</title></head>" +
        "<body style=\"font-family:sans-serif;text-align:center;padding:48px 24px\">" +
        "<h2>授权已完成喵</h2><p>可以回到 Pexiov 了～</p></body></html>"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tokenMutex = Mutex()
    private val stateFlow = MutableStateFlow<GoogleAuthState>(GoogleAuthState.Unconfigured)
    val state: StateFlow<GoogleAuthState> = stateFlow.asStateFlow()

    private var prefs: SharedPreferences? = null

    @Volatile
    private var cachedAccess: String = ""

    @Volatile
    private var cachedExpiresAt: Long = 0L

    /** 正在等回调的本地监听：重新点连接或超时会关掉旧的。 */
    private var pendingServer: ServerSocket? = null
    private var pendingJob: Job? = null

    private val clientId: String get() = BuildConfig.GOOGLE_DRIVE_CLIENT_ID.trim()

    /** 桌面应用客户端配了密钥就带上；没配（只靠 PKCE 的公共客户端）也能换令牌。 */
    private val clientSecret: String get() = BuildConfig.GOOGLE_DRIVE_CLIENT_SECRET.trim()

    val isConfigured: Boolean get() = clientId.isNotBlank()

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

    /**
     * 在外部浏览器里打开谷歌授权页：先在本机回环地址起一个临时 HTTP 监听，
     * 授权完成后浏览器会跳到它，收下 code 再换取令牌。
     */
    @Synchronized
    fun authorize(context: Context) {
        init(context)
        if (!isConfigured) {
            stateFlow.value = GoogleAuthState.Unconfigured
            return
        }
        val p = prefs ?: return
        pendingJob?.cancel()
        runCatching { pendingServer?.close() }
        pendingServer = null
        pendingJob = null

        val server = try {
            ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        } catch (_: IOException) {
            stateFlow.value = GoogleAuthState.Failed("本地回调端口开不了，稍后再试喵")
            return
        }
        server.soTimeout = AUTH_TIMEOUT_MS.toInt()
        val redirectUri = GoogleOAuth.loopbackRedirect(server.localPort)
        val verifier = GoogleOAuth.newVerifier()
        val state = GoogleOAuth.newState()
        p.edit()
            .putString(PrefsKeys.GOOGLE_PENDING_STATE, state)
            .putString(PrefsKeys.GOOGLE_PENDING_VERIFIER, SecurePrefs.encrypt(verifier))
            .apply()
        val url = GoogleOAuth.buildAuthUrl(clientId, redirectUri, state, GoogleOAuth.challenge(verifier))
        stateFlow.value = GoogleAuthState.Connecting
        pendingServer = server
        pendingJob = scope.launch {
            val callback = try {
                awaitLoopback(server)
            } finally {
                runCatching { server.close() }
                if (pendingServer === server) pendingServer = null
            }
            // 被新一次「连接」取消掉的旧监听：结果作废，别覆盖新一次的状态
            if (!isActive) return@launch
            when (callback) {
                null -> {
                    if (stateFlow.value is GoogleAuthState.Connecting) {
                        clearPending()
                        stateFlow.value = failedOrConnected("等待浏览器授权超时，请重新点一次连接喵")
                    }
                }
                is GoogleOAuth.Callback.Failed -> {
                    clearPending()
                    stateFlow.value = failedOrConnected(callback.message)
                }
                is GoogleOAuth.Callback.None -> {
                    clearPending()
                    stateFlow.value = failedOrConnected("谷歌授权回调看不懂，请重新点一次连接喵")
                }
                is GoogleOAuth.Callback.Code -> {
                    val expected = p.getString(PrefsKeys.GOOGLE_PENDING_STATE, null).orEmpty()
                    val pendingVerifier = SecurePrefs.decrypt(p.getString(PrefsKeys.GOOGLE_PENDING_VERIFIER, null).orEmpty())
                    clearPending()
                    if (pendingVerifier.isBlank() || expected.isBlank() || expected != callback.state) {
                        stateFlow.value = failedOrConnected("谷歌授权校验没对上，请重新点一次连接喵")
                    } else {
                        stateFlow.value = GoogleAuthState.Connecting
                        exchangeCode(callback.code, pendingVerifier, redirectUri)
                    }
                }
            }
        }
        if (!ExternalOpen.openBrowser(context.applicationContext, url)) {
            pendingJob?.cancel()
            pendingJob = null
            runCatching { server.close() }
            pendingServer = null
            clearPending()
            stateFlow.value = GoogleAuthState.Failed("没找到可用的浏览器，先把默认浏览器装好再来喵")
        }
    }

    private fun failedOrConnected(message: String): GoogleAuthState =
        if (hasRefreshToken()) {
            GoogleAuthState.Connected(prefs?.getString(PrefsKeys.GOOGLE_EMAIL, null).orEmpty())
        } else {
            GoogleAuthState.Failed(message)
        }

    /** 等浏览器把授权结果跳到 http://127.0.0.1:<端口>/?code=…&state=…，回一页提示后关掉。 */
    private suspend fun awaitLoopback(server: ServerSocket): GoogleOAuth.Callback? =
        withContext(Dispatchers.IO) {
            val socket = try {
                server.accept()
            } catch (_: IOException) {
                // soTimeout 到了（等待授权超时）或监听被新一次连接 / 取消关掉
                return@withContext null
            }
            socket.use { client ->
                client.soTimeout = 10_000
                val requestLine = runCatching {
                    BufferedReader(InputStreamReader(client.getInputStream(), Charsets.UTF_8)).readLine()
                }.getOrNull().orEmpty()
                val callback = GoogleOAuth.parseLoopbackRequest(requestLine)
                val body = CALLBACK_HTML.toByteArray(Charsets.UTF_8)
                val head = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n" +
                    "Content-Length: ${body.size}\r\nConnection: close\r\n\r\n"
                runCatching {
                    client.getOutputStream().apply {
                        write(head.toByteArray(Charsets.US_ASCII))
                        write(body)
                        flush()
                    }
                }
                callback
            }
        }

    private fun clearPending() {
        prefs?.edit()
            ?.remove(PrefsKeys.GOOGLE_PENDING_STATE)
            ?.remove(PrefsKeys.GOOGLE_PENDING_VERIFIER)
            ?.apply()
    }

    private suspend fun exchangeCode(code: String, verifier: String, redirectUri: String) {
        val p = prefs ?: return
        try {
            val form = GoogleOAuth.codeExchangeForm(code, clientId, redirectUri, verifier, clientSecret)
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
            postForm(GoogleOAuth.TOKEN_ENDPOINT, GoogleOAuth.refreshForm(refresh, clientId, clientSecret))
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
        if (status in 400..401 && error == "invalid_client") {
            forgetSession(GoogleAuthState.Failed("谷歌登录配置不对（OAuth 客户端 ID 或密钥不匹配）喵"))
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
