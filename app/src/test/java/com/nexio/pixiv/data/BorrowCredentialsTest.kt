package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 服务端下发借号凭据的纯规则单测：优先级、可用性与缓存新鲜度。 */
class BorrowCredentialsTest {

    private val remote = BorrowCredential("remote-id", "remote-secret")
    private val cached = BorrowCredential("cached-id", "cached-secret")
    private val local = BorrowCredential("local-id", "local-secret")

    @Test
    fun remoteWinsOverCacheAndLocal() {
        assertEquals(remote, BorrowCredentialRules.pick(remote, cached, local))
        assertEquals(cached, BorrowCredentialRules.pick(null, cached, local))
        assertEquals(local, BorrowCredentialRules.pick(null, null, local))
        assertNull(BorrowCredentialRules.pick(null, null, null))
    }

    @Test
    fun blankOrPartialCredentialsAreSkipped() {
        val blank = BorrowCredential("", "")
        val half = BorrowCredential("only-id", " ")
        assertFalse(blank.isUsable)
        assertFalse(half.isUsable)
        assertTrue(remote.isUsable)
        assertEquals(cached, BorrowCredentialRules.pick(blank, half, cached))
        assertNull(BorrowCredentialRules.pick(blank, half, null))
    }

    @Test
    fun cacheIsFreshOnlyWithinWindow() {
        val now = 1_000_000_000_000L
        assertFalse(BorrowCredentialRules.isFresh(now, 0L))
        assertTrue(BorrowCredentialRules.isFresh(now, now))
        assertTrue(BorrowCredentialRules.isFresh(now, now - BorrowCredentialRules.FRESH_MS + 1))
        assertFalse(BorrowCredentialRules.isFresh(now, now - BorrowCredentialRules.FRESH_MS))
        // 系统时间被往回拨：当作不新鲜，重新向服务端要一次
        assertFalse(BorrowCredentialRules.isFresh(now, now + 1000L))
    }
}
