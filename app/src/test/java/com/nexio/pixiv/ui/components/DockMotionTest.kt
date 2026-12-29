package com.nexio.pixiv.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 形变会话中底栏让位 / 恢复绘制裁剪阈值：缩回或恢复到位即停画采样层与模糊层（issue #67）。 */
class DockMotionTest {

    @Test
    fun dockDrawsInFullVisualRange() {
        assertTrue(dockShouldDrawLayer(progress = 0f, blurPx = 0f, scale = 1f))
        assertTrue(dockShouldDrawLayer(progress = 0.4f, blurPx = 6f, scale = 0.95f))
        // 接近完全退场但仍有 >5% 可见度时继续绘制，避免提前闪隐
        val nearlyGone = (1f - DockBlurMinAlpha) - 0.01f
        assertTrue(dockShouldDrawLayer(progress = nearlyGone, blurPx = DockBlurRadiusPx, scale = DockExitScale))
    }

    @Test
    fun dockStopsDrawingBelowAlphaThresholdOrAfterHidden() {
        // progress >= 0.95（alpha < 0.05）几乎不可见，不再绘制模糊玻璃底栏
        assertFalse(
            dockShouldDrawLayer(
                progress = 1f - DockBlurMinAlpha + 0.01f,
                blurPx = DockBlurRadiusPx,
                scale = DockExitScale,
            ),
        )
        // progress = 1（morphDockHidden 后精确状态）直接停画
        assertFalse(dockShouldDrawLayer(progress = 1f, blurPx = DockBlurRadiusPx, scale = DockExitScale))
    }
}
