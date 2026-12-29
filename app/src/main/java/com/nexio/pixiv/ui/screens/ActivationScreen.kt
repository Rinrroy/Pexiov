package com.nexio.pixiv.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.text.NexioText
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberCanvasBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.glass.BrightLargeTone
import com.haooz.softglass.glass.NoneFill
import com.haooz.softglass.melt.GlassMeltConfig
import com.haooz.softglass.melt.GlassMeltGroup
import com.haooz.softglass.platform.isRuntimeShaderEffectSupported
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.AppLanguage
import com.nexio.pixiv.ui.components.AppIcon
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import com.nexio.pixiv.ui.theme.PexiovCoral
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

private const val INTRO_MS = 2150
private const val TRANSITION_MS = 1500
private const val BACK_MS = 520
private val MorphCurve = CubicBezierEasing(0.35f, 0.55f, 0.4f, 1f)
internal val ActivationFade = CubicBezierEasing(0.32f, 0.94f, 0.6f, 1f)
internal val ButtonTint = Color(0x66FFFFFF)
internal val GuideAccent = PexiovCoral
internal val GuideBrandInk = Color(0xFF5E3B2F)
internal val GuideBackground = Brush.verticalGradient(listOf(Color(0xFFFBDCCA), Color(0xFFFEEBDE), Color(0xFFFFF6F0)))

internal fun Float.segment(start: Int, duration: Int) = ((this - start) / duration).coerceIn(0f, 1f)

private fun Float.quadOut() = this * (2f - this)

// 阻尼比 0.9 的弹簧阶跃响应。各个图层只在绘制时读取时钟。
internal fun Float.rise(delay: Int, period: Int): Float {
    val t = (this - delay).coerceAtLeast(0f) * 6.283185f / period
    return (1f - exp(-0.9f * t) * (cos(0.43589f * t) + 2.06474f * sin(0.43589f * t))).coerceIn(0f, 1f)
}

internal class ActivationMotion(opened: Boolean, reduced: Boolean) {
    val intro = Animatable(if (opened || reduced) INTRO_MS.toFloat() else 0f)
    val page = Animatable(if (opened) TRANSITION_MS.toFloat() else 0f)
    private val back = Animatable(0f)
    val lightProgress get() = intro.value.rise(0, 600)
    val rippleProgress get() = intro.value.segment(120, 1000).quadOut()
    val rippleOpacity get() = intro.value.segment(120, 850).quadOut()
    val waveProgress get() = intro.value.segment(150, 2000).quadOut() * 1.2f
    val waveOpacity get() = intro.value.segment(150, 1800).quadOut() * 0.8f
    val waveCenterY get() = 0.4425f + 0.0575f * brandEnter
    val brandEnter get() = intro.value.rise(300, 900)
    val buttonEnter get() = intro.value.rise(700, 780)
    val exit get() = FastOutSlowInEasing.transform(back.value / BACK_MS)
    val settingProgress get() = page.value / TRANSITION_MS * (1f - exit)
    val morph get() = MorphCurve.transform(page.value.segment(0, 780)) * (1f - exit)
    val pageAlpha get() = ActivationFade.transform(page.value.segment(0, 430)) * (1f - 1.15f * exit).coerceAtLeast(0f)
    val handoff get() = ((exit - 0.72f) / 0.28f).coerceIn(0f, 1f)
    val buttonAlpha get() = if (back.value > 0f) handoff else buttonEnter * (1f - page.value.segment(0, 120).quadOut().quadOut())
    val buttonDrop get() = if (back.value > 0f) (-92).dp * (1f - sin(handoff * 1.5707964f)) else 0.dp
    val showGlow by derivedStateOf { settingProgress < 1f }
    val showPage by derivedStateOf { page.value > 0f }
    val showButton by derivedStateOf { buttonAlpha > 0.01f }
    val ready by derivedStateOf { page.value >= 580f && back.value == 0f }

    // 返回单独计时，从当前帧收回，提前按返回也不会先跳到语言页的终态。
    suspend fun move(open: Boolean, reduced: Boolean) {
        if (open) {
            if (reduced) page.snapTo(TRANSITION_MS.toFloat())
            else if (page.value == 0f) page.animateTo(TRANSITION_MS.toFloat(), tween(TRANSITION_MS, easing = LinearEasing))
        } else if (page.value > 0f) {
            if (!reduced) back.animateTo(BACK_MS.toFloat(), tween(BACK_MS, easing = LinearEasing))
            page.snapTo(0f)
            back.snapTo(0f)
        }
    }

