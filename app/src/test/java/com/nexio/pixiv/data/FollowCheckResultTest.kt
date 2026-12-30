package com.nexio.pixiv.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FollowCheckResultTest {
    @Test
    fun successCoolsFromCompletionAndRetriesOnlyFailedTasks() = runBlocking {
        var time = 100L
        var last = 0L
        var calls = 0
        suspend fun attempt(fail: Boolean) = runFollowCheck(last, 60L, { time }, { last = it }) {
            calls++
            if (fail) error("offline")
            time += 10
            FollowCheckResult.Completed
        }
        val failed = attempt(true)
        assertEquals(FollowCheckResult.Failed, failed)
        assertEquals(0L, last)
        val completed = attempt(false)
        assertEquals(FollowCheckResult.Completed, completed)
        assertEquals(110L, last)
        assertEquals(FollowCheckResult.Failed, failed.merge(completed))
        time = 169L
        assertEquals(FollowCheckResult.Skipped, attempt(false))
        assertEquals(2, calls)
        time = 170L
        assertEquals(FollowCheckResult.Completed, attempt(false))
        assertEquals(180L, last)
    }

    @Test
    fun skippedAndPartialFailuresDoNotAdvanceCooldown() = runBlocking {
        var writes = 0
        for (outcome in listOf(FollowCheckResult.Skipped, FollowCheckResult.Failed)) {
            val actual = runFollowCheck(0L, 60L, recordSuccess = { writes++ }) { outcome }
            assertEquals(outcome, actual)
        }
        assertEquals(0, writes)
    }

    @Test
    fun cancellationPropagatesEvenWhenRequestReturnsNormally() = runBlocking {
        var writes = 0
        for (explicit in listOf(true, false)) {
            val result = runCatching {
                coroutineScope {
                    runFollowCheck(0L, 60L, recordSuccess = { writes++ }) {
                        if (explicit) throw CancellationException()
                        cancel()
                        FollowCheckResult.Completed
                    }
                }
            }
            assertTrue(result.exceptionOrNull() is CancellationException)
        }
        assertEquals(0, writes)
    }
}
