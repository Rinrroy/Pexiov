package com.nexio.pixiv.ui

import com.nexio.pixiv.data.NovelRankingMode
import com.nexio.pixiv.data.NovelRankingPage
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.RankingMode
import com.nexio.pixiv.data.RankingPage
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RankingKindTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun r18Work(id: Long) = com.nexio.pixiv.data.Illust(
        0, id, "t$id", "u", 1L, emptyList(), 1, 1, 0, "", xRestrict = 1,
    )

    private fun model(load: suspend (RankingMode, String?, Boolean) -> RankingPage) = RankingViewModel(
        repository = PixivRepository(),
        novelRanking = { _, _, _ -> NovelRankingPage(emptyList()) },
        scope = scope,
        imageRanking = load,
    )

    @Test
    fun periodChangesResetOnlyResultsAcrossAllThreeKinds() {
        val vm = model { _, _, _ -> RankingPage(emptyList()) }
        vm.ensureLoaded()
        for (kind in RankingKind.entries) {
            if (kind != vm.kind) {
                vm.selectKind(kind)
                assertEquals(RankingScrollReset.PAGE, vm.pendingScrollReset)
                vm.consumeScrollReset()
            }
            for (index in listOf(1, 2, 0)) {
                if (kind == RankingKind.NOVEL) {
                    vm.selectNovelMode(MainNovelRankingModes[index])
                } else {
                    vm.selectMode(MainRankingNormalModes[index])
                }
                assertEquals(RankingScrollReset.RESULTS, vm.pendingScrollReset)
                vm.consumeScrollReset()
                assertNull(vm.pendingScrollReset)
            }
        }
        vm.selectNovelMode(NovelRankingMode.ROOKIE)
        assertEquals(RankingScrollReset.PAGE, vm.pendingScrollReset)
        vm.selectOverall()
        assertEquals(RankingScrollReset.PAGE, vm.pendingScrollReset)
    }

    @Test
    fun mangaRequestsKeepTheirKindAcrossPeriodAndDateChanges() {
        val calls = mutableListOf<Triple<RankingMode, String?, Boolean>>()
        val vm = model { mode, date, manga ->
            calls += Triple(mode, date, manga)
            RankingPage(emptyList())
        }
        vm.ensureLoaded()
        vm.selectKind(RankingKind.MANGA)
        vm.selectMode(RankingMode.WEEKLY)
        vm.selectDate("20261215")
        vm.selectKind(RankingKind.NOVEL)
        vm.selectKind(RankingKind.MANGA)
        assertEquals(RankingKind.MANGA, vm.kind)
        vm.selectKind(RankingKind.ILLUST)
        assertNull(vm.date)
        vm.selectKind(RankingKind.MANGA)
        assertEquals("20261215", vm.date)
        assertEquals(
            listOf(
                Triple(RankingMode.DAILY, null, false),
                Triple(RankingMode.DAILY, null, true),
                Triple(RankingMode.WEEKLY, null, true),
                Triple(RankingMode.WEEKLY, "20261215", true),
                Triple(RankingMode.DAILY, null, false),
                Triple(RankingMode.WEEKLY, "20261215", true),
            ),
            calls,
        )
    }

    @Test
    fun r18RankingFollowsNextUrlUntilNoCursor() {
        val requests = mutableListOf<Triple<RankingMode, String?, Boolean>>()
        val nextUrls = mutableListOf<String>()
        val page1Url = "https://app-api.pixiv.net/v1/illust/ranking?mode=day_r18&filter=for_ios&offset=30"
        val page2Url = "https://app-api.pixiv.net/v1/illust/ranking?mode=day_r18&filter=for_ios&offset=60"
        fun items(prefix: Int, count: Int, start: Int = 0) = (start until start + count).map { index ->
            r18Work((prefix * 1000L) + index)
        }
        val vm = RankingViewModel(
            repository = PixivRepository(),
            novelRanking = { _, _, _ -> NovelRankingPage(emptyList()) },
            scope = scope,
            imageRanking = { mode, date, manga ->
                requests += Triple(mode, date, manga)
                // 实际 R-18 日榜首页少于 30 条，但有 next_url：不能按条数判断有没有下一页。
                RankingPage(items(1, 28), date = "20261230", nextUrl = page1Url)
            },
            r18RankingNext = { url ->
                nextUrls += url
                when (url) {
                    page1Url -> RankingPage(items(2, 28), nextUrl = page2Url)
                    page2Url -> RankingPage(items(3, 5), nextUrl = null)
                    else -> error("unexpected next_url: $url")
                }
            },
        )
        vm.selectMode(RankingMode.DAILY_R18)
        assertTrue(vm.imageHasMore)
        assertEquals(28, vm.items.size)
        vm.loadMoreImage()
        assertEquals(listOf(page1Url), nextUrls)
        assertEquals(56, vm.items.size)
        assertEquals(listOf(55, 56), vm.items.takeLast(2).map { it.rank })
        assertTrue(vm.imageHasMore)
        vm.loadMoreImage()
        assertEquals(listOf(page1Url, page2Url), nextUrls)
        assertEquals(61, vm.items.size)
        assertFalse(vm.imageHasMore)
        // 到底后不再请求
        vm.loadMoreImage()
        assertEquals(listOf(page1Url, page2Url), nextUrls)
        assertEquals(listOf(RankingMode.DAILY_R18 to null), requests.map { it.first to it.second })
    }

    @Test
    fun r18RankingLoadMoreFailureKeepsListAndAllowsRetry() {
        val attempts = mutableListOf<String>()
        val page1Url = "https://app-api.pixiv.net/v1/illust/ranking?mode=day_r18&filter=for_ios&offset=30"
        val vm = RankingViewModel(
            repository = PixivRepository(),
            novelRanking = { _, _, _ -> NovelRankingPage(emptyList()) },
            scope = scope,
            imageRanking = { _, _, _ ->
                RankingPage((0 until 28).map { r18Work(it.toLong()) }, nextUrl = page1Url)
            },
            r18RankingNext = { url ->
                attempts += url
                if (attempts.size == 1) error("offline")
                RankingPage((0 until 3).map { r18Work(100 + it.toLong()) }, nextUrl = null)
            },
        )
        vm.selectMode(RankingMode.DAILY_R18)
        vm.loadMoreImage()
        assertTrue(vm.imageMoreFailed)
        assertEquals(28, vm.items.size)
        assertTrue(vm.imageHasMore)
        vm.loadMoreImage()
        assertFalse(vm.imageMoreFailed)
        assertEquals(31, vm.items.size)
        assertFalse(vm.imageHasMore)
        assertEquals(listOf(page1Url, page1Url), attempts)
    }

    @Test
    fun lateIllustrationResponseCannotOverwriteManga() {
        lateinit var pending: Continuation<RankingPage>
        val vm = model { _, _, manga ->
            if (manga) RankingPage(emptyList(), date = "20261227") else suspendCoroutine { pending = it }
        }
        vm.ensureLoaded()
        vm.selectKind(RankingKind.MANGA)
        pending.resume(RankingPage(emptyList(), date = "20261226"))
        assertEquals("20261227", vm.latestDate)
        assertEquals(RankingScrollReset.PAGE, vm.pendingScrollReset)
    }

    @Test
    fun overallRestoresItsPeriodAndIssueAfterSwitchingBoards() {
        val vm = model { _, _, _ -> RankingPage(emptyList()) }
        vm.selectMode(RankingMode.MONTHLY)
        vm.selectDate("20261212")
        vm.selectMode(RankingMode.ORIGINAL)
        assertNull(vm.date)
        assertFalse(vm.overall)
        vm.selectNovelMode(NovelRankingMode.WEEKLY)
        vm.selectNovelDate("20261215")
        vm.selectNovelMode(NovelRankingMode.ROOKIE)
        assertNull(vm.novelDate)
        vm.selectKind(RankingKind.ILLUST)
        assertEquals(RankingMode.ORIGINAL, vm.mode)
        vm.selectOverall()
        assertTrue(vm.overall)
        assertEquals(RankingMode.MONTHLY, vm.mode)
        assertEquals("20261212", vm.date)
        vm.selectKind(RankingKind.NOVEL)
        assertEquals(NovelRankingMode.ROOKIE, vm.novelMode)
        vm.selectOverall()
        assertEquals(NovelRankingMode.WEEKLY, vm.novelMode)
        assertEquals("20261215", vm.novelDate)
    }

    @Test
    fun topicFiltersBelongToBothTheTypeAndTheBoard() {
        // 只验证本地选择，不启动网络请求。
        scope.cancel()
        val vm = model { _, _, _ -> error("No request expected") }
        vm.selectFeatured(FeaturedRanking.CONVERSION)
        vm.selectFeatureFilter(1)
        vm.selectKind(RankingKind.MANGA)
        assertTrue(vm.overall)
        vm.selectFeatured(FeaturedRanking.WALLPAPER)
        assertNull(vm.featured)
        vm.selectFeatured(FeaturedRanking.CONVERSION)
        assertEquals(0, vm.featuredFilter)
        vm.selectFeatured(FeaturedRanking.GALLERY)
        vm.selectFeatureFilter(2)
        vm.selectKind(RankingKind.ILLUST)
        assertEquals(FeaturedRanking.CONVERSION, vm.featured)
        assertEquals(1, vm.featuredFilter)
        vm.selectOverall()
        assertTrue(vm.overall)
        vm.selectFeatured(FeaturedRanking.CONVERSION)
        assertEquals(1, vm.featuredFilter)
        vm.selectKind(RankingKind.MANGA)
        assertEquals(FeaturedRanking.GALLERY, vm.featured)
        assertEquals(2, vm.featuredFilter)
    }
}
