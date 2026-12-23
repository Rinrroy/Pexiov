package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import com.google.firebase.FirebaseApp
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import com.nexio.pixiv.BuildConfig
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** PixShaft 开发者平台凭据。正式包不再内嵌，运行时由 Firebase Remote Config 下发。 */
internal data class BorrowCredential(
    val clientId: String,
    val clientSecret: String,
) {
    val isUsable: Boolean get() = clientId.isNotBlank() && clientSecret.isNotBlank()
}

/** 凭据选取与新鲜度的纯规则，方便单测。 */
internal object BorrowCredentialRules {
    /** 缓存多久算旧：超过就再向服务端要一次。 */
    const val FRESH_MS = 6 * 60 * 60 * 1000L

    /** 远端 > 本机缓存 > debug 构建值；两项缺一不可。 */
    fun pick(remote: BorrowCredential?, cached: BorrowCredential?, local: BorrowCredential?): BorrowCredential? =
        listOf(remote, cached, local).firstOrNull { it != null && it.isUsable }

    fun isFresh(nowMs: Long, fetchedAtMs: Long): Boolean =
        fetchedAtMs > 0L && nowMs >= fetchedAtMs && nowMs - fetchedAtMs < FRESH_MS
}

/**
 * 借号凭据的唯一来源：Firebase Remote Config（参数 `pixshaft_client_id` / `pixshaft_client_secret`）
 * → 本机加密缓存（[SecurePrefs]）→ debug 构建的本地值。
 *
 * Remote Config 拉取失败、没装 Firebase 配置或断网时静默退回已有凭据；都没有就返回 null，
 * 热度搜索照旧走 popular-preview 前 30 条。
 */
internal object BorrowCredentials {
    const val RC_CLIENT_ID = "pixshaft_client_id"
    const val RC_CLIENT_SECRET = "pixshaft_client_secret"

    /** Remote Config 两次拉取的最小间隔（秒）。 */
    private const val FETCH_INTERVAL_SECONDS = 3600L
    private const val FETCH_TIMEOUT_MS = 6000L
    private const val FAIL_BACKOFF_MS = 60_000L

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var memory: BorrowCredential? = null

    @Volatile
    private var lastAttemptAt = 0L

    @Volatile
    private var lastAttemptOk = false

    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** 启动后后台预热一次，第一次搜索就不用等 Remote Config；没装 Firebase 配置或断网会静默跳过。 */
    fun warmUp() {
        if (appContext == null) return
        bgScope.launch { runCatching { resolve() } }
    }

    /** 同步读当前能用的凭据（不发网络）：内存 → 本机加密缓存 → debug 构建值。 */
    fun peek(): BorrowCredential? {
        memory?.takeIf { it.isUsable }?.let { return it }
        val cached = readCache()
        if (cached != null) {
            memory = cached
            return cached
        }
        return localBuild()
    }

    /** 借号前调用：缓存还新就直接用；否则向 Remote Config 拉一次，拉不到用旧值兜底。 */
    suspend fun resolve(force: Boolean = false): BorrowCredential? {
        val current = peek()
        if (!force && current != null && cacheFresh()) return current
        if (!force && !shouldAttempt()) return current
        val remote = fetchRemote()
        lastAttemptAt = System.currentTimeMillis()
        lastAttemptOk = remote != null
        if (remote != null) {
            saveCache(remote)
            memory = remote
            return remote
        }
        return current
    }

    /** 上次拉取失败后先冷却一会儿，别每次搜索都去敲一次服务端。 */
    private fun shouldAttempt(): Boolean =
        lastAttemptOk || lastAttemptAt == 0L || System.currentTimeMillis() - lastAttemptAt >= FAIL_BACKOFF_MS

    private fun cacheFresh(): Boolean {
        val fetchedAt = prefs()?.getLong(PrefsKeys.BORROW_FETCH_AT, 0L) ?: 0L
        return BorrowCredentialRules.isFresh(System.currentTimeMillis(), fetchedAt)
    }

    private fun prefs(): SharedPreferences? =
        appContext?.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)

    private fun readCache(): BorrowCredential? {
        val store = prefs() ?: return null
        val id = SecurePrefs.decrypt(store.getString(PrefsKeys.BORROW_CLIENT_ID, "").orEmpty())
        val secret = SecurePrefs.decrypt(store.getString(PrefsKeys.BORROW_CLIENT_SECRET, "").orEmpty())
        return BorrowCredential(id, secret).takeIf { it.isUsable }
    }

    private fun saveCache(credential: BorrowCredential) {
        val store = prefs() ?: return
        store.edit()
            .putString(PrefsKeys.BORROW_CLIENT_ID, SecurePrefs.encrypt(credential.clientId))
            .putString(PrefsKeys.BORROW_CLIENT_SECRET, SecurePrefs.encrypt(credential.clientSecret))
            .putLong(PrefsKeys.BORROW_FETCH_AT, System.currentTimeMillis())
            .apply()
    }

    /** 只有 debug 包会带本地凭据；正式包这里恒为 null。 */
    private fun localBuild(): BorrowCredential? =
        BorrowCredential(BuildConfig.PIXSHAFT_CLIENT_ID, BuildConfig.PIXSHAFT_CLIENT_SECRET).takeIf { it.isUsable }

    private suspend fun fetchRemote(): BorrowCredential? = withContext(Dispatchers.IO) {
        val context = appContext ?: return@withContext null
        val ready = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
        if (!ready) return@withContext null
        runCatching {
            val config = FirebaseRemoteConfig.getInstance()
            config.setConfigSettingsAsync(
                FirebaseRemoteConfigSettings.Builder()
                    .setMinimumFetchIntervalInSeconds(FETCH_INTERVAL_SECONDS)
                    .build(),
            )
            val fetched = withTimeoutOrNull(FETCH_TIMEOUT_MS) {
                suspendCancellableCoroutine<Boolean> { cont ->
                    config.fetch().addOnCompleteListener { task ->
                        if (cont.isActive) cont.resume(task.isSuccessful)
                    }
                }
            }
            if (fetched != true) return@runCatching null
            // activate() 在「本次没有新模板」时返回 false，此时沿用上次已激活的配置，照样可以读到值；
            // 所以只等它跑完，不拿返回值当失败。
            withTimeoutOrNull(FETCH_TIMEOUT_MS) {
                suspendCancellableCoroutine<Boolean> { cont ->
                    config.activate().addOnCompleteListener { task ->
                        if (cont.isActive) cont.resume(task.isSuccessful)
                    }
                }
            }
            BorrowCredential(
                config.getString(RC_CLIENT_ID).trim(),
                config.getString(RC_CLIENT_SECRET).trim(),
            ).takeIf { it.isUsable }
        }.getOrNull()
    }
}
