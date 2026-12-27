package com.nexio.pixiv.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MangaLetteringTest : LocalizedTest() {
    @get:Rule val folder = TemporaryFolder()

    private val sample = MangaBubble(MangaBox(110, 150, 195, 335), "早上好！", true, false)

    @Test
    fun roundTripAndNormalizedCoordinates() {
        val json = """[{"box":[0.11,0.15,0.195,0.335],"dir":"v","text":"早上好！"}]"""
        assertEquals(listOf(sample), MangaLettering.decode("```json\n$json\n```"))
        assertEquals(listOf(sample), MangaLettering.decode(MangaLettering.encode(listOf(sample))))
        assertEquals(emptyList<MangaBubble>(), MangaLettering.decode("[]"))
    }

    @Test
    fun unsafeBoxesAndPlainTextAreNeverPainted() {
        for (invalid in listOf("旧译文", "[] extra", "[{}]")) {
            assertThrows(TranslationFailure::class.java) { MangaLettering.decode(invalid) }
        }
        for (box in listOf("0,0,1000,1000", "300,300,120,420", "-12,80,30,200", "10,20,99,1040")) {
            assertThrows(TranslationFailure::class.java) { MangaLettering.decode("""[{"box":[$box],"text":"a"}]""") }
        }
    }

    @Test
    fun correctsOffsetWithoutMovingUnrelatedBlocks() {
        val box = MangaBox(100, 145, 180, 310)
        val other = sample.copy(box = MangaBox(480, 200, 520, 460))
        assertEquals(listOf(sample.copy(box = box), other), MangaLettering.align(listOf(sample, other), listOf(box)))
    }

    @Test
    fun clearGlyphsLeavesBorderAndSourceIntactOnTintedAndDarkPaper() {
        for (color in listOf(-1, 0xffffeebb.toInt(), 0xff000000.toInt())) {
            val ink = if (color == 0xff000000.toInt()) -1 else 0xff000000.toInt()
            val page = IntArray(200 * 200) { color }
            for (x in 0 until 200) page[24 * 200 + x] = ink
            val expected = page.copyOf()
            for (x in 25..32) for (y in 34..42) page[y * 200 + x] = ink
            val original = page.copyOf()
            val output = page.copyOf()
            val patch = MangaInk(page, 200, 200).clean(sample, output)
            assertNotNull(patch)
            assertArrayEquals(expected, output)
            assertArrayEquals(original, page)
        }
    }

    @Test
    fun renderBufferSurvivesFurtherPageScansAndDoesNotChangeSource() {
        val original = IntArray(200 * 200) { -1 }
        for (x in 25..32) for (y in 34..42) original[y * 200 + x] = 0xff000000.toInt()
        val page = original.copyOf()
        val ink = MangaInk(page, 200, 200)
        val plan = ink.plan(listOf(sample))
        assertEquals(listOf(sample), plan.placed)
        val output = ink.copyForRendering()
        assertArrayEquals(original, output)
        assertNotNull(ink.clean(sample, output))
        val second = ink.copyForRendering()
        assertEquals(plan, ink.plan(listOf(sample)))
        assertArrayEquals(IntArray(200 * 200) { -1 }, output)
        assertArrayEquals(original, second)
        assertArrayEquals(original, page)
    }

    @Test
    fun refusesBlankAndBusyAreas() {
        val blank = IntArray(40000) { -1 }
        assertNull(MangaInk(blank, 200, 200).clean(sample, blank.copyOf()))
        val busy = IntArray(40000) { it * 123457 }
        assertNull(MangaInk(busy, 200, 200).clean(sample, busy.copyOf()))
    }

    @Test
    fun separateCacheAndPerPageReplacement() {
        fun cache(prefix: String) = AiTranslationCache.open(folder.root, -123, "zh", "", listOf(prefix + "a", prefix + "b"))
        cache("").save(TranslationProgress(listOf("text", null)))
        val store = cache(MangaLettering.VERSION)
        assertNull(store.load())
        store.save(TranslationProgress(listOf("[]", "[]")))
        val json = MangaLettering.encode(listOf(sample))
        store.save(TranslationProgress(listOf(json, null)), replacePage = 0)
        assertEquals(listOf(json, "[]"), store.load()?.lines)
        assertEquals("text", cache("").load()?.lines?.first())
    }

    @Test
    fun highResLongStripTileCleaningErasesInkWhileKeepingNativeArtworkSharp() {
        val w = 1000
        val h = 4000
        val canvas = IntArray(w * h) { index ->
            val x = index % w
            val y = index / w
            // 顶部保留 1px 棋盘格高频细节，检验嵌字流程不会对整张条漫做降采样糊化。
            if (y < 400 && (x + y) and 1 == 0) 0xff222222.toInt() else -1
        }
        val expectedHeader = canvas.copyOfRange(0, w * 400)
        for (x in 210..236) {
            for (y in 860..910) canvas[y * w + x] = 0xff000000.toInt()
            for (y in 940..990) canvas[y * w + x] = 0xff000000.toInt()
        }

        val (planW, planH) = requireNotNull(inkPlanDimensions(w, h))
        assertTrue(planW.toLong() * planH <= MaxInkPlanPixels)
        val planInput = IntArray(planW * planH) { index ->
            val sx = (index % planW) * w / planW
            val sy = (index / planW) * h / planH
            canvas[sy * w + sx]
        }
        val bubble = MangaBubble(MangaBox(150, 200, 350, 280), "早上好！", true, false)
        val plan = MangaInk(planInput, planW, planH).plan(listOf(bubble))
        assertEquals(1, plan.placed.size)

        var peakTilePixels = 0
        val patches = cleanPlacedTiles(
            pageWidth = w,
            pageHeight = h,
            placed = plan.placed,
            readTile = { tile ->
                peakTilePixels = maxOf(peakTilePixels, tile.area)
                val out = IntArray(tile.area)
                for (row in 0 until tile.height) {
                    canvas.copyInto(out, row * tile.width, (tile.top + row) * w + tile.left, (tile.top + row) * w + tile.right)
                }
                out
            },
            writeTile = { tile, output ->
                for (row in 0 until tile.height) {
                    output.copyInto(canvas, (tile.top + row) * w + tile.left, row * tile.width, (row + 1) * tile.width)
                }
            },
        )
        assertEquals(1, patches.size)
        assertTrue(peakTilePixels in 1..500_000)
        for (x in 210..236) {
            for (y in 860..990) assertEquals(-1, canvas[y * w + x])
        }
        assertArrayEquals(expectedHeader, canvas.copyOfRange(0, w * 400))
    }

    @Test
    fun hintSampleSizeDownsamplesLargePagesWithinThreeMegapixels() {
        assertEquals(1, AiTranslator.hintSampleSize(1200, 1600))
        assertEquals(1, AiTranslator.hintSampleSize(1500, 2000))
        assertEquals(2, AiTranslator.hintSampleSize(2400, 3200))
        assertEquals(4, AiTranslator.hintSampleSize(1200, 12000))
        for ((w, h) in listOf(2400 to 3400, 1200 to 15000, 6000 to 8000)) {
            val sample = AiTranslator.hintSampleSize(w, h)
            assertTrue((w / sample).toLong() * (h / sample) <= MaxInkPlanPixels)
        }
    }
}
