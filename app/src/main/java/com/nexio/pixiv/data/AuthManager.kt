package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.R
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request

/**
 * pixiv OAuth（WebView PKCE 登录 + refresh_token 续期）。
 * 客户端凭据来自 Pixiv Android 客户端公开常量。
 */
object AuthManager {

    private const val CLIENT_ID = "MOBrBDS8blbauoSck0ZfDbtuzpyT"
    private const val CLIENT_SECRET = "lsACyCD94FhDUtGTXi3QzcFE2uU1hqtDaKeqrdwj"
    private const val HASH_SALT = "28c1fdd170a5204386cb1313c7077b34f83e4aaf4aa829ce78c231e05b0bae2c"
    private const val REDIRECT_URI = "https://app-api.pixiv.net/web/v1/users/auth/pixiv/callback"
    private const val UA = "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)"

    private lateinit var prefs: SharedPreferences
    private val refreshLock = Mutex()
    private val premiumRefreshLock = Mutex()

    @Volatile
    private var generation = 0L

    @Volatile
    private var premiumCheckedAtMs = 0L

    @Volatile
    private var premiumCheckedUid = 0L

    @Volatile
    private var cachedPlainToken: String? = null

    @Volatile
    private var cachedPlainTokenExpiresAtMs = 0L

    @Volatile
    private var cachedPlainTokenGeneration = -1L

    private const val PREMIUM_REFRESH_COOLDOWN_MS = 60_000L
    internal var info by mutableStateOf(AccountInfo())
        private set

    @Synchronized
    internal fun exportRefreshToken(): String = if (isLoggedIn) {
        SecurePrefs.decrypt(prefs.getString(PrefsKeys.REFRESH_TOKEN, null).orEmpty())
    } else {
        ""
    }

    /** 在异步请求开始时记录账号和会话代际，完成时拒收属于旧会话的回调。 */
    internal fun currentSessionSnapshot(): AuthSessionSnapshot = synchronized(this) {
        AuthSessionSnapshot(
            accountId = if (isLoggedIn) userId else 0L,
            generation = generation,
        )
    }

    internal fun isCurrentSession(expected: AuthSessionSnapshot): Boolean = synchronized(this) {
        expected.isStillCurrent(currentSessionSnapshot())
    }

    var isLoggedIn by mutableStateOf(false)
        private set
    var userName by mutableStateOf("")
        private set
    var userId by mutableLongStateOf(0L)
        private set
    var isPremium by mutableStateOf(false)
        private set
    /** 是否已经从登录或刷新响应确认过会员状态。false 时不能把 isPremium=false 当作非会员结论。 */
    var premiumKnown by mutableStateOf(false)
        private set
    /** 登录响应里的头像（px_170x170），拿不到就是空串。 */
    var userAvatar by mutableStateOf("")
        private set

    private var codeVerifier: String = ""

    /** 每次调用都重新绑定当前 context 的 prefs 并按落盘状态刷新（可重复调用；不同进程/测试环境换 context 也不会读到旧状态）。 */
    @Synchronized
    fun init(context: Context) {
        prefs = context.getSharedPreferences(PrefsKeys.FILE_AUTH, Context.MODE_PRIVATE)
        isLoggedIn = !prefs.getString(PrefsKeys.REFRESH_TOKEN, null).isNullOrEmpty()
        userName = prefs.getString(PrefsKeys.USER_NAME, "").orEmpty()
        userId = prefs.getLong(PrefsKeys.USER_ID, 0L)
        premiumKnown = prefs.contains(PrefsKeys.IS_PREMIUM)
        isPremium = prefs.getBoolean(PrefsKeys.IS_PREMIUM, false)
        userAvatar = prefs.getString(PrefsKeys.USER_AVATAR, "").orEmpty()
        info = AccountInfo(
            handle = prefs.getString(PrefsKeys.ACCOUNT_HANDLE, null).orEmpty(),
            email = SecurePrefs.decrypt(prefs.getString(PrefsKeys.ACCOUNT_MAIL, null).orEmpty()),
            verified = prefs.getString(PrefsKeys.ACCOUNT_VERIFIED, null)?.toBooleanStrictOrNull(),
            rating = prefs.getInt(PrefsKeys.ACCOUNT_RATING, -1).takeIf { it in 0..2 },
            premium = if (prefs.contains(PrefsKeys.IS_PREMIUM)) isPremium else null,
            expiresAt = prefs.getLong(PrefsKeys.EXPIRES_AT, 0),
            method = prefs.getString(PrefsKeys.ACCOUNT_LOGIN, null).orEmpty(),
        )
    }

