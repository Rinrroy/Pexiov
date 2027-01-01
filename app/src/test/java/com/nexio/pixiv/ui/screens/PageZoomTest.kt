package com.nexio.pixiv.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 看图缩放页的纯规则单测：缩放范围、双击切换与位移夹取（放大后不能拖出图片边界）。 */
class PageZoomTest {

    private fun zoomed(scale: Float = 2f, ratio: Float = 0.5f): PageZoom = PageZoom().apply {
        this.ratio = ratio
        setViewport(IntSize(1000, 2000))
        zoomBy(scale)
    }

    @Test
    fun zoomIsClampedBetweenOneAndSix() {
        val zoom = PageZoom().apply { setViewport(IntSize(1000, 2000)) }
        zoom.zoomBy(0.5f)
        assertEquals(1f, zoom.scale, 0.0001f)
        assertFalse(zoom.zoomed)
        zoom.zoomBy(20f)
        assertEquals(6f, zoom.scale, 0.0001f)
        assertTrue(zoom.zoomed)
    }

    @Test
    fun doubleTapTogglesBetweenOneAndTwoAndHalf() {
        val zoom = PageZoom().apply { setViewport(IntSize(1000, 2000)) }
        zoom.toggleZoom()
        assertEquals(2.5f, zoom.scale, 0.0001f)
        zoom.toggleZoom()
        assertEquals(1f, zoom.scale, 0.0001f)
        assertEquals(Offset.Zero, zoom.offset)
    }

    @Test
    fun panIsClampedToDisplayedImageWhenZoomed() {
        // 竖向 FillWidth：视口 1000x2000、图比例 0.5 → 图片占满 1000x2000；2 倍时最多各移 500 / 1000
        val zoom = zoomed(scale = 2f, ratio = 0.5f)
        zoom.panBy(Offset(9999f, -9999f))
        assertEquals(500f, zoom.offset.x, 0.01f)
        assertEquals(-1000f, zoom.offset.y, 0.01f)
        zoom.panBy(Offset(-20000f, 20000f))
        assertEquals(-500f, zoom.offset.x, 0.01f)
        assertEquals(1000f, zoom.offset.y, 0.01f)
    }

    @Test
    fun panIsIgnoredWhenNotZoomed() {
        val zoom = PageZoom().apply {
            ratio = 0.5f
            setViewport(IntSize(1000, 2000))
        }
        zoom.panBy(Offset(120f, 80f))
        assertEquals(Offset.Zero, zoom.offset)
    }

    @Test
    fun fitLetterboxClampUsesDisplayedImageWidth() {
        // 横屏 Fit：视口 2000x1000、图比例 0.5 → 图片显示为 500x1000（左右黑边）；2 倍最多各移 250 / 500
        val zoom = PageZoom().apply {
            ratio = 0.5f
            setViewport(IntSize(2000, 1000))
            zoomBy(2f)
        }
        zoom.panBy(Offset(1000f, 1000f))
        assertEquals(250f, zoom.offset.x, 0.01f)
        assertEquals(500f, zoom.offset.y, 0.01f)
    }

    @Test
    fun fillWidthAnchorMatchesListPageWidthWithFitOverlay() {
        // 竖读长图（比例 0.5，屏 1000x2000）：列表里满宽 1000，Fit 里宽 1000… 同宽 → 锚 1
        assertEquals(1f, fillWidthAnchor(0.5f, IntSize(1000, 2000)), 0.001f)
        // 很长的图（0.3）：Fit 宽度 = 2000*0.3=600，列表满宽 1000 → 锚 1000/600
        assertEquals(1000f / 600f, fillWidthAnchor(0.3f, IntSize(1000, 2000)), 0.001f)
        // 横图（2.0）：Fit 宽度 = 1000（宽受限）→ 锚 1
        assertEquals(1f, fillWidthAnchor(2.0f, IntSize(1000, 2000)), 0.001f)
        // 视口无效时不放大
        assertEquals(1f, fillWidthAnchor(0.3f, IntSize(0, 0)), 0.001f)
    }

    @Test
    fun tapZoneSplitsEdgesFromCenter() {
        // 左三成上一页、右三成下一页、中间切顶栏
        assertEquals(ViewerTapZone.PREV, viewerTapZone(10f, 1000f, hasPrev = true, hasNext = true))
        assertEquals(ViewerTapZone.CHROME, viewerTapZone(500f, 1000f, hasPrev = true, hasNext = true))
        assertEquals(ViewerTapZone.NEXT, viewerTapZone(950f, 1000f, hasPrev = true, hasNext = true))
        // 边界：恰好 30% 与 70% 归中间
        assertEquals(ViewerTapZone.CHROME, viewerTapZone(300f, 1000f, hasPrev = true, hasNext = true))
        assertEquals(ViewerTapZone.CHROME, viewerTapZone(700f, 1000f, hasPrev = true, hasNext = true))
        // 首页点左边、末页点右边退回切顶栏；宽度无效也按切顶栏
        assertEquals(ViewerTapZone.CHROME, viewerTapZone(10f, 1000f, hasPrev = false, hasNext = true))
        assertEquals(ViewerTapZone.CHROME, viewerTapZone(950f, 1000f, hasPrev = true, hasNext = false))
        assertEquals(ViewerTapZone.CHROME, viewerTapZone(10f, 0f, hasPrev = true, hasNext = true))
    }

    @Test
    fun resetClearsScaleAndOffset() {
        val zoom = zoomed()
        zoom.panBy(Offset(100f, 100f))
        zoom.reset()
        assertEquals(1f, zoom.scale, 0.0001f)
        assertEquals(Offset.Zero, zoom.offset)
        assertFalse(zoom.zoomed)
    }
}
