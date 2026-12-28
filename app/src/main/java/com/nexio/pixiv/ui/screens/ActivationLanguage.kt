package com.nexio.pixiv.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppLanguage
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.LangSettings

private val SlideCurve = CubicBezierEasing(0.17f, 0.89f, 0.32f, 1f)
private val RowCurve = CubicBezierEasing(0.4f, 0.8f, 0.74f, 1f)

@Composable
internal fun ActivationLanguage(
    motion: ActivationMotion,
    opened: Boolean,
    reduced: Boolean,
    backdrop: GlassBackdrop,
    diameter: Dp,
    bottom: Dp,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    onSelect: (AppLanguage) -> Unit,
) {
    val interactive = opened && motion.ready
    BoxWithConstraints(Modifier.fillMaxSize().then(if (opened) Modifier else Modifier.clearAndSetSemantics { })) {
        val height = maxHeight
        val layout = GuideLayout(maxWidth, height, WindowInsets.safeDrawing.asPaddingValues())
        val scroll = rememberScrollState()
        val listTop = layout.contentTop + 16.dp + layout.icon + layout.titleHeight + layout.gap

        // 标题与卡片共用滚动区域，横屏和大字号下最后一行仍可滚到底栏上方。
        Column(
            Modifier.fillMaxSize().padding(top = layout.contentTop).verticalScroll(scroll, enabled = interactive)
                .padding(bottom = 140.dp + layout.nav),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.zIndex(2f).graphicsLayer {
                    val slide = SlideCurve.transform(motion.page.value.segment(0, 780))
                    translationY = (1f - slide + motion.exit * 0.62f) * height.toPx()
                    alpha = motion.page.value.segment(40, 200) * motion.pageAlpha
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LanguageHeader(motion, reduced, layout)
            }
            Spacer(Modifier.height(layout.gap))
            Column(
                Modifier.width(layout.width).selectableGroup(),
                verticalArrangement = Arrangement.spacedBy(CardGap),
            ) {
                AppLanguage.entries.forEachIndexed { index, language ->
                    val first = index == 0
                    val position = if (first) {
                        // 形变直接画在首行上，滚动后返回也从当前行的位置收回。
                        Modifier.zIndex(1f).graphicsLayer {
                            val start = (height - bottom - listTop).toPx() + scroll.value - size.height / 2f
                            translationY = start * (1f - motion.morph)
                            alpha = 1f - motion.handoff
                        }.guideGlass(diameter) { motion.morph }
                            .activationArrow {
                                if (opened) 1f - ActivationFade.transform(motion.page.value.segment(0, 167))
                                else (1f - motion.morph / 0.28f).coerceIn(0f, 1f)
                            }
                    } else {
                        val rowTop = listTop + (CardHeight + CardGap) * index
                        Modifier.languageEntry(motion, index, height, rowTop).guideGlass(diameter)
                    }
                    val reveal = if (first) Modifier.graphicsLayer {
                        alpha = ((motion.morph - 0.8f) / 0.2f).coerceIn(0f, 1f) * motion.pageAlpha
                    } else Modifier
                    GuideChoice(
                        text = if (language == AppLanguage.System) OnboardingText.system else I18n.t(language.label),
                        selected = LangSettings.current == language,
                        enabled = interactive,
                        modifier = position.then(reveal),
                        onSelect = { onSelect(language) },
                    )
                }
            }
        }
        GuideBackButton(
            layout,
            backdrop,
            onBack,
            Modifier.graphicsLayer {
                alpha = ActivationFade.transform(motion.page.value.segment(100, 200)) * motion.pageAlpha
            },
        )
        GuideFooter(
            layout = layout,
            enabled = interactive,
            onContinue = onContinue,
            modifier = Modifier.align(Alignment.BottomCenter).graphicsLayer {
                val t = 1f - motion.page.value.segment(300, 280)
                alpha = (1f - t * t * t * t) * motion.pageAlpha
                translationY = motion.exit * height.toPx() * 0.62f
            },
        )
    }
}

@Composable
private fun LanguageHeader(motion: ActivationMotion, reduced: Boolean, layout: GuideLayout) {
    GuideAnimation(
        resource = R.raw.onboarding_language,
        modifier = Modifier.padding(top = 10.dp, bottom = 6.dp).size(layout.icon),
        elapsed = { if (reduced) Float.MAX_VALUE else motion.page.value },
    )
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).heightIn(min = layout.titleHeight),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = OnboardingText.language,
            contentAlignment = Alignment.Center,
            transitionSpec = {
                (fadeIn(tween(280)) + scaleIn(tween(280), initialScale = 0.95f)) togetherWith
                    (fadeOut(tween(280)) + scaleOut(tween(280), targetScale = 0.95f))
            },
            label = "languageTitle",
        ) { title ->
            val blur by transition.animateFloat(transitionSpec = { tween(280) }, label = "titleBlur") {
                if (it == EnterExitState.Visible) 0f else 8f
            }
            GuideTitle(
                title,
                Modifier.graphicsLayer {
                    val radius = blur.dp.toPx()
                    renderEffect = if (radius > 0.01f) BlurEffect(radius, radius) else null
                },
            )
        }
    }
}

private fun Modifier.languageEntry(motion: ActivationMotion, index: Int, height: Dp, rowTop: Dp) = graphicsLayer {
    val ms = motion.page.value
    val start = index * 83
    alpha = ActivationFade.transform(ms.segment(start, 300)) * motion.pageAlpha
    val radius = 80f * (1f - ActivationFade.transform(ms.segment(start, 200)))
    renderEffect = if (alpha > 0.001f && radius > 0.5f) BlurEffect(null, radius, radius, TileMode.Clamp) else null
    scaleX = 0.6f + 0.4f * RowCurve.transform(ms.segment(start, 330))
    scaleY = scaleX
    translationY = (height - 168.8.dp - rowTop).toPx() * (1f - ms.rise(start + 83, 800)) + motion.exit * height.toPx() * 0.62f
}
