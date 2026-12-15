package com.nexio.pixiv.ui.theme

import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import com.haooz.nexioui.indication.NexioIndication
import com.haooz.nexioui.material.LocalMaterialNoneEnabled
import com.haooz.nexioui.material.LocalUseFakeProgressiveBlur
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.SoftGlassTheme
import com.nexio.pixiv.ui.glass.AppMaterialSettings

/**
 * 主题统一走 NexioUI + SoftGlass（与 NexioSchedule 的 CourseScheduleTheme 同口径）：
 * - [SoftGlassTheme] 把材质 4 档（柔光 / 液态 / 磨砂 / 无材质）下发给所有 softglass 控件；
 * - [LocalMaterialNoneEnabled] / [LocalUseFakeProgressiveBlur] 让 NexioUI 的顶栏等控件跟随同一档位
 *   （无材质档退成渐变遮罩、渐进模糊切 COUI 两遍高斯）；
 * - [LocalIndication] 覆盖回 [NexioIndication]：NexioTheme 会把它换成水波纹，这里保证
 *   `Modifier.clickable` 仍是整块淡色按压反馈。
 */
@Composable
fun NexioPixivTheme(
    isDark: Boolean,
    content: @Composable () -> Unit,
) {
    val indicationColor = NexioTheme.colorScheme.onBackground
    val indication = remember(indicationColor) { NexioIndication(color = indicationColor) }
    CompositionLocalProvider(
        LocalMaterialNoneEnabled provides AppMaterialSettings.isNoneTier(),
        LocalUseFakeProgressiveBlur provides AppMaterialSettings.progressiveBlurUseFake(),
    ) {
        SoftGlassTheme(
            level = AppMaterialSettings.glassLevel(),
            isDark = isDark,
        ) {
            NexioTheme(isDark = isDark) {
                CompositionLocalProvider(
                    LocalIndication provides indication,
                    content = content,
                )
            }
        }
    }
}
