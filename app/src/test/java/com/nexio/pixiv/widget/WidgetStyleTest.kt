package com.nexio.pixiv.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetStyleTest {
    @Test
    fun renderDownscaleKeepsRemoteViewsBitmapUnderLimit() {
        // 1440×480 的 4×2 卡：按面积缩到 16.5 万像素内，ARGB_8888 约 660KB
        val scale = RankingWidget.renderDownscale(1440f, 480f)
        val pixels = (1440f * scale) * (480f * scale)
        assertTrue(pixels <= 165_000f + 1f)
        assertEquals(1f, RankingWidget.renderDownscale(200f, 100f), 0.0001f)
    }

    @Test
    fun styleForPicksLayoutByWidgetSize() {
        assertEquals(WidgetStyle.SMALL, RankingWidget.styleFor(150, 150))
        assertEquals(WidgetStyle.SMALL, RankingWidget.styleFor(0, 0))
        assertEquals(WidgetStyle.WIDE, RankingWidget.styleFor(300, 150))
        assertEquals(WidgetStyle.WIDE, RankingWidget.styleFor(230, 130))
        assertEquals(WidgetStyle.LARGE, RankingWidget.styleFor(300, 300))
        assertEquals(WidgetStyle.LARGE, RankingWidget.styleFor(160, 300))
        assertEquals(WidgetStyle.WIDE, RankingWidget.styleFor(250, 180))
        // 很宽的 4×1 / 5×2 仍然走左右版
        assertEquals(WidgetStyle.WIDE, RankingWidget.styleFor(420, 110))
    }
}
