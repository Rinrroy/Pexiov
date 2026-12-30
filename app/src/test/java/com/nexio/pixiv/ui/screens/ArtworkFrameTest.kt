package com.nexio.pixiv.ui.screens

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class ArtworkFrameTest {
    @Test
    fun frameFollowsTheCurrentImage() {
        assertEquals(480.dp, artworkFrameHeight(360.dp, 600.dp, 0.75f))
        assertEquals(270.dp, artworkFrameHeight(360.dp, 600.dp, 2f))
    }

    @Test
    fun tallAndWideWorksFitTheWindow() {
        assertEquals(620.dp, artworkFrameHeight(360.dp, 620.dp, 0.1f))
        assertEquals(270.dp, artworkFrameHeight(360.dp, 620.dp, 5f))
        assertEquals(100.dp, artworkFrameHeight(720.dp, 100.dp, 0.7f))
    }

    @Test
    fun missingDimensionsUseAPortraitFrame() {
        listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY).forEach { ratio ->
            assertEquals(500.dp, artworkFrameHeight(350.dp, 620.dp, ratio))
        }
    }
}
