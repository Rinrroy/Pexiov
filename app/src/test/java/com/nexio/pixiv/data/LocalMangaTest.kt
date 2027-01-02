package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalMangaTest {
    @Test
    fun partialInkHintCannotShrinkACompleteOcrColumn() {
        val full = MangaBox(690, 440, 740, 806)
        val hints = listOf(MangaBox(694, 647, 742, 803))
        val rows = LocalManga.group(listOf(OcrLine(0, full, "今日はいい天気だね")), hints, false)
        val restored = MangaLettering.decode(MangaLettering.encode(rows))
        assertEquals(full, MangaLettering.align(restored, hints).single().box)
        assertTrue(restored.single().vertical)
    }

    @Test
    fun verticalColumnsReadRightToLeftAndRepairSkipsUnrelatedText() {
        val rows = LocalManga.group(
            listOf(
                OcrLine(1, MangaBox(300, 100, 330, 220), "会おう"),
                OcrLine(2, MangaBox(350, 100, 380, 220), "また"),
                OcrLine(3, MangaBox(30, 30, 60, 130), "別"),
            ),
            listOf(MangaBox(294, 95, 390, 230)),
            true,
        )
        assertEquals("また会おう", rows.single().text)
        assertEquals(MangaBox(300, 100, 380, 220), rows.single().box)
    }

    @Test
    fun horizontalBlocksRetainLineOrderAndIgnoreNumericNoise() {
        val rows = LocalManga.group(
            listOf(
                OcrLine(1, MangaBox(20, 160, 130, 190), "世界"),
                OcrLine(1, MangaBox(20, 120, 150, 150), "こんにちは"),
                OcrLine(2, MangaBox(10, 200, 150, 220), "057"),
            ),
            emptyList(),
            false,
        )
        assertEquals("こんにちは世界", rows.single().text)
    }
}
