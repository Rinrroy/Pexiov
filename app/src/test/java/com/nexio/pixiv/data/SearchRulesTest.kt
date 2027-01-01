package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [SearchRules] 的纯 JVM 单测：门槛过滤、去重、翻页预算与到底判定。 */
class SearchRulesTest : LocalizedTest() {

    private fun illust(id: Long, bookmarks: Int = 0, views: Int = 0) = Illust(
        rank = 0,
        id = id,
        title = "t$id",
        userName = "u",
        userId = 0L,
        tags = emptyList(),
        width = 0,
        height = 0,
        viewCount = views,
        thumbUrl = "",
        bookmarkCount = bookmarks,
    )

    @Test
    fun matches_requires_both_thresholds_inclusive() {
        val item = illust(1, bookmarks = 500, views = 1000)
        assertTrue(SearchRules.matches(item, 500, 1000))
        assertFalse(SearchRules.matches(item, 501, 1000))
        assertFalse(SearchRules.matches(item, 500, 1001))
        // 0 = 不限
        assertTrue(SearchRules.matches(item, 0, 0))
        assertTrue(SearchRules.matches(illust(2, 0, 0), 0, 0))
    }

    @Test
    fun pageBudget_is_one_without_threshold_and_clamped_to_1_10_with_threshold() {
        assertEquals(1, SearchRules.pageBudget(0, 0, requested = 6))
        assertEquals(1, SearchRules.pageBudget(0, 0, requested = 50))
        assertEquals(6, SearchRules.pageBudget(500, 0, requested = 6))
        assertEquals(6, SearchRules.pageBudget(0, 1000, requested = 6))
        assertEquals(1, SearchRules.pageBudget(500, 0, requested = 0))
        assertEquals(10, SearchRules.pageBudget(500, 0, requested = 50))
    }

    @Test
    fun appendFiltered_filters_by_threshold_keeps_order_and_dedupes_across_pages() {
        val out = mutableListOf<Illust>()
        val seen = HashSet<Long>()
        val page1 = listOf(
            illust(1, 600, 2000),
            illust(2, 100, 2000),
            illust(3, 500, 1000),
        )
        assertEquals(2, SearchRules.appendFiltered(out, seen, page1, 500, 1000))
        assertEquals(listOf(1L, 3L), out.map { it.id })

        // 第二页里 3 是重复的，4 达标，5 浏览量不够
        val page2 = listOf(
            illust(3, 999, 9999),
            illust(4, 800, 5000),
            illust(5, 800, 999),
        )
        assertEquals(1, SearchRules.appendFiltered(out, seen, page2, 500, 1000))
        assertEquals(listOf(1L, 3L, 4L), out.map { it.id })
    }

    @Test
    fun requiredTags_match_all_tags_ignoring_case() {
        val item = illust(1, bookmarks = 500, views = 1000).copy(tags = listOf("猫", "女の子", "Original"))
        assertTrue(SearchRules.matches(item, 0, 0, listOf("猫")))
        assertTrue(SearchRules.matches(item, 500, 1000, listOf("猫", "女の子")))
        assertTrue(SearchRules.matches(item, 0, 0, listOf("original")))
        assertFalse(SearchRules.matches(item, 0, 0, listOf("猫", "空")))
        assertFalse(SearchRules.matches(item, 501, 1000, listOf("猫")))
    }

    @Test
    fun appendFiltered_applies_required_tags_and_budget_counts_tag_filter() {
        val out = mutableListOf<Illust>()
        val seen = HashSet<Long>()
        val page = listOf(
            illust(1, 600, 2000).copy(tags = listOf("猫", "女の子")),
            illust(2, 600, 2000).copy(tags = listOf("猫")),
            illust(3, 600, 2000).copy(tags = listOf("猫", "女の子", "空")),
        )
        assertEquals(2, SearchRules.appendFiltered(out, seen, page, 0, 0, listOf("猫", "女の子")))
        assertEquals(listOf(1L, 3L), out.map { it.id })
        assertEquals(6, SearchRules.pageBudget(0, 0, requested = 6, hasTagFilter = true))
        assertEquals(1, SearchRules.pageBudget(0, 0, requested = 6, hasTagFilter = false))
    }

    @Test
    fun appendFiltered_without_threshold_keeps_order_and_dedupes() {
        val out = mutableListOf<Illust>()
        val seen = HashSet<Long>()
        assertEquals(2, SearchRules.appendFiltered(out, seen, listOf(illust(1), illust(2), illust(1)), 0, 0))
        assertEquals(listOf(1L, 2L), out.map { it.id })
        assertEquals(0, SearchRules.appendFiltered(out, seen, listOf(illust(2)), 0, 0))
    }

