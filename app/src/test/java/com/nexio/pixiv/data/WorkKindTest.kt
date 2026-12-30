package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkKindTest {
    @Test
    fun eachVisualWorkBelongsToOneCategoryRegardlessOfPageCount() {
        val illustration = Illust(0, 1L, "Art", "A", 1L, listOf("漫画"), 100, 80, 0, "", pageCount = 30)
        val manga = illustration.copy(type = 1, pageCount = 1, tags = emptyList())
        val animation = illustration.copy(type = 2, pageCount = 1)
        val works = listOf(illustration, manga, animation)
        assertEquals(listOf(illustration, animation), works.filter { WorkKind.accepts(WorkKind.ILLUSTRATION, it) })
        assertEquals(listOf(manga), works.filter { WorkKind.accepts(WorkKind.MANGA, it) })
        assertEquals(emptyList<Illust>(), works.filter { WorkKind.accepts(WorkKind.NOVEL, it) })
    }

    @Test
    fun followingOrderPutsNovelFirstOnlyWhenEnabled() {
        assertEquals(listOf(WorkKind.ILLUSTRATION, WorkKind.MANGA, WorkKind.NOVEL), WorkKind.followingOrder(false))
        assertEquals(WorkKind.ILLUSTRATION, WorkKind.followingDefault(false))
        assertEquals(listOf(WorkKind.NOVEL, WorkKind.ILLUSTRATION, WorkKind.MANGA), WorkKind.followingOrder(true))
        assertEquals(WorkKind.NOVEL, WorkKind.followingDefault(true))
    }
}
