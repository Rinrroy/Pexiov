package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** 本地小说收藏的成员索引：新增、取消、移除后查询结果都要随列表立即更新。 */
class NovelFavoritesTest {
    private fun novel(id: Long, title: String = "标题$id") = Novel(
        id = id,
        title = title,
        userName = "作者",
        userId = 7L,
        description = "简介",
        tags = listOf("纯爱"),
        textCount = 1000,
        bookmarkCount = 12,
        coverUrl = "https://example.com/cover.jpg",
        createDate = "2026-12-27T00:00:00+09:00",
        content = "很长的正文".repeat(100),
    )

    @Test
    fun local_copy_keeps_rating_and_ai_type_and_reads_legacy_entries() {
        val work = novel(1).copy(xRestrict = 1, aiType = 2, content = "")
        assertEquals(listOf(work), NovelFavorites.decode(NovelFavorites.encode(listOf(work))))
        val legacy = NovelFavorites.decode("""[{"id":1}]""").single()
        assertEquals(0, legacy.xRestrict)
        assertEquals(0, legacy.aiType)
    }

    @Test
    fun toggle_updates_membership_and_strips_content_without_touching_other_favorites() {
        val first = novel(910000001L)
        val second = novel(910000002L)
        try {
            assertFalse(NovelFavorites.contains(first.id))

            assertTrue(NovelFavorites.toggle(first))
            assertEquals(listOf(first.id), NovelFavorites.items.map { it.id })
            assertTrue(NovelFavorites.contains(first.id))
            assertFalse(NovelFavorites.contains(second.id))
            assertEquals("", NovelFavorites.items.single().content)
            assertEquals(first.title, NovelFavorites.items.single().title)

            assertTrue(NovelFavorites.toggle(second))
            assertEquals(listOf(second.id, first.id), NovelFavorites.items.map { it.id })
            assertEquals("", NovelFavorites.items.first().content)
            assertTrue(NovelFavorites.contains(first.id))
            assertTrue(NovelFavorites.contains(second.id))
            assertFalse(NovelFavorites.contains(Long.MAX_VALUE))

            // 重复点已喜欢的作品（即使带入换过的标题和正文）只取消收藏，不新增也不替换旧条目。
            assertFalse(NovelFavorites.toggle(first.copy(title = "改过的标题")))
            assertEquals(listOf(second.id), NovelFavorites.items.map { it.id })
            assertFalse(NovelFavorites.contains(first.id))
            assertTrue(NovelFavorites.contains(second.id))

            assertTrue(NovelFavorites.toggle(first))
            assertEquals(listOf(first.id, second.id), NovelFavorites.items.map { it.id })
            assertTrue(NovelFavorites.contains(first.id))
        } finally {
            NovelFavorites.remove(first.id)
            NovelFavorites.remove(second.id)
        }
    }

    @Test
    fun remove_updates_membership_and_ignores_ids_not_favorited() {
        val kept = novel(910000011L)
        val removed = novel(910000012L)
        try {
            assertTrue(NovelFavorites.toggle(removed))
            assertTrue(NovelFavorites.toggle(kept))

            val before = NovelFavorites.items
            NovelFavorites.remove(910000099L)
            assertSame(before, NovelFavorites.items)
            assertTrue(NovelFavorites.contains(removed.id))

            NovelFavorites.remove(removed.id)
            assertEquals(listOf(kept.id), NovelFavorites.items.map { it.id })
            assertFalse(NovelFavorites.contains(removed.id))
            assertTrue(NovelFavorites.contains(kept.id))

            NovelFavorites.remove(removed.id)
            assertTrue(NovelFavorites.contains(kept.id))
            assertFalse(NovelFavorites.contains(removed.id))
        } finally {
            NovelFavorites.remove(kept.id)
            NovelFavorites.remove(removed.id)
        }
    }
}