    /** 生成 PKCE 并返回登录地址（应用内 WebView 与外部浏览器共用）。 */
    fun buildLoginUrl(): String {
        val bytes = ByteArray(48).also { SecureRandom().nextBytes(it) }
        codeVerifier = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        // 浏览器登录时本进程可能在后台被回收：verifier 落盘，回调回来还能换令牌。
        if (::prefs.isInitialized) {
            prefs.edit { putString(PrefsKeys.LOGIN_CODE_VERIFIER, SecurePrefs.encrypt(codeVerifier)) }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        val challenge = Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return "https://app-api.pixiv.net/web/v1/login?code_challenge=$challenge" +
            "&code_challenge_method=S256&client=pixiv-android"
    }

    /** WebView 截获或浏览器回调 pixiv://account/login?code=… 后换令牌。 */
    suspend fun exchangeCode(code: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val session = generation
            val verifier = codeVerifier.ifBlank {
                if (::prefs.isInitialized) {
                    SecurePrefs.decrypt(prefs.getString(PrefsKeys.LOGIN_CODE_VERIFIER, null).orEmpty())
                } else {
                    ""
                }
            }
            val body = FormBody.Builder()
                .add("code", code)
                .add("code_verifier", verifier)
                .add("grant_type", "authorization_code")
                .add("client_id", CLIENT_ID)
                .add("client_secret", CLIENT_SECRET)
                .add("redirect_uri", REDIRECT_URI)
                .add("include_policy", "true")
                .build()
            val json = postToken(body)
            currentCoroutineContext().ensureActive()
            storeToken(json, session, "web")
            codeVerifier = ""
            if (::prefs.isInitialized) prefs.edit { remove(PrefsKeys.LOGIN_CODE_VERIFIER) }
        }
    }

