package com.nexio.pixiv.data

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 云端追更（小说 + 漫画）解析、分页与双向同步规划的纯 JVM 单测。 */
class WatchlistSyncTest {
    private val manga100 = SeriesRef(100, "漫画本地", novel = false)
    private val novel100 = SeriesRef(100, "小说本地", novel = true)

    @Test
    fun parseWatchPage_reads_manga_envelope_and_keeps_order() {
        val body = """
            {"error":false,"message":"","body":{"page":{
              "total":123,"maxPage":5,"watchedSeriesIds":["2001",2002,2001]
            }}}
        """.trimIndent()
        val page = WatchlistApi.parseWatchPage(body)
        assertEquals(listOf(2001L, 2002L), page.ids)
        assertEquals(123, page.total)
        assertEquals(5, page.maxPage)
        assertEquals(listOf(2001L, 2002L), WatchlistApi.parseWatchedIds(body))
    }

    @Test
    fun parseWatchPage_accepts_valid_empty_page_and_numeric_strings() {
        val empty = WatchlistApi.parseWatchPage(
            """{"error":false,"body":{"page":{"total":0,"maxPage":1,"watchedSeriesIds":[]}}}""",
        )
        assertEquals(WatchPage(emptyList(), 0, 1), empty)
        val numericStrings = WatchlistApi.parseWatchPage(
            """{"error":false,"body":{"page":{"total":"12","maxPage":"3","watchedSeriesIds":["7",7]}}}""",
        )
        assertEquals(WatchPage(listOf(7L), 12, 3), numericStrings)
    }

    @Test
    fun parseWatchPage_rejects_missing_envelope_and_non_array_ids() {
        val malformed = listOf(
            "[]",
            """{"error":false}""",
            """{"error":false,"body":{}}""",
            """{"error":false,"body":{"page":{}}}""",
            """{"error":false,"body":{"page":{"watchedSeriesIds":null}}}""",
            """{"error":false,"body":{"page":{"watchedSeriesIds":{}}}}""",
            """{"error":false,"body":{"page":{"watchedSeriesIds":"7"}}}""",
        )
        for (body in malformed) {
            assertTrue(body, runCatching { WatchlistApi.parseWatchPage(body) }.isFailure)
        }
    }

    @Test
    fun parseWatchPage_rejects_invalid_ids_instead_of_filtering_them_out() {
        val invalidItems = listOf("\"bad\"", "0", "-3", "true", "1.5", "null", "{}")
        for (item in invalidItems) {
            val body = """{"error":false,"body":{"page":{"total":1,"maxPage":1,"watchedSeriesIds":[$item]}}}"""
            assertTrue(item, runCatching { WatchlistApi.parseWatchPage(body) }.isFailure)
        }
        // 小说解析也拒绝坏页，只有“可省略分页元数据”与漫画不同。
        val badNovel = """{"error":false,"body":{"page":{"watchedSeriesIds":[7,"bad"]}}}"""
        assertTrue(runCatching { WatchlistApi.parseWatchedIds(badNovel) }.isFailure)
    }

    @Test
    fun parseWatchPage_requires_consistent_paging_metadata() {
        val malformed = listOf(
            """{"error":false,"body":{"page":{"maxPage":1,"watchedSeriesIds":[7]}}}""",
            """{"error":false,"body":{"page":{"total":1,"watchedSeriesIds":[7]}}}""",
            """{"error":false,"body":{"page":{"total":true,"maxPage":1,"watchedSeriesIds":[7]}}}""",
            """{"error":false,"body":{"page":{"total":"abc","maxPage":1,"watchedSeriesIds":[7]}}}""",
            """{"error":false,"body":{"page":{"total":-1,"maxPage":1,"watchedSeriesIds":[7]}}}""",
            """{"error":false,"body":{"page":{"total":1,"maxPage":true,"watchedSeriesIds":[7]}}}""",
            """{"error":false,"body":{"page":{"total":1,"maxPage":1.5,"watchedSeriesIds":[7]}}}""",
            """{"error":false,"body":{"page":{"total":1,"maxPage":0,"watchedSeriesIds":[7]}}}""",
        )
        for (body in malformed) {
            assertTrue(body, runCatching { WatchlistApi.parseWatchPage(body) }.isFailure)
        }
        val failed = runCatching { WatchlistApi.parseWatchPage("""{"error":true,"message":"need login"}""") }
        assertTrue(failed.isFailure)
        assertEquals("need login", failed.exceptionOrNull()?.message)
    }

