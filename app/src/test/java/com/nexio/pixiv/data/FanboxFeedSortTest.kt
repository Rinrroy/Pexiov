package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Test

/** [FanboxFollowing.sortFeed] 的纯 JVM 单测：去重、解析失败回落、时区等价与稳定排序。 */
class FanboxFeedSortTest {
    private fun post(id: String, publishedAt: String, title: String = id) = FanboxPost(
        id = id,
        creatorId = "creator",
        title = title,
        coverImageUrl = "",
        excerpt = "",
        publishedAt = publishedAt,
        feeRequired = 0,
        isRestricted = false,
        tags = emptyList(),
    )

    @Test
    fun sort_dedupes_by_id_and_orders_by_parsed_instant() {
        val items = listOf(
            post("old-duplicate", "2026-01-01T00:00:00Z", "keep-first"),
            post("offset", "2026-01-01T09:00:00+09:00"),
            post("same-instant", "2026-01-01T00:00:00Z"),
            post("newest", "2026-01-02T00:00:00+09:00", "first"),
            post("newest", "2099-01-01T00:00:00Z", "drop-duplicate"),
            post("older", "2025-12-31T23:59:59Z"),
        )
        val sorted = FanboxFollowing.sortFeed(items)
        assertEquals(listOf("newest", "old-duplicate", "offset", "same-instant", "older"), sorted.map { it.id })
        assertEquals("first", sorted.first().title)
        assertEquals("keep-first", sorted[1].title)
    }

    @Test
    fun sort_treats_invalid_or_missing_timestamp_as_epoch_and_keeps_equal_order() {
        val items = listOf(
            post("bad-first", "not-a-timestamp"),
            post("valid", "1970-01-01T00:00:00Z"),
            post("empty", ""),
            post("valid-plus-offset", "1970-01-01T00:00:00+00:00"),
        )
        assertEquals(listOf("bad-first", "valid", "empty", "valid-plus-offset"), FanboxFollowing.sortFeed(items).map { it.id })
        assertEquals(emptyList<FanboxPost>(), FanboxFollowing.sortFeed(emptyList()))
    }
}
