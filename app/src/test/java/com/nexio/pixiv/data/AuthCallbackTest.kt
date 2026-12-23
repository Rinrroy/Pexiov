package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 浏览器登录回调（pixiv://account/login?code=…）解析单测。 */
class AuthCallbackTest {

    @Test
    fun parsesCodeFromPixivAccountCallback() {
        assertEquals("abc123", AuthManager.loginCodeFromCallback("pixiv://account/login?code=abc123&via=web"))
        assertEquals("abc123", AuthManager.loginCodeFromCallback("pixiv://account/login?via=web&code=abc123"))
        assertEquals("abc 123", AuthManager.loginCodeFromCallback("pixiv://account/login?code=abc%20123"))
    }

    @Test
    fun ignoresOtherLinks() {
        assertNull(AuthManager.loginCodeFromCallback("https://www.pixiv.net/artworks/1"))
        assertNull(AuthManager.loginCodeFromCallback("pixiv://account/login"))
        assertNull(AuthManager.loginCodeFromCallback("pixiv://account/login?code="))
        assertNull(AuthManager.loginCodeFromCallback("pixiv://illusts/123?code=abc"))
        assertNull(AuthManager.loginCodeFromCallback("pexiov://downloads"))
    }
}
