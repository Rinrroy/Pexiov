package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SeriesOrderTest {
    private fun summary(id: Long, date: String) = SeriesLatest(id, "t$id", date, 0, false)

    private fun novel(id: Long, order: Int?, date: String) = Novel(
        id = id, title = "n$id", userName = "u", userId = 1L, description = "", tags = emptyList(),
        textCount = 10, bookmarkCount = 0, coverUrl = "", createDate = date, seriesOrder = order,
    )

    private fun chapter(id: Long, order: Int?, date: String): SeriesChapter {
        val n = novel(id, order, date)
        return SeriesChapter(summary(id, date), novel = n)
    }

    @Test
    fun mangaDescendingApiOrderIsRestoredToAscendingBySeriesOrder() {
        val apiPage = listOf(
            chapter(30L, 3, "2026-03-03T00:00:00+09:00"),
            chapter(20L, 2, "2026-02-02T00:00:00+09:00"),
            chapter(10L, 1, "2026-01-01T00:00:00+09:00"),
        )
        assertEquals(listOf(10L, 20L, 30L), SeriesOrder.sortChapters(apiPage, ascending = true).map { it.summary.id })
        assertEquals(listOf(30L, 20L, 10L), SeriesOrder.sortChapters(apiPage, ascending = false).map { it.summary.id })
        assertEquals(20L, SeriesOrder.nextChapterChapters(apiPage, currentId = 10L)?.summary?.id)
        assertNull(SeriesOrder.prevChapterChapters(apiPage, currentId = 10L))
    }

    @Test
    fun missingOrdersFallBackToDateThenIdAndExplicitOrdersComeFirst() {
        val items = listOf(
            chapter(5L, null, "2026-05-05T00:00:00+09:00"),
            chapter(2L, 1, "2026-01-01T00:00:00+09:00"),
            chapter(8L, null, "2026-05-05T00:00:00+09:00"),
            chapter(1L, null, "2026-04-04T00:00:00+09:00"),
        )
        assertEquals(listOf(2L, 1L, 5L, 8L), SeriesOrder.sortChapters(items, ascending = true).map { it.summary.id })
    }

    @Test
    fun nextNovelWalksAdjacentChapterInReadingOrder() {
        val novels = listOf(
            novel(30L, 3, "2026-03-03T00:00:00+09:00"),
            novel(10L, 1, "2026-01-01T00:00:00+09:00"),
            novel(20L, 2, "2026-02-02T00:00:00+09:00"),
        )
        assertEquals(20L, SeriesOrder.nextNovel(novels, currentId = 10L, currentOrder = 1)?.id)
        assertEquals(30L, SeriesOrder.nextNovel(novels, currentId = 20L, currentOrder = 2)?.id)
        assertNull(SeriesOrder.nextNovel(novels, currentId = 30L, currentOrder = 3))
    }
}
