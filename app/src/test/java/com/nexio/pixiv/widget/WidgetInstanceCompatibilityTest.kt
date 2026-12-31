package com.nexio.pixiv.widget

import com.nexio.pixiv.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 兼容性单测：标准桌面多尺寸默认版式与按实例独立主图共用同一套渲染决策，互不覆盖。 */
class WidgetInstanceCompatibilityTest {
    private fun config(vararg pairs: Pair<Int, Long>): WidgetInstanceConfig = WidgetInstanceConfig(linkedMapOf(*pairs))

    @Test
    fun standardMultiSizeProvidersKeepTheirOwnDefaultTemplateAndLayout() {
        val expected = listOf(
            Triple(RankingWidgetProvider::class.java.name, WidgetStyle.SMALL, R.layout.widget_ranking_small),
            Triple(RankingWideWidgetProvider::class.java.name, WidgetStyle.WIDE, R.layout.widget_ranking_wide),
            Triple(RankingLargeWidgetProvider::class.java.name, WidgetStyle.LARGE, R.layout.widget_ranking_large),
        )
        expected.forEach { (provider, style, layout) ->
            val spec = RankingWidget.widgetRenderSpec(provider, minWidthDp = 0, minHeightDp = 0)
            assertEquals(WidgetRenderSpec(style, RankingWidget.fallbackWidthDp(style), RankingWidget.fallbackHeightDp(style)), spec)
            assertEquals(layout, RankingWidget.widgetLayoutRes(spec.style))
        }
    }

    @Test
    fun standardProviderDefaultSurvivesPartialOptionsAndResize() {
        val wide = RankingWidget.widgetRenderSpec(RankingWideWidgetProvider::class.java.name, 250, 0)
        assertEquals(WidgetRenderSpec(WidgetStyle.WIDE, 250, 140), wide)
        val large = RankingWidget.widgetRenderSpec(RankingLargeWidgetProvider::class.java.name, 0, 250)
        assertEquals(WidgetRenderSpec(WidgetStyle.LARGE, 250, 250), large)
        val resizedWide = RankingWidget.widgetRenderSpec(RankingWideWidgetProvider::class.java.name, 110, 110)
        assertEquals(WidgetRenderSpec(WidgetStyle.SMALL, 110, 110), resizedWide)
        assertEquals(R.layout.widget_ranking_small, RankingWidget.widgetLayoutRes(resizedWide.style))
        val stretchedLarge = RankingWidget.widgetRenderSpec(RankingLargeWidgetProvider::class.java.name, 250, 110)
        assertEquals(WidgetRenderSpec(WidgetStyle.WIDE, 250, 110), stretchedLarge)
        assertEquals(R.layout.widget_ranking_wide, RankingWidget.widgetLayoutRes(stretchedLarge.style))
    }

    @Test
    fun providerListStaysPairedWithDefaultStylesAndLayouts() {
        val expectedStyles = listOf(
            WidgetStyle.SMALL,
            WidgetStyle.WIDE,
            WidgetStyle.LARGE,
            WidgetStyle.SMALL,
            WidgetStyle.WIDE,
            WidgetStyle.LARGE,
        )
        assertEquals(expectedStyles, RankingWidget.providers.map { RankingWidget.defaultStyleFor(it.name) })
        assertEquals(
            listOf(
                R.layout.widget_ranking_small,
                R.layout.widget_ranking_wide,
                R.layout.widget_ranking_large,
                R.layout.widget_ranking_small,
                R.layout.widget_ranking_wide,
                R.layout.widget_ranking_large,
            ),
            expectedStyles.map { RankingWidget.widgetLayoutRes(it) },
        )
    }

