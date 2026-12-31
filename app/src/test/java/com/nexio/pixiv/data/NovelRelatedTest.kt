package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [NovelRelated] 的纯 JVM 单测：标签种子与相关度排序。 */
class NovelRelatedTest {

    private fun novel(
        id: Long,
        tags: List<String> = emptyList(),
        bookmarks: Int = 0,
        userId: Long = 100L + id,
    ) = Novel(
        id = id,
        title = "小说$id",
        userName = "作者$userId",
        userId = userId,
        description = "",
        tags = tags,
        textCount = 1000,
        bookmarkCount = bookmarks,
        coverUrl = "",
        createDate = "",
    )

    @Test
    fun pick_orders_by_shared_tags_then_bookmarks_and_drops_self_or_author() {
        val current = novel(1, tags = listOf("猫", "纯爱", "原创"), bookmarks = 999, userId = 10)
        val candidates = listOf(
            novel(2, tags = listOf("猫", "纯爱", "原创"), bookmarks = 5, userId = 20),
            novel(3, tags = listOf("猫"), bookmarks = 500, userId = 21),
            novel(4, tags = listOf("猫", "纯爱"), bookmarks = 500, userId = 22),
            novel(5, tags = listOf("原创"), bookmarks = 9999, userId = 23),
            novel(1, tags = listOf("猫", "纯爱"), bookmarks = 99999, userId = 24),
            novel(6, tags = listOf("猫", "纯爱"), bookmarks = 99999, userId = 10),
            novel(7, tags = listOf("无关"), bookmarks = 99999, userId = 25),
            novel(4, tags = listOf("猫", "纯爱"), bookmarks = 500, userId = 22),
            novel(8, tags = listOf("猫", "纯爱"), bookmarks = 500, userId = 26),
        )
        assertEquals(listOf(2L, 8L, 4L, 5L, 3L), NovelRelated.pick(current, candidates).map { it.id })
    }

    @Test
    fun pick_returns_empty_without_tags_or_limit() {
        val current = novel(1, tags = emptyList())
        assertTrue(NovelRelated.pick(current, listOf(novel(2, tags = listOf("猫")))).isEmpty())
        val withTags = novel(1, tags = listOf("猫"))
        assertTrue(NovelRelated.pick(withTags, listOf(novel(2, tags = listOf("猫"))), limit = 0).isEmpty())
        assertEquals(1, NovelRelated.pick(withTags, listOf(novel(2, tags = listOf("猫")))).size)
    }

    @Test
    fun seedTags_trims_dedupes_and_caps() {
        assertEquals(listOf("猫", "纯爱", "原创"), NovelRelated.seedTags(listOf(" 猫 ", "纯爱", "猫", "", "原创", "第四个")))
        assertTrue(NovelRelated.seedTags(emptyList()).isEmpty())
    }
}
