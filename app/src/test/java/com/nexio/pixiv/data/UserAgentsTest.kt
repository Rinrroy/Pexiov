package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** [UserAgents] 登录 WebView 移动 UA 的纯 JVM 单测：型号 / 系统版本用传入的本机值。 */
class UserAgentsTest {

    @Test
    fun mobile_uses_device_model_and_android_version() {
        val ua = UserAgents.mobile(
            model = "2410DPN6CC",
            androidVersion = "17",
            chromeVersion = "132.0.6834.163",
        )
        assertEquals(
            "Mozilla/5.0 (Linux; Android 17; 2410DPN6CC) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/132.0.6834.163 Mobile Safari/537.36",
            ua,
        )
    }

    @Test
    fun mobile_falls_back_when_fields_blank_and_sanitizes_parentheses() {
        val ua = UserAgents.mobile(model = "", androidVersion = "", chromeVersion = "")
        assertEquals(
            "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36",
            ua,
        )
        val clean = UserAgents.mobile(model = "X(1)", androidVersion = "17")
        assertEquals(true, clean.contains("(Linux; Android 17; X1)"))
    }

    @Test
    fun chromeVersionFrom_reads_system_webview_ua() {
        val ua = "Mozilla/5.0 (Linux; Android 17; 2410DPN6CC; wv) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Version/4.0 Chrome/132.0.6834.163 Mobile Safari/537.36"
        assertEquals("132.0.6834.163", UserAgents.chromeVersionFrom(ua))
        assertNull(UserAgents.chromeVersionFrom(null))
        assertNull(UserAgents.chromeVersionFrom("Java/1.8"))
    }
}
