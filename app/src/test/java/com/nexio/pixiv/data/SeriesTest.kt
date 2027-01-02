package com.nexio.pixiv.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SeriesTest {
    private val manga = SeriesRef(42, "漫画", false)
    private val novel = SeriesRef(42, "小说", true)
    private val filter = SeriesFilter(mature = false, explicit = false, ai = false, rules = MuteRules())
    private val base = "https://app-api.pixiv.net/v2/novel/series"
    private val next = "$base?series_id=42&offset=30"
    private val first = """{"novels":[{"id":1},{"id":2}],"next_url":"$next","novel_series_latest_novel":null}"""
    private val last = """{"novels":[{"id":2},{"id":3,"content_order":3,"text_length":100}],"next_url":null}"""
    private val summary = SeriesLatest(3, "第三话", "2026-03-03T08:30:00+09:00", 0, false, 78, listOf("猫", "云"))
    private val entry = SeriesEntry(11, manga, 123, setOf(1), summary, 78)

    @Test
    fun mangaUsesNewestFirstAndKeepsItsPreview() {
        val json = """{
            "illust_series_detail":{"id":42,"title":"连载","series_work_count":3,"user":{"id":78,"name":"作者"}},
            "illust_series_first_illust":{"id":1},
            "illusts":[{"id":3,"page_count":6,"series":{"id":42,"order":3},"tags":[{"name":"猫"},"云"]},{"id":2}],
            "next_url":"https://app-api.pixiv.net/v1/illust/series?illust_series_id=42&offset=2"
        }"""
        val page = SeriesApi.parse(manga, json, filter)
        val work = requireNotNull(page.latest?.illust)
        assertEquals(3L, work.id)
        assertEquals(78L, work.userId)
        assertEquals(3, page.total)
        assertTrue(work.isManga)
        assertEquals(6, work.pageCount)
        assertEquals(3, work.seriesOrder)
        assertEquals("连载", work.seriesTitle)
        assertEquals(listOf("猫", "云"), work.tags)
        val tail = SeriesApi.parse(manga, """{"illusts":[{"id":2},{"id":1}]}""", filter)
        val merged = page.append(tail)
        assertEquals(listOf(3L, 2L, 1L), merged.chapters.map { it.summary.id })
        assertEquals(page.latest, merged.latest)
    }

    @Test
    fun mangaKeepsPagingWhenLatestIsFilteredAndNoExplicitLatestWasGiven() = runBlocking {
        val head = SeriesApi.parse(
            manga,
            """{"illusts":[{"id":3,"x_restrict":1},{"id":2}],"next_url":"https://app-api.pixiv.net/v1/illust/series?illust_series_id=42&offset=2"}""",
            filter,
        )
        assertNull(head.latest)
        assertFalse(head.latestResolved)
        val tail = SeriesApi.parse(manga, """{"illusts":[{"id":1}],"next_url":null}""", filter)
        val resolved = head.resolveLatest { cursor ->
            assertEquals(head.next, cursor)
            tail
        }
        assertEquals(1L, resolved.latest?.summary?.id)
        assertTrue(resolved.latestResolved)
    }

    @Test
    fun novelTailUpdatesLatestWithoutDuplicatingChapters() = runBlocking {
        val head = SeriesApi.parse(novel, first, filter)
        val tail = SeriesApi.parse(novel, last, filter)
        assertFalse(head.latestResolved)
        assertNull(head.latest)
        val prior = entry.copy(ref = novel)
        assertEquals(prior.latest, prior.refresh(head).latest)
        val full = head.append(tail)
        assertEquals(listOf(1L, 2L, 3L), full.chapters.map { it.summary.id })
        assertTrue(full.latestResolved)
        assertNull(full.next)
        val work = requireNotNull(full.latest?.novel)
        assertEquals(3L, work.id)
        assertEquals(3, work.seriesOrder)
        assertEquals(100, work.textCount)
        assertEquals(novel, work.seriesRef)
        val checked = head.resolveLatest { cursor ->
            assertEquals(head.next, cursor)
            tail
        }
        assertEquals(full.latest, checked.latest)
        assertEquals(head.chapters, checked.chapters)
    }

    @Test
    fun explicitNovelLatestSkipsExtraRequests() = runBlocking {
        val json = first.replace("null", """{"id":9,"title":"最新篇"}""")
        val page = SeriesApi.parse(novel, json, filter).resolveLatest { error("Unexpected request") }
        assertEquals(9L, page.latest?.novel?.id)
        assertEquals(9L, page.append(SeriesApi.parse(novel, last, filter)).latest?.novel?.id)
    }

    @Test
    fun hiddenLatestNeverPromotesAnOlderChapter() {
        listOf(
            """"x_restrict":1""",
            """"tags":["R-18G"]""",
            """"is_muted":true""",
            """"visible":false""",
            """"illust_ai_type":2""",
            """"user":{"is_access_blocking_user":true}""",
        ).forEach { flag ->
            val page = SeriesApi.parse(manga, """{"illusts":[{"id":3,$flag},{"id":2}]}""", filter)
            assertEquals(listOf(2L), page.chapters.map { it.summary.id })
            assertNull(page.latest)
            assertNull(entry.refresh(page).latest)
        }
        val json = first.replace("null", """{"id":2,"is_muted":true}""")
        val head = SeriesApi.parse(novel, json, filter)
        assertTrue(head.latestResolved)
        assertNull(head.latest)
        assertEquals(listOf(1L), head.chapters.map { it.summary.id })
        val merged = head.append(SeriesApi.parse(novel, last, filter))
        assertNull(merged.latest)
        assertEquals(listOf(1L, 3L), merged.chapters.map { it.summary.id })
    }

    @Test
    fun invalidCursorsAndWrongSeriesAreRejected() {
        assertEquals("/v1/illust/series", SeriesApi.url(manga).encodedPath)
        assertEquals("42", SeriesApi.url(manga).queryParameter("illust_series_id"))
        assertEquals(SeriesApi.url(novel, next.toHttpUrl()), SeriesApi.url(novel, "$base?offset=30&series_id=42".toHttpUrl()))
        listOf(
            next.replace("https://", "http://"),
            next.replace("pixiv.net", "example.net"),
            next.replace("/novel/", "/illust/"),
            next.replace("=42", "=43"),
            next.replace("=30", "=0"),
            "$next&offset=60",
            "$next#x",
            "$base?series_id=42",
        ).forEach { bad ->
            assertTrue(bad, runCatching { SeriesApi.url(novel, bad.toHttpUrl()) }.isFailure)
        }
        val mismatch = """{"novel_series_detail":{"id":8},"novels":[]}"""
        assertTrue(runCatching { SeriesApi.parse(novel, mismatch, filter) }.isFailure)
        assertTrue(runCatching { SeriesApi.parse(novel, "{}", filter) }.isFailure)
    }

    @Test
    fun unresolvedTailRejectsLoopsAndCrossSeriesResults() = runBlocking {
        val head = SeriesApi.parse(novel, first, filter)
        val wrong = SeriesApi.parse(manga, """{"illusts":[]}""", filter)
        var calls = 0
        assertTrue(runCatching { head.append(head) }.isFailure)
        assertTrue(runCatching { head.append(wrong) }.isFailure)
        assertTrue(runCatching { head.resolveLatest { wrong } }.isFailure)
        val loop = runCatching {
            head.resolveLatest {
                calls++
                head
            }
        }
        assertTrue(loop.isFailure)
        assertEquals(1, calls)
    }

    @Test
    fun mangaContinuesToNextPageWhenFirstScreenIsFullyFiltered() = runBlocking {
        val headJson = """
            {"illust_series_detail":{"id":42,"title":"连载","series_work_count":3,"user":{"id":78,"name":"作者"}},
             "illusts":[{"id":3,"is_muted":true}],
             "next_url":"https://app-api.pixiv.net/v1/illust/series?illust_series_id=42&offset=1"}
        """.trimIndent()
        val head = SeriesApi.parse(manga, headJson, filter)
        assertFalse(head.latestResolved)
        assertNull(head.latest)
        val tail = SeriesApi.parse(
            manga,
            """{"illusts":[{"id":2},{"id":1}],"next_url":null}""",
            filter,
        )
        val resolved = head.resolveLatest { tail }
        assertEquals(2L, resolved.latest?.illust?.id)
        assertTrue(resolved.latestResolved)
    }

    @Test
    fun latestChapterKeepsCoverAndCoverSurvivesStorage() {
        val json = """{
            "illust_series_detail":{"id":42,"title":"连载","series_work_count":2,"user":{"id":78,"name":"作者"}},
            "illusts":[
                {"id":3,"page_count":6,"image_urls":{"medium":"https://i.pximg.net/cover-3.jpg"},"series":{"id":42,"order":2}},
                {"id":2,"image_urls":{"square_medium":"https://i.pximg.net/cover-2.jpg"},"series":{"id":42,"order":1}}
            ],
            "next_url":null
        }"""
        val page = SeriesApi.parse(manga, json, filter)
        assertEquals("https://i.pximg.net/cover-3.jpg", page.latest?.summary?.coverUrl)
        val saved = SeriesEntry(11, manga, 123, emptySet(), page.latest?.summary, 78)
        val restored = SeriesLibrary.decode(SeriesLibrary.encode(listOf(saved))).values.single()
        assertEquals("https://i.pximg.net/cover-3.jpg", restored.latest?.coverUrl)
        // 旧存档没有 cover 字段时按空串处理
        val old = """[{"id":42,"owner":11,"novel":false,"since":123,"read":[],"work":3,"rating":0,"ai":false}]"""
        assertEquals("", SeriesLibrary.decode(old).values.single().latest?.coverUrl)
    }

    @Test
    fun storedRecordsIsolateOwnerAndMediaType() {
        val otherUser = entry.copy(owner = 22)
        val book = entry.copy(ref = novel)
        val items = listOf(entry, otherUser, book)
        val restored = SeriesLibrary.decode(SeriesLibrary.encode(items))
        assertEquals(items.associateBy { it.key }, restored)
        assertEquals(listOf(entry, book), SeriesLibrary.shelf(restored.values, 11, filter))
        assertEquals(listOf(otherUser), SeriesLibrary.shelf(restored.values, 22, filter))
        assertTrue(SeriesLibrary.shelf(restored.values, 0, filter).isEmpty())
    }

    @Test
    fun oldRecordsKeepProgressAndInvalidIdentityCannotBeOverwritten() {
        val old = """[{"id":42,"owner":11,"novel":false,"since":123,"read":[1],"work":3,"rating":0,"ai":false}]"""
        val restored = SeriesLibrary.decode(old).values.single()
        assertEquals(setOf(1L), restored.read)
        assertEquals(3L, restored.latest?.id)
        assertTrue(restored.latest?.tags.orEmpty().isEmpty())
        assertTrue(runCatching { SeriesLibrary.decode(old.replace("[1]", "[-1]")) }.isFailure)
        assertTrue(runCatching { SeriesLibrary.decode(old.replace("11", "0")) }.isFailure)
        assertTrue(runCatching { SeriesLibrary.decode(SeriesLibrary.encode(listOf(entry, entry))) }.isFailure)
        assertNull(SeriesLibrary.decode(old.replace("\"rating\":0", "\"rating\":-1")).values.single().latest)
    }

    @Test
    fun muteRulesAlsoApplyToLocalSnapshots() {
        val book = entry.copy(ref = novel)
        val items = listOf(entry, book)
        fun muted(rule: MuteEntry?) = SeriesLibrary.shelf(items, 11, filter.copy(rules = MuteRules(listOf(requireNotNull(rule)))))
        assertTrue(muted(MuteEntry.user(78, "作者")).isEmpty())
        assertTrue(muted(MuteEntry.tag("云")).all { it.latest == null && !it.unread })
        val hideManga = muted(MuteEntry.work(3, "漫画"))
        assertEquals(book, hideManga.first())
        assertNull(hideManga.last().latest)
        assertTrue(entry.unread)
    }

    @Test
    fun openingNewestDoesNotMarkSkippedChaptersAndUnfollowRetainsProgress() {
        val read = entry.mark(3)
        assertFalse(read.unread)
        assertEquals(setOf(1L, 3L), read.read)
        assertEquals(read, read.mark(3))
        val refreshed = read.refresh(SeriesApi.parse(manga, """{"illusts":[{"id":4}]}""", filter))
        assertTrue(refreshed.unread)
        assertEquals(read.read, refreshed.read)
        val removed = refreshed.unfollow()
        assertFalse(removed.followed)
        assertEquals(read.read, removed.read)
        assertNull(removed.latest)
        assertTrue(SeriesLibrary.shelf(listOf(removed), 11, filter).isEmpty())
    }

    @Test
    fun unreadComesFirstThenNewestInstantAcrossTimeZones() {
        val newer = entry.copy(ref = novel, latest = summary.copy(date = "2026-03-03T00:00:00Z"))
        val read = entry.copy(ref = manga.copy(id = 9), latest = summary.copy(date = "2026-04-03T00:00:00Z")).mark(3)
        assertEquals(listOf(newer, entry, read), SeriesLibrary.shelf(listOf(entry, read, newer), 11, filter))
    }

    @Test
    fun failedCheckPreservesOtherResultsAndStopsOnRateLimitOrLogout() = runBlocking {
        val items = (1L..5L).map { entry.copy(ref = manga.copy(id = it)) }
        listOf(SeriesLoginError(), IllegalStateException("HTTP 429")).forEach { stop ->
            val requests = mutableListOf<Long>()
            val successes = mutableListOf<Long>()
            val failures = mutableMapOf<Long, Exception>()
            val outcome = SeriesLibrary.checkShelf(
                items,
                active = { true },
                load = { item ->
                    requests += item.ref.id
                    when (item.ref.id) {
                        1L -> error("HTTP 503")
                        3L -> throw stop
                        else -> SeriesPage(item.ref, 0, emptyList(), null, null)
                    }
                },
                success = { item, _ -> successes += item.ref.id },
                failure = { item, reason -> failures[item.ref.id] = reason },
            )
            assertEquals(FollowCheckResult.Failed, outcome)
            assertEquals(listOf(1L, 2L, 3L), requests)
            assertEquals(listOf(2L), successes)
            assertEquals(setOf(1L, 3L, 4L, 5L), failures.keys)
            assertEquals(stop, failures[5L])
        }
    }

    @Test
    fun cancellationAndUnfollowDiscardLateResults() = runBlocking {
        var active = true
        val outcome = SeriesLibrary.checkShelf(
            listOf(entry),
            active = { active },
            load = {
                active = false
                SeriesPage(manga, 0, emptyList(), null, null)
            },
            success = { _, _ -> error("Unfollowed") },
            failure = { _, _ -> error("Unfollowed") },
        )
        assertEquals(FollowCheckResult.Skipped, outcome)
        val result = runCatching {
            SeriesLibrary.checkShelf(
                listOf(entry),
                active = { true },
                load = { throw CancellationException() },
                success = { _, _ -> error("Cancelled") },
                failure = { _, _ -> error("Cancelled") },
            )
        }
        assertTrue(result.exceptionOrNull() is CancellationException)
    }
}
