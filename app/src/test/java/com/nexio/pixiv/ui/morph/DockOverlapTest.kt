package com.nexio.pixiv.ui.morph

import androidx.compose.ui.geometry.Rect
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 一镜到底底栏重叠检测：卡片与底栏胶囊 / 搜索圆钮有交集才算「压在底栏上」。 */
class DockOverlapTest {

    @After
    fun tearDown() {
        BottomDockBounds.clearAll()
    }

    @Test
    fun overlappingCardTriggersFullDockExit() {
        BottomDockBounds.put("home_dock", Rect(100f, 2900f, 1340f, 3100f))
        // 卡片下半截压在底栏位置上
        assertTrue(BottomDockBounds.overlaps(Rect(80f, 2700f, 700f, 3000f)))
        // 整张卡片在底栏后面
        assertTrue(BottomDockBounds.overlaps(Rect(200f, 2950f, 500f, 3150f)))
    }

    @Test
    fun cardAwayFromDockDoesNotTrigger() {
        BottomDockBounds.put("home_dock", Rect(100f, 2900f, 1340f, 3100f))
        // 底栏上方留缝的卡片
        assertFalse(BottomDockBounds.overlaps(Rect(80f, 2500f, 700f, 2890f)))
        // 与底栏同一高度但在横向范围外
        assertFalse(BottomDockBounds.overlaps(Rect(1400f, 2900f, 1430f, 3100f)))
        // 没有任何底栏登记（如底栏已撤下）时不误判
        BottomDockBounds.clear("home_dock")
        assertFalse(BottomDockBounds.overlaps(Rect(80f, 2700f, 700f, 3000f)))
    }

    @Test
    fun landscapePillAndSearchAreSeparateRects() {
        BottomDockBounds.put("home_dock", Rect(40f, 2900f, 400f, 3060f))
        BottomDockBounds.put("home_dock_search", Rect(1320f, 2900f, 1400f, 3060f))
        assertTrue(BottomDockBounds.overlaps(Rect(300f, 2800f, 500f, 3000f)))
        assertTrue(BottomDockBounds.overlaps(Rect(1300f, 2800f, 1440f, 2950f)))
        // 两块中间的卡片不算重叠
        assertFalse(BottomDockBounds.overlaps(Rect(600f, 2800f, 900f, 3000f)))
    }

    @Test
    fun emptyRectIsIgnored() {
        BottomDockBounds.put("home_dock", Rect(100f, 2900f, 1340f, 3100f))
        BottomDockBounds.put("home_dock", Rect(10f, 10f, 10f, 10f))
        assertFalse(BottomDockBounds.overlaps(Rect(10f, 10f, 60f, 60f)))
    }
}
