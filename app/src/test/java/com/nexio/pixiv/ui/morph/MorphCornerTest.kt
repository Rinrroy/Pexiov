package com.nexio.pixiv.ui.morph

import com.haooz.nexioui.window.ScreenCornerRadiiPx
import org.junit.Assert.assertEquals
import org.junit.Test

/** 一镜到底圆角单测：屏幕物理圆角读不到（0）时不能把过渡态缩成硬直角。 */
class MorphCornerTest {

    @Test
    fun zeroScreenRadiusKeepsStartCorner() {
        val screen = ScreenCornerRadiiPx.Zero
        val start = 75f
        // 展开进度任意处插值都不低于源卡片圆角
        listOf(0f, 0.5f, 1f).forEach { fraction ->
            val radius = screen.interpolateFrom(start, fraction).coerceAtLeast(start)
            assertEquals(start, radius.maxRadius, 0.001f)
        }
    }

    @Test
    fun measuredScreenRadiusIsNotClamped() {
        val screen = ScreenCornerRadiiPx.uniform(140f)
        val radius = screen.interpolateFrom(75f, 1f).coerceAtLeast(75f)
        assertEquals(140f, radius.maxRadius, 0.001f)
    }

    @Test
    fun coerceAtLeastAppliesPerCorner() {
        val radii = ScreenCornerRadiiPx(0f, 30f, 90f, 60f).coerceAtLeast(50f)
        assertEquals(50f, radii.topLeft, 0f)
        assertEquals(50f, radii.topRight, 0f)
        assertEquals(90f, radii.bottomRight, 0f)
        assertEquals(60f, radii.bottomLeft, 0f)
    }
}
