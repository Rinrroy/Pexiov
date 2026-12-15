package com.nexio.pixiv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.haooz.nexioui.material.LocalMaterialNoneEnabled
import com.haooz.nexioui.material.LocalUseFakeProgressiveBlur
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.SoftGlassTheme
import com.nexio.pixiv.ui.glass.AppMaterialSettings

/**
 * 主题统一走 NexioUI + SoftGlass：
 * - [SoftGlassTheme] 把材质 4 档（柔光 / 液态 / 磨砂 / 无材质）下发给所有 softglass 控件；
 * - [LocalMaterialNoneEnabled] / [LocalUseFakeProgressiveBlur] 让 NexioUI 的顶栏等控件跟随同一档位
 *   （无材质档退成渐变遮罩、渐进模糊切 COUI 两遍高斯）。
 */
@Composable
fun NexioPixivTheme(
    isDark: Boolean,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalMaterialNoneEnabled provides AppMaterialSettings.isNoneTier(),
        LocalUseFakeProgressiveBlur provides AppMaterialSettings.progressiveBlurUseFake(),
    ) {
        SoftGlassTheme(
            level = AppMaterialSettings.glassLevel(),
            isDark = isDark,
        ) {
            NexioTheme(isDark = isDark, content = content)
        }
    }
}
