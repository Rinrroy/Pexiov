package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.material.NexioGlassStyle
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.glass.LiquidLens
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.SoftGlassStyle
import com.haooz.softglass.glass.applySoftGlassLive
import com.haooz.softglass.liquidClear
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.nexio.pixiv.ui.glass.AppMaterialSettings

/** 卡面玻璃圆角：与 NexioUI Card 默认圆角一致（20dp）。 */
val CardGlassCorner: Dp = 20.dp

/**
 * 卡片柔光玻璃（照搬 NexioSchedule 课卡口径）：
 * - 样式来自 [NexioGlassStyle]；液态档换位移场 + [liquidClear]，卡片小尺寸 lens 5/25dp，其余档不折射；
 * - 卡片画在 backdrop 录制层之外、采样脚下的白底采样层，不会采到自己递归崩溃；
 * - 无材质档 / 无 AGSL 着色 / 无采样层时退回实色 Card 表面。
 */
@Composable
private fun rememberCardGlassStyle(isDark: Boolean): SoftGlassStyle {
    val liquid = AppMaterialSettings.isLiquidTier()
    return remember(isDark, liquid) {
        val base = NexioGlassStyle.copy(
            cornerRadius = CardGlassCorner,
            liquidRefraction = liquid,
            liquidLens = LiquidLens(
                refractionHeight = 5.dp,
                refractionAmount = 25.dp,
            ),
            lightIntensity = 0.8f,
            lightOppositeIntensity = 0.45f,
            lightAngleRange = 1.78f,
            edgeLightFalloff = 0.86f,
        )
        if (liquid) base.liquidClear() else base
    }
}

/** 当前列表页给卡片用的玻璃采样层；null = 卡片走实色。 */
val LocalCardGlassBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

/** 当前子树里的卡片是否允许画玻璃（默认允许；录制副本里置 false，避免嵌套采样）。 */
val LocalCardGlassEnabled = staticCompositionLocalOf { true }

/**
 * 卡片采样层底下是否有"有内容"的背景（壁纸 / 图片）。
 * 与 Nexio 同口径：玻璃需要有内容的底可采才显形，纯色底上退回实色 Card；默认 false（主页无壁纸）。
 * 详情页等有封面图作背景的地方置 true。
 */
val LocalCardGlassHasContent = staticCompositionLocalOf { false }

/** 当前列表是否真的启用了卡片玻璃（无材质档 / 缺着色 / 无采样层 / 录制副本时 false）。 */
@Composable
fun isCardGlassActive(): Boolean =
    LocalCardGlassEnabled.current &&
        LocalCardGlassBackdrop.current != null &&
        AppMaterialSettings.glassEffectsEnabled() &&
        AppMaterialSettings.isCardGlassAvailable() &&
        // 与 Nexio 同口径：玻璃采不到有内容的背景（无壁纸 / 纯色底）时退回实色 Card，
        // 否则只是一层采纯色的半透明膜，看着像"透明"而不是材质
        LocalCardGlassHasContent.current

/**
 * 卡面玻璃 modifier：有采样层且玻璃可用时挂 [drawBackdrop]，否则返回 null 让调用方走普通 Card。
 */
@Composable
fun rememberCardGlassModifier(shape: Shape): Modifier? {
    if (!LocalCardGlassEnabled.current) return null
    if (!LocalCardGlassHasContent.current) return null
    val backdrop = LocalCardGlassBackdrop.current ?: return null
    if (!AppMaterialSettings.glassEffectsEnabled()) return null
    if (!AppMaterialSettings.isCardGlassAvailable()) return null

    val density = LocalDensity.current
    val isDark = NexioTheme.isDark
    val glassStyle = rememberCardGlassStyle(isDark)
    val glassBlur = AppMaterialSettings.glassBlurDp()
    val radiusPx = remember(density) { with(density) { CardGlassCorner.toPx() } }
    val shapeRef: () -> Shape = remember(shape) { { shape } }
    val effects: GlassEffectScope.() -> Unit = remember(backdrop, glassBlur, glassStyle, radiusPx) {
        {
            blur(glassBlur.dp.toPx())
            runtimeShaderEffect(
                key = "PexiovCardGlass_${size.width.toInt()}x${size.height.toInt()}_p${padding.toInt()}",
                shaderString = SOFT_GLASS_LIVE_SHADER,
                uniformShaderName = "content",
            ) {
                applySoftGlassLive(
                    style = glassStyle,
                    panelWidth = size.width,
                    panelHeight = size.height,
                    padding = padding,
                    radiusPx = radiusPx,
                )
            }
        }
    }
    // 卡面白膜：液态档再降一档（与上游 cardSurfaceAlpha 同口径，白膜会压平位移场）
    val surfaceColor = if (isDark) {
        Color(0xFF262626).copy(alpha = AppMaterialSettings.cardSurfaceAlpha(0.72f))
    } else {
        Color.White.copy(alpha = AppMaterialSettings.cardSurfaceAlpha(0.78f))
    }
    return remember(backdrop, shapeRef, effects, surfaceColor) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = shapeRef,
            effects = effects,
            shadow = null,
            onDrawSurface = { drawRect(surfaceColor) },
        )
    }
}

/**
 * 玻璃卡面容器：
 * - 玻璃可用时（[isCardGlassActive]）画 [drawBackdrop] + 白膜，点击走语义 + 轻触回调；
 * - 否则退回主题实色 Card 表面；
 * 内容区的按压反馈仍由内部组件自己负责（例如 IllustCard 的 Sink）。
 */
@Composable
fun GlassCardBox(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = CardGlassCorner,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = remember(cornerRadius) { ContinuousRoundedRectangle(cornerRadius) }
    val glassModifier = rememberCardGlassModifier(shape = shape)
    val containerColor = NexioTheme.colorScheme.surfaceContainer
    val surfaceModifier = if (glassModifier != null) {
        Modifier.clip(shape).then(glassModifier)
    } else {
        Modifier.clip(shape).background(containerColor)
    }
    Box(
        modifier = modifier
            .then(surfaceModifier)
            .then(
                if (onClick != null) {
                    Modifier
                        .semantics {
                            role = Role.Button
                            onClick {
                                onClick()
                                true
                            }
                        }
                        .pointerInput(onClick) { detectTapGestures { onClick() } }
                } else {
                    Modifier
                },
            )
            .padding(contentPadding),
    ) {
        content()
    }
}
