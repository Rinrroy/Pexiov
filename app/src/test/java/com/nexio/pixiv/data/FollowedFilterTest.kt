package com.nexio.pixiv.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FollowedFilterTest {
    @Test
    fun onlyFiltersWhenEnabledLoggedInAndCacheBelongsToAccount() {
        val cached = setOf(7L, 42L)
        assertNull(followedIdsFor(false, true, 99L, 99L, cached))
        assertNull(followedIdsFor(true, false, 99L, 99L, cached))
        assertNull(followedIdsFor(true, true, 0L, 0L, cached))
        assertNull(followedIdsFor(true, true, 99L, 42L, cached))
        assertNull(followedIdsFor(true, true, 99L, 0L, cached))
        assertEquals(cached, followedIdsFor(true, true, 99L, 99L, cached))
        assertEquals(emptySet<Long>(), followedIdsFor(true, true, 99L, 99L, emptySet()))
    }

    @Test
    fun idCacheRoundTripsSortedPositiveIdsAndDropsJunk() {
        val encoded = encodeFollowedIds(setOf(42L, 7L, 7L, 0L, -3L))
        assertEquals("7,42", encoded)
        assertEquals(setOf(7L, 42L), decodeFollowedIds(encoded))
        assertEquals(setOf(7L, 42L), decodeFollowedIds(" 42, junk,7,, -1,0,42 "))
        assertEquals(emptySet<Long>(), decodeFollowedIds(null))
        assertEquals(emptySet<Long>(), decodeFollowedIds(""))
        assertEquals(emptySet<Long>(), decodeFollowedIds("not-an-id, 0, -9"))
        assertEquals(emptySet<Long>(), decodeFollowedIds(encodeFollowedIds(emptySet())))
    }

    @Test
    fun collectsPublicThenPrivatePagesAndDeduplicates() = runBlocking {
        val calls = mutableListOf<Pair<FollowVisibility, Int>>()
        val pages = mapOf(
            (FollowVisibility.PUBLIC to 0) to FollowedIdPage(listOf(1L, 2L, 0L, -5L), 30),
            (FollowVisibility.PUBLIC to 30) to FollowedIdPage(listOf(2L, 3L), null),
            (FollowVisibility.PRIVATE to 0) to FollowedIdPage(listOf(4L), 20),
            (FollowVisibility.PRIVATE to 20) to FollowedIdPage(listOf(1L, 5L), null),
        )
        val result = collectFollowedIds { visibility, offset ->
            calls += visibility to offset
            pages.getValue(visibility to offset)
        }
        assertTrue(result.complete)
        assertEquals(setOf(1L, 2L, 3L, 4L, 5L), result.ids)
        assertEquals(
            listOf(
                FollowVisibility.PUBLIC to 0,
                FollowVisibility.PUBLIC to 30,
                FollowVisibility.PRIVATE to 0,
                FollowVisibility.PRIVATE to 20,
            ),
            calls,
        )
    }

    @Test
    fun emptyFirstPagesStillVisitBothVisibilities() = runBlocking {
        val calls = mutableListOf<Pair<FollowVisibility, Int>>()
        val result = collectFollowedIds { visibility, offset ->
            calls += visibility to offset
            FollowedIdPage(emptyList(), null)
        }
        assertTrue(result.complete)
        assertTrue(result.ids.isEmpty())
        assertEquals(FollowVisibility.entries.map { it to 0 }, calls)
    }

    @Test
    fun pageCapMarksSnapshotIncompleteWithoutOverwriting() = runBlocking {
        var calls = 0
        val result = collectFollowedIds(maxPages = 2) { _, offset ->
            calls++
            FollowedIdPage(listOf(calls.toLong()), offset + 30)
        }
        assertFalse(result.complete)
        assertEquals(2, calls)
        assertEquals(setOf(1L, 2L), result.ids)
    }

    @Test
    fun nonAdvancingCursorStopsAsIncompleteAndKeepsFetchedIds() = runBlocking {
        for (badNext in listOf(0, -10, 30)) {
            var calls = 0
            val result = collectFollowedIds { _, offset ->
                calls++
                if (offset == 0) FollowedIdPage(listOf(8L), 30) else FollowedIdPage(listOf(9L), badNext)
            }
            assertFalse(result.complete)
            assertEquals(2, calls)
            assertEquals(setOf(8L, 9L), result.ids)
        }
    }

    @Test
    fun firstPageCursorZeroIsRejected() = runBlocking {
        var calls = 0
        val result = collectFollowedIds { _, _ ->
            calls++
            FollowedIdPage(listOf(11L), 0)
        }
        assertFalse(result.complete)
        assertEquals(1, calls)
        assertEquals(setOf(11L), result.ids)
    }

    @Test
    fun rawRepeatedCursorPageIsNotAcceptedAsComplete() = runBlocking {
        val body = """
            {"user_previews":[{"user":{"id":"7","name":"User 7","profile_image_urls":{"medium":"https://i.pximg.net/a.jpg"}},"illusts":[]}],"next_url":"https://app-api.pixiv.net/v1/user/following?user_id=99&restrict=public&offset=0"}
        """.trimIndent()
        val page = FollowingPage.parse(body, 99L, FollowVisibility.PUBLIC, 0)
        assertTrue(page.invalidNextCursor)
        val result = collectFollowedIds { _, _ ->
            FollowedIdPage(page.authors.map { it.user.userId }, page.nextOffset, page.invalidNextCursor)
        }
        assertFalse(result.complete)
        assertEquals(setOf(7L), result.ids)
    }

    @Test
    fun rawEmptyPageWithNextUrlIsNotAcceptedAsComplete() = runBlocking {
        val body = """
            {"user_previews":[],"next_url":"https://app-api.pixiv.net/v1/user/following?user_id=99&restrict=public&offset=0"}
        """.trimIndent()
        val page = FollowingPage.parse(body, 99L, FollowVisibility.PUBLIC, 0)
        assertTrue(page.invalidNextCursor)
        val result = collectFollowedIds { _, _ ->
            FollowedIdPage(page.authors.map { it.user.userId }, page.nextOffset, page.invalidNextCursor)
        }
        assertFalse(result.complete)
        assertTrue(result.ids.isEmpty())
    }

    @Test
    fun malformedOrMismatchedNextUrlDoesNotCompleteSync() = runBlocking {
        val base = "https://app-api.pixiv.net/v1/user/following?offset=30"
        for (url in listOf("invalid", "$base&user_id=100", "$base&restrict=private")) {
            val body = """{"user_previews":[{"user":{"id":"7"}}],"next_url":"$url"}"""
            val page = FollowingPage.parse(body, 99L, FollowVisibility.PUBLIC, 0)
            assertTrue(url, page.invalidNextCursor)
            val result = collectFollowedIds { _, _ ->
                FollowedIdPage(page.authors.map { it.user.userId }, page.nextOffset, page.invalidNextCursor)
            }
            assertFalse(url, result.complete)
        }
    }

    @Test
    fun rawLastPageWithoutNextUrlCompletes() = runBlocking {
        val body = """
            {"user_previews":[{"user":{"id":"7","name":"User 7","profile_image_urls":{"medium":"https://i.pximg.net/a.jpg"}},"illusts":[]}],"next_url":null}
        """.trimIndent()
        val page = FollowingPage.parse(body, 99L, FollowVisibility.PUBLIC, 0)
        assertFalse(page.invalidNextCursor)
        val result = collectFollowedIds { _, _ ->
            FollowedIdPage(page.authors.map { it.user.userId }, page.nextOffset, page.invalidNextCursor)
        }
        assertTrue(result.complete)
        assertEquals(setOf(7L), result.ids)
    }
}
