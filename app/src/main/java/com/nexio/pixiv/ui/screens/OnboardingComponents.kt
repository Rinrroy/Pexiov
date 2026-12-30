package com.nexio.pixiv.ui.screens

import androidx.annotation.RawRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.pressfeedback.SinkFeedback
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textbutton.TextButton
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberCanvasBackdrop
import com.haooz.softglass.melt.GlassMeltConfig
import com.haooz.softglass.melt.GlassMeltGroup
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.nexio.pixiv.R
import io.github.alexzhirkevich.compottie.Lottie
import io.github.alexzhirkevich.compottie.LottieCompositionSpec
import io.github.alexzhirkevich.compottie.rememberLottieComposition
import io.github.alexzhirkevich.compottie.rememberLottiePainter

private val CardTint = Color(0xD9FFFFFF)
private val CardRadius = 20.dp
private val CardShape = ContinuousRoundedRectangle(CardRadius)
internal val CardHeight = 60.dp
internal val CardGap = 8.dp

/** 各页沿用课程表的手机尺寸。小窗压缩留白，宽屏按相同的比例增加左右边距。 */
internal class GuideLayout(val screenWidth: Dp, val screenHeight: Dp, safe: PaddingValues) {
    val nav = safe.calculateBottomPadding()
    private val space = ((screenHeight - nav - 620.dp) / 128.dp).coerceIn(0f, 1f)
    val top = maxOf(lerp(8.dp, 46.dp, space), safe.calculateTopPadding())
    val bar = lerp(48.dp, 56.dp, space)
    val contentTop = top + bar
    val icon = lerp(42.dp, 70.dp, space)
    val titleHeight = lerp(54.dp, 96.dp, space)
    val gap = lerp(6.dp, 20.dp, space)
    val bottom = lerp(14.dp, 38.dp, space) + nav
    private val side = 28.dp + (screenWidth - 600.dp).coerceIn(0.dp, 600.dp) * 0.36f
    val width = (screenWidth - side * 2).coerceAtLeast(0.dp)
}

@Composable
internal fun GuideBackButton(layout: GuideLayout, backdrop: GlassBackdrop, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.padding(top = layout.top).fillMaxWidth().height(layout.bar)) {
        GlassMeltGroup(
            modifier = Modifier.align(Alignment.CenterStart).padding(start = 16.dp),
            config = GlassMeltConfig(enabled = false),
        ) {
            IconButton(
                onClick = onBack,
                backdrop = backdrop,
                icon = NexioIcons.ChevronBackward,
                contentDescription = OnboardingText.back,
                iconSize = 24.dp,
                iconOffset = DpOffset((-2).dp, 0.dp),
                iconTint = Color(0xE6000000),
                performHapticFeedback = false,
            )
        }
    }
}

// 顶部留白随正文滚动，遮罩固定从屏幕顶端延伸至顶栏下方 24dp。
internal fun Modifier.guideScroll(state: ScrollState, contentTop: Dp, enabled: Boolean = true) = graphicsLayer {
    compositingStrategy = if (state.canScrollBackward) CompositingStrategy.Offscreen else CompositingStrategy.Auto
}.drawWithCache {
    val edge = 24.dp.toPx()
    val fade = contentTop.toPx() + edge
    val brush = Brush.verticalGradient(listOf(Color.Black, Color.Transparent), endY = fade)
    onDrawWithContent {
        drawContent()
        if (state.canScrollBackward) {
            drawRect(
                brush,
                size = Size(size.width, fade),
                alpha = (state.value / edge).coerceAtMost(1f),
                blendMode = BlendMode.DstOut,
            )
        }
    }
}.verticalScroll(state, enabled = enabled).padding(top = contentTop)

// 渐隐覆盖滚动内容的末端，不额外占据正文高度。
private fun Modifier.footerFade() = drawWithCache {
    val fade = 24.dp.toPx()
    val brush = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0f), Color.White), startY = -fade, endY = 0f)
    onDrawBehind {
        drawRect(brush, topLeft = Offset(0f, -fade), size = Size(size.width, fade))
    }
}

