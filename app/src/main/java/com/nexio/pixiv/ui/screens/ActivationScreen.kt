package com.nexio.pixiv.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberCanvasBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.glass.BrightLargeTone
import com.haooz.softglass.glass.NoneFill
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.ui.components.AppIcon
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.launch

// 入场节奏参考 NexioSchedule，字标和光场由 Pexiov 自行绘制。时钟只在图层/绘制阶段读取。
private const val INTRO_MS = 2150
private const val TRANSITION_MS = 780
private const val MORPH_MS = 390
private const val ROW_ENTER_MS = 240
private const val BACK_MS = 520
private const val FADE_MS = 1500
private val MorphCurve = CubicBezierEasing(0.35f, 0.55f, 0.4f, 1f)
private val SlideCurve = CubicBezierEasing(0.17f, 0.89f, 0.32f, 1f)
private val FadeCurve = CubicBezierEasing(0.32f, 0.94f, 0.6f, 1f)

private fun Float.segment(start: Int, duration: Int) = ((this - start) / duration).coerceIn(0f, 1f)

// 阻尼比 0.9 的弹簧阶跃响应，共享同一时钟，系统关闭动画时直接取终值。
private fun Float.rise(delay: Int, period: Int): Float {
    val t = (this - delay).coerceAtLeast(0f) * 6.283185f / period
    return (1f - exp(-0.9f * t) * (cos(0.43589f * t) + 2.06474f * sin(0.43589f * t))).coerceIn(0f, 1f)
}

internal class ActivationMotion(opened: Boolean, reduced: Boolean) {
    val intro = Animatable(if (opened || reduced) INTRO_MS.toFloat() else 0f)
    val page = Animatable(if (opened) TRANSITION_MS.toFloat() else 0f)
    val background = Animatable(if (opened) 0f else 1f)
    val brandEnter get() = intro.value.rise(300, 900)
    val buttonEnter get() = intro.value.rise(700, 780)
    val morph get() = MorphCurve.transform(page.value.segment(0, MORPH_MS))
    val showGlow by derivedStateOf { background.value > 0f }
    val showPage by derivedStateOf { page.value > 0f }
    val ready by derivedStateOf { page.value >= TRANSITION_MS }
    val morphing by derivedStateOf { page.value > 0f && page.value < MORPH_MS }
    val showButton by derivedStateOf { intro.value > 720f && page.value < 145f }
    var firstRow by mutableStateOf(Rect.Zero)
    var origin by mutableStateOf(Offset.Zero)

    fun Modifier.chrome(bottom: Boolean) = graphicsLayer {
        val progress = FadeCurve.transform(if (bottom) page.value.segment(300, 280) else page.value.segment(100, 200))
        alpha = progress
        translationY = (1f - progress) * (if (bottom) 26.dp else (-12).dp).toPx()
    }

    fun Modifier.header(height: Dp) = graphicsLayer {
        val progress = SlideCurve.transform(page.value.segment(235, 260))
        alpha = progress
        translationY = minOf(height * 0.06f, 36.dp).toPx() * (1f - progress)
    }

    // 圆钮先落到第一行，再依次显示其余选项。反向返回时同样不会穿过可见文字。
    fun Modifier.languageRow(index: Int): Modifier = if (index == 0) {
        onGloballyPositioned { firstRow = Rect(it.positionInRoot(), it.size.toSize()) }
            .graphicsLayer { alpha = morph.segmentFraction(0.9f, 1f) }
    } else {
        graphicsLayer {
            val t = page.value.segment(MORPH_MS + (index - 1) * 44, ROW_ENTER_MS)
            alpha = FadeCurve.transform(t)
            scaleX = 0.97f + 0.03f * SlideCurve.transform(t)
            scaleY = scaleX
            translationY = (1f - SlideCurve.transform(t)) * 8.dp.toPx()
        }
    }
}

private fun Float.segmentFraction(start: Float, end: Float) = ((this - start) / (end - start)).coerceIn(0f, 1f)

