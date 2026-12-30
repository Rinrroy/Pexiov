package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaRepairTest : LocalizedTest() {
    private val first = MangaBox(291, 166, 343, 283)
    private val second = MangaBox(159, 254, 275, 371)
    private val hints = listOf(first, second)
    private val a = MangaBubble(first, "先绕城示众，", true, false)
    private val b = MangaBubble(second, "然后再处刑。", true, false)

    @Test
    fun partialResultsKeepSafeRowsAndResolveIds() {
        val raw = """[{"id":1,"text":"先绕城示众，"},null,{"box":[0,0,1000,1000],"text":"x"},
            {"id":2,"dir":"v","text":"然后再处刑。"},{"box":[0,0,-1,50],"text":"bad"},
            {"id":22,"text":"invalid"},{"id":1,"text":"重复"},{"id":2,"text":""}]"""
        assertEquals(listOf(a, b), MangaLettering.decode(raw, hints))
        assertThrows(TranslationFailure::class.java) { MangaLettering.decode(raw) }
    }

    @Test
    fun pageFourNestedAndDuplicateBoxesDoNotFailThePage() {
        val raw = listOf(
            MangaBox(627, 206, 922, 283),
            MangaBox(901, 206, 922, 280),
            MangaBox(36, 832, 461, 995),
            MangaBox(244, 917, 332, 945),
            MangaBox(652, 923, 680, 951),
            MangaBox(652, 923, 680, 951),
            MangaBox(506, 840, 605, 992),
            MangaBox(585, 931, 605, 992),
        )
        val entries = raw.map { a.copy(box = it) }
        val preferred = raw.filterIndexed { index, _ -> index % 2 == 1 }
        val result = MangaLettering.decode(MangaLettering.encode(entries), preferred)
        assertEquals(preferred, result.map { it.box })
        assertEquals(result, MangaLettering.decode(MangaLettering.encode(result)))
    }

    @Test
    fun splitCachedCombinedBoxPreservesPunctuationAndOrder() {
        val combined = a.copy(box = MangaBox(159, 166, 380, 397), text = a.text + b.text)
        assertEquals(listOf(a, b), MangaLettering.splitCombined(combined, hints.reversed()))
        assertEquals(emptyList<MangaBubble>(), MangaLettering.splitCombined(a, hints))
    }

    @Test
    fun supplementNeverReplacesSuccessfulText() {
        val additions = listOf(a.copy(text = "不应替换"), b, b)
        assertEquals(listOf(a, b), MangaLettering.merge(listOf(a), additions))
        assertEquals(listOf(a), MangaLettering.merge(listOf(a), emptyList()))
    }

    @Test
    fun offsetColumnsInOneBalloonSplitWithoutErasingOutline() {
        val width = 600
        val pixels = IntArray(width * 600) { 0xff555555.toInt() }
        fun fill(x: Int, y: Int, w: Int, h: Int, color: Int) {
            for (row in y until y + h) pixels.fill(color, row * width + x, row * width + x + w)
        }
        fill(80, 120, 110, 108, -1)
        fill(144, 60, 86, 102, -1)
        val expected = pixels.clone()
        for (x in listOf(100, 115, 130, 145, 167, 182)) {
            for (i in 0..5) {
                val y = (if (x <= 145) 133 else 79) + i * 13
                fill(x, y, 10, 3, 0xff000000.toInt())
                fill(x + 4, y, 2, 10, 0xff000000.toInt())
            }
        }
        val ink = MangaInk(pixels, width, 600)
        val boxes = ink.hints()
        assertEquals(2, boxes.size)
        assertFalse(boxes[0].conflicts(boxes[1]))
        val rows = boxes.map { a.copy(box = it) }
        val missing = ink.plan(rows.take(1))
        assertEquals(listOf(boxes.last()), missing.gaps)
        assertTrue(missing.incomplete)
        val complete = ink.plan(rows)
        assertFalse(complete.incomplete)
        val output = pixels.copyOf()
        complete.placed.forEach { ink.clean(it, output) }
        assertTrue(expected.contentEquals(output))
    }
}
