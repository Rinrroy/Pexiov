package com.nexio.pixiv.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoRefillPolicyTest {
    @Test
    fun legacyModeOnlyRefillsWhenEverythingIsHidden() {
        val policy = AutoRefillPolicy()
        assertFalse(policy.shouldLoad(rawCount = 0, shownCount = 0, canLoadMore = true, fillPage = false))
        assertFalse(policy.shouldLoad(30, 1, true, false))
        assertTrue(policy.shouldLoad(30, 0, true, false))
    }

    @Test
    fun followedModeFillsFirstPageAndStopsAtPageSize() {
        val policy = AutoRefillPolicy()
        assertTrue(policy.shouldLoad(30, 5, true, true))
        assertTrue(policy.shouldLoad(60, 12, true, true))
        assertTrue(policy.shouldLoad(90, 21, true, true))
        assertTrue(policy.shouldLoad(120, 29, true, true))
        assertFalse(policy.shouldLoad(150, 30, true, true))
        assertFalse(policy.shouldLoad(180, 30, true, true))
    }

    @Test
    fun sameRawCountNeverTriggersTwiceEvenIfShownStaysShort() {
        val policy = AutoRefillPolicy()
        assertTrue(policy.shouldLoad(30, 4, true, true))
        assertFalse(policy.shouldLoad(30, 4, true, true))
        assertFalse(policy.shouldLoad(30, 4, false, true))
        assertFalse(policy.shouldLoad(30, 0, true, true))
        assertTrue(policy.shouldLoad(60, 4, true, true))
        assertFalse(policy.shouldLoad(60, 4, true, true))
    }

    @Test
    fun consecutiveHopsAreCapped() {
        val policy = AutoRefillPolicy(maxHops = 3)
        assertTrue(policy.shouldLoad(30, 1, true, true))
        assertTrue(policy.shouldLoad(60, 1, true, true))
        assertTrue(policy.shouldLoad(90, 1, true, true))
        assertFalse(policy.shouldLoad(120, 1, true, true))
        assertFalse(policy.shouldLoad(150, 1, true, true))
        assertEqualsMaxHopsDefault()
    }

    private fun assertEqualsMaxHopsDefault() {
        assertTrue(MAX_AUTO_REFILL_HOPS >= 1)
        val policy = AutoRefillPolicy()
        repeat(MAX_AUTO_REFILL_HOPS) { index ->
            assertTrue(policy.shouldLoad(30 * (index + 1), 1, true, true))
        }
        assertFalse(policy.shouldLoad(30 * (MAX_AUTO_REFILL_HOPS + 1), 1, true, true))
    }

    @Test
    fun blockedLoadDoesNotConsumeHop() {
        val policy = AutoRefillPolicy(maxHops = 1)
        assertFalse(policy.shouldLoad(30, 3, false, true))
        assertTrue(policy.shouldLoad(30, 3, true, true))
        assertFalse(policy.shouldLoad(30, 3, true, true))
    }

    @Test
    fun refreshWithFewerRawItemsResetsHopsAndPageSize() {
        val policy = AutoRefillPolicy(maxHops = 2)
        assertTrue(policy.shouldLoad(30, 1, true, true))
        assertTrue(policy.shouldLoad(60, 1, true, true))
        assertFalse(policy.shouldLoad(90, 1, true, true))
        assertTrue(policy.shouldLoad(12, 3, true, true))
        assertFalse(policy.shouldLoad(24, 12, true, true))
        assertTrue(policy.shouldLoad(36, 11, true, true))
    }

    @Test
    fun togglingFillModeResetsHopBudget() {
        val policy = AutoRefillPolicy(maxHops = 1)
        assertFalse(policy.shouldLoad(30, 5, true, false))
        assertTrue(policy.shouldLoad(30, 5, true, true))
        assertFalse(policy.shouldLoad(60, 5, true, true))
        assertFalse(policy.shouldLoad(60, 5, true, false))
        assertFalse(policy.shouldLoad(60, 1, true, false))
        assertTrue(policy.shouldLoad(60, 0, true, false))
        assertFalse(policy.shouldLoad(90, 0, true, false))
    }

    @Test
    fun reachingTargetResetsHopBudgetForNextUnderfill() {
        val policy = AutoRefillPolicy(maxHops = 1)
        assertTrue(policy.shouldLoad(30, 2, true, true))
        assertFalse(policy.shouldLoad(60, 2, true, true))
        assertFalse(policy.shouldLoad(60, 30, true, true))
        assertTrue(policy.shouldLoad(90, 29, true, true))
        assertFalse(policy.shouldLoad(120, 1, true, true))
    }

    @Test
    fun zeroRawCountNeverLoadsAndNegativeCountsAreIgnored() {
        val policy = AutoRefillPolicy()
        assertFalse(policy.shouldLoad(0, 0, true, true))
        assertTrue(policy.shouldLoad(30, -4, true, true))
        assertFalse(policy.shouldLoad(-10, 0, true, true))
        assertFalse(policy.shouldLoad(0, 0, true, true))
    }
}
