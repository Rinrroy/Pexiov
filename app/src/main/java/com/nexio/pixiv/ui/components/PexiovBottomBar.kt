package com.nexio.pixiv.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.zIndex
import com.haooz.nexioui.bottombar.BottomBarItem
import com.haooz.nexioui.capsuleslider.CapsuleFlingTracker
import com.haooz.nexioui.capsuleslider.CapsuleSelector
import com.haooz.nexioui.capsuleslider.CapsuleSlider
import com.haooz.nexioui.capsuleslider.capsuleSliderPill
import com.haooz.nexioui.interaction.InteractiveHighlight
import com.haooz.nexioui.material.NexioMaterial
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.glass.BarFill
import com.haooz.softglass.glass.BrightLargeTone
import com.haooz.softglass.glass.GlassLightDirection
import com.haooz.softglass.glass.LiquidLens
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.SoftGlassStyle
import com.haooz.softglass.glass.applySoftGlass
import com.haooz.softglass.shape.ContinuousCapsule
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tanh
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private const val BOTTOM_BAR_SHADER_KEY = "PexiovBottomBarGlass"

/**
 * 底栏专用玻璃参数：在库默认基础上单独调一档——玻璃体更薄、边光更亮、
 * 采样模糊收小，让底栏浮在内容上时不至于糊成一块。
 */
private val BottomBarGlassBase = SoftGlassStyle(
    cornerRadius = 28.dp,
    edgeWidth = 60f,
    edgePow = 4f,
    thickness = 96f,
    reflectOffset = 600f,
    refractionScale = 1f,
    refractIOR = 3f,
    reflectionStrength = 0.8f,
    reflectionLighten = 1f,
    colorPow = 1.2f,
    glassColorMix = 0.12f,
    alpha = 1f,
    innerBottom = 0.05f,
    usePowGate = true,
    lightDirection = GlassLightDirection,
    lightAngleRange = 1f,
    lightIntensity = 1.6f,
    lightOppositeIntensity = 0.8f,
    luminanceAmount = 0.12f,
    saturation = 2.0f,
    brightness = 0.05f,
    innerColorWhite = 0.22f,
    innerColorMix = 0.55f,
    // 玻璃体浓度：比默认 0.85 薄一档，底栏更通透
    bodyDensity = 0.9f,
    darker = 0.12f,
    edgeHighlight = true,
    edgeLightFalloff = 1f,
    smallBlurRadius = 24f,
    bigBlurRadius = 500f,
    backdropGain = 1.05f,
)

/**
 * 底栏：玻璃参数走上面的定制档，手势与滑块沿用库内 CapsuleSelector
 * （点按切换 / 抓住拖动 / 松手吸附 + 甩动补格）。
 */
