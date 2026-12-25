package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 应用内网页容器路由规则（FANBOX 等留应用内，登录 / 支付交回浏览器）的纯 JVM 单测。 */
class WebBrowserPolicyTest {

    @Test
    fun affiliated_hosts_stay_in_app() {
        assertEquals(WebBrowserPolicy.Decision.IN_APP, WebBrowserPolicy.decide("https://www.fanbox.cc/@artist/posts"))
        assertEquals(WebBrowserPolicy.Decision.IN_APP, WebBrowserPolicy.decide("https://fanbox.cc/"))
        assertEquals(WebBrowserPolicy.Decision.IN_APP, WebBrowserPolicy.decide("https://artist.booth.pm/items/123"))
        assertEquals(WebBrowserPolicy.Decision.IN_APP, WebBrowserPolicy.decide("https://www.pixiv.net/artworks/123"))
        assertEquals(WebBrowserPolicy.Decision.IN_APP, WebBrowserPolicy.decide("https://www.pixivision.net/zh/a/123"))
        assertEquals(WebBrowserPolicy.Decision.IN_APP, WebBrowserPolicy.decide("https://pixiv.me/someone"))
        assertTrue(WebBrowserPolicy.isAffiliated("https://www.fanbox.cc/@a"))
        assertFalse(WebBrowserPolicy.isAffiliated("https://evil.com/pixiv.net"))
        assertFalse(WebBrowserPolicy.isAffiliated("https://notpixiv.net/"))
    }

    @Test
    fun sensitive_pages_go_external() {
        assertEquals(WebBrowserPolicy.Decision.EXTERNAL, WebBrowserPolicy.decide("https://accounts.pixiv.net/login"))
        assertEquals(WebBrowserPolicy.Decision.EXTERNAL, WebBrowserPolicy.decide("https://www.pixiv.net/login.php"))
        assertEquals(WebBrowserPolicy.Decision.EXTERNAL, WebBrowserPolicy.decide("https://www.fanbox.cc/@a/payment"))
        assertEquals(WebBrowserPolicy.Decision.EXTERNAL, WebBrowserPolicy.decide("https://www.pixiv.net/checkout/step1"))
        assertEquals(WebBrowserPolicy.Decision.EXTERNAL, WebBrowserPolicy.decide("https://accounts.pixiv.net/signup"))
        assertTrue(WebBrowserPolicy.isSensitive("https://www.pixiv.net/oauth/authorize"))
        assertTrue(WebBrowserPolicy.isSensitive("https://www.fanbox.cc/subscription/plan"))
        assertFalse(WebBrowserPolicy.isSensitive("https://www.pixiv.net/artworks/123"))
        assertFalse(WebBrowserPolicy.isSensitive("https://www.fanbox.cc/@artist/posts"))
    }

    @Test
    fun other_sites_and_bad_schemes() {
        assertEquals(WebBrowserPolicy.Decision.EXTERNAL, WebBrowserPolicy.decide("https://example.com/page"))
        assertEquals(WebBrowserPolicy.Decision.BLOCKED, WebBrowserPolicy.decide("javascript:alert(1)"))
        assertEquals(WebBrowserPolicy.Decision.BLOCKED, WebBrowserPolicy.decide("file:///etc/hosts"))
        assertEquals(WebBrowserPolicy.Decision.BLOCKED, WebBrowserPolicy.decide(""))
        assertEquals(WebBrowserPolicy.Decision.BLOCKED, WebBrowserPolicy.decide(null))
    }
}
