package com.nexio.pixiv.data

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 网页接口的 Cookie 会话：先预热首页拿 Cookie，搜索等接口才返回完整结果。
 *
 * 应用内网页登录后 [loginCookie] 会带上 CookieManager 里的登录 Cookie（撤销、留言等写操作
 * 之外的公开网页接口也能用登录态，排行 \/ 作品详情里对未登录不可见的作品才拿得到真实数据）。
 */
internal class PixivWebSession(
    base: OkHttpClient,
    private val loginCookie: () -> String? = { null },
) : CookieJar {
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
        val stored = jar.filter { it.matches(url) }
        val login = loginCookies(url, loginCookie())
        if (login.isEmpty()) return stored
        val names = login.mapTo(HashSet()) { it.name }
        return stored.filter { it.name !in names } + login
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

/** 把 CookieManager 返回的整串 Cookie 头拆成绑定到 www.pixiv.net 的 [Cookie]；其他域名不发送。 */
internal fun loginCookies(url: HttpUrl, header: String?): List<Cookie> {
    if (header.isNullOrBlank()) return emptyList()
    if (url.host != "www.pixiv.net") return emptyList()
    return header.split(';').mapNotNull { part ->
        val item = part.trim()
        val eq = item.indexOf('=')
        if (eq <= 0) return@mapNotNull null
        val name = item.substring(0, eq).trim()
        val value = item.substring(eq + 1).trim()
        if (name.isEmpty()) return@mapNotNull null
        runCatching {
            Cookie.Builder().name(name).value(value).domain(url.host).path("/").build()
        }.getOrNull()
    }
}