    /** 从浏览器登录回调（pixiv://account/login?code=…）里取授权码；不是登录回调返回 null。 */
    fun loginCodeFromCallback(url: String): String? {
        if (!url.startsWith("pixiv://account/", ignoreCase = true)) return null
        val query = url.substringAfter('?', "")
        if (query.isEmpty()) return null
        val code = query.split('&')
            .map { it.split('=', limit = 2) }
            .firstOrNull { it.size == 2 && it[0] == "code" }
            ?.get(1)
            ?: return null
        return runCatching { java.net.URLDecoder.decode(code, "UTF-8") }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    suspend fun accessToken(): String? {
        // 进程内明文 token 快路径：避开每次网络请求都要抢全局锁 + Keystore 解密 Binder IPC。
        val cached = cachedPlainToken
        if (cached != null && isLoggedIn && generation == cachedPlainTokenGeneration &&
            System.currentTimeMillis() < cachedPlainTokenExpiresAtMs - 120_000L
        ) {
            return cached
        }
        return withContext(Dispatchers.IO) {
            refreshLock.withLock {
                if (!isLoggedIn) return@withLock null
                val expected = generation
                if (System.currentTimeMillis() < info.expiresAt - 120_000L) {
                    val stored = SecurePrefs.decrypt(prefs.getString(PrefsKeys.ACCESS_TOKEN, null).orEmpty())
                    if (stored.isNotBlank()) {
                        if (generation == expected) {
                            cachedPlainToken = stored
                            cachedPlainTokenExpiresAtMs = info.expiresAt
                            cachedPlainTokenGeneration = generation
                        }
                        return@withLock stored.takeIf { generation == expected }
                    }
                }
                runCatching { renew() }.getOrNull()?.takeIf { generation == expected && it.isNotBlank() }
            }
        }
    }

    /** 读取当前账号最新会员状态，不把本地缓存当作权限真相；60 秒内成功确认过则直接复用并做切号竞态保护。 */
    internal suspend fun refreshPremiumStatus(force: Boolean = false): Result<Boolean> = withContext(Dispatchers.IO) {
        premiumRefreshLock.withLock {
            runCatching {
                val (expectedSession, expectedUid) = synchronized(this@AuthManager) {
                    check(isLoggedIn && userId > 0L) { I18n.t(R.string.not_signed_in) }
                    if (!force && premiumKnown && premiumCheckedUid == userId &&
                        System.currentTimeMillis() - premiumCheckedAtMs < PREMIUM_REFRESH_COOLDOWN_MS
                    ) {
                        return@runCatching isPremium
                    }
                    generation to userId
                }
                val token = accessToken() ?: error(I18n.t(R.string.not_signed_in))
                val request = Request.Builder()
                    .url("https://app-api.pixiv.net/v1/user/detail?user_id=$expectedUid&filter=for_android")
                    .header("User-Agent", UA)
                    .header("Accept-Language", "zh-CN")
                    .header("Authorization", "Bearer $token")
                    .build()
                AppHttp.client.newCall(request).execute().use { response ->
                    check(response.isSuccessful) { I18n.t(R.string.account_status_http, response.code) }
                    val root = JsonParser.parseString(response.body?.string().orEmpty()).asJsonObject
                    val container = root.get("response")?.takeIf { it.isJsonObject }?.asJsonObject ?: root
                    val user = container.get("user")?.takeIf { it.isJsonObject }?.asJsonObject
                        ?: error(I18n.t(R.string.account_status_missing_user))
                    val profile = container.get("profile")?.takeIf { it.isJsonObject }?.asJsonObject
                    val reportedUid = user.get("id")?.takeIf { it.isJsonPrimitive }?.asString?.toLongOrNull()
                    if (reportedUid != null) {
                        check(reportedUid == expectedUid) { I18n.t(R.string.account_status_mismatch) }
                    }
                    // 必须取本次响应中的真实 is_premium（位于 profile.is_premium），不能静默回退到旧缓存。
                    val premium = AccountInfo.readDetailPremium(root) ?: error(I18n.t(R.string.account_status_missing))
                    synchronized(this@AuthManager) {
                        check(generation == expectedSession && isLoggedIn && userId == expectedUid) { I18n.t(R.string.account_changed) }
                        val latest = AccountInfo.read(user, info.expiresAt, info.method, info, profile)
                        prefs.edit { putBoolean(PrefsKeys.IS_PREMIUM, premium) }
                        info = latest
                        isPremium = premium
                        premiumKnown = true
                        premiumCheckedUid = expectedUid
                        premiumCheckedAtMs = System.currentTimeMillis()
                    }
                    premium
                }
            }
        }
    }

    /** 手动刷新与后台自动续期共用互斥锁，避免两个响应覆盖轮换后的令牌。 */
    internal suspend fun refreshAccount(): Result<Unit> = withContext(Dispatchers.IO) {
        val expected = generation
        refreshLock.withLock {
            runCatching {
                check(isLoggedIn && generation == expected)
                renew()
                Unit
            }
        }
    }

    private fun renew(): String {
        val session = generation
        val token = exportRefreshToken()
        check(token.isNotBlank())
        val json = exchangeRefresh(token)
        storeToken(json, session, null, token)
        return SecurePrefs.decrypt(prefs.getString(PrefsKeys.ACCESS_TOKEN, null).orEmpty())
    }

    private fun exchangeRefresh(token: String): JsonObject {
        val body = FormBody.Builder()
            .add("grant_type", PrefsKeys.REFRESH_TOKEN)
            .add(PrefsKeys.REFRESH_TOKEN, token)
            .add("client_id", CLIENT_ID)
            .add("client_secret", CLIENT_SECRET)
            .add("include_policy", "true")
            .build()
        return postToken(body)
    }

    @Synchronized
    fun rememberAvatar(uid: Long, url: String) {
        if (!isLoggedIn || uid != userId || url.isBlank() || url == userAvatar) return
        userAvatar = url
        prefs.edit { putString(PrefsKeys.USER_AVATAR, url) }
    }

    suspend fun loginWithRefreshToken(token: String): Result<Unit> = withContext(Dispatchers.IO) {
        val cleaned = token.trim()
        val session = generation
        refreshLock.withLock {
            runCatching {
                require(cleaned.isNotEmpty() && cleaned.none { it.isWhitespace() })
                val json = exchangeRefresh(cleaned)
                currentCoroutineContext().ensureActive()
                storeToken(json, session, "token", cleaned)
            }
        }
    }

    @Synchronized
    fun logout() {
        generation++
        cachedPlainToken = null
        cachedPlainTokenExpiresAtMs = 0L
        premiumCheckedAtMs = 0L
        premiumCheckedUid = 0L
        prefs.edit { clear() }
        AppHttp.clearCache()
        PixivWeb.invalidateAuth()
        isLoggedIn = false
        userName = ""
        userId = 0L
        isPremium = false
        premiumKnown = false
        userAvatar = ""
        info = AccountInfo()
        FollowStatus.clear()
        FollowedArtistsStore.clear()
        // 退出登录顺手清理受限借号会话（后台 best-effort）
        PremiumBorrowManager.logoutAsync()
    }

    private fun postToken(body: FormBody): JsonObject {
        val time = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'+00:00'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date())
        val hash = md5(time + HASH_SALT)
        val request = Request.Builder()
            .url("https://oauth.secure.pixiv.net/auth/token")
            .header("User-Agent", UA)
            .header("X-Client-Time", time)
            .header("X-Client-Hash", hash)
            .header("App-OS", "android")
            .header("App-OS-Version", "14")
            .header("App-Version", "5.0.234")
            .post(body)
            .build()
        AppHttp.client.newBuilder().followRedirects(false).build().newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            check(response.isSuccessful) { I18n.t(R.string.login_failed_http, response.code) }
            return JsonParser.parseString(text).asJsonObject
        }
    }

    @Synchronized
    private fun storeToken(json: JsonObject, session: Long, login: String?, fallback: String = "") {
        check(session == generation)
        val root = json.get("response")?.takeIf { it.isJsonObject }?.asJsonObject ?: json
        fun JsonObject.str(key: String) = get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
        val access = root.str(PrefsKeys.ACCESS_TOKEN)
        val refresh = root.str(PrefsKeys.REFRESH_TOKEN).ifBlank { fallback }
        val user = root.get("user")?.takeIf { it.isJsonObject }?.asJsonObject ?: error(I18n.t(R.string.login_user_missing))
        val id = user.str("id").toLongOrNull() ?: error(I18n.t(R.string.login_uid_missing))
        check(access.isNotBlank() && refresh.isNotBlank() && id > 0)
        if (login == null) check(isLoggedIn && id == userId)
        val same = id == userId && isLoggedIn
        val name = user.str("name").ifBlank { if (same) userName else "" }
        val images = user.get("profile_image_urls")?.takeIf { it.isJsonObject }?.asJsonObject
        val avatar = images?.str("px_170x170").orEmpty().ifBlank { images?.str("medium").orEmpty() }
            .ifBlank { if (same) userAvatar else "" }
        val expiresAt = System.currentTimeMillis() + (root.str("expires_in").toLongOrNull() ?: 3600L) * 1000L
        val next = AccountInfo.read(user, expiresAt, login ?: info.method, if (same) info else null)
        fun protect(value: String): String = SecurePrefs.encrypt(value).also {
            check(it.isEmpty() || SecurePrefs.isEncrypted(it)) { I18n.t(R.string.login_storage_error) }
        }
        prefs.edit {
            putString(PrefsKeys.ACCESS_TOKEN, protect(access))
            putString(PrefsKeys.REFRESH_TOKEN, protect(refresh))
            putLong(PrefsKeys.EXPIRES_AT, expiresAt)
            putString(PrefsKeys.USER_NAME, name)
            putLong(PrefsKeys.USER_ID, id)
            putString(PrefsKeys.ACCOUNT_HANDLE, next.handle)
            putString(PrefsKeys.ACCOUNT_MAIL, protect(next.email))
            putString(PrefsKeys.ACCOUNT_VERIFIED, next.verified?.toString())
            putInt(PrefsKeys.ACCOUNT_RATING, next.rating ?: -1)
            putString(PrefsKeys.ACCOUNT_LOGIN, next.method)
            val premium = next.premium
            if (premium != null) putBoolean(PrefsKeys.IS_PREMIUM, premium) else remove(PrefsKeys.IS_PREMIUM)
            putString(PrefsKeys.USER_AVATAR, avatar)
        }
        if (login != null) generation++
        if (!same) {
            premiumCheckedAtMs = 0L
            premiumCheckedUid = 0L
            // 新账号 / 首次登录：清掉之前（未登录或别的账号）留下的 API HTTP 缓存
            AppHttp.clearCache()
            FollowStatus.clear()
            FollowedArtistsStore.clear()
        }
        userName = name
        userId = id
        premiumKnown = next.premium != null
        isPremium = next.premium == true
        userAvatar = avatar
        info = next
        cachedPlainToken = access
        cachedPlainTokenExpiresAtMs = expiresAt
        cachedPlainTokenGeneration = generation
        isLoggedIn = true
        // 登录 / 换令牌完成后通知界面刷新网页登录态（账号页重新检查）
        if (login != null) PixivWeb.invalidateAuth()
        PixivWeb.loginEpoch++
    }

    private fun md5(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