    @Test
    fun renumberFrom_continues_rank_across_pages() {
        val out = mutableListOf(illust(1).copy(rank = 1), illust(2).copy(rank = 2))
        // 第二页解析出来又是页内序号 1、2：按累计位置接着排
        val page2 = listOf(illust(3).copy(rank = 1), illust(4).copy(rank = 2))
        val start = out.size
        out.addAll(page2)
        SearchRules.renumberFrom(out, start)
        assertEquals(listOf(1, 2, 3, 4), out.map { it.rank })
        // 筛选掉条目后序号也跟着累计位置收紧，不留空号
        val filtered = mutableListOf(illust(1), illust(2).copy(rank = 5), illust(3).copy(rank = 9))
        SearchRules.renumberFrom(filtered, 0)
        assertEquals(listOf(1, 2, 3), filtered.map { it.rank })
    }

    @Test
    fun bookmarkLevels_coverHighTiersAndFormatLabels() {
        assertEquals(0, SearchRules.BOOKMARK_LEVELS.first())
        assertEquals(100000, SearchRules.BOOKMARK_LEVELS.max())
        assertTrue(SearchRules.BOOKMARK_LEVELS.containsAll(listOf(1000, 5000, 10000, 50000, 100000)))
        assertEquals("不限", SearchRules.bookmarkLabel(0))
        assertEquals("250+", SearchRules.bookmarkLabel(250))
        assertEquals("1000+", SearchRules.bookmarkLabel(1000))
        assertEquals("1万+", SearchRules.bookmarkLabel(10000))
        assertEquals("10万+", SearchRules.bookmarkLabel(100000))
    }

    @Test
    fun borrowAllowed_only_for_logged_in_popular_non_premium_non_r18_searches() {
        assertTrue(SearchRules.borrowAllowed(loggedIn = true, sort = 0, ownPremium = false, r18Wanted = false))
        assertFalse(SearchRules.borrowAllowed(loggedIn = false, sort = 0, ownPremium = false, r18Wanted = false))
        assertFalse(SearchRules.borrowAllowed(loggedIn = true, sort = 0, ownPremium = true, r18Wanted = false))
        assertFalse(SearchRules.borrowAllowed(loggedIn = true, sort = 1, ownPremium = false, r18Wanted = false))
        assertFalse(SearchRules.borrowAllowed(loggedIn = true, sort = 2, ownPremium = false, r18Wanted = false))
        // R-18 口径（开了「R-18 作品」或「仅 R-18」）一律不借号：借号共享缓存与借来账号都不受本机设置控制
        assertFalse(SearchRules.borrowAllowed(loggedIn = true, sort = 0, ownPremium = false, r18Wanted = true))
    }

    @Test
    fun isLastPage_true_only_when_batch_smaller_than_20() {
        assertEquals(20, SearchRules.MIN_PAGE_SIZE)
        assertTrue(SearchRules.isLastPage(0))
        assertTrue(SearchRules.isLastPage(19))
        assertFalse(SearchRules.isLastPage(20))
        assertFalse(SearchRules.isLastPage(30))
        assertFalse(SearchRules.isLastPage(36))
    }

    @Test
    fun appendFilteredNovels_matches_required_tags_case_insensitively_and_dedupes() {
        fun novel(id: Long, tags: List<String>) = Novel(
            id = id,
            title = "n$id",
            userName = "u",
            userId = 1L,
            description = "",
            tags = tags,
            textCount = 1000,
            bookmarkCount = 10,
            coverUrl = "",
            createDate = "",
        )
        val out = mutableListOf<Novel>()
        val seen = HashSet<Long>()
        val page = listOf(
            novel(1L, listOf("猫", "百合")),
            novel(2L, listOf("猫")),
            novel(3L, listOf("猫", "百合", "Original")),
            novel(1L, listOf("猫", "百合")),
        )
        assertEquals(2, SearchRules.appendFilteredNovels(out, seen, page, listOf("猫", "百合")))
        assertEquals(listOf(1L, 3L), out.map { it.id })
        assertTrue(SearchRules.matchesNovel(novel(4L, listOf("Original")), listOf("original")))
        assertFalse(SearchRules.matchesNovel(novel(4L, listOf("猫")), listOf("猫", "百合")))
    }
}
