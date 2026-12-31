package com.nexio.pixiv.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.material.NexioGlassStyle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.backdrop.shadow.glassShadow
import com.haooz.softglass.glass.BrightTone
import com.haooz.softglass.glass.CustomizeFill
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.ThemeFill
import com.haooz.softglass.glass.applySoftGlass
import com.haooz.softglass.shape.ContinuousCapsule
import com.nexio.pixiv.ui.glass.AppMaterialSettings

/** 吸顶玻璃胶囊投影：复用顶栏圆钮同一套 glassShadow（24dp 模糊、10% 黑、2dp 外扩）。 */
internal fun Modifier.capsuleGlassShadow(shape: Shape = ContinuousCapsule()): Modifier =
    glassShadow(
        binding = null,
        glassShape = { shape },
        radius = 24.dp,
        color = Color.Black.copy(alpha = 0.1f),
        offset = DpOffset.Zero,
        spread = 2.dp,
        padding = 36.dp,
    )

/** 吸顶时每个胶囊各自采样列表，选中项使用主题色。 */
@Composable
internal fun GlassCapsule(
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    tinted: Boolean = false,
    content: @Composable () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val isDark = NexioTheme.isDark
    val effectsOn = AppMaterialSettings.glassEffectsEnabled()
    val glassBlur = AppMaterialSettings.glassBlurDp()
    val glassStyle = AppMaterialSettings.chromeGlassStyle(
        base = NexioGlassStyle,
        isDark = isDark,
        fill = if (tinted) CustomizeFill(scheme.primary) else ThemeFill,
        tone = BrightTone,
    )
    val shape = remember { ContinuousCapsule() }
    val shapeBlock: () -> Shape = remember(shape) { { shape } }
    val effects: GlassEffectScope.() -> Unit = remember(effectsOn, glassBlur, glassStyle) {
        {
            if (effectsOn) {
                blur(glassBlur.dp.toPx())
                runtimeShaderEffect(
                    key = "TabPillGlass",
                    shaderString = SOFT_GLASS_LIVE_SHADER,
                    uniformShaderName = "content",
                ) {
                    applySoftGlass(style = glassStyle, width = size.width, height = size.height)
                }
            }
        }
    }
    val solidSurfaceColor = when {
        tinted -> scheme.primary
        !isDark -> Color.White.copy(alpha = AppMaterialSettings.solidSurfaceAlpha(0.6f))
        else -> Color(0xFF121212).copy(alpha = AppMaterialSettings.solidSurfaceAlpha(0.54f))
    }
    val solidSurface: DrawScope.() -> Unit = remember(solidSurfaceColor) {
        { drawRect(solidSurfaceColor) }
    }
    Box(
        modifier = modifier.drawBackdrop(
            backdrop = backdrop,
            shape = shapeBlock,
            effects = effects,
            shadow = null,
            onDrawSurface = if (effectsOn) null else solidSurface,
            melt = false,
        ),
        propagateMinConstraints = true,
    ) {
        content()
    }
}
