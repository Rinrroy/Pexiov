package com.nexio.pixiv.ui.glass

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

/**
 * 液态玻璃：vibrancy → blur → lens，顺序与 Backdrop 官方示例一致。
 *
 * 约束：
 * - [backdrop] 必须来自 `rememberLayerBackdrop()` + `Modifier.layerBackdrop()`。
 * - effects / shape / onDraw* 这些 lambda 参与 DrawBackdropNode 的 equals，必须 remember，
 *   否则每次重组都会让缓存失效。
 * - lens 只在 API 33+ 生效，31–32 只有模糊，更低版本退化成半透明色块。
 */
@Composable
fun Modifier.liquidGlass(
    backdrop: Backdrop,
    shape: Shape,
    blurRadius: Dp = 8.dp,
    refractionHeight: Dp = 12.dp,
    refractionAmount: Dp = 20.dp,
    surfaceColor: Color = Color.Unspecified,
    highlight: Highlight? = Highlight.Default,
    shadow: Shadow? = Shadow.Default,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
): Modifier {
    val shapeProvider: () -> Shape = remember(shape) { { shape } }

    val effects: BackdropEffectScope.() -> Unit = remember(blurRadius, refractionHeight, refractionAmount) {
        {
            vibrancy()
            blur(blurRadius.toPx())
            lens(refractionHeight.toPx(), refractionAmount.toPx())
        }
    }

    val hasSurface = surfaceColor != Color.Unspecified
    val surface: (DrawScope.() -> Unit)? = remember(surfaceColor, hasSurface) {
        if (hasSurface) {
            val color = surfaceColor
            { drawRect(color) }
        } else {
            null
        }
    }

    val highlightProvider: (() -> Highlight?)? = remember(highlight) {
        highlight?.let { h -> { h } }
    }
    val shadowProvider: (() -> Shadow?)? = remember(shadow) {
        shadow?.let { s -> { s } }
    }

    return this.drawBackdrop(
        backdrop = backdrop,
        shape = shapeProvider,
        effects = effects,
        highlight = highlightProvider,
        shadow = shadowProvider,
        layerBlock = layerBlock,
        onDrawSurface = surface,
    )
}