    @Test
    fun completeNovelIds_keeps_visible_ids_and_rejects_truncated_nonempty_page() {
        assertEquals(listOf(7L), WatchlistApi.completeNovelIds(WatchPage(listOf(7L), 1, 1)))
        assertEquals(listOf(7L), WatchlistApi.completeNovelIds(WatchPage(listOf(7L), 2, 1)))
        assertEquals(emptyList<Long>(), WatchlistApi.completeNovelIds(WatchPage(emptyList(), 0, 1)))
    }

    @Test
    fun mangaPageUrl_uses_one_based_page_and_rejects_non_positive() {
        assertEquals("https://www.pixiv.net/ajax/watch_list/manga?p=1&lang=zh", WatchlistApi.mangaPageUrl(1))
        assertEquals("https://www.pixiv.net/ajax/watch_list/manga?p=7&lang=zh", WatchlistApi.mangaPageUrl(7))
        assertTrue(runCatching { WatchlistApi.mangaPageUrl(0) }.isFailure)
    }

    @Test
    fun nextMangaPage_walks_to_last_page_and_refuses_inconsistent_pages() {
        val result = WatchPage(emptyList(), 0, 3)
        assertEquals(2, WatchlistApi.nextMangaPage(1, result))
        assertEquals(3, WatchlistApi.nextMangaPage(2, result))
        assertEquals(null, WatchlistApi.nextMangaPage(3, result))
        val capped = WatchPage(emptyList(), 0, WatchlistApi.MAX_MANGA_PAGES)
        assertEquals(2, WatchlistApi.nextMangaPage(1, capped))
        assertEquals(null, WatchlistApi.nextMangaPage(WatchlistApi.MAX_MANGA_PAGES, capped))
        val tooMany = WatchPage(emptyList(), 0, WatchlistApi.MAX_MANGA_PAGES + 1)
        assertTrue(runCatching { WatchlistApi.nextMangaPage(1, tooMany) }.isFailure)
        assertTrue(runCatching { WatchlistApi.nextMangaPage(2, WatchPage(emptyList(), 0, 1)) }.isFailure)
        assertTrue(runCatching { WatchlistApi.nextMangaPage(0, result) }.isFailure)
    }

    @Test
    fun collectMangaWatchlist_merges_all_pages_when_counts_match() = runBlocking {
        val pages = mapOf(
            1 to WatchPage(listOf(1L, 2L), 3, 2),
            2 to WatchPage(listOf(3L), 3, 2),
        )
        val requested = mutableListOf<Int>()
        val ids = collectMangaWatchlist { page ->
            requested += page
            pages.getValue(page)
        }
        assertEquals(listOf(1, 2), requested)
        assertEquals(listOf(1L, 2L, 3L), ids)
    }

    @Test
    fun collectMangaWatchlist_accepts_valid_empty_and_stops_on_single_page() = runBlocking {
        val requested = mutableListOf<Int>()
        val ids = collectMangaWatchlist { page ->
            requested += page
            WatchPage(emptyList(), 0, 1)
        }
        assertEquals(listOf(1), requested)
        assertTrue(ids.isEmpty())
    }

    @Test
    fun collectMangaWatchlist_accepts_hidden_series_omitted_from_ids() = runBlocking {
        val pages = mapOf(
            1 to WatchPage(listOf(1L, 2L), 3, 2),
            2 to WatchPage(listOf(4L), 6, 2),
        )
        val requested = mutableListOf<Int>()
        val ids = collectMangaWatchlist { page ->
            requested += page
            pages.getValue(page)
        }
        assertEquals(listOf(1, 2), requested)
        assertEquals(listOf(1L, 2L, 4L), ids)
    }

