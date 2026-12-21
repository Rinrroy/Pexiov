package com.nexio.pixiv.ui.theme

import android.os.Build
import androidx.compose.foundation.LocalIndication
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.haooz.nexioui.indication.NexioIndication
import com.haooz.nexioui.material.LocalMaterialNoneEnabled
import com.haooz.nexioui.material.LocalUseFakeProgressiveBlur
import com.haooz.nexioui.theme.NexioColorScheme
import com.haooz.nexioui.theme.NexioDarkColorScheme
import com.haooz.nexioui.theme.NexioLightColorScheme
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.SoftGlassTheme
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.ui.glass.AppMaterialSettings

/**
 * 主题统一走 NexioUI + SoftGlass（与 NexioSchedule 的 CourseScheduleTheme 同口径）：
 * - [SoftGlassTheme] 把材质 4 档（柔光 / 液态 / 磨砂 / 无材质）下发给所有 softglass 控件；
 * - [LocalMaterialNoneEnabled] / [LocalUseFakeProgressiveBlur] 让 NexioUI 的顶栏等控件跟随同一档位
 *   （无材质档退成渐变遮罩、渐进模糊切 COUI 两遍高斯）；
 * - [LocalIndication] 覆盖回 [NexioIndication]：NexioTheme 会把它换成水波纹，这里保证
 *   `Modifier.clickable` 仍是整块淡色按压反馈。
 * - 莫奈取色：Android 12+ 且开关打开时，用系统的壁纸动态色（Material You）覆盖语板主色，
 *   并告诉 NexioUI「当前是动态色」，它的弹层 / 底栏容器会跟着用容器色而不是固定色。
 */
@Composable
fun NexioPixivTheme(
    isDark: Boolean,
    content: @Composable () -> Unit,
) {
    val dynamic = AppSettings.monetColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val colorScheme = rememberColorScheme(isDark = isDark, dynamic = dynamic)
    val indicationColor = colorScheme.onBackground
    val indication = remember(indicationColor) { NexioIndication(color = indicationColor) }
    CompositionLocalProvider(
        LocalMaterialNoneEnabled provides AppMaterialSettings.isNoneTier(),
        LocalUseFakeProgressiveBlur provides AppMaterialSettings.progressiveBlurUseFake(),
    ) {
        SoftGlassTheme(
            level = AppMaterialSettings.glassLevel(),
            isDark = isDark,
        ) {
            NexioTheme(isDark = isDark, colorScheme = colorScheme, isDynamicColor = dynamic) {
                CompositionLocalProvider(
                    LocalIndication provides indication,
                    content = content,
                )
            }
        }
    }
}

/** 应用当前是否用深色：设置了主题模式就按模式来，跟随系统时再看系统深浅。 */
@Composable
fun isAppInDarkTheme(): Boolean {
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
    return AppSettings.themeMode.isDark(systemDark)
}

/** 深色跟随系统；开了莫奈取色就用壁纸色，否则用应用自带语板。 */
@Composable
fun rememberColorScheme(isDark: Boolean, dynamic: Boolean): NexioColorScheme {
    val context = LocalContext.current
    return remember(isDark, dynamic) {
        val base = if (isDark) NexioDarkColorScheme else NexioLightColorScheme
        if (!dynamic) {
            base
        } else {
            val material = if (isDark) {
                dynamicDarkColorScheme(context)
            } else {
                dynamicLightColorScheme(context)
            }
            base.fromMaterial(material)
        }
    }
}

/**
 * 把 Material3 的动态语板映射到 NexioUI 语板。
 * 只覆盖「会影响观感」的主色 / 容器色 / 文本色，禁用态与滑块派生色沿用 Nexio 原有值。
 */
private fun NexioColorScheme.fromMaterial(material: ColorScheme): NexioColorScheme = copy(
    primary = material.primary,
    onPrimary = material.onPrimary,
    primaryContainer = material.primaryContainer,
    onPrimaryContainer = material.onPrimaryContainer,
    background = material.background,
    onBackground = material.onBackground,
    surface = material.surface,
    onSurface = material.onSurface,
    surfaceVariant = material.surfaceVariant,
    onSurfaceVariant = material.onSurfaceVariant,
    onSurfaceVariantSummary = material.onSurfaceVariant,
    onSurfaceVariantActions = material.onSurfaceVariant,
    outline = material.outline,
    dividerLine = material.outlineVariant,
    secondary = material.secondary,
    onSecondary = material.onSecondary,
    secondaryVariant = material.secondary,
    onSecondaryVariant = material.onSurfaceVariant,
    secondaryContainer = material.secondaryContainer,
    onSecondaryContainer = material.onSecondaryContainer,
    tertiaryContainer = material.tertiaryContainer,
    onTertiaryContainer = material.onTertiaryContainer,
    onSurfaceSecondary = material.onSurfaceVariant,
    surfaceContainer = material.surfaceContainer,
    surfaceContainerHigh = material.surfaceContainerHigh,
    surfaceContainerHighest = material.surfaceContainerHighest,
    onSurfaceContainer = material.onSurface,
    onSurfaceContainerHigh = material.onSurface,
    onSurfaceContainerHighest = material.onSurface,
    error = material.error,
    disabledPrimaryButton = material.primary.copy(alpha = 0.38f),
    disabledPrimarySlider = material.primary.copy(alpha = 0.38f),
    disabledOnPrimaryButton = material.onPrimary.copy(alpha = 0.38f),
    disabledOnPrimary = material.onPrimary.copy(alpha = 0.38f),
    disabledSecondary = material.onSurface.copy(alpha = 0.38f),
    disabledOnSurface = material.onSurface.copy(alpha = 0.38f),
    disabledOnSecondaryVariant = material.onSurface.copy(alpha = 0.38f),
    sliderBackground = material.surfaceContainerHighest,
    sliderKeyPoint = material.primary,
    sliderKeyPointForeground = material.onPrimary,
)
