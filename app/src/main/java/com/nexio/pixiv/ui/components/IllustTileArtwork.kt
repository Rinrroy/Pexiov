package com.nexio.pixiv.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.palette.graphics.Palette
import com.haooz.nexioui.theme.NexioTheme
import kotlin.math.abs

/** 卡片等待首张预览时的脉冲透明度。 */
@Composable
internal fun rememberTilePulse(): State<Float> =
    rememberInfiniteTransition(label = "tilePulse").animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 760, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "tilePulseAlpha",
    )

/** 卡片等待首张预览时的脉冲层：叠在占位底色上，只在绘制期读动画值。 */
@Composable
internal fun TilePulseOverlay(
    isDark: Boolean,
    pulse: State<Float>,
    modifier: Modifier = Modifier,
) {
    val maxAlpha = if (isDark) 0.55f else 0.75f
    Box(
        modifier = modifier
            .graphicsLayer { alpha = pulse.value * maxAlpha }
            .background(NexioTheme.colorScheme.surfaceContainerHighest),
    )
}

/**
 * 信息区底色：从封面取主色后做「低饱和 + 中明度」处理（不是系统莫奈取色）：
 * 色相沿用原图气质，饱和度收到 30% 以内、亮度提到 39%–45%，不再压成脏黑块；白字对比度仍够用。
 * 取不到主色时回落中性灰蓝。必须后台调用。
 */
internal fun dominantCardColor(bitmap: Bitmap): Color = runCatching {
    val dominant = Palette.from(bitmap)
        .maximumColorCount(8)
        .generate()
        .getDominantColor(Color(0xFF6B7280).toArgb())
    mutedCardColor(Color(dominant))
}.getOrDefault(Color(0xFF454C58))

/** 把任意颜色压成低饱和、中明度的卡片底色：keep 原色相，饱和度最多 30%，亮度 39–45%。 */
internal fun mutedCardColor(color: Color): Color {
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val lightness = (max + min) / 2f
    val delta = max - min
    val saturation = if (delta == 0f) 0f else delta / (1f - abs(2f * lightness - 1f))
    val hue = when {
        delta == 0f -> 0f
        max == r -> ((((g - b) / delta) % 6f) + 6f) % 6f
        max == g -> (b - r) / delta + 2f
        else -> (r - g) / delta + 4f
    } / 6f
    val outSaturation = (saturation * 0.42f).coerceIn(0.04f, 0.30f)
    val outLightness = (0.40f + (lightness - 0.5f) * 0.10f).coerceIn(0.39f, 0.45f)
    return hslToColor(hue.coerceIn(0f, 1f), outSaturation, outLightness)
}

/** HSL → Compose Color（h/s/l 均在 0..1）。 */
private fun hslToColor(h: Float, s: Float, l: Float): Color {
    val c = (1f - abs(2f * l - 1f)) * s
    val hp = h * 6f
    val x = c * (1f - abs(hp % 2f - 1f))
    val (r1, g1, b1) = when {
        hp < 1f -> Triple(c, x, 0f)
        hp < 2f -> Triple(x, c, 0f)
        hp < 3f -> Triple(0f, c, x)
        hp < 4f -> Triple(0f, x, c)
        hp < 5f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val m = l - c / 2f
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = 1f,
    )
}
