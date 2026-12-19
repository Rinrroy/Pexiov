package com.nexio.pixiv.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MangaLetteringTest {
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
}
