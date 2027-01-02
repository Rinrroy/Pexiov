package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 选页下载的范围输入解析。 */
class PageRangeTest {
    @Test
    fun parsesRangesAndMixedLists() {
        assertEquals(setOf(1, 2, 3, 4), parsePageRange("2-5", 10))
        assertEquals(setOf(0, 2, 4, 5, 6, 7), parsePageRange("1,3,5-8", 10))
        assertEquals(setOf(3), parsePageRange(" 4 ", 10))
        assertEquals(setOf(0, 1, 2), parsePageRange("1，2、3", 10))
        assertEquals(setOf(1, 2), parsePageRange("２－３", 10))
        assertEquals(setOf(0, 1, 2), parsePageRange("1 - 3", 10))
        assertEquals(setOf(0, 2, 3, 4), parsePageRange("1, 3 - 5", 10))
    }

    @Test
    fun rejectsEmptyOutOfRangeAndMalformedInput() {
        assertNull(parsePageRange("", 10))
        assertNull(parsePageRange("   ", 10))
        assertNull(parsePageRange("0", 10))
        assertNull(parsePageRange("11", 10))
        assertNull(parsePageRange("2-11", 10))
        assertNull(parsePageRange("5-2", 10))
        assertNull(parsePageRange("3-1,2", 4))
        assertNull(parsePageRange("1-2-3", 10))
        assertNull(parsePageRange("abc", 10))
        assertEquals(setOf(0), parsePageRange("1,", 10))
        assertNull(parsePageRange("2-5", 0))
    }
}
