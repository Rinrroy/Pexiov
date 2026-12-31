package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FollowedRaceTest {
    @Test
    fun delayedFollowCallbackFromPreviousAccountDoesNotPassSessionGuard() {
        val requestFromA = AuthSessionSnapshot(accountId = 101L, generation = 7L)
        val callbackWhileUsingB = AuthSessionSnapshot(accountId = 202L, generation = 8L)

        assertTrue(requestFromA.isStillCurrent(requestFromA))
        assertFalse(requestFromA.isStillCurrent(callbackWhileUsingB))
        assertFalse(callbackWhileUsingB.isStillCurrent(requestFromA))
    }

    @Test
    fun reloginToSameAccountInvalidatesEarlierRequestAndLoggedOutSnapshotNeverMatches() {
        val request = AuthSessionSnapshot(accountId = 101L, generation = 7L)
        val relogged = request.copy(generation = 9L)
        val loggedOut = AuthSessionSnapshot(accountId = 0L, generation = 8L)

        assertFalse(request.isStillCurrent(relogged))
        assertFalse(request.isStillCurrent(loggedOut))
        assertFalse(loggedOut.isStillCurrent(loggedOut))
    }

    @Test
    fun unfollowDuringPaginationIsNotRestoredByStaleLaterPage() {
        val fetchedPages = setOf(1L, 2L, 3L)
        val successfulLocalChanges = linkedMapOf(2L to false)

        assertEquals(setOf(1L, 3L), overlayFollowedChanges(fetchedPages, successfulLocalChanges))
    }

    @Test
    fun followDuringPaginationSurvivesAndLatestLocalActionWins() {
        val successfulLocalChanges = linkedMapOf(9L to true, 2L to false)
        // 同一画师期间先取关后重新关注，提交快照时以最后一次成功操作为准。
        successfulLocalChanges[2L] = true

        assertEquals(setOf(1L, 2L, 3L, 9L), overlayFollowedChanges(setOf(1L, 2L, 3L), successfulLocalChanges))
        assertEquals(setOf(1L, 2L, 3L), overlayFollowedChanges(setOf(1L, 2L, 3L), emptyMap()))
    }
}