@Composable
internal fun ActivationScreen(
    opened: Boolean,
    onOpen: () -> Unit,
    firstRowColor: Color,
    content: @Composable BoxWithConstraintsScope.(ActivationMotion) -> Unit,
) {
    val reduced = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    val motion = remember { ActivationMotion(opened, reduced) }
    LaunchedEffect(reduced) {
        if (reduced) {
            motion.intro.snapTo(INTRO_MS.toFloat())
        } else if (motion.intro.value == 0f) {
            motion.intro.animateTo(INTRO_MS.toFloat(), tween(INTRO_MS, easing = LinearEasing))
        }
    }
    LaunchedEffect(opened, reduced) {
        val page = if (opened) TRANSITION_MS.toFloat() else 0f
        val background = if (opened) 0f else 1f
        if (reduced) {
            motion.page.snapTo(page)
            motion.background.snapTo(background)
        } else {
            val easing = if (opened) LinearEasing else FastOutSlowInEasing
            launch {
                if (motion.page.value != page) motion.page.animateTo(page, tween(if (opened) TRANSITION_MS else BACK_MS, easing = easing))
            }
            if (motion.background.value != background) {
                motion.background.animateTo(background, tween(if (opened) FADE_MS else BACK_MS, easing = easing))
            }
        }
    }

    // 仅背景录入玻璃层。字标、按钮和列表均为兄弟层，按钮永远不能采样自身。
    val backdrop = rememberLayerBackdrop()
    val glass = AppMaterialSettings.glassEffectsEnabled()
    if (motion.showGlow) {
        val recording = if (glass && motion.showButton) Modifier.layerBackdrop(backdrop) else Modifier
        ActivationGlow(motion, reduced, Modifier.fillMaxSize().graphicsLayer { alpha = motion.background.value }.then(recording))
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).onGloballyPositioned { motion.origin = it.positionInRoot() },
    ) {
        val diameter = minOf(96.dp, maxHeight * 0.22f, maxWidth * 0.32f).coerceAtLeast(48.dp)
        val bottom = minOf(148.dp, maxHeight * 0.195f).coerceAtLeast(diameter / 2)
        val dark = NexioTheme.isDark
        val ink = if (dark) Color(0xFFF0F7FF) else Color(0xFF142D40)
        val tint = if (dark) Color(0x80233752) else Color(0x6BFFFFFF)
        val height = maxHeight
        if (!motion.ready) {
            val size = minOf(98.dp, height * 0.215f, maxWidth * 0.26f)
            val typeSize = with(LocalDensity.current) { (size * 0.56f).toSp() }
            Column(
                modifier = Modifier.align(Alignment.Center).offset(y = height * -0.105f)
                    .then(if (opened) Modifier.clearAndSetSemantics { } else Modifier)
                    .graphicsLayer {
                        val exit = FadeCurve.transform(motion.page.value.segment(83, 280))
                        alpha = motion.brandEnter * (1f - exit)
                        scaleX = 0.848f + 0.152f * motion.brandEnter + 0.1f * exit
                        scaleY = scaleX
                        translationY = height.toPx() * 0.09f * (1f - motion.brandEnter) - 199.dp.toPx() * motion.page.value.rise(83, 800)
                        val blur = 14.dp.toPx() * exit
                        renderEffect = if (alpha > 0f && blur > 0.5f) BlurEffect(blur, blur) else null
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AppIcon(size, Modifier.continuousClip(size * 0.29f))
                NexioText(
                    "Pexiov",
                    Modifier.padding(top = size * 0.14f).semantics { heading() },
                    color = ink,
                    fontSize = typeSize,
                    letterSpacing = typeSize * -0.035f,
                    lineHeight = typeSize * 1.16f,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
        if (opened || motion.showPage) content(motion)
        if (motion.showButton) {
            val source = if (glass) backdrop else rememberCanvasBackdrop { drawRect(Color.Transparent) }
            ActivationButton(
                source,
                diameter,
                ink,
                tint,
                onOpen,
                motion.buttonEnter * (1f - motion.page.value.segment(0, 145)),
                Modifier.align(Alignment.BottomCenter).padding(bottom = bottom - diameter / 2)
                    .then(if (opened) Modifier.clearAndSetSemantics { } else Modifier)
                    .graphicsLayer {
                        // 只用图层缩放；淡入交给玻璃自己的 alpha，整层半透明会把玻璃效果打回方形。
                        scaleX = 0.8f + 0.2f * motion.buttonEnter
                        scaleY = scaleX
                    },
            )
        }
        if (motion.morphing) {
            Canvas(Modifier.fillMaxSize()) {
                val end = motion.firstRow.translate(-motion.origin)
                if (end.isEmpty) return@Canvas
                val start = Rect(Offset(center.x, size.height - bottom.toPx()), diameter.toPx() / 2f)
                val t = motion.morph
                val rect = lerp(start, end, t)
                val radius = start.height / 2f * (1f - t) + 20.dp.toPx() * t
                val alpha = motion.page.value.segment(0, 120) * (1f - t.segmentFraction(0.9f, 1f))
                val outline = ContinuousRoundedRectangle(radius.toDp()).createOutline(rect.size, layoutDirection, this)
                translate(rect.left, rect.top) {
                    drawOutline(outline, androidx.compose.ui.graphics.lerp(tint, firstRowColor, t), alpha = alpha)
                    drawOutline(
                        outline,
                        Color.White,
                        style = Stroke(1.dp.toPx()),
                        alpha = 0.65f * alpha * (1f - t),
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivationButton(
    backdrop: GlassBackdrop,
    diameter: Dp,
    ink: Color,
    tint: Color,
    onClick: () -> Unit,
    alpha: Float,
    modifier: Modifier,
) {
    IconButton(
        onClick = onClick,
        backdrop = backdrop,
        contentDescription = OnboardingText.next,
        modifier = modifier,
        buttonHeight = diameter,
        contentAlpha = alpha,
        shadowAlpha = alpha,
        containerColor = tint,
        fill = NoneFill,
        tone = BrightLargeTone,
    ) {
        Canvas(Modifier.size(diameter)) {
            val tip = center + Offset(size.width * 0.2f, 0f)
            val stroke = size.width * 0.032f
            val head = size.width * 0.135f
            drawLine(ink, center - Offset(size.width * 0.2f, 0f), tip, stroke, StrokeCap.Round)
            drawLine(ink, tip, tip - Offset(head, head), stroke, StrokeCap.Round)
            drawLine(ink, tip, tip - Offset(head, -head), stroke, StrokeCap.Round)
        }
    }
}