    fun Modifier.brand() = graphicsLayer {
        val ms = page.value
        val restore = ActivationFade.transform(back.value.segment(90, 280))
        val fade = ActivationFade.transform(ms.segment(83, 280)) * (1f - restore)
        alpha = brandEnter * (1f - fade)
        scaleX = 0.848f + 0.152f * brandEnter + 0.1f * ActivationFade.transform(ms.segment(233, 330)) * (1f - restore)
        scaleY = scaleX
        translationY = 234f / 2608f * size.height * (1f - brandEnter) - 199.dp.toPx() * ms.rise(83, 800) * (1f - restore)
        val blur = 80f * ActivationFade.transform(ms.segment(167, 250)) * (1f - restore)
        renderEffect = if (alpha > 0f && blur > 0.5f) BlurEffect(blur, blur) else null
    }
}

@Composable
internal fun ActivationScreen(
    opened: Boolean,
    onOpen: () -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    onSelect: (AppLanguage) -> Unit,
) {
    val reduced = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor == 0f
    val motion = remember { ActivationMotion(opened, reduced) }
    LaunchedEffect(reduced) {
        if (reduced) motion.intro.snapTo(INTRO_MS.toFloat())
        else if (motion.intro.value == 0f) motion.intro.animateTo(INTRO_MS.toFloat(), tween(INTRO_MS, easing = LinearEasing))
    }
    LaunchedEffect(opened, reduced) { motion.move(opened, reduced) }
    val backdrop = rememberLayerBackdrop()
    val live = AppMaterialSettings.glassEffectsEnabled() && isRuntimeShaderEffectSupported()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val height = maxHeight
        val diameter = minOf(96.dp, height * 0.22f, maxWidth * 0.32f).coerceAtLeast(48.dp)
        val nav = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
        val bottom = maxOf(minOf(148.dp, height * 0.21f), nav + diameter / 2)
        val active = motion.showGlow
        Box(
            Modifier.fillMaxSize().layerBackdrop(backdrop, recordKey = active, mustRecord = { active })
                .background(GuideBackground),
        ) {
            if (active) {
                ActivationGlow(
                    motion,
                    diameter,
                    bottom,
                    reduced,
                    Modifier.fillMaxSize().graphicsLayer { alpha = 1f - motion.settingProgress },
                )
            }
        }
        if (active) {
            val size = minOf(98.dp, height * 0.215f, maxWidth * 0.26f)
            Box(
                with(motion) { Modifier.fillMaxSize().brand() }.then(if (opened) Modifier.clearAndSetSemantics { } else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                GuideBrand(size, Modifier.offset(y = height * -0.09f))
            }
        }
        if (opened || motion.showPage) {
            ActivationLanguage(motion, opened, reduced, backdrop, diameter, bottom, onBack, onContinue, onSelect)
        }
        if (!opened && motion.showButton) {
            GlassMeltGroup(config = GlassMeltConfig(enabled = false)) {
                IconButton(
                    onClick = onOpen,
                    enabled = !motion.showPage,
                    backdrop = if (live) backdrop else rememberCanvasBackdrop { drawRect(ButtonTint) },
                    contentDescription = OnboardingText.next,
                    buttonHeight = diameter,
                    shadowAlpha = 0f,
                    containerColor = ButtonTint,
                    fill = NoneFill,
                    tone = BrightLargeTone,
                    performHapticFeedback = false,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = bottom - diameter / 2)
                        .graphicsLayer {
                            translationY = motion.buttonDrop.toPx()
                            alpha = motion.buttonAlpha
                            scaleX = 0.8f + 0.2f * motion.buttonEnter
                            scaleY = scaleX
                        },
                ) {
                    Box(Modifier.size(diameter).activationArrow { 1f })
                }
            }
        }
    }
}

internal fun Modifier.activationArrow(alpha: () -> Float): Modifier = drawWithCache {
    val arrowStroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
    val half = 19.dp.toPx()
    val delta = 18.dp.toPx() * 0.70710677f
    val center = Offset(size.width / 2f, size.height / 2f)
    val tip = center.x + half
    val arrow = Path().apply {
        moveTo(center.x - half, center.y)
        lineTo(tip, center.y)
        moveTo(tip, center.y)
        lineTo(tip - delta, center.y - delta)
        moveTo(tip, center.y)
        lineTo(tip - delta, center.y + delta)
    }
    onDrawBehind {
        val opacity = alpha()
        if (opacity > 0.01f) drawPath(arrow, Color(0xFF6B5A42), alpha = opacity, style = arrowStroke)
    }
}

@Composable
internal fun GuideBrand(size: Dp, modifier: Modifier = Modifier) {
    val typeSize = with(LocalDensity.current) { (size * 0.56f).toSp() }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        AppIcon(size, Modifier.continuousClip(size * 0.26f))
        NexioText(
            "Pexiov",
            Modifier.padding(top = size * 0.14f).semantics { heading() },
            color = GuideBrandInk,
            fontSize = typeSize,
            letterSpacing = typeSize * -0.035f,
            lineHeight = typeSize * 1.16f,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}
