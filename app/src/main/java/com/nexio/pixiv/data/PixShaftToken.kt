package com.nexio.pixiv.data

import java.util.Base64
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request

/**
 * PixShaft 数据接口（open.pixshaft.com）的 client_credentials 令牌。
 *
 * 凭据随包内嵌后，数据接口也可以直连上游（省掉 VPS 中转那一跳）；令牌只在内存里缓存，
 * 过期前 60 秒刷新，401 时强制刷新重试一次。没有内嵌凭据（本地无 local.properties）时不走这里。
 */
internal object PixShaftToken {
    private val lock = Mutex()
    private var token: String = ""
    private var expiresAtMs: Long = 0L

    private val client: okhttp3.OkHttpClient by lazy {
        AppHttp.base.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    suspend fun get(force: Boolean = false): String? = withContext(Dispatchers.IO) {
        if (!PixShaftRelay.hasBundledCredential) return@withContext null
        lock.withLock {
            val now = System.currentTimeMillis()
            if (!force && token.isNotBlank() && now < expiresAtMs - 60_000L) return@withLock token
            val basic = Base64.getEncoder().encodeToString(
                "${PixShaftRelay.borrowClientId}:${PixShaftRelay.borrowClientSecret}".toByteArray(Charsets.UTF_8),
            )
            val body = FormBody.Builder().add("grant_type", "client_credentials").build()
            val request = Request.Builder()
                .url(PixShaftRelay.DATA_DIRECT_URL + "oauth/token")
                .header("Authorization", "Basic $basic")
                .header("Accept", "application/json")
                .post(body)
                .build()
            runCatching {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use ""
                    val text = response.body?.string().orEmpty()
                    val json = com.google.gson.JsonParser.parseString(text).asJsonObject
                    val value = json.get("access_token")?.asString.orEmpty()
                    val ttl = json.get("expires_in")?.asLong ?: 3600L
                    if (value.isNotBlank()) {
                        token = value
                        expiresAtMs = now + ttl * 1000L
                    }
                    value
                }
            }.getOrDefault("").takeIf { it.isNotBlank() }
        }
    }

    /** 清空缓存（退出登录或切换账号时不需要，令牌与用户无关；仅测试用）。 */
    fun clear() {
        token = ""
        expiresAtMs = 0L
    }
}