    @Test
    fun collectMangaWatchlist_accepts_total_change_between_pages() = runBlocking {
        val pages = mapOf(
            1 to WatchPage(listOf(1L), 3, 2),
            2 to WatchPage(listOf(2L, 3L), 4, 2),
        )
        val requested = mutableListOf<Int>()
        val ids = collectMangaWatchlist { page ->
            requested += page
            pages.getValue(page)
        }
        assertEquals(listOf(1, 2), requested)
        assertEquals(listOf(1L, 2L, 3L), ids)
    }

    @Test
    fun collectMangaWatchlist_rejects_excessive_or_regressing_page_bounds() = runBlocking {
        val requested = mutableListOf<Int>()
        val tooMany = runCatching {
            collectMangaWatchlist { page ->
                requested += page
                WatchPage(listOf(1L), 1, WatchlistApi.MAX_MANGA_PAGES + 1)
            }
        }.exceptionOrNull()
        assertEquals(listOf(1), requested)
        assertTrue(tooMany is IllegalStateException)
        val regressing = runCatching {
            collectMangaWatchlist { page ->
                if (page == 1) WatchPage(listOf(1L), 2, 2) else WatchPage(listOf(2L), 2, 1)
            }
        }.exceptionOrNull()
        assertTrue(regressing is IllegalStateException)
    }

    @Test
    fun loadWatchRefs_keeps_the_successful_kind_when_the_other_fails() = runBlocking {
        val onlyNovels = loadWatchRefs(
            fetchNovels = { listOf(1L, 2L) },
            fetchManga = { throw IOException("manga http 500") },
        )
        assertEquals(listOf(SeriesRef(1, "", novel = true), SeriesRef(2, "", novel = true)), onlyNovels)
        val onlyManga = loadWatchRefs(
            fetchNovels = { throw IOException("novel http 500") },
            fetchManga = { listOf(1L, 2L) },
        )
        assertEquals(listOf(SeriesRef(1, "", novel = false), SeriesRef(2, "", novel = false)), onlyManga)
    }

    @Test
    fun loadWatchRefs_keeps_empty_success_and_propagates_login_requirement() = runBlocking {
        val novelsEmpty = loadWatchRefs(
            fetchNovels = { emptyList() },
            fetchManga = { throw IOException("manga down") },
        )
        assertTrue(novelsEmpty.isEmpty())
        val login = runCatching {
            loadWatchRefs(
                fetchNovels = { throw WatchWebLoginError("web login required") },
                fetchManga = { listOf(1L) },
            )
        }.exceptionOrNull()
        assertTrue(login is WatchWebLoginError)
    }

    @Test
    fun loadWatchRefs_fails_only_when_both_kinds_fail_and_preserves_cancellation() = runBlocking {
        val bothFailed = runCatching {
            loadWatchRefs(
                fetchNovels = { throw IOException("novel down") },
                fetchManga = { throw IOException("manga down") },
            )
        }.exceptionOrNull()
        assertTrue(bothFailed is IOException)
        assertEquals("novel down", bothFailed?.message)
        val cancelled = runCatching {
            loadWatchRefs(
                fetchNovels = { listOf(1L) },
                fetchManga = { throw CancellationException("scope closed") },
            )
        }.exceptionOrNull()
        assertTrue(cancelled is CancellationException)
    }

    @Test
    fun watchRefs_dedupes_each_kind_without_merging_same_numeric_id() {
        val refs = WatchlistApi.watchRefs(novels = listOf(42L, 42L, 7L), manga = listOf(42L, 9L, 42L))
        assertEquals(
            listOf(
                SeriesRef(42, "", novel = true),
                SeriesRef(7, "", novel = true),
                SeriesRef(42, "", novel = false),
                SeriesRef(9, "", novel = false),
            ),
            refs,
        )
        assertEquals(listOf("n42", "n7", "m42", "m9"), refs.map { it.key })
    }

