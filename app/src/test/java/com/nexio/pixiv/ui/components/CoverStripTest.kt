package com.nexio.pixiv.ui.components

import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverStripTest {
    private fun blurCoverStrip(input: IntArray, width: Int, height: Int): IntArray {
        val buffer = CoverStripBlur(width, height)
        input.copyInto(buffer.pixels)
        return buffer.blur()
    }

    @Test
    fun reusedWorkspaceMatchesExactNeighborhoodMeansForEveryPixel() {
        val random = Random(7)
        for ((w, h) in listOf(1 to 1, 7 to 5, 24 to 30, 160 to 64)) {
            val buffer = CoverStripBlur(w, h)
            repeat(3) { pass ->
                val input = buffer.pixels
                for (i in input.indices) input[i] = if (pass == 1) -1 else random.nextInt()
                val expected = IntArray(w * h) { i ->
                    val x = i % w
                    val y = i / w
                    val radius = y * 12 / h
                    var r = 0
                    var g = 0
                    var b = 0
                    var count = 0
                    for (dy in maxOf(0, y - radius)..minOf(h - 1, y + radius)) {
                        for (dx in maxOf(0, x - radius)..minOf(w - 1, x + radius)) {
                            val color = input[dy * w + dx]
                            r += (color ushr 16) and 255
                            g += (color ushr 8) and 255
                            b += color and 255
                            count++
                        }
                    }
                    0xff000000.toInt() or ((r / count) shl 16) or ((g / count) shl 8) or (b / count)
                }
                assertArrayEquals(expected, buffer.blur())
            }
        }
    }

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
