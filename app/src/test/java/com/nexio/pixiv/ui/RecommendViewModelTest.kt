package com.nexio.pixiv.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.NovelBatch
import com.nexio.pixiv.data.PixivisionItem
import com.nexio.pixiv.data.RecommendBatch
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecommendViewModelTest {
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val account = mutableStateOf(1L)
    private val feature = PixivisionItem(1, "", "", "", "")

    @After
    fun tearDown() {
        scope.cancel()
    }

    private fun switchTo(id: Long) {
        account.value = id
        Snapshot.sendApplyNotifications()
    }

    private fun page(id: Long) = RecommendBatch(
        listOf(Illust(1, id, "", "", id, emptyList(), 1, 1, 0, "")),
        "next-$id",
    )

    @Test
    fun retryIsLocalToTheFailedTabAndReusesItsCursor() {
        var attempts = 0
        val vm = RecommendViewModel(
            account = { 1L },
            illustrations = { cursor ->
                if (cursor == null) {
                    page(1)
                } else {
                    assertEquals("next-1", cursor)
                    if (attempts++ == 0) error("offline")
                    page(2)
                }
            },
            manga = { page(10) },
            novelPage = { NovelBatch(emptyList(), null) },
            features = { emptyList() },
            scope = scope,
        )
        vm.selectTab(0)
        vm.loadMore()
        assertTrue(vm.moreFailed)
        assertEquals(listOf(1L), vm.items.map { it.id })
        vm.selectTab(1)
        assertFalse(vm.moreFailed)
        vm.selectTab(0)
        assertTrue(vm.moreFailed)
        vm.loadMore()
        assertFalse(vm.moreFailed)
        assertEquals(listOf(1L, 2L), vm.items.map { it.id })
    }

    @Test
    fun failedRefreshPreservesRowsAndNextCursor() {
        var fail = false
        val calls = mutableListOf<String?>()
        val vm = RecommendViewModel(
            account = { 1L },
            illustrations = { cursor ->
                calls += cursor
                if (fail) error("offline")
                page(if (cursor == null) 1L else 2L)
            },
            manga = { page(1) },
            novelPage = { NovelBatch(emptyList(), null) },
            features = { emptyList() },
            scope = scope,
        )
        vm.selectTab(0)
        fail = true
        vm.refresh()
        assertFalse(vm.refreshing)
        fail = false
        vm.loadMore()
        assertEquals(listOf(null, null, "next-1"), calls)
        assertEquals(listOf(1L, 2L), vm.items.map { it.id })
    }

    @Test
    fun switchingWhileLoggedInInvalidatesAllTabsAndReloadsOnlySelectedTab() {
        val calls = mutableListOf<Pair<Long, String?>>()
        val vm = RecommendViewModel(
            account = { account.value },
            illustrations = { page(account.value) },
            manga = { page(account.value) },
            novelPage = { cursor ->
                calls += account.value to cursor
                NovelBatch(emptyList(), null)
            },
            features = { listOf(feature) },
            scope = scope,
        )
        vm.selectTab(0)
        vm.selectTab(1)
        vm.selectTab(2)
        vm.selectTab(2)
        assertTrue(vm.loaded && vm.mangaLoaded && vm.novelsLoaded && vm.novelsEndReached)
        assertEquals(listOf(feature), vm.pixivision)
        switchTo(2)
        assertTrue(vm.items.isEmpty() && vm.mangaItems.isEmpty() && vm.pixivision.isEmpty())
        assertFalse(vm.loaded || vm.mangaLoaded || vm.novelsLoaded || vm.novelsEndReached)
        assertEquals(2, vm.tab)
        vm.selectTab(vm.tab)
        assertEquals(listOf(1L to null, 2L to null), calls)
        assertTrue(vm.novelsLoaded)
        assertFalse(vm.loaded || vm.mangaLoaded)
        vm.selectTab(0)
        assertEquals(2L, vm.items.single().id)
        switchTo(0)
        vm.selectTab(0)
        assertTrue(vm.items.isEmpty() && vm.pixivision.isEmpty())
        assertFalse(vm.loaded)
    }

    @Test
    fun cancelledRequestsCannotPublishLatePagesFeaturesOrErrorsEvenAfterSwitchingBack() {
        val oldJobs = mutableListOf<Job>()
        lateinit var more: Continuation<RecommendBatch>
        lateinit var first: Continuation<RecommendBatch>
        lateinit var cards: Continuation<List<PixivisionItem>>
        val vm = RecommendViewModel(
            account = { account.value },
            illustrations = { cursor ->
                if (cursor == null) {
                    page(account.value)
                } else {
                    oldJobs += currentCoroutineContext()[Job]!!
                    suspendCoroutine { more = it }
                }
            },
            manga = {
                oldJobs += currentCoroutineContext()[Job]!!
                suspendCoroutine { first = it }
            },
            novelPage = { NovelBatch(emptyList(), null) },
            features = {
                oldJobs += currentCoroutineContext()[Job]!!
                suspendCoroutine { cards = it }
            },
            scope = scope,
        )
        vm.selectTab(0)
        vm.loadMore()
        vm.selectTab(1)
        assertTrue(vm.loadingMore && vm.mangaLoading)
        switchTo(2)
        assertEquals(3, oldJobs.size)
        assertTrue(oldJobs.all { it.isCancelled })
        assertFalse(vm.loadingMore || vm.mangaLoading)
        switchTo(1)
        more.resume(page(99))
        first.resumeWithException(IllegalStateException("late"))
        cards.resume(listOf(feature))
        assertTrue(vm.items.isEmpty() && vm.pixivision.isEmpty())
        assertNull(vm.mangaError)
    }

    @Test
    fun r18TopFillsRecommendWhenR18Enabled() {
        val previous = com.nexio.pixiv.data.AppSettings.r18Scope
        val previousEnabled = com.nexio.pixiv.data.AppSettings.r18Enabled
        com.nexio.pixiv.data.AppSettings.r18Scope = com.nexio.pixiv.data.R18Scope.ALL.id
        com.nexio.pixiv.data.AppSettings.r18Enabled = true
        try {
            val r18 = Illust(1, 9, "r18", "", 9, emptyList(), 1, 1, 0, "", xRestrict = 1)
            val vm = RecommendViewModel(
                account = { 1L },
                illustrations = { page(1) },
                manga = { page(10) },
                novelPage = { NovelBatch(emptyList(), null) },
                features = { emptyList() },
                r18Illusts = { listOf(r18) },
                r18Mangas = { listOf(r18) },
                scope = scope,
            )
            vm.selectTab(0)
            // 全部口径：R-18 只掺进主流，不再整块堆在前面
            assertEquals(listOf(1L, 9L), vm.items.map { it.id })
            vm.selectTab(1)
            assertEquals(listOf(10L, 9L), vm.mangaItems.map { it.id })
        } finally {
            com.nexio.pixiv.data.AppSettings.r18Scope = previous
            com.nexio.pixiv.data.AppSettings.r18Enabled = previousEnabled
        }
    }

    @Test
    fun allScopeSprinklesOnlyALimitedNumberOfR18ItemsIntoTheFeed() {
        val previous = com.nexio.pixiv.data.AppSettings.r18Scope
        val previousEnabled = com.nexio.pixiv.data.AppSettings.r18Enabled
        com.nexio.pixiv.data.AppSettings.r18Scope = com.nexio.pixiv.data.R18Scope.ALL.id
        com.nexio.pixiv.data.AppSettings.r18Enabled = true
        try {
            val baseItems = (1L..30L).map { Illust(1, it, "base$it", "", it, emptyList(), 1, 1, 0, "") }
            val r18 = (101L..120L).map { Illust(1, it, "r$it", "", it, emptyList(), 1, 1, 0, "", xRestrict = 1) }
            val vm = RecommendViewModel(
                account = { 1L },
                illustrations = { RecommendBatch(baseItems, null) },
                manga = { page(10) },
                novelPage = { NovelBatch(emptyList(), null) },
                features = { emptyList() },
                r18Illusts = { r18 },
                r18Mangas = { emptyList() },
                scope = scope,
            )
            vm.selectTab(0)
            val ids = vm.items.map { it.id }
            // 只掺上限那么多条 R-18，其余丢弃
            assertEquals(30 + R18_MIX_LIMIT, ids.size)
            assertEquals(R18_MIX_LIMIT, ids.count { it >= 101L })
            // 不再全部堆在开头：第一条仍是主推荐流，R-18 分散在后面
            assertEquals(1L, ids.first())
            assertEquals(baseItems.map { it.id }, ids.filter { it in 1L..30L })
            // 主推荐流为空时才直接给 R-18（截到上限）
            val emptyBase = RecommendViewModel(
                account = { 1L },
                illustrations = { RecommendBatch(emptyList(), null) },
                manga = { page(10) },
                novelPage = { NovelBatch(emptyList(), null) },
                features = { emptyList() },
                r18Illusts = { r18 },
                r18Mangas = { emptyList() },
                scope = scope,
            )
            emptyBase.selectTab(0)
            assertEquals(R18_MIX_LIMIT, emptyBase.items.size)
        } finally {
            com.nexio.pixiv.data.AppSettings.r18Scope = previous
            com.nexio.pixiv.data.AppSettings.r18Enabled = previousEnabled
        }
    }

    @Test
    fun sprinkleR18KeepsOrderDedupsAndCaps() {
        val base = (1L..10L).map { Illust(1, it, "b$it", "", it, emptyList(), 1, 1, 0, "") }
        val extra = listOf(3L, 11L, 12L, 13L, 14L).map { Illust(1, it, "e$it", "", it, emptyList(), 1, 1, 0, "") }
        val out = sprinkleR18(base, extra, Illust::id, limit = 2)
        assertEquals(12, out.size)
        assertEquals(2, out.count { it.id >= 11L })
        // 条件：不改变主推荐流原有顺序
        assertEquals(base.map { it.id }, out.filter { it.id <= 10L }.map { it.id })
        // 空主流时只取上限条
        assertEquals(2, sprinkleR18(emptyList(), extra, Illust::id, limit = 2).size)
        // 全是重复时不新增
        assertEquals(base, sprinkleR18(base, base, Illust::id, limit = 2))
    }

    @Test
    fun allScopeFallsBackToR18RankingWhenOfficialRecommendIsEmpty() {
        val previous = com.nexio.pixiv.data.AppSettings.r18Scope
        val previousEnabled = com.nexio.pixiv.data.AppSettings.r18Enabled
        com.nexio.pixiv.data.AppSettings.r18Scope = com.nexio.pixiv.data.R18Scope.ALL.id
        com.nexio.pixiv.data.AppSettings.r18Enabled = true
        try {
            fun r18(id: Long, type: Int = 0) =
                Illust(1, id, "r$id", "", id, emptyList(), 1, 1, 0, "", type = type, xRestrict = 1)
            val queries = mutableListOf<Pair<com.nexio.pixiv.data.RankingMode, Int>>()
            val vm = RecommendViewModel(
                account = { 1L },
                illustrations = { page(1) },
                manga = { page(10) },
                novelPage = { NovelBatch(emptyList(), null) },
                features = { emptyList() },
                r18Illusts = { emptyList() },
                r18Mangas = { emptyList() },
                r18Ranking = { mode, p, _ ->
                    queries += mode to p
                    if (mode == com.nexio.pixiv.data.RankingMode.DAILY_R18 && p == 1) {
                        listOf(r18(9), r18(10), r18(12, type = 1))
                    } else {
                        emptyList()
                    }
                },
                scope = scope,
            )
            vm.selectTab(0)
            // 没有网页 Cookie、官网推荐为空时，全部口径也用 R-18 排行兜底掺入
            assertEquals(listOf(1L, 9L, 10L, 12L), vm.items.map { it.id })
            assertEquals(listOf(com.nexio.pixiv.data.RankingMode.DAILY_R18 to 1), queries)
            // 漫画只拿排行里的漫画条目
            vm.selectTab(1)
            assertEquals(listOf(10L, 12L), vm.mangaItems.map { it.id })
        } finally {
            com.nexio.pixiv.data.AppSettings.r18Scope = previous
            com.nexio.pixiv.data.AppSettings.r18Enabled = previousEnabled
        }
    }

    @Test
    fun r18OnlyIllustFeedShowsOfficialRecommendFirstThenPagesThroughR18Ranking() {
        val previous = com.nexio.pixiv.data.AppSettings.r18Scope
        val previousEnabled = com.nexio.pixiv.data.AppSettings.r18Enabled
        com.nexio.pixiv.data.AppSettings.r18Enabled = false
        com.nexio.pixiv.data.AppSettings.r18Scope = com.nexio.pixiv.data.R18Scope.R18_ONLY.id
        try {
            fun r18(id: Long) = Illust(1, id, "r$id", "", id, emptyList(), 1, 1, 0, "", xRestrict = 1)
            var recommendedCalls = 0
            val queries = mutableListOf<Pair<com.nexio.pixiv.data.RankingMode, Int>>()
            val vm = RecommendViewModel(
                account = { 1L },
                illustrations = {
                    recommendedCalls++
                    page(1)
                },
                manga = { page(10) },
                novelPage = { NovelBatch(emptyList(), null) },
                features = { emptyList() },
                r18Illusts = { listOf(r18(9)) },
                r18Ranking = { mode, p, _ ->
                    queries += mode to p
                    when {
                        mode == com.nexio.pixiv.data.RankingMode.DAILY_R18 && p == 1 -> listOf(r18(9), r18(10))
                        mode == com.nexio.pixiv.data.RankingMode.DAILY_R18 && p == 2 -> listOf(r18(10), r18(11))
                        else -> emptyList()
                    }
                },
                scope = scope,
            )
            vm.selectTab(0)
            assertEquals(0, recommendedCalls)
            // 首屏只有官网 R-18 推荐，没有混入排行
            assertEquals(listOf(9L), vm.items.map { it.id })
            assertTrue(queries.isEmpty())
            assertFalse(vm.endReached)
            vm.loadMore()
            assertEquals(listOf(9L, 10L, 11L), vm.items.map { it.id })
            assertTrue(vm.endReached)
            assertEquals(com.nexio.pixiv.data.R18IllustFeed.queries.size, queries.size)
            // 查询用尽后不再请求
            vm.loadMore()
            assertEquals(com.nexio.pixiv.data.R18IllustFeed.queries.size, queries.size)
        } finally {
            com.nexio.pixiv.data.AppSettings.r18Scope = previous
            com.nexio.pixiv.data.AppSettings.r18Enabled = previousEnabled
        }
    }

    @Test
    fun r18OnlyIllustFeedFallsBackToRankingWhenOfficialRecommendIsEmpty() {
        val previous = com.nexio.pixiv.data.AppSettings.r18Scope
        val previousEnabled = com.nexio.pixiv.data.AppSettings.r18Enabled
        com.nexio.pixiv.data.AppSettings.r18Enabled = false
        com.nexio.pixiv.data.AppSettings.r18Scope = com.nexio.pixiv.data.R18Scope.R18_ONLY.id
        try {
            fun r18(id: Long) = Illust(1, id, "r$id", "", id, emptyList(), 1, 1, 0, "", xRestrict = 1)
            val queries = mutableListOf<Pair<com.nexio.pixiv.data.RankingMode, Int>>()
            val vm = RecommendViewModel(
                account = { 1L },
                illustrations = { page(1) },
                manga = { page(10) },
                novelPage = { NovelBatch(emptyList(), null) },
                features = { emptyList() },
                r18Illusts = { emptyList() },
                r18Ranking = { mode, p, _ ->
                    queries += mode to p
                    when {
                        mode == com.nexio.pixiv.data.RankingMode.DAILY_R18 && p == 1 -> listOf(r18(9), r18(10))
                        mode == com.nexio.pixiv.data.RankingMode.DAILY_R18 && p == 2 -> listOf(r18(11))
                        else -> emptyList()
                    }
                },
                scope = scope,
            )
            vm.selectTab(0)
            // 官网推荐为空时用 R-18 排行第 1 页兜底
            assertEquals(listOf(9L, 10L), vm.items.map { it.id })
            assertEquals(listOf(com.nexio.pixiv.data.RankingMode.DAILY_R18 to 1), queries)
            vm.loadMore()
            assertEquals(listOf(9L, 10L, 11L), vm.items.map { it.id })
            assertTrue(vm.endReached)
        } finally {
            com.nexio.pixiv.data.AppSettings.r18Scope = previous
            com.nexio.pixiv.data.AppSettings.r18Enabled = previousEnabled
        }
    }
}
