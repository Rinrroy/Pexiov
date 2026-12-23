package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** PixShaft 地址的纯规则单测：数据走中转、借号有凭据就直连 pixshaft.com。 */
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

    @Test
    fun borrowGoesDirectOnlyWhenCredentialIsBundled() {
        if (PixShaftRelay.hasBundledCredential) {
            assertEquals("https://pixshaft.com/", PixShaftRelay.borrowBaseUrl)
            assertTrue(PixShaftRelay.borrowClientId.isNotBlank())
            assertTrue(PixShaftRelay.borrowClientSecret.isNotBlank())
        } else {
            assertEquals(PixShaftRelay.BASE_URL, PixShaftRelay.borrowBaseUrl)
            assertEquals(PixShaftRelay.PLACEHOLDER_CLIENT_ID, PixShaftRelay.borrowClientId)
            assertEquals(PixShaftRelay.PLACEHOLDER_CLIENT_SECRET, PixShaftRelay.borrowClientSecret)
        }
    }
}
