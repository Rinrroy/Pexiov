package com.nexio.pixiv.ui

import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.NovelRankingMode
import com.nexio.pixiv.data.NovelRankingPage
import com.nexio.pixiv.data.PixivRepository
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 小说排行分页 / 切换榜单的状态机：续页在途时切换，新榜单必须还能继续翻页。 */
class RankingNovelViewModelTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun novel(id: Long, rank: Int) = Novel(
        id = id,
        title = "novel-$id",
        userName = "author",
        userId = 1L,
        description = "",
        tags = emptyList(),
        textCount = 100,
        bookmarkCount = 1,
        coverUrl = "",
        createDate = "",
        rank = rank,
    )

    private fun viewModel(
        load: suspend (NovelRankingMode, Int, String?) -> NovelRankingPage,
    ) = RankingViewModel(
        repository = PixivRepository(null),
        novelRanking = load,
        scope = scope,
    )

    @Test
    fun inFlightLoadMoreIsReleasedWhenDateChangesAndNewBoardStillPaginates() {
        val calls = mutableListOf<Triple<NovelRankingMode, Int, String?>>()
        lateinit var stalePage: Continuation<NovelRankingPage>
        val vm = viewModel { mode, page, date ->
            calls += Triple(mode, page, date)
            when {
                date == null && page == 1 -> NovelRankingPage(
                    items = listOf(novel(1, 1), novel(2, 2)),
                    date = "20261226",
                    hasNextPage = true,
                )

                date == null && page == 2 -> suspendCoroutine { stalePage = it }
                date == "20261225" && page == 1 -> NovelRankingPage(
                    items = listOf(novel(11, 1), novel(12, 2)),
                    date = "20261225",
                    nextDate = "20261226",
                    hasNextPage = true,
                )

                date == "20261225" && page == 2 -> NovelRankingPage(
                    items = listOf(novel(13, 3)),
                    date = "20261225",
                    nextDate = "20261226",
                    hasNextPage = false,
                )

                else -> error("unexpected request: $mode/$page/$date")
            }
        }
        vm.selectKind(RankingKind.NOVEL)
        assertEquals("20261226", vm.novelLatestDate)
        vm.loadMoreNovel()
        assertTrue(vm.novelLoadingMore)

        vm.selectNovelDate("20261225")
        assertFalse(vm.novelLoadingMore)
        assertEquals("20261225", vm.novelDate)
        assertEquals(listOf(11L, 12L), vm.novelItems.map { it.id })
        assertTrue(vm.novelHasMore)
        // 旧期号不算最新一期，不能覆盖已经拿到的最新日期。
        assertEquals("20261226", vm.novelLatestDate)

        // 迟到的旧续页结果不能写进新榜单，也不能影响新榜单的翻页状态。
        stalePage.resume(NovelRankingPage(items = listOf(novel(99, 1)), hasNextPage = false))
        assertEquals(listOf(11L, 12L), vm.novelItems.map { it.id })
        assertTrue(vm.novelHasMore)
        assertFalse(vm.novelLoadingMore)

        vm.loadMoreNovel()
        assertEquals(listOf(11L, 12L, 13L), vm.novelItems.map { it.id })
        assertFalse(vm.novelHasMore)
        assertFalse(vm.novelLoadingMore)
        assertEquals(
            listOf(
                Triple(NovelRankingMode.DAILY, 1, null),
                Triple(NovelRankingMode.DAILY, 2, null),
                Triple(NovelRankingMode.DAILY, 1, "20261225"),
                Triple(NovelRankingMode.DAILY, 2, "20261225"),
            ),
            calls,
        )
    }

    @Test
    fun inFlightLoadMoreIsReleasedWhenBoardModeChanges() {
        val calls = mutableListOf<Triple<NovelRankingMode, Int, String?>>()
        lateinit var stalePage: Continuation<NovelRankingPage>
        val vm = viewModel { mode, page, date ->
            calls += Triple(mode, page, date)
            when {
                mode == NovelRankingMode.DAILY && page == 1 -> NovelRankingPage(
                    items = listOf(novel(1, 1)),
                    date = "20261226",
                    hasNextPage = true,
                )

                mode == NovelRankingMode.DAILY && page == 2 -> suspendCoroutine { stalePage = it }
                mode == NovelRankingMode.WEEKLY && page == 1 -> NovelRankingPage(
                    items = listOf(novel(21, 1)),
                    date = "20261226",
                    hasNextPage = true,
                )

                mode == NovelRankingMode.WEEKLY && page == 2 -> NovelRankingPage(
                    items = listOf(novel(22, 2)),
                    date = "20261226",
                    hasNextPage = false,
                )

                else -> error("unexpected request: $mode/$page/$date")
            }
        }
        vm.selectKind(RankingKind.NOVEL)
        vm.loadMoreNovel()
        assertTrue(vm.novelLoadingMore)

        vm.selectNovelMode(NovelRankingMode.WEEKLY)
        assertFalse(vm.novelLoadingMore)
        assertEquals(listOf(21L), vm.novelItems.map { it.id })
        assertTrue(vm.novelHasMore)

        stalePage.resume(NovelRankingPage(items = listOf(novel(99, 1)), hasNextPage = false))
        assertEquals(listOf(21L), vm.novelItems.map { it.id })
        assertTrue(vm.novelHasMore)

        vm.loadMoreNovel()
        assertEquals(listOf(21L, 22L), vm.novelItems.map { it.id })
        assertFalse(vm.novelHasMore)
        assertFalse(vm.novelLoadingMore)
        assertEquals(
            listOf(
                Triple(NovelRankingMode.DAILY, 1, null),
                Triple(NovelRankingMode.DAILY, 2, null),
                Triple(NovelRankingMode.WEEKLY, 1, null),
                Triple(NovelRankingMode.WEEKLY, 2, null),
            ),
            calls,
        )
    }

    @Test
    fun loadMoreDeduplicatesAndStopsAtLastPage() {
        var requests = 0
        val vm = viewModel { _, page, _ ->
            requests++
            when (page) {
                1 -> NovelRankingPage(items = listOf(novel(1, 1), novel(2, 2)), hasNextPage = true)
                2 -> NovelRankingPage(items = listOf(novel(2, 2), novel(3, 3)), hasNextPage = false)
                else -> error("unexpected page $page")
            }
        }
        vm.selectKind(RankingKind.NOVEL)
        assertTrue(vm.novelLoadedOnce)
        assertEquals(listOf(1L, 2L), vm.novelItems.map { it.id })
        vm.loadMoreNovel()
        assertEquals(listOf(1L, 2L, 3L), vm.novelItems.map { it.id })
        assertFalse(vm.novelHasMore)
        assertFalse(vm.novelLoadingMore)
        assertEquals(2, requests)

        vm.loadMoreNovel()
        assertEquals(2, requests)
    }

    @Test
    fun dateSelectionPassesChosenIssueAndOnlyLatestRequestRefreshesLatestDate() {
        val dates = mutableListOf<String?>()
        val vm = viewModel { _, _, date ->
            dates += date
            when (date) {
                null -> NovelRankingPage(
                    items = listOf(novel(1, 1)),
                    date = "20261226",
                )

                "20261225" -> NovelRankingPage(
                    items = listOf(novel(2, 1)),
                    date = "20261225",
                    nextDate = "20261226",
                )

                else -> error("unexpected date $date")
            }
        }
        vm.selectKind(RankingKind.NOVEL)
        assertEquals("20261226", vm.novelLatestDate)
        vm.selectNovelDate("20261225")
        assertEquals(listOf(2L), vm.novelItems.map { it.id })
        assertEquals("20261225", vm.novelDate)
        assertEquals("20261226", vm.novelLatestDate)

        vm.selectNovelDate(null)
        assertEquals(listOf(1L), vm.novelItems.map { it.id })
        assertEquals(listOf(null, "20261225", null), dates)
    }

    @Test
    fun refreshIndexesUniqueFirstPageItems() {
        val vm = viewModel { _, page, _ ->
            when (page) {
                1 -> NovelRankingPage(
                    items = listOf(novel(1, 1), novel(1, 2), novel(2, 3)),
                    hasNextPage = true,
                )
                2 -> NovelRankingPage(
                    items = listOf(novel(1, 1), novel(2, 2), novel(3, 3)),
                    hasNextPage = false,
                )
                else -> error("unexpected page $page")
            }
        }
        vm.selectKind(RankingKind.NOVEL)
        assertEquals(listOf(1L, 2L), vm.novelItems.map { it.id })
        vm.loadMoreNovel()
        assertEquals(listOf(1L, 2L, 3L), vm.novelItems.map { it.id })
        vm.refreshNovel()
        vm.loadMoreNovel()
        assertEquals(listOf(1L, 2L, 3L), vm.novelItems.map { it.id })
    }
}
