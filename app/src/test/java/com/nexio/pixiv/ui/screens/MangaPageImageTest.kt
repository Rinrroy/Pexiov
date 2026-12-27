package com.nexio.pixiv.ui.screens

import coil.size.Dimension
import coil.size.Size
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaPageImageTest {
    @Test
    fun keepsNativeDecoderForSmallOrUnreadableHeaders() {
        assertNull(letteringDecodeSize(-1, -1))
        assertNull(letteringDecodeSize(0, 3000))
        assertNull(letteringDecodeSize(540, 900))
        assertNull(letteringDecodeSize(1500, 2000))
    }

    @Test
    fun keepsFullOriginalResolutionInReaderUpToSixteenMegapixels() {
        assertNull(readerDecodeSize(-1, -1))
        assertNull(readerDecodeSize(2400, 3200))
        assertNull(readerDecodeSize(3000, 4500))
        assertNull(readerDecodeSize(1200, 12000))
        assertNull(readerDecodeSize(4000, 4000))
    }

    @Test
    fun capsExtremeMonsterScansWithinReaderCacheBudget() {
        for ((w, h) in listOf(4001 to 4000, 5000 to 7000, 90000 to 120000, 1 to Int.MAX_VALUE)) {
            val size = requireNotNull(readerDecodeSize(w, h))
            val width = (size.width as Dimension.Pixels).px
            val height = (size.height as Dimension.Pixels).px
            assertTrue(width in 1..w && height in 1..h)
            assertTrue(width.toLong() * height <= MaxReaderPixels)
        }
    }

    @Test
    fun scalesPortraitAndLandscapeSymmetrically() {
        assertEquals(Size(1500, 2000), letteringDecodeSize(3000, 4000))
        assertEquals(Size(2000, 1500), letteringDecodeSize(4000, 3000))
    }

    @Test
    fun boundsPixelWorkBeforeAllocatingEvenForLargeHeaders() {
        for ((w, h) in listOf(1501 to 2000, 2011 to 3719, 4096 to 4096, 90000 to 120000, 1 to Int.MAX_VALUE)) {
            val size = requireNotNull(letteringDecodeSize(w, h))
            val width = (size.width as Dimension.Pixels).px
            val height = (size.height as Dimension.Pixels).px
            assertTrue(width in 1..w && height in 1..h)
            assertTrue(width.toLong() * height <= 3_000_000L)
            assertTrue(abs(width.toDouble() / w - height.toDouble() / h) <= 1.0 / minOf(w, h))
        }
    }
}
