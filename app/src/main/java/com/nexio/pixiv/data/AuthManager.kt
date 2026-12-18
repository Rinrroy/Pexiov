package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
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
    private val client = AppHttp.client

    var isLoggedIn by mutableStateOf(false)
        private set
    var userName by mutableStateOf("")
        private set
    var userId by mutableStateOf(0L)
        private set
    var isPremium by mutableStateOf(false)
    /** 登录响应里的头像（px_170x170），拿不到就是空串。 */
    var userAvatar by mutableStateOf("")
        private set

    private var codeVerifier: String = ""

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PrefsKeys.FILE_AUTH, Context.MODE_PRIVATE)
        isLoggedIn = !prefs.getString(PrefsKeys.REFRESH_TOKEN, null).isNullOrEmpty()
        userName = prefs.getString(PrefsKeys.USER_NAME, "").orEmpty()
        userId = prefs.getLong(PrefsKeys.USER_ID, 0L)
        isPremium = prefs.getBoolean(PrefsKeys.IS_PREMIUM, false)
        userAvatar = prefs.getString(PrefsKeys.USER_AVATAR, "").orEmpty()
    }

    /** 生成 PKCE 并返回 WebView 登录地址。 */
    fun buildLoginUrl(): String {
        val bytes = ByteArray(48).also { SecureRandom().nextBytes(it) }
        codeVerifier = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        val digest = MessageDigest.getInstance("SHA-256").digest(codeVerifier.toByteArray(Charsets.US_ASCII))
        val challenge = Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        return "https://app-api.pixiv.net/web/v1/login?code_challenge=$challenge" +
            "&code_challenge_method=S256&client=pixiv-android"
    }

    /** WebView 截获 pixiv:// 回调里的 code 后换令牌。 */
    suspend fun exchangeCode(code: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val body = FormBody.Builder()
                .add("code", code)
                .add("code_verifier", codeVerifier)
                .add("grant_type", "authorization_code")
                .add("client_id", CLIENT_ID)
                .add("client_secret", CLIENT_SECRET)
                .add("redirect_uri", REDIRECT_URI)
                .add("include_policy", "true")
                .build()
            val json = postToken(body)
            storeToken(json)
        }
    }

    /** access_token 过期前自动续期；返回可用 token 或 null。 */
    suspend fun accessToken(): String? = withContext(Dispatchers.IO) {
        val refresh = prefs.getString(PrefsKeys.REFRESH_TOKEN, null) ?: return@withContext null
        val expiresAt = prefs.getLong(PrefsKeys.EXPIRES_AT, 0L)
        val cached = prefs.getString(PrefsKeys.ACCESS_TOKEN, null)
        if (cached != null && System.currentTimeMillis() < expiresAt - 120_000) {
            return@withContext cached
        }
        runCatching {
            val body = FormBody.Builder()
                .add("grant_type", PrefsKeys.REFRESH_TOKEN)
                .add(PrefsKeys.REFRESH_TOKEN, refresh)
                .add("client_id", CLIENT_ID)
                .add("client_secret", CLIENT_SECRET)
                .add("include_policy", "true")
                .build()
            val json = postToken(body)
            storeToken(json)
            prefs.getString(PrefsKeys.ACCESS_TOKEN, null)
        }.getOrNull()
    }

    /** 从任何来源解析到头像都存一份，网络抽风时界面还能用上次的。 */
    fun rememberAvatar(url: String) {
        if (url.isBlank() || url == userAvatar) return
        userAvatar = url
        if (::prefs.isInitialized) prefs.edit().putString(PrefsKeys.USER_AVATAR, url).apply()
    }

    /**
     * 用 refresh_token 直接登录：贴一串已有的令牌即可，不用走 WebView。
     * 失败会把错误信息带回去（过期 / 复制不全最常见）。
     */
    suspend fun loginWithRefreshToken(token: String): Result<Unit> = withContext(Dispatchers.IO) {
        val cleaned = token.trim()
        if (cleaned.isEmpty()) return@withContext Result.failure(IllegalArgumentException("token 为空"))
        runCatching {
            val body = FormBody.Builder()
                .add("grant_type", PrefsKeys.REFRESH_TOKEN)
                .add(PrefsKeys.REFRESH_TOKEN, cleaned)
                .add("client_id", CLIENT_ID)
                .add("client_secret", CLIENT_SECRET)
                .add("include_policy", "true")
                .build()
            storeToken(postToken(body))
            Unit
        }
    }

    fun logout() {
        prefs.edit().clear().apply()
        isLoggedIn = false
        userName = ""
        userId = 0L
        isPremium = false
        userAvatar = ""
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
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            check(response.isSuccessful) { "登录失败 HTTP ${response.code}: ${text.take(200)}" }
            return JsonParser.parseString(text).asJsonObject
        }
    }

    private fun storeToken(json: JsonObject) {
        val root = json.getAsJsonObject("response") ?: json
        val access = root.get(PrefsKeys.ACCESS_TOKEN)?.asString ?: error("响应缺少 access_token")
        val refresh = root.get(PrefsKeys.REFRESH_TOKEN)?.asString ?: error("响应缺少 refresh_token")
        val expiresIn = root.get("expires_in")?.asLong ?: 3600L
        val user = root.getAsJsonObject("user")
        val name = user?.get("name")?.asString.orEmpty()
        val id = user?.get("id")?.asString?.toLongOrNull() ?: 0L
        val premium = user?.get(PrefsKeys.IS_PREMIUM)?.takeIf { !it.isJsonNull }?.asBoolean ?: false
        val avatar = user?.getAsJsonObject("profile_image_urls")
            ?.get("px_170x170")?.takeIf { !it.isJsonNull }?.asString.orEmpty()
        prefs.edit()
            .putString(PrefsKeys.ACCESS_TOKEN, access)
            .putString(PrefsKeys.REFRESH_TOKEN, refresh)
            .putLong(PrefsKeys.EXPIRES_AT, System.currentTimeMillis() + expiresIn * 1000)
            .putString(PrefsKeys.USER_NAME, name)
            .putLong(PrefsKeys.USER_ID, id)
            .putBoolean(PrefsKeys.IS_PREMIUM, premium)
            .putString(PrefsKeys.USER_AVATAR, avatar)
            .apply()
        isLoggedIn = true
        userName = name
        userId = id
        isPremium = premium
        userAvatar = avatar
    }

    private fun md5(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
