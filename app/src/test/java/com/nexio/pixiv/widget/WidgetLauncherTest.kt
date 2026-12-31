package com.nexio.pixiv.widget

import com.nexio.pixiv.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 纯 JVM 单测：标准桌面多尺寸 provider 的路由、尺寸映射与添加回退决策。 */
class WidgetLauncherTest {
    @Test
    fun standardPinRoute_keepsMiuiBroadcast_andUsesSystemPinOnStandardLauncher() {
        assertEquals(WidgetPinRoute.MIUI_BROADCAST, standardPinRoute(isMiuiLauncher = true, isRequestPinSupported = true))
        assertEquals(WidgetPinRoute.MIUI_BROADCAST, standardPinRoute(isMiuiLauncher = true, isRequestPinSupported = false))
        assertEquals(WidgetPinRoute.SYSTEM_PIN, standardPinRoute(isMiuiLauncher = false, isRequestPinSupported = true))
        assertEquals(WidgetPinRoute.MANUAL_GUIDE, standardPinRoute(isMiuiLauncher = false, isRequestPinSupported = false))
    }

    @Test
    fun systemPinOutcome_fallsBackToManualGuide_whenUnsupportedOrRejected() {
        assertEquals(WidgetPinOutcome.REQUESTED, systemPinOutcome(isRequestPinSupported = true, requestAccepted = true))
        assertEquals(WidgetPinOutcome.MANUAL_GUIDE, systemPinOutcome(isRequestPinSupported = true, requestAccepted = false))
        assertEquals(WidgetPinOutcome.MANUAL_GUIDE, systemPinOutcome(isRequestPinSupported = false, requestAccepted = true))
        assertEquals(WidgetPinOutcome.MANUAL_GUIDE, systemPinOutcome(isRequestPinSupported = false, requestAccepted = false))
    }

    @Test
    fun standardVariants_mapToIndependentProvidersAndStyles() {
        assertEquals(StandardWidgetVariant.values().toList(), StandardWidgetVariant.entries)
        assertEquals(RankingWidgetProvider::class.java, StandardWidgetVariant.COMPACT.providerClass)
        assertEquals(WidgetStyle.SMALL, StandardWidgetVariant.COMPACT.style)
        assertEquals(R.string.small_2_2, StandardWidgetVariant.COMPACT.titleRes)
        assertEquals(R.string.full_cover_with_bottom_title, StandardWidgetVariant.COMPACT.summaryRes)

        assertEquals(RankingWideWidgetProvider::class.java, StandardWidgetVariant.WIDE.providerClass)
        assertEquals(WidgetStyle.WIDE, StandardWidgetVariant.WIDE.style)
        assertEquals(R.string.wide_4_2, StandardWidgetVariant.WIDE.titleRes)
        assertEquals(R.string.cover_left_title_artist_update, StandardWidgetVariant.WIDE.summaryRes)

        assertEquals(RankingLargeWidgetProvider::class.java, StandardWidgetVariant.LARGE.providerClass)
        assertEquals(WidgetStyle.LARGE, StandardWidgetVariant.LARGE.style)
        assertEquals(R.string.large_4_4_2_4, StandardWidgetVariant.LARGE.titleRes)
        assertEquals(R.string.full_bleed_cover_with_larger, StandardWidgetVariant.LARGE.summaryRes)

        val providers = StandardWidgetVariant.entries.map { it.providerClass }
        assertEquals(providers.size, providers.toSet().size)
    }

    @Test
    fun defaultStyleFor_mapsStandardAndXiaomiProviders_andKeepsExistingXiaomiMapping() {
        assertEquals(WidgetStyle.SMALL, RankingWidget.defaultStyleFor(RankingWidgetProvider::class.java.name))
        assertEquals(WidgetStyle.WIDE, RankingWidget.defaultStyleFor(RankingWideWidgetProvider::class.java.name))
        assertEquals(WidgetStyle.LARGE, RankingWidget.defaultStyleFor(RankingLargeWidgetProvider::class.java.name))

        assertEquals(WidgetStyle.SMALL, RankingWidget.defaultStyleFor(XiaomiRankingCompactWidgetProvider::class.java.name))
        assertEquals(WidgetStyle.WIDE, RankingWidget.defaultStyleFor(XiaomiRankingWideWidgetProvider::class.java.name))
        assertEquals(WidgetStyle.LARGE, RankingWidget.defaultStyleFor(XiaomiRankingLargeWidgetProvider::class.java.name))

        assertEquals(WidgetStyle.SMALL, RankingWidget.defaultStyleFor(null))
        assertEquals(WidgetStyle.SMALL, RankingWidget.defaultStyleFor("com.example.UnknownProvider"))
    }

