package com.nexio.pixiv.data

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** 网页接口的 Cookie 会话：先预热首页拿 Cookie，搜索等接口才返回完整结果。 */
internal class PixivWebSession(base: OkHttpClient) : CookieJar {
    private val jar = mutableListOf<Cookie>()
    val webClient = base.newBuilder().cookieJar(this).build()

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        for (cookie in cookies) {
            jar.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
            if (cookie.expiresAt > System.currentTimeMillis()) jar.add(cookie)
        }
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        jar.removeAll { it.expiresAt <= now }
        return jar.filter { it.matches(url) }
    }

    // 预热和实际请求共用同一模式的 Cookie。失败后允许下次重试。
    private val warmUpLock = Any()
    private var warmed = false

    fun warmUp() = synchronized(warmUpLock) {
        if (warmed) return@synchronized
        try {
            webClient.newCall(
                Request.Builder().url("https://www.pixiv.net/").header("User-Agent", PixivRepository.WEB_UA).build(),
            ).execute().use { warmed = it.isSuccessful }
        } catch (_: java.io.IOException) {
            // 正式请求仍会尝试连接。
        }
    }
}
