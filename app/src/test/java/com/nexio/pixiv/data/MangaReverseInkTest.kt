package com.nexio.pixiv.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaReverseInkTest {
    private val w = 600
    private val black = 0xff000000.toInt()
    private val texture = IntArray(w * w) { p ->
        val x = p % w
        val y = p / w
        when {
            x == 145 || x == 210 || x + y == 266 -> black
            (x + y) % 3 == 0 -> 0xff565656.toInt()
            else -> 0xff292929.toInt()
        }
    }

    private fun drawText(page: IntArray, left: Int, top: Int, horizontal: Boolean = false) {
        for (i in 0..5) {
            for (j in 0..1) {
                val x = left + if (horizontal) 11 * i else 14 * j
                val y = top + if (horizontal) 14 * j else 11 * i
                for (v in 0..8) {
                    for (u in 0..8) {
                        if (v == 1 || v == 6 || u == 4) page[(y + v) * w + x + u] = -1
                    }
                }
            }
        }
    }

    @Test
    fun whiteLettersOnScreentoneDoNotEraseTheDarkDrawing() {
        val pixels = texture.clone()
        drawText(pixels, 132, 70)
        val original = pixels.clone()
        val ink = MangaInk(pixels, w, w)
        val hints = ink.hints()
        assertEquals(1, hints.size)
        val output = original.clone()
        val row = MangaBubble(hints.single(), "白色对白", true, false)
        val patch = requireNotNull(ink.clean(row, output))
        assertEquals(-1, patch.ink)
        assertTrue(output.none { it == -1 })
        assertArrayEquals(original, pixels)
        for (i in output.indices) {
            if (original[i] != -1) assertEquals(original[i], output[i])
        }
    }

    @Test
    fun separatedWhiteGroupsAreRecoverableFromCacheOrGapFill() {
        val pixels = texture.clone()
        drawText(pixels, 160, 70)
        drawText(pixels, 108, 121)
        val ink = MangaInk(pixels, w, w)
        val boxes = ink.hints()
        assertEquals(2, boxes.size)
        val rows = boxes.map { MangaBubble(it, "测试", true, false) }
        assertEquals(boxes, ink.plan(emptyList()).gaps)
        assertEquals(listOf(boxes.last()), ink.plan(rows.take(1)).gaps)
        assertFalse(ink.plan(rows).incomplete)
    }

    @Test
    fun horizontalReversedTextAndPlainPaperCanShareAPage() {
        val pixels = texture.clone()
        drawText(pixels, 34, 300, horizontal = true)
        for (y in 240..399) pixels.fill(-1, y * w + 230, y * w + 410)
        val layer = IntArray(pixels.size)
        drawText(layer, 300, 301)
        for (i in layer.indices) if (layer[i] == -1) pixels[i] = black
        val ink = MangaInk(pixels, w, w)
        val patches = ink.hints().mapNotNull { ink.clean(MangaBubble(it, "字", true, false), null) }
        assertEquals(setOf(black, -1), patches.map { it.ink }.toSet())
    }

    @Test
    fun emptyScreenToneAndBrightPanelEdgesAreNotDialogue() {
        val page = texture.clone()
        for (y in 0 until w) page.fill(-1, y * w + 230, y * w + 237)
        for (x in 420..500 step 16) page[300 * w + x] = -1
        assertTrue(MangaInk(page, w, w).hints().isEmpty())
    }
}
