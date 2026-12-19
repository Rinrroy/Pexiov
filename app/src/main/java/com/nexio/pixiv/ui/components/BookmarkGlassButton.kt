package com.nexio.pixiv.ui.components

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.haooz.nexioui.interaction.InteractiveHighlight
import com.haooz.nexioui.material.NexioGlassStyle
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.glass.BrightTone
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.ThemeFill
import com.haooz.softglass.glass.applySoftGlass
import com.haooz.softglass.shape.ContinuousCapsule
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

private const val BookmarkGlassKey = "PexiovBookmarkGlassButton"

private data class BookmarkDrag(
    val scaleX: Float,
    val scaleY: Float,
    val translationX: Float,
    val translationY: Float,
)

/** 与 NexioUI 玻璃圆钮相同的按压高光、拖动拉伸和阻尼位移；长按留给收藏编辑。 */
private fun bookmarkDrag(
    width: Float,
    height: Float,
    press: Float,
    offset: Offset,
    density: Float,
): BookmarkDrag {
    val h = height.coerceAtLeast(1f)
    val minDim = minOf(width, h).coerceAtLeast(1f)
    val pressedScale = 1f + 2.dp.value * density / h * press.coerceAtLeast(0f)
    val angle = atan2(offset.y, offset.x)
    return BookmarkDrag(
        scaleX = pressedScale + 0.012f * abs(cos(angle) * offset.x / minDim),
        scaleY = pressedScale + 0.012f * abs(sin(angle) * offset.y / minDim),
        translationX = minDim * tanh(0.032f * offset.x / minDim),
        translationY = minDim * tanh(0.032f * offset.y / minDim),
    )
}

@Composable
internal fun BookmarkGlassButton(
    icon: ImageVector,
    contentDescription: String,
    onClickLabel: String?,
    onClick: () -> Unit,
    onLongClickLabel: String?,
    onLongClick: (() -> Unit)?,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    buttonHeight: Dp = 42.dp,
    backdropAlpha: Float = 1f,
    shadowAlpha: Float = 1f,
    contentAlpha: Float = 1f,
    containerColor: Color = Color.Unspecified,
    performHapticFeedback: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val isLight = !NexioTheme.isDark
    val highlight = remember(scope) {
        InteractiveHighlight(
            animationScope = scope,
            isDark = { !isLight },
            radiusScale = { 1f },
        )
    }
    val resolvedColor = when {
        containerColor != Color.Unspecified -> containerColor
        isLight -> Color(0xFFFAFAFA).copy(alpha = NexioMaterial.glassSurfaceAlpha(0.76f, true))
        else -> NexioTheme.colorScheme.surfaceContainer.copy(alpha = NexioMaterial.glassSurfaceAlpha(0.84f, false))
    }
    val interaction = remember { MutableInteractionSource() }
    val shape: () -> Shape = remember { { ContinuousCapsule() } }
    val blurDp = NexioMaterial.glassBlurDp()
    val glassOn = NexioMaterial.glassEffectsEnabled()
    val style = NexioMaterial.chromeGlassStyle(
        base = NexioGlassStyle,
        isDark = !isLight,
        fill = ThemeFill,
        tone = BrightTone,
    )
    val effects: GlassEffectScope.() -> Unit = remember(blurDp, glassOn, style) {
        {
            if (glassOn) {
                blur(blurDp.dp.toPx())
                runtimeShaderEffect(
                    key = BookmarkGlassKey,
                    shaderString = SOFT_GLASS_LIVE_SHADER,
                    uniformShaderName = "content",
                ) {
                    applySoftGlass(style = style, width = size.width, height = size.height)
                }
            }
        }
    }
    val surface: DrawScope.() -> Unit = remember(resolvedColor) { { drawRect(resolvedColor) } }
    val iconTint = if (isLight) Color.Black.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.85f)
    val shadowColor = if (isLight) Color(0x12000000) else Color(0x20000000)

    Box(
        modifier = modifier
            .wrapContentSize()
            .size(buttonHeight)
            .graphicsLayer {
                val drag = bookmarkDrag(
                    width = size.width,
                    height = size.height,
                    press = highlight.pressProgress,
                    offset = highlight.offset,
                    density = density,
                )
                scaleX = drag.scaleX
                scaleY = drag.scaleY
                translationX = drag.translationX
                translationY = drag.translationY
            }
            .drawBehind {
                if (shadowAlpha <= 0.01f) return@drawBehind
                val blurRadius = 10f * density * shadowAlpha
                val spread = 2f * density * shadowAlpha
                val outer = size.minDimension / 2f + spread
                val inner = size.minDimension / 2f
                val path = Path().apply {
                    addOval(
                        androidx.compose.ui.geometry.Rect(center.x - outer, center.y - outer, center.x + outer, center.y + outer),
                        Path.Direction.Clockwise,
                    )
                    addOval(
                        androidx.compose.ui.geometry.Rect(center.x - inner, center.y - inner, center.x + inner, center.y + inner),
                        Path.Direction.CounterClockwise,
                    )
                }
                val paint = Paint().apply {
                    color = shadowColor.copy(alpha = (shadowColor.alpha * 3.2f).coerceAtMost(1f)).toArgb()
                    maskFilter = BlurMaskFilter(blurRadius.coerceAtLeast(0.1f), BlurMaskFilter.Blur.OUTER)
                }
                drawIntoCanvas { canvas -> canvas.nativeCanvas.drawPath(path.asAndroidPath(), paint) }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(buttonHeight)
                .drawBackdrop(
                    backdrop = backdrop,
                    shadow = null,
                    shape = shape,
                    effects = effects,
                    layerBlock = { alpha = backdropAlpha * contentAlpha },
                    onDrawSurface = if (glassOn) null else surface,
                )
                .zIndex(0f),
        )
        Box(
            modifier = Modifier
                .size(buttonHeight)
                .clip(ContinuousCapsule())
                .graphicsLayer { alpha = contentAlpha }
                .then(highlight.modifier)
                .then(highlight.gestureModifier)
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    hapticFeedbackEnabled = false,
                    onLongClickLabel = onLongClickLabel,
                    onLongClick = onLongClick?.let { action ->
                        {
                            if (performHapticFeedback) {
                                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            }
                            action()
                        }
                    },
                    onClickLabel = onClickLabel,
                    onClick = {
                        if (performHapticFeedback) {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        }
                        onClick()
                    },
                )
                .semantics { this.contentDescription = contentDescription }
                .zIndex(1f),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(23.dp),
                tint = iconTint,
            )
        }
    }
}
