package com.nexio.pixiv.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaTextLayoutTest {
    private fun layout(text: String, vertical: Boolean, along: Float = 40f, across: Float = 50f) =
        layoutMangaText(text, vertical, along, across, 10f) { it.codePointCount(0, it.length).toFloat() }

    @Test
    fun balancesShortFinalLinesInBothDirections() {
        for (vertical in listOf(true, false)) {
            val result = checkNotNull(layout("一二三四五六七八九", vertical))
            assertEquals(listOf("一二三", "四五六", "七八九"), result.lines)
            assertEquals(10f, result.size, .001f)
        }
    }

    @Test
    fun keepsPunctuationWithNeighbours() {
        for (vertical in listOf(true, false)) {
            val result = checkNotNull(layout("好啊「你好」，世界！", vertical))
            assertEquals("好啊「你好」，世界！", result.lines.joinToString(""))
            assertTrue(result.lines.none { it.first() in "」，！" || it.last() == '「' })
            assertTrue(result.lines.all { it.length * result.size <= 40.001f })
        }
    }

    @Test
    fun respectsWordsAndExplicitParagraphs() {
        val result = checkNotNull(layout("  Good   day!\r\n\nHello world  ", false, 90f))
        assertEquals(listOf("Good day!", "Hello", "world"), result.lines)
    }

    @Test
    fun shrinksForCrossAxisAndKeepsSurrogatePairsWhole() {
        val result = checkNotNull(layout("𠀀\n𠀁\n𠀂", true, 80f, 20f))
        assertEquals(listOf("𠀀", "𠀁", "𠀂"), result.lines)
        assertEquals(20f / 3.44f, result.size, .001f)
    }

    @Test
    fun boundsWorkOnLongInputAndSignalsTruncation() {
        val result = checkNotNull(layout("𠀀".repeat(50000), true))
        assertEquals("𠀀".repeat(255) + "…", result.lines.joinToString(""))
        assertTrue(result.size > 0f)
    }

    @Test
    fun verticalQuotesAndLongRuns() {
        assertEquals(listOf("「好」"), layout("“好”", true)?.lines)
        assertEquals(listOf("“好”"), layout("“好”", false)?.lines)
        val text = "a".repeat(65)
        val result = checkNotNull(layout(text, false, 40f, 80f))
        assertEquals(text, result.lines.joinToString(""))
        assertTrue(result.lines.all { it.length * result.size <= 40.001f })
    }

    @Test
    fun rejectsEmptyAndInvalidInput() {
        assertNull(layout(" \n\t", true))
        assertNull(layout("字", true, along = 0f))
        assertNull(layout("字", true, across = Float.NaN))
    }
}
