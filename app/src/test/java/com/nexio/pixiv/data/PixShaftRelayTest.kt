package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** PixShaft 中转地址的纯规则单测：地址与反馈接口同源、占位凭据非空。 */
class PixShaftRelayTest {

    @Test
    fun baseUrlUsesHttpsAndSameHostAsFeedback() {
        assertTrue(PixShaftRelay.BASE_URL.startsWith("https://"))
        assertTrue(PixShaftRelay.BASE_URL.endsWith("/"))
        assertTrue(PixShaftRelay.BASE_URL.startsWith(FeedbackClient.BASE_URL.substringBefore("/api/")))
        assertTrue(PixShaftRelay.BASE_URL.endsWith("/api/pixshaft/"))
    }

    @Test
    fun dataUrlJoinsPathOnce() {
        assertEquals(
            "${PixShaftRelay.BASE_URL}v1/rankings/bookmarks",
            PixShaftRelay.dataUrl("/v1/rankings/bookmarks"),
        )
        assertEquals(
            "${PixShaftRelay.BASE_URL}v1/rankings/bookmarks",
            PixShaftRelay.dataUrl("v1/rankings/bookmarks"),
        )
    }

    @Test
    fun placeholderCredentialIsNonBlank() {
        assertTrue(PixShaftRelay.PLACEHOLDER_CLIENT_ID.isNotBlank())
        assertTrue(PixShaftRelay.PLACEHOLDER_CLIENT_SECRET.isNotBlank())
    }
}
