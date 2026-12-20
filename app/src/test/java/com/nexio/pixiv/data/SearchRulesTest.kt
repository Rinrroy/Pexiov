package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [SearchRules] 的纯 JVM 单测：门槛过滤、去重、翻页预算与到底判定。 */
class SearchRulesTest {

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
    fun usersNyuTag_maps_level_to_pixiv_tag() {
        assertEquals(null, SearchRules.usersNyuTag(0))
        assertEquals(null, SearchRules.usersNyuTag(-100))
        assertEquals("100users入り", SearchRules.usersNyuTag(100))
        assertEquals("100000users入り", SearchRules.usersNyuTag(100000))
        assertEquals(100000, SearchRules.USERS_NYU_LEVELS.max())
        assertTrue(SearchRules.USERS_NYU_LEVELS.containsAll(listOf(100, 1000, 10000, 50000, 100000)))
    }

    @Test
    fun withUsersNyu_appends_tag_once() {
        assertEquals("猫", SearchRules.withUsersNyu("猫", 0))
        assertEquals("猫 #1000users入り", SearchRules.withUsersNyu("猫", 1000))
        assertEquals("#猫 #50000users入り", SearchRules.withUsersNyu("#猫", 50000))
        assertEquals("#猫 #1000users入り", SearchRules.withUsersNyu("#猫 #1000users入り", 1000))
        assertEquals("#猫 #1000USERS入り", SearchRules.withUsersNyu("#猫 #1000USERS入り", 1000))
        assertEquals("#500users入り", SearchRules.withUsersNyu("  ", 500))
        val parsed = SearchQuery.parse(SearchRules.withUsersNyu("猫", 10000))
        assertTrue(parsed.isMixed)
        assertEquals(listOf("10000users入り"), parsed.tags)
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
}