    @Test
    fun instanceOverridesStayIndependentAcrossStandardMultiSizeProviders() {
        val config = config(11 to 900L, 22 to 901L, 33 to 902L)
        val widgets = listOf(
            Triple(11, RankingWideWidgetProvider::class.java.name, WidgetStyle.WIDE),
            Triple(22, RankingLargeWidgetProvider::class.java.name, WidgetStyle.LARGE),
            Triple(33, RankingWidgetProvider::class.java.name, WidgetStyle.SMALL),
        )
        val expectedPids = mapOf(11 to 900L, 22 to 901L, 33 to 902L)
        widgets.forEach { (widgetId, provider, style) ->
            assertEquals(style, RankingWidget.widgetRenderSpec(provider, 0, 0).style)
            val target = resolveWidgetCover(widgetId, config, defaultPid = 500L)
            assertTrue(target.hasOverride)
            assertEquals(expectedPids.getValue(widgetId), target.pid)
            assertEquals(widgetInstanceSnapshotPath(widgetId), target.snapshotPath)
            assertNotEquals(WIDGET_DEFAULT_SNAPSHOT_PATH, target.snapshotPath)
        }
        val paths = listOf(11, 22, 33).map(::widgetInstanceSnapshotPath)
        assertEquals(3, paths.toSet().size)
    }

    @Test
    fun sharedDefaultSnapshotSkipsOverriddenInstancesInMultiSizeProviders() {
        val config = config(11 to 900L, 22 to 901L)
        val widgets = listOf(
            Triple(11, RankingWideWidgetProvider::class.java.name, WidgetStyle.WIDE),
            Triple(22, RankingLargeWidgetProvider::class.java.name, WidgetStyle.LARGE),
            Triple(33, RankingWideWidgetProvider::class.java.name, WidgetStyle.WIDE),
            Triple(44, RankingLargeWidgetProvider::class.java.name, WidgetStyle.LARGE),
        )
        val defaultRendered = widgets.filter { !resolveWidgetCover(it.first, config, 500L).hasOverride }
        assertEquals(listOf(33, 44), defaultRendered.map { it.first })
        defaultRendered.forEach { (widgetId, provider, style) ->
            assertEquals(style, RankingWidget.widgetRenderSpec(provider, 0, 0).style)
            val target = resolveWidgetCover(widgetId, config, 500L)
            assertFalse(target.hasOverride)
            assertEquals(500L, target.pid)
            assertEquals(WIDGET_DEFAULT_SNAPSHOT_PATH, target.snapshotPath)
        }
    }

    @Test
    fun newStandardProvidersInheritLegacyDefaultUntilOwnPicked() {
        // 仅写过旧版 WIDGET_CUSTOM_PID 的用户升级后，未单独选择的新标准多尺寸组件继续跟随该默认主图。
        val config = config(11 to 900L)
        val wide = resolveWidgetCover(22, config, defaultPid = 500L)
        val large = resolveWidgetCover(33, config, defaultPid = 500L)
        assertFalse(wide.hasOverride)
        assertEquals(500L, wide.pid)
        assertEquals(WIDGET_DEFAULT_SNAPSHOT_PATH, wide.snapshotPath)
        assertEquals(wide.copy(widgetId = 33), large)
        val pickedLarge = config.withOverride(33, 902L)
        assertEquals(902L, resolveWidgetCover(33, pickedLarge, 500L).pid)
        assertEquals(500L, resolveWidgetCover(22, pickedLarge, 500L).pid)
        assertEquals(900L, resolveWidgetCover(11, pickedLarge, 500L).pid)
    }

    @Test
    fun resettingInstanceFallsBackToDefaultWhileKeepingProviderTemplate() {
        val cleared = config(11 to 900L).withoutOverride(11)
        val spec = RankingWidget.widgetRenderSpec(RankingWideWidgetProvider::class.java.name, 250, 110)
        assertEquals(WidgetRenderSpec(WidgetStyle.WIDE, 250, 110), spec)
        assertEquals(R.layout.widget_ranking_wide, RankingWidget.widgetLayoutRes(spec.style))
        val target = resolveWidgetCover(11, cleared, defaultPid = 500L)
        assertFalse(target.hasOverride)
        assertEquals(500L, target.pid)
        assertEquals(WIDGET_DEFAULT_SNAPSHOT_PATH, target.snapshotPath)
    }
}