    @Test
    fun styleForWithDefault_usesProviderDefaultOnlyWhenOptionsAreMissing() {
        assertEquals(WidgetStyle.WIDE, RankingWidget.styleFor(WidgetStyle.WIDE, minWidthDp = 0, minHeightDp = 0))
        assertEquals(WidgetStyle.WIDE, RankingWidget.styleFor(WidgetStyle.WIDE, minWidthDp = 250, minHeightDp = 0))
        assertEquals(WidgetStyle.LARGE, RankingWidget.styleFor(WidgetStyle.LARGE, minWidthDp = 0, minHeightDp = 250))
        assertEquals(WidgetStyle.SMALL, RankingWidget.styleFor(WidgetStyle.SMALL, minWidthDp = -1, minHeightDp = -1))

        // options 已回报时按实际尺寸挑版式；缩小后的宽/大组件可回落到小版式
        assertEquals(WidgetStyle.WIDE, RankingWidget.styleFor(WidgetStyle.WIDE, minWidthDp = 250, minHeightDp = 110))
        assertEquals(WidgetStyle.LARGE, RankingWidget.styleFor(WidgetStyle.LARGE, minWidthDp = 250, minHeightDp = 250))
        assertEquals(WidgetStyle.SMALL, RankingWidget.styleFor(WidgetStyle.WIDE, minWidthDp = 110, minHeightDp = 110))
        assertEquals(WidgetStyle.SMALL, RankingWidget.styleFor(WidgetStyle.SMALL, minWidthDp = 110, minHeightDp = 110))
    }

    @Test
    fun standardLauncherTargetSizes_resolveToExpectedStyles() {
        val compact = RankingWidget.defaultStyleFor(RankingWidgetProvider::class.java.name)
        val wide = RankingWidget.defaultStyleFor(RankingWideWidgetProvider::class.java.name)
        val large = RankingWidget.defaultStyleFor(RankingLargeWidgetProvider::class.java.name)
        assertEquals(WidgetStyle.SMALL, RankingWidget.styleFor(compact, minWidthDp = 110, minHeightDp = 110))
        assertEquals(WidgetStyle.WIDE, RankingWidget.styleFor(wide, minWidthDp = 250, minHeightDp = 110))
        assertEquals(WidgetStyle.LARGE, RankingWidget.styleFor(large, minWidthDp = 250, minHeightDp = 250))
        // 大尺寸拉宽到 4×2 比例时仍应走宽版，避免裁切或文字溢出
        assertEquals(WidgetStyle.WIDE, RankingWidget.styleFor(large, minWidthDp = 250, minHeightDp = 110))
        assertNotEquals(compact.name, wide.name)
        assertNotEquals(wide.name, large.name)
    }

    @Test
    fun fallbackDrawingSizes_matchEachStyle() {
        assertEquals(150, RankingWidget.fallbackWidthDp(WidgetStyle.SMALL))
        assertEquals(150, RankingWidget.fallbackHeightDp(WidgetStyle.SMALL))
        assertEquals(300, RankingWidget.fallbackWidthDp(WidgetStyle.WIDE))
        assertEquals(140, RankingWidget.fallbackHeightDp(WidgetStyle.WIDE))
        assertEquals(250, RankingWidget.fallbackWidthDp(WidgetStyle.LARGE))
        assertEquals(250, RankingWidget.fallbackHeightDp(WidgetStyle.LARGE))
    }

    @Test
    fun rankingWidgetProviders_includeStandardSizesAndKeepAllXiaomiProviders() {
        val providers = RankingWidget.providers
        assertEquals(6, providers.size)
        assertTrue(providers.contains(RankingWidgetProvider::class.java))
        assertTrue(providers.contains(RankingWideWidgetProvider::class.java))
        assertTrue(providers.contains(RankingLargeWidgetProvider::class.java))
        assertTrue(providers.contains(XiaomiRankingCompactWidgetProvider::class.java))
        assertTrue(providers.contains(XiaomiRankingWideWidgetProvider::class.java))
        assertTrue(providers.contains(XiaomiRankingLargeWidgetProvider::class.java))
    }
}
