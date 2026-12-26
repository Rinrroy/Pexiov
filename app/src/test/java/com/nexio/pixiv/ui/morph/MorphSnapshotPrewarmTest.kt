package com.nexio.pixiv.ui.morph

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MorphSnapshotPrewarmTest {
    @Test
    fun keepsThreeMegapixelFloorForSmallOrUninitializedViewports() {
        val floor = 3L * 1024 * 1024
        assertEquals(floor, MorphSnapshotPrewarm.maxPoolPixels(0L))
        assertEquals(floor, MorphSnapshotPrewarm.maxCardPixels(0L))
        assertEquals(floor, MorphSnapshotPrewarm.maxPoolPixels(720L * 1560))
        assertEquals(floor, MorphSnapshotPrewarm.maxCardPixels(720L * 1560))
    }

    @Test
    fun scalesPoolAndCardBudgetsWithHighResolutionViewports() {
        for ((w, h) in listOf(1080 to 2400, 1260 to 2800, 1440 to 3200)) {
            val viewport = w.toLong() * h
            val pool = MorphSnapshotPrewarm.maxPoolPixels(viewport)
            val card = MorphSnapshotPrewarm.maxCardPixels(viewport)
            assertEquals(viewport * 2L, pool)
            assertEquals(viewport * 3L / 2L, card)
            // 两列瀑布流四张竖卡总面积约 1.2~1.5 屏，单列长卡约 1.0~1.3 屏，都应落在动态预算内。
            val twoColumnCard = (w / 2L) * (h * 3L / 5L)
            assertTrue(twoColumnCard * 4L <= pool)
            assertTrue(twoColumnCard <= card)
        }
    }
}