@Composable
internal fun GuideFooter(
    layout: GuideLayout,
    enabled: Boolean,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
    finishBackdrop: GlassBackdrop? = null,
    consent: @Composable () -> Unit = {},
) {
    val finish = finishBackdrop != null
    Column(
        modifier.fillMaxWidth().then(if (finish) Modifier else Modifier.footerFade().background(Color.White))
            .padding(bottom = layout.bottom),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        consent()
        GlassMeltGroup(config = GlassMeltConfig(enabled = false)) {
            TextButton(
                text = if (finish) OnboardingText.start else OnboardingText.next,
                onClick = onContinue,
                enabled = enabled,
                backdrop = finishBackdrop ?: rememberCanvasBackdrop { drawRect(Color.White) },
                minHeight = 50.dp,
                fillColor = if (finish) Color.White else null,
                textColor = if (finish) Color.Black else null,
                modifier = Modifier.width(layout.width),
            )
        }
    }
}

@Composable
internal fun GuideTitle(title: String, modifier: Modifier = Modifier) {
    NexioText(
        text = title,
        color = Color(0xE6000000),
        fontSize = 32.sp,
        lineHeight = 42.sp,
        fontWeight = FontWeight.Medium,
        fontFamily = FontFamily.SansSerif,
        textAlign = TextAlign.Center,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
internal fun GuideAnimation(@RawRes resource: Int, modifier: Modifier, elapsed: (() -> Float)? = null) {
    val resources = LocalResources.current
    val animation by rememberLottieComposition(resource) {
        LottieCompositionSpec.JsonString(resources.openRawResource(resource).bufferedReader().use { it.readText() })
    }
    val clock = remember(resource) { Animatable(0f) }
    val duration = animation?.duration?.inWholeMilliseconds?.toInt() ?: 0
    LaunchedEffect(duration) {
        if (elapsed == null && duration > 0) clock.animateTo(1f, tween(duration, easing = LinearEasing))
    }
    val painter = rememberLottiePainter(
        composition = animation,
        progress = { if (elapsed == null || duration == 0) clock.value else (elapsed() / duration).coerceIn(0f, 1f) },
        clipToCompositionBounds = false,
    )
    Lottie(painter = painter, contentDescription = null, modifier = modifier)
}

@Composable
internal fun GuideChoice(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    onSelect: () -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = CardHeight).clip(CardShape)
            .selectable(
                selected = selected,
                interactionSource = remember { MutableInteractionSource() },
                indication = remember { SinkFeedback() },
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onSelect,
            )
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (icon != null) Icon(icon, null, tint = GuideAccent, modifier = Modifier.size(24.dp))
        NexioText(text, Modifier.weight(1f), color = Color(0xFF1A1A1A), fontSize = 17.sp)
        if (selected) Image(painterResource(R.drawable.onboarding_check), null, Modifier.size(20.dp))
    }
}

internal fun Modifier.guideGlass(buttonSize: Dp = 96.dp, progress: () -> Float = { 1f }) = drawWithCache {
    val diameter = buttonSize.toPx()
    val stroke = Stroke(0.7.dp.toPx())
    val inset = stroke.width / 2f
    val center = Offset(size.width / 2f, size.height / 2f)
    val light = Offset(diameter * 0.433f, diameter * 0.433f)
    val rim = Brush.linearGradient(listOf(Color.White.copy(alpha = 0.2f), Color.White), start = center - light, end = center + light)
    onDrawBehind {
        val t = progress()
        val w = diameter + (size.width - diameter) * t
        val h = diameter + (size.height - diameter) * t
        val r = diameter / 2f * (1f - t) + CardRadius.toPx() * t
        val topLeft = Offset(center.x - w / 2f, center.y - h / 2f)
        val tint = ButtonTint.copy(alpha = ButtonTint.alpha + (CardTint.alpha - ButtonTint.alpha) * t)
        drawRoundRect(tint, topLeft, Size(w, h), CornerRadius(r))
        drawRoundRect(
            brush = rim,
            topLeft = topLeft + Offset(inset, inset),
            size = Size(w - stroke.width, h - stroke.width),
            cornerRadius = CornerRadius(r - inset),
            style = stroke,
        )
    }
}
