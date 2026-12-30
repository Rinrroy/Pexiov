package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 网页登录态工具与账号浏览设置（user_x_restrict）解析的纯 JVM 单测。 */
class PixivWebTest : LocalizedTest() {

    @Test
    fun parseViewingRestrict_reads_self_settings() {
        val body = """{"error":false,"message":"","body":{"user_status":{"user_id":"74558551","user_x_restrict":"2"}}}"""
        assertEquals(2, AccountSettings.parseViewingRestrict(body))
        assertEquals(0, AccountSettings.parseViewingRestrict(body.replace("\"2\"", "\"0\"")))
        assertEquals(1, AccountSettings.parseViewingRestrict(body.replace("\"2\"", "\"1\"")))
    }

    @Test
    fun parseViewingRestrict_rejects_missing_or_bad_value() {
        assertTrue(runCatching { AccountSettings.parseViewingRestrict("""{"error":true,"body":[]}""") }.isFailure)
        assertTrue(
            runCatching {
                AccountSettings.parseViewingRestrict(
                    """{"error":false,"body":{"user_status":{"user_x_restrict":"oops"}}}""",
                )
            }.isFailure,
        )
    }

    @Test
    fun onlyExplicitSignOutRequiresLogin() {
        val guest = """{"error":false,"body":{"user_status":{"is_logged_in":false}}}"""
        assertEquals(PixivWeb.WebLoginState.Expired, PixivWeb.parseLoginState(guest, 42L))
        assertTrue(PixivWeb.webFailureMessage(401, "").second)
        val unavailable = listOf(
            "",
            "<html>busy</html>",
            """{"error":true,"body":[]}""",
            """{"error":false,"body":{"user_status":{"is_logged_in":true}}}""",
            """{"error":false,"body":{"user_status":{"user_id":"bad"}}}""",
        )
        unavailable.forEach { assertEquals(PixivWeb.WebLoginState.Unavailable, PixivWeb.parseLoginState(it, 42L)) }
    }

    @Test
    fun webFailureMessage_maps_common_errors() {
        val login = PixivWeb.webFailureMessage(400, "请重新登录。如果出现的问题仍未解决，请重新启动浏览器。")
        assertTrue(login.second)
        assertTrue(login.first.contains("网页登录"))
        val rejected = PixivWeb.webFailureMessage(422, "不正确的请求。")
        assertFalse(rejected.second)
        assertTrue(rejected.first.contains("没同步"))
        assertTrue(PixivWeb.webFailureMessage(429, "").first.contains("频繁"))
        val other = PixivWeb.webFailureMessage(200, "保存失败了")
        assertFalse(other.second)
        assertEquals("保存失败了", other.first)
    }
}
