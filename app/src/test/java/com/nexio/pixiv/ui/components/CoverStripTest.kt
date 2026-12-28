package com.nexio.pixiv.ui.components

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverStripTest {
    @Test
    fun preservesSolidColorsEvenAtEdges() {
        val source = IntArray(72 * 32) { 0xff714fa3.toInt() }
        assertArrayEquals(source, blurCoverStrip(source, 72, 32))
        assertArrayEquals(intArrayOf(-1), blurCoverStrip(intArrayOf(-1), 1, 1))
    }

    @Test
    fun detailIsPreservedAtTheSeamAndSoftenedBelow() {
        val source = IntArray(72 * 32) { if (it % 72 < 36) 0xff000000.toInt() else -1 }
        val result = blurCoverStrip(source, 72, 32)
        assertArrayEquals(source.copyOf(72), result.copyOf(72))
        assertEquals(0, result[32] and 255)
        assertTrue((result[72 * 31 + 32] and 255) > (result[72 * 14 + 32] and 255))
        assertEquals(255, result.last() and 255)
    }
}
