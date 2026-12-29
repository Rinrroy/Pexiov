package com.nexio.pixiv.ui.screens

import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

/** 画廊入场转场浮层预览尺寸：只缩小不放大、保持宽高比，且不超过屏幕包围盒（issue #65）。 */
class TransitionPreviewSizeTest {

    @Test
    fun oversizedMasterShrinksIntoTargetBounds() {
        // 3:4 原图放进 1080x2400 屏幕包围盒：应缩到 1080x1440，而不是原尺寸解码。
        assertEquals(
            IntSize(1080, 1440),
            transitionPreviewSize(srcW = 3000, srcH = 4000, maxW = 1080, maxH = 2400),
        )
        // 16:9 横图放进竖屏包围盒
        assertEquals(
            IntSize(1080, 608),
            transitionPreviewSize(srcW = 1920, srcH = 1080, maxW = 1080, maxH = 2400),
        )
    }

    @Test
    fun largeOriginalAndLongMangaFitTheWindow() {
        assertEquals(IntSize(1080, 1266), transitionPreviewSize(3744, 4388, 1080, 2400))
        assertEquals(IntSize(240, 2400), transitionPreviewSize(1000, 10000, 1080, 2400))
    }

    @Test
    fun smallerImageIsNeverUpscaled() {
        assertEquals(
            IntSize(500, 800),
            transitionPreviewSize(srcW = 500, srcH = 800, maxW = 1080, maxH = 2400),
        )
    }

    @Test
    fun invalidBoundsFallbackSafely() {
        assertEquals(
            IntSize.Zero,
            transitionPreviewSize(srcW = 0, srcH = 1000, maxW = 1080, maxH = 2400),
        )
        assertEquals(
            IntSize(2000, 1000),
            transitionPreviewSize(srcW = 2000, srcH = 1000, maxW = 0, maxH = 0),
        )
    }
}
