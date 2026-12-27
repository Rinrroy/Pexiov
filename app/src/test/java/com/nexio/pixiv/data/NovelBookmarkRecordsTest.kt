package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class NovelBookmarkRecordsTest {
    private fun bm(
        id: String,
        novel: Long,
        block: Int,
        ts: Long,
    ) = ReaderBookmark(
        id = id,
        novelId = novel,
        blockIndex = block,
        paragraphIndex = 0,
        chapterTitle = "",
        excerpt = "",
        createdAt = ts,
    )

    @Test
    fun addReplacesSamePositionAndKeepsLimit() {
        val items = (1..85).map { bm("b$it", 1L, it, it.toLong()) }
        val added = NovelBookmarkRecords.add(
            items,
            bm("new", 1L, 999, 1000L),
        )
        assertEquals(80, added.size)
        assertEquals("new", added.first().id)
    }

    @Test
    fun addReturnsEqualListWhenExactDuplicate() {
        val items = listOf(bm("a", 1L, 1, 5L))
        val next = NovelBookmarkRecords.add(
            items,
            bm("a", 1L, 1, 5L),
        )
        assertEquals(items, next)
    }

    @Test
    fun removeDropsEntryAndReturnsOriginalWhenMissing() {
        val items = listOf(bm("a", 1L, 1, 1L), bm("b", 1L, 2, 2L))
        assertEquals(
            listOf(bm("b", 1L, 2, 2L)),
            NovelBookmarkRecords.remove(items, 1L, "a"),
        )
        assertEquals(
            items,
            NovelBookmarkRecords.remove(items, 1L, "z"),
        )
        assertEquals(
            emptyList<ReaderBookmark>(),
            NovelBookmarkRecords.remove(emptyList(), 1L, "a"),
        )
    }

    @Test
    fun removeOnlyAffectsMatchingNovel() {
        val items = listOf(bm("a", 1L, 1, 1L), bm("a", 2L, 1, 1L))
        assertEquals(
            listOf(bm("a", 2L, 1, 1L)),
            NovelBookmarkRecords.remove(items, 1L, "a"),
        )
    }
}
