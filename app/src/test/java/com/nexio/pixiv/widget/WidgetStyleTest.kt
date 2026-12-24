package com.nexio.pixiv.widget

import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetStyleTest {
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
