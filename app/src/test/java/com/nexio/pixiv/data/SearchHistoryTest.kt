package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchHistoryTest {
    @Test
    fun addKeepsNewestFirstAndDedupes() {
        val items = listOf("b", "c")
        assertEquals(listOf("a", "b", "c"), SearchHistoryItems.add(items, "a"))
        assertEquals(listOf("c", "b"), SearchHistoryItems.add(items, "c"))
    }

    @Test
    fun addTrimsAndIgnoresBlankWords() {
        assertEquals(listOf("a"), SearchHistoryItems.add(emptyList(), "  a  "))
        assertNull(SearchHistoryItems.add(emptyList(), "   "))
        assertNull(SearchHistoryItems.add(emptyList(), ""))
    }

    @Test
    fun addRespectsLimitOfThirty() {
        val full = (1..30).map { "w$it" }
        val next = SearchHistoryItems.add(full, "w0")!!
        assertEquals(30, next.size)
        assertEquals("w0", next.first())
        assertEquals("w29", next.last())
    }

    @Test
    fun addReportsNoChangeWhenAlreadyAtTop() {
        val items = listOf("a", "b")
        assertNull(SearchHistoryItems.add(items, "a"))
        assertEquals(listOf("a", "b"), items)
    }

    @Test
    fun removeDropsOneEntryAndReportsMissingOnes() {
        assertEquals(listOf("a"), SearchHistoryItems.remove(listOf("a", "b"), "b"))
        assertNull(SearchHistoryItems.remove(listOf("a", "b"), "z"))
        assertNull(SearchHistoryItems.remove(emptyList(), "a"))
    }

    @Test
    fun removeOnlyDropsExactMatch() {
        assertNull(SearchHistoryItems.remove(listOf("a", "b"), "B"))
    }
}
