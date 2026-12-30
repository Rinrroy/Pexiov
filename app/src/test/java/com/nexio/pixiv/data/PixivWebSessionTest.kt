package com.nexio.pixiv.data

import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PixivWebSessionTest {
    private val pixiv = "https://www.pixiv.net/ajax/illust/153832954".toHttpUrl()

    @Test
    fun loginCookieHeaderSplitsIntoCookiesForPixivHost() {
        val cookies = loginCookies(pixiv, "PHPSESSID=abc123; device_token=xyz; ; broken")
        assertEquals(listOf("PHPSESSID", "device_token"), cookies.map { it.name })
        assertEquals("abc123", cookies.first().value)
        assertTrue(cookies.all { it.matches(pixiv) })
    }

    @Test
    fun loginCookiesAreNotSentToOtherHosts() {
        assertEquals(emptyList<Cookie>(), loginCookies("https://i.pximg.net/a.jpg".toHttpUrl(), "PHPSESSID=abc"))
        assertEquals(emptyList<Cookie>(), loginCookies("https://app-api.pixiv.net/v1/illust/detail".toHttpUrl(), "PHPSESSID=abc"))
        assertEquals(emptyList<Cookie>(), loginCookies(pixiv, null))
        assertEquals(emptyList<Cookie>(), loginCookies(pixiv, "   "))
    }

    @Test
    fun sessionMergesLoginCookiesAndReplacesSameNameFromJar() {
        val session = PixivWebSession(okhttp3.OkHttpClient.Builder().build()) { "PHPSESSID=fresh; extra=1" }
        session.saveFromResponse(pixiv, listOf(Cookie.parse(pixiv, "PHPSESSID=stale; Path=/")!!, Cookie.parse(pixiv, "keep=2; Path=/")!!))
        val sent = session.loadForRequest(pixiv).associate { it.name to it.value }
        assertEquals("fresh", sent["PHPSESSID"])
        assertEquals("1", sent["extra"])
        assertEquals("2", sent["keep"])
    }
}
