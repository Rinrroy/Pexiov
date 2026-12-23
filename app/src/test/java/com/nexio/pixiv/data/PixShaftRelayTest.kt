package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** PixShaft 地址的纯规则单测：有凭据就直连，没凭据退回 VPS 中转。 */
class PixShaftRelayTest {

    @Test
    fun relayBaseUrlUsesHttpsAndSameHostAsFeedback() {
        assertTrue(PixShaftRelay.BASE_URL.startsWith("https://"))
        assertTrue(PixShaftRelay.BASE_URL.endsWith("/"))
        assertTrue(PixShaftRelay.BASE_URL.startsWith(FeedbackClient.BASE_URL.substringBefore("/api/")))
        assertTrue(PixShaftRelay.BASE_URL.endsWith("/api/pixshaft/"))
    }

    @Test
    fun dataUrlJoinsPathOnce() {
        val expected = "${PixShaftRelay.dataBaseUrl}v1/rankings/bookmarks"
        assertEquals(expected, PixShaftRelay.dataUrl("/v1/rankings/bookmarks"))
        assertEquals(expected, PixShaftRelay.dataUrl("v1/rankings/bookmarks"))
    }

    @Test
    fun placeholderCredentialIsNonBlank() {
        assertTrue(PixShaftRelay.PLACEHOLDER_CLIENT_ID.isNotBlank())
        assertTrue(PixShaftRelay.PLACEHOLDER_CLIENT_SECRET.isNotBlank())
    }

    @Test
    fun directUrlsOnlyWhenCredentialIsBundled() {
        if (PixShaftRelay.hasBundledCredential) {
            assertEquals("https://pixshaft.com/", PixShaftRelay.borrowBaseUrl)
            assertEquals("https://open.pixshaft.com/", PixShaftRelay.dataBaseUrl)
            assertTrue(PixShaftRelay.borrowClientId.isNotBlank())
            assertTrue(PixShaftRelay.borrowClientSecret.isNotBlank())
        } else {
            assertEquals(PixShaftRelay.BASE_URL, PixShaftRelay.borrowBaseUrl)
            assertEquals(PixShaftRelay.BASE_URL, PixShaftRelay.dataBaseUrl)
            assertEquals(PixShaftRelay.PLACEHOLDER_CLIENT_ID, PixShaftRelay.borrowClientId)
            assertEquals(PixShaftRelay.PLACEHOLDER_CLIENT_SECRET, PixShaftRelay.borrowClientSecret)
        }
    }
}
