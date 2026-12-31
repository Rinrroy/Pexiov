package com.nexio.pixiv.data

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
              "total":123,"maxPage":5,"watchedSeriesIds":["2001",2002,"bad",-3,2001,0]
            }}}
        """.trimIndent()
        val page = WatchlistApi.parseWatchPage(body)
        assertEquals(listOf(2001L, 2002L), page.ids)
        assertEquals(123, page.total)
        assertEquals(5, page.maxPage)
        assertEquals(listOf(2001L, 2002L), WatchlistApi.parseWatchedIds(body))
    }

    @Test
    fun parseWatchPage_defaults_missing_fields_and_surfaces_api_error() {
        val empty = WatchlistApi.parseWatchPage("""{"error":false,"body":{}}""")
        assertEquals(WatchPage(emptyList(), 0, 1), empty)
        val blankPage = WatchlistApi.parseWatchPage("""{"error":false,"body":{"page":{"watchedSeriesIds":[7]}}}""")
        assertEquals(WatchPage(listOf(7L), 1, 1), blankPage)
        val numericStrings = WatchlistApi.parseWatchPage(
            """{"error":false,"body":{"page":{"total":"12","maxPage":"3","watchedSeriesIds":[7]}}}""",
        )
        assertEquals(WatchPage(listOf(7L), 12, 3), numericStrings)
        val failed = runCatching { WatchlistApi.parseWatchPage("""{"error":true,"message":"need login"}""") }
        assertTrue(failed.isFailure)
        assertEquals("need login", failed.exceptionOrNull()?.message)
    }

    @Test
    fun mangaPageUrl_uses_one_based_page_and_rejects_non_positive() {
        assertEquals("https://www.pixiv.net/ajax/watch_list/manga?p=1", WatchlistApi.mangaPageUrl(1))
        assertEquals("https://www.pixiv.net/ajax/watch_list/manga?p=7", WatchlistApi.mangaPageUrl(7))
        assertTrue(runCatching { WatchlistApi.mangaPageUrl(0) }.isFailure)
    }

    @Test
    fun nextMangaPage_walks_to_last_page_and_refuses_too_many_pages() {
        val result = WatchPage(emptyList(), 0, 3)
        assertEquals(2, WatchlistApi.nextMangaPage(1, result))
        assertEquals(3, WatchlistApi.nextMangaPage(2, result))
        assertEquals(null, WatchlistApi.nextMangaPage(3, result))
        val capped = WatchPage(emptyList(), 0, WatchlistApi.MAX_MANGA_PAGES)
        assertEquals(2, WatchlistApi.nextMangaPage(1, capped))
        assertEquals(null, WatchlistApi.nextMangaPage(WatchlistApi.MAX_MANGA_PAGES, capped))
        val tooMany = WatchPage(emptyList(), 0, WatchlistApi.MAX_MANGA_PAGES + 1)
        assertTrue(runCatching { WatchlistApi.nextMangaPage(1, tooMany) }.isFailure)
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
    fun planSeriesSync_skips_failed_cloud_kind_instead_of_uploading_to_it() {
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
}
