package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaColorTest {
    private val paper = 0xff9695b7.toInt()
    private val halo = 0xffffffff.toInt()
    private val ink = 0xff000000.toInt()

    /** 彩稿气泡：深色面板里的淡紫气泡，白描边连成一片包着黑字。 */
    private fun coloredPage(): IntArray {
        val w = 400
        val page = IntArray(w * w) { 0xff1d152c.toInt() }
        fun fill(l: Int, t: Int, r: Int, b: Int, color: Int) {
            for (y in t until b) page.fill(color, y * w + l, y * w + r)
        }
        fill(40, 40, 360, 360, paper)
        fill(110, 90, 290, 310, halo)
        // 3 列竖排黑字，占描边块约一成
        for (col in 0..2) {
            val x = 126 + col * 54
            for (row in 0..4) {
                val y = 110 + row * 38
                fill(x, y, x + 26, y + 5, ink)
                fill(x + 10, y, x + 15, y + 26, ink)
                fill(x, y + 21, x + 26, y + 26, ink)
                fill(x, y, x + 5, y + 26, ink)
            }
        }
        return page
    }

    @Test
    fun tintedBubbleWithWhiteHaloErasesTextToPaper() {
        val w = 400
        val page = coloredPage()
        val box = MangaBox(300, 250, 700, 750)
        val output = page.copyOf()
        val patch = MangaInk(page, w, w).clean(MangaBubble(box, "测试译文", true, false), output)
        assertNotNull(patch)
        assertEquals(ink, patch!!.ink)
        assertTrue("底色应是气泡的淡紫或字块的白色描边", patch.paper == paper || patch.paper == halo)
        // 框里的黑字已擦掉，面板与气泡外框保持原样
        for (y in 100 until 300) for (x in 120 until 280) assertTrue(output[y * w + x] != ink)
        assertEquals(page[0], output[0])
        assertEquals(paper, output[60 * w + 60])
        // 原数组不被改动
        assertEquals(halo, page[100 * w + 150])
    }

    @Test
    fun consecutiveBubblesDoNotSharePaperColors() {
        val w = 200
        val page = IntArray(w * w) { if (it % w < 100) paper else halo }
        for (x in listOf(32, 132)) {
            for (y in 60..70) page.fill(ink, y * w + x, y * w + x + 4)
        }
        val detector = MangaInk(page, w, w)
        for (left in listOf(100, 600, 100)) {
            val box = MangaBox(left, 250, left + 150, 400)
            val row = MangaBubble(box, "字", true, false)
            val output = page.copyOf()
            val patch = requireNotNull(detector.clean(row, output))
            val expected = if (left == 100) paper else halo
            assertEquals(expected, patch.paper)
            assertEquals(expected, output[65 * w + left / 5 + 12])
            assertEquals(ink, page[65 * w + left / 5 + 12])
        }
    }

    @Test
    fun darkPanelOutsideBubbleIsNeverTreatedAsPaper() {
        val w = 400
        val page = coloredPage()
        // 框住面板一角（不是字），没有可擦的字迹
        val output = page.copyOf()
        val patch = MangaInk(page, w, w).clean(MangaBubble(MangaBox(0, 0, 250, 250), "x", true, false), output)
        assertNull(patch)
        assertTrue(page.contentEquals(output))
    }

    @Test
    fun alignSnapsEachOffsetBubbleToItsOwnHint() {
        val first = MangaBox(100, 100, 200, 300)
        val second = MangaBox(500, 120, 600, 320)
        val a = MangaBubble(MangaBox(108, 108, 204, 296), "第一句", true, false)
        val b = MangaBubble(MangaBox(506, 126, 604, 314), "第二句", true, false)
        val aligned = MangaLettering.align(listOf(a, b), listOf(first, second))
        assertEquals(listOf(first, second), aligned.map { it.box })
        assertEquals(listOf("第一句", "第二句"), aligned.map { it.text })
    }

    @Test
    fun alignLeavesUnmatchedBubbleInPlace() {
        val hint = MangaBox(100, 100, 200, 300)
        val near = MangaBubble(MangaBox(104, 104, 202, 298), "贴着的", true, false)
        val far = MangaBubble(MangaBox(600, 100, 680, 300), "无关的", true, false)
        val aligned = MangaLettering.align(listOf(near, far), listOf(hint))
        assertEquals(listOf(hint, far.box), aligned.map { it.box })
        // 没有可对齐的字迹时原样返回
        assertEquals(listOf(far), MangaLettering.align(listOf(far), listOf(hint)))
        assertEquals(listOf(near), MangaLettering.align(listOf(near), emptyList()))
    }

    @Test
    fun alignPairsOneHintToOneBubbleWhenBoxesCompete() {
        val hint = MangaBox(100, 100, 200, 300)
        val closer = MangaBubble(MangaBox(104, 104, 202, 298), "更近的", true, false)
        val looser = MangaBubble(MangaBox(180, 104, 300, 298), "偏一点的", true, false)
        val aligned = MangaLettering.align(listOf(looser, closer), listOf(hint))
        assertEquals(hint, aligned[1].box)
        assertEquals(looser.box, aligned[0].box)
    }
}
