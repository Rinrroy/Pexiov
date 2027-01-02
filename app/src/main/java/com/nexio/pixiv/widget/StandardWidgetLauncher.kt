package com.nexio.pixiv.widget

import com.nexio.pixiv.R
import com.nexio.pixiv.data.PrefsKeys

/** 标准安卓桌面（非小米 miuiWidget）可选的小组件尺寸，每个尺寸对应一个独立 AppWidgetProvider。 */
internal enum class StandardWidgetVariant(
    val providerClass: Class<out StandardRankingWidgetProvider>,
    val style: WidgetStyle,
    val titleRes: Int,
    val summaryRes: Int,
    /** 小米桌面一键添加的待确认记录键（与小米专属小部件分开存）。 */
    val pendingKey: String,
) {
    COMPACT(
        RankingWidgetProvider::class.java,
        WidgetStyle.SMALL,
        R.string.small_2_2,
        R.string.full_cover_with_bottom_title,
        PrefsKeys.STANDARD_PIN_COMPACT,
    ),
    WIDE(
        RankingWideWidgetProvider::class.java,
        WidgetStyle.WIDE,
        R.string.wide_4_2,
        R.string.cover_left_title_artist_update,
        PrefsKeys.STANDARD_PIN_WIDE,
    ),
    LARGE(
        RankingLargeWidgetProvider::class.java,
        WidgetStyle.LARGE,
        R.string.large_4_4_2_4,
        R.string.full_bleed_cover_with_larger,
        PrefsKeys.STANDARD_PIN_LARGE,
    ),
}

/** 标准桌面一键添加小组件走哪条路径。 */
internal enum class WidgetPinRoute {
    /** 小米桌面：走 miui INSTALL_WIDGET 私有广播，保留原有路径。 */
    MIUI_BROADCAST,

    /** 非小米标准桌面：走系统 requestPinAppWidget。 */
    SYSTEM_PIN,

    /** 系统接口不可用：不调用系统弹窗，直接展示手动添加步骤。 */
    MANUAL_GUIDE,
}

/** 系统 requestPinAppWidget 调用后的落点。 */
internal enum class WidgetPinOutcome {
    /** 系统已受理；确认弹窗能否正常响应由桌面决定。 */
    REQUESTED,

    /** 桌面不支持或调用失败：展示手动添加步骤。 */
    MANUAL_GUIDE,
}

internal fun standardPinRoute(isMiuiLauncher: Boolean, isRequestPinSupported: Boolean): WidgetPinRoute = when {
    isMiuiLauncher -> WidgetPinRoute.MIUI_BROADCAST
    isRequestPinSupported -> WidgetPinRoute.SYSTEM_PIN
    else -> WidgetPinRoute.MANUAL_GUIDE
}

internal fun systemPinOutcome(isRequestPinSupported: Boolean, requestAccepted: Boolean): WidgetPinOutcome =
    if (isRequestPinSupported && requestAccepted) WidgetPinOutcome.REQUESTED else WidgetPinOutcome.MANUAL_GUIDE