@Composable
fun PexiovBottomBar(
    items: List<BottomBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    height: Dp = 56.dp,
    tabWidthFraction: Float = 0.21f,
) {
    if (items.isEmpty()) return

    val isLightTheme = !NexioTheme.isDark
    val iconTint = NexioTheme.colorScheme.onSurfaceContainer.copy(alpha = 0.8f)
    val us = LocalDensity.current
    val animationScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    val glassEffectsOn = NexioMaterial.glassEffectsEnabled()
    val materialLevel = NexioMaterial.level
    // 模糊跟材质档走：柔光 10dp、液态压到 6dp、磨砂/无材质另算
    val glassBlurDp = if (NexioMaterial.isLiquid()) 6f else 10f
    val glassStyle = remember(isLightTheme, materialLevel) {
        val base = NexioMaterial.chromeGlassStyle(
            base = BottomBarGlassBase,
            isDark = !isLightTheme,
            fill = BarFill,
            tone = BrightLargeTone,
        )
        if (NexioMaterial.isLiquid()) {
            // 液态档：参考 CZero 底栏——大色散出彩边、折射带加宽、玻璃体更透，
            // 按压时由下面的 pillEffects 按 pressProgress 再放大折射与色散
            base.copy(
                liquidLens = LiquidLens(
                    refractionHeight = 14.dp,
                    refractionAmount = 52.dp,
                    chromaticAberration = 1.6f,
                ),
                // 液态玻璃：压掉乳白让它看得穿，但保留玻璃体和边缘折射带
                edgeWidth = 120f,
                bodyDensity = 0.45f,
                innerColorWhite = 0.1f,
                innerColorMix = 0.22f,
                luminanceAmount = 0.05f,
                saturation = 1.5f,
                brightness = 0.03f,
                darker = 0.06f,
                glassColorMix = 0.06f,
                alpha = 1f,
                reflectionStrength = 1.0f,
                lightIntensity = 2.0f,
                lightOppositeIntensity = 1.0f,
            )
        } else {
            base
        }
    }
    val pillHighlight = remember(animationScope) {
        InteractiveHighlight(animationScope = animationScope, isDark = { !isLightTheme })
    }
    val capsuleShape: () -> Shape = remember { { ContinuousCapsule() } }
    val pillEffects: GlassEffectScope.() -> Unit = remember(glassEffectsOn, glassStyle, glassBlurDp) {
        {
            if (glassEffectsOn) {
                blur(glassBlurDp.dp.toPx(), TileMode.Mirror)
                padding = 0f
                // 长按 / 拖动时把折射和色散推上去，做出「液态被光照到」的观感
                val press = pillHighlight.pressProgress.coerceIn(0f, 1f)
                val drawStyle = if (NexioMaterial.isLiquid()) {
                    glassStyle.copy(
                        liquidLens = LiquidLens(
                            refractionHeight = (14 + 6 * press).dp,
                            refractionAmount = (52 + 26 * press).dp,
                            chromaticAberration = 1.6f + 1.4f * press,
                        ),
                    )
                } else {
                    glassStyle
                }
                runtimeShaderEffect(
                    key = BOTTOM_BAR_SHADER_KEY,
                    shaderString = SOFT_GLASS_LIVE_SHADER,
                    uniformShaderName = "content",
                ) {
                    applySoftGlass(style = drawStyle, width = size.width, height = size.height)
                }
            }
        }
    }
    // 底色：玻璃生效时也淡淡压一层，底栏在任何背景上都看得出轮廓
    val surfaceTint: DrawScope.() -> Unit = remember(isLightTheme, materialLevel) {
        {
            val liquid = NexioMaterial.isLiquid()
            val base = if (isLightTheme) Color(0xFFFAFAFA) else Color(0xFF242424)
            val alpha = when {
                !glassEffectsOn -> if (isLightTheme) 0.96f else 0.94f
                liquid -> if (isLightTheme) 0.06f else 0.05f
                else -> if (isLightTheme) 0.62f else 0.55f
            }
            drawRect(base.copy(alpha = alpha))
            if (liquid && glassEffectsOn) {
                // 液态档：顶部一道高光、底缘一道反光——白底上没有可折射的内容时，
                // 靠这两条边光也能读出「液态玻璃」，同时贴合 CZero 的观感
                val h = size.height
                val w = size.width
                drawRect(
                    brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.55f),
                            Color.White.copy(alpha = 0.06f),
                            Color.Transparent,
                        ),
                        startY = 0f,
                        endY = h * 0.55f,
                    ),
                    size = androidx.compose.ui.geometry.Size(w, h),
                )
                drawRect(
                    brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.18f),
                        ),
                        startY = h * 0.72f,
                        endY = h,
                    ),
                    size = androidx.compose.ui.geometry.Size(w, h),
                )
                // 边缘一圈很淡的色散彩边：参考 CZero 的液态玻璃轮廓，
                // 有图垫底时会和真实折射叠在一起，白底上也能看出「液态」的质感
                drawRoundRect(
                    brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                        colors = listOf(
                            Color(0x66FF7A7A),
                            Color(0x66FFD37A),
                            Color(0x667AFF9E),
                            Color(0x667AC8FF),
                            Color(0x66C77AFF),
                        ),
                    ),
                    size = androidx.compose.ui.geometry.Size(w, h),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2f, h / 2f),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6.dp.toPx()),
                )
            }
        }
    }
    // 形变对齐 NexioUI BottomBar：按压 2dp 放大 + 沿力向轻微拉伸 + tanh 阻尼位移，
    // 不再额外叠一层整条果冻，拖动时手感由库内同一套参数决定。
    val jellyLayer: GraphicsLayerScope.() -> Unit = remember {
        {
            val off = pillHighlight.offset
            val press = pillHighlight.pressProgress.coerceAtLeast(0f)
            val h = size.height.coerceAtLeast(1f)
            val w = size.width.coerceAtLeast(1f)
            val minDim = minOf(w, h).coerceAtLeast(1f)
            val pressScale = 1f + 2.dp.toPx() / h * press
            val penalty = 0.97f
            val refY = minDim * 0.6f
            val angle = atan2(off.y, off.x)
            scaleX = pressScale + 0.012f * abs(cos(angle) * off.x / minDim) * penalty
            scaleY = pressScale + 0.012f * abs(sin(angle) * off.y / refY) * penalty
            translationX = minDim * tanh(0.032f * off.x / minDim)
            translationY = minDim * tanh(0.032f * off.y / minDim)
        }
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth().height(height),
        contentAlignment = Alignment.Center,
    ) {
        val viewConfiguration = LocalViewConfiguration.current
        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val itemCount = items.size
        val pillWidthDp = (maxWidth * tabWidthFraction * itemCount).coerceAtMost(maxWidth - 24.dp)

        val pillPx = with(us) { pillWidthDp.toPx() }
        val padPx = with(us) { 4.dp.toPx() }
        val tabWidthPx = (pillPx - padPx * 2f) / itemCount
        val selectorInsetPx = with(us) { CapsuleSlider.Inset.toPx() }
        val selectorWidthPx = tabWidthPx - selectorInsetPx * 2f
        val selectorHeightPx = with(us) { (height - CapsuleSlider.VerticalInset).roundToPx() }
        val trailMaxPx = with(us) { CapsuleSlider.TrailMax.toPx() }
        val flingThreshold = with(us) { CapsuleSlider.FlingVelocityDpPerSecond.toPx() }
        val ltrSign = if (isLtr) 1f else -1f

        var currentIndex by remember { mutableIntStateOf(selectedIndex.coerceIn(0, itemCount - 1)) }
        val latestSelected by rememberUpdatedState(selectedIndex)

        val slotLeft: (Float) -> Float = { index ->
            if (isLtr) padPx + index * tabWidthPx + selectorInsetPx
            else pillPx - padPx - (index + 1f) * tabWidthPx + selectorInsetPx
        }
        val capsule = remember(animationScope, itemCount, tabWidthPx, pillPx, padPx, selectorInsetPx) {
            CapsuleSelector(
                scope = animationScope,
                widthPx = selectorWidthPx,
                startLeftPx = slotLeft(currentIndex.toFloat()),
                leftLimit = { padPx..(pillPx - padPx - selectorWidthPx) },
            )
        }
        val settleToSlot: (Int) -> Unit = { index ->
            val target = slotLeft(index.toFloat())
            capsule.settleTo(target, forward = target > capsule.leftPx)
        }
        // 落点一律按「胶囊左边界」算：拖动时用跟手的目标位置，不用滞后的弹簧位置。
        val indexAtLeft: (Float) -> Int = { leftPx ->
            val center = leftPx + selectorWidthPx * 0.5f
            val raw = if (isLtr) (center - padPx) / tabWidthPx - 0.5f
            else (pillPx - padPx - center) / tabWidthPx - 0.5f
            raw.fastRoundToInt().fastCoerceIn(0, itemCount - 1)
        }
        val minLeftPx = padPx
        val maxLeftPx = (pillPx - padPx - selectorWidthPx).coerceAtLeast(minLeftPx)

        LaunchedEffect(capsule) {
            snapshotFlow { latestSelected }.collectLatest { index ->
                val target = index.coerceIn(0, itemCount - 1)
                if (target != currentIndex) {
                    currentIndex = target
                    settleToSlot(target)
                }
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .width(pillWidthDp)
                .height(height)
                .zIndex(1f)
                .graphicsLayer(jellyLayer)
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = capsuleShape,
                    effects = pillEffects,
                    onDrawSurface = surfaceTint,
                ),
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .then(pillHighlight.modifier)
                    .clip(ContinuousCapsule()),
            )
            Box(
                modifier = Modifier.capsuleSliderPill(
                    selector = capsule,
                    heightPx = selectorHeightPx,
                    pressProgress = { pillHighlight.pressProgress },
                ),
            )
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items.forEach { item ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(ContinuousCapsule())
                            .semantics { role = Role.Tab },
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.contentDescription,
                            modifier = Modifier.size(22.dp),
                            tint = iconTint,
                        )
                        NexioText(
                            text = item.label,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = iconTint,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // 手势层只覆盖胶囊宽度
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .width(pillWidthDp)
                .fillMaxHeight()
                .then(pillHighlight.gestureModifier)
                .pointerInput(capsule, itemCount, tabWidthPx, isLtr, padPx, pillPx, trailMaxPx, flingThreshold) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downX = down.position.x
                        val startIndex = currentIndex.coerceIn(0, itemCount - 1)
                        val fling = CapsuleFlingTracker(down.uptimeMillis, downX)

                        val capsuleHalf = tabWidthPx * CapsuleSlider.GrabHalfWidthRatio
                        var dragging = abs(downX - capsule.centerPx) <= capsuleHalf
                        var pressedTab = -1
                        var dragAnchorLeft = capsule.leftPx
                        var dragAnchorX = downX
                        var trailVelocity = 0f
                        // 手指对应的胶囊左边界（不滞后的目标位置），松手落点就看它
                        var dragLeft = capsule.leftPx.coerceIn(minLeftPx, maxLeftPx)
                        var settled = false

                        if (!dragging) {
                            pressedTab = if (isLtr) {
                                floor((downX - padPx) / tabWidthPx).toInt()
                            } else {
                                floor((pillPx - padPx - downX) / tabWidthPx).toInt()
                            }.fastCoerceIn(0, itemCount - 1)
                            currentIndex = pressedTab
                            settleToSlot(pressedTab)
                            dragLeft = slotLeft(pressedTab.toFloat()).coerceIn(minLeftPx, maxLeftPx)
                        }

                        fun commit(target: Int) {
                            val clamped = target.coerceIn(0, itemCount - 1)
                            currentIndex = clamped
                            settleToSlot(clamped)
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(clamped)
                        }

                        var lastX = downX
                        try {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    val positionalTarget = if (dragging) {
                                        indexAtLeft(dragLeft)
                                    } else {
                                        pressedTab.fastCoerceIn(0, itemCount - 1)
                                    }
                                    val flingDir = if (dragging) {
                                        fling.flingDirection(flingThreshold, touchSlop) * ltrSign.toInt()
                                    } else 0
                                    val target = CapsuleSlider.flingTarget(
                                        startIndex = startIndex,
                                        positionalTarget = positionalTarget,
                                        indexDirection = flingDir,
                                        lastIndex = itemCount - 1,
                                    )
                                    settled = true
                                    commit(target)
                                    break
                                }

                                val dx = change.position.x - lastX
                                val totalDx = change.position.x - downX
                                fling.onMove(change.uptimeMillis, change.position, downX)

                                if (!dragging && abs(totalDx) > touchSlop) {
                                    dragging = true
                                    dragAnchorLeft = capsule.leftPx
                                    dragAnchorX = change.position.x
                                    trailVelocity = 0f
                                    lastX = change.position.x
                                }
                                if (dragging) {
                                    trailVelocity = trailVelocity * CapsuleSlider.TrailSmoothing +
                                        dx * (1f - CapsuleSlider.TrailSmoothing)
                                    val trail = (abs(trailVelocity) * CapsuleSlider.TrailGain)
                                        .coerceAtMost(trailMaxPx)
                                    val dir = when {
                                        trailVelocity > 0.5f -> 1
                                        trailVelocity < -0.5f -> -1
                                        else -> 0
                                    }
                                    // 先夹再喂给胶囊，避免拖出边界后回拉时多走一截
                                    dragLeft = (dragAnchorLeft + (change.position.x - dragAnchorX))
                                        .coerceIn(minLeftPx, maxLeftPx)
                                    capsule.onDrag(
                                        leftPx = dragLeft,
                                        trailPx = trail,
                                        dir = dir,
                                    )
                                    currentIndex = indexAtLeft(dragLeft)
                                }
                                lastX = change.position.x
                                change.consume()
                            }
                        } finally {
                            // 手势被系统/上层取消时也不能停在半路：按跟手位置落回最近的格子
                            if (!settled) {
                                val fallback = if (dragging) indexAtLeft(dragLeft) else startIndex
                                currentIndex = fallback
                                settleToSlot(fallback)
                            }
                        }
                    }
                },
        )
    }
}