    @Test
    fun planSeriesSync_imports_and_uploads_both_kinds() {
        val novelFollowed = SeriesEntry(1, novel100, followedAt = 10)
        val mangaFollowed = SeriesEntry(1, manga100, followedAt = 10)
        val mangaLocalOnly = SeriesEntry(1, SeriesRef(200, "仅本地", novel = false), followedAt = 10)
        val mangaUnfollowed = SeriesEntry(1, SeriesRef(300, "已取关", novel = false), read = setOf(5))
        val plan = planSeriesSync(
            local = listOf(novelFollowed, mangaFollowed, mangaLocalOnly, mangaUnfollowed),
            cloudNovelIds = listOf(100L, 101L, 101L, 0L, -1L),
            cloudMangaIds = listOf(100L, 201L, 201L),
        )
        assertEquals(listOf(SeriesRef(101, "", novel = true), SeriesRef(201, "", novel = false)), plan.imports)
        assertEquals(listOf(mangaLocalOnly.ref), plan.uploads)
    }

    @Test
    fun planSeriesSync_skips_failed_or_incomplete_cloud_kind_instead_of_uploading_to_it() {
        val novelLocalOnly = SeriesEntry(1, novel100, followedAt = 10)
        val mangaLocalOnly = SeriesEntry(1, manga100, followedAt = 10)
        val mangaFailed = planSeriesSync(
            local = listOf(novelLocalOnly, mangaLocalOnly),
            cloudNovelIds = emptyList(),
            cloudMangaIds = null,
        )
        assertTrue(mangaFailed.imports.isEmpty())
        assertEquals(listOf(novelLocalOnly.ref), mangaFailed.uploads)
        val novelFailed = planSeriesSync(
            local = listOf(novelLocalOnly, mangaLocalOnly),
            cloudNovelIds = null,
            cloudMangaIds = emptyList(),
        )
        assertTrue(novelFailed.imports.isEmpty())
        assertEquals(listOf(mangaLocalOnly.ref), novelFailed.uploads)
    }

    @Test
    fun loadDetails_keeps_order_and_distinguishes_unavailable_from_no_visible_chapter() = runBlocking {
        val refs = (1L..6L).map { SeriesRef(it, "", novel = it % 2L == 1L) }
        val active = java.util.concurrent.atomic.AtomicInteger(0)
        val peak = java.util.concurrent.atomic.AtomicInteger(0)
        val out = WatchlistApi.loadDetails(refs) { ref ->
            val now = active.incrementAndGet()
            peak.updateAndGet { maxOf(it, now) }
            try {
                kotlinx.coroutines.delay(30)
                when (ref.id) {
                    2L -> throw IOException("gone")
                    4L -> SeriesPage(ref, 0, emptyList(), null, null)
                    else -> SeriesPage(
                        ref,
                        1,
                        emptyList(),
                        SeriesChapter(SeriesLatest(ref.id * 10, "t", "2027-01-01T00:00:00+09:00", 0, false)),
                        null,
                    )
                }
            } finally {
                active.decrementAndGet()
            }
        }
        assertEquals(refs.map { it.id }, out.map { it.ref.id })
        assertTrue(peak.get() in 2..WatchlistApi.DETAIL_CONCURRENCY)
        assertEquals(false, out[0].unavailable)
        assertEquals(false, out[0].noVisibleChapter)
        assertTrue(out[1].unavailable)
        assertEquals(false, out[1].noVisibleChapter)
        assertEquals(false, out[3].unavailable)
        assertTrue(out[3].noVisibleChapter)
        assertEquals("", out[3].coverUrl)
    }

    @Test
    fun loadDetails_falls_back_to_visible_chapter_cover_when_latest_is_hidden() = runBlocking {
        val ref = SeriesRef(9, "连载", novel = false)
        val out = WatchlistApi.loadDetails(listOf(ref)) {
            val cover = SeriesLatest(5, "旧话", "2027-01-01T00:00:00+09:00", 0, false, coverUrl = "https://i.pximg.net/old.jpg")
            SeriesPage(ref, 2, listOf(SeriesChapter(cover)), null, null)
        }
        val series = out.single()
        assertTrue(series.noVisibleChapter)
        assertEquals("https://i.pximg.net/old.jpg", series.coverUrl)
    }
}
