package com.nexio.pixiv.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.haooz.nexioui.interaction.DampedDragAnimation
import com.haooz.nexioui.interaction.InteractiveHighlight
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.GlassEnvironment
import com.haooz.softglass.GlassPreset
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberCombinedBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.backdrop.shadow.Shadow
import com.haooz.softglass.glass.BarFill
import com.haooz.softglass.glass.BrightLargeTone
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.applySoftGlassLive
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.G2CapsuleField
import com.haooz.softglass.shape.G2CapsuleGeometry
import com.haooz.softglass.shape.G2SdfCommon
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private const val LIQUID_BAR_GLASS_KEY = "PexiovLiquidBottomBarGlass"
private const val LIQUID_SLIDER_LENS_KEY = "PexiovLiquidBottomBarSliderLens"

/**
 * 液态玻璃档底栏（移植自 NexioSchedule LiquidGlassBottomBar）：可见栏与选中滑块共用同一录制层做玻璃采样。
 */
@Composable
fun LiquidGlassBottomBar(
    selectedTabIndex: () -> Int,
    onTabSelected: (Int) -> Unit,
    backdrop: GlassBackdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    barHeight: Dp = 56.dp,
    sliderHeight: Dp = 48.dp,
    /** 是否绘制选中滑块（编辑底栏是纯动作栏，没有选中态，传 false）。 */
    showSlider: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    val isLightTheme = !NexioTheme.isDark
    val containerColor =
        if (isLightTheme) Color(0xFFFAFAFA).copy(alpha = 0.4f) else Color(0xFF121212).copy(alpha = 0.4f)
    val tabsBackdrop = rememberLayerBackdrop()
    val sliderBackdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop)
    val shape: () -> Shape = remember { { ContinuousCapsule() } }

    val glassBlur = AppMaterialSettings.glassBlurDp()
    val glassEffectsOn = AppMaterialSettings.glassEffectsEnabled()
    val barGlassStyle = AppMaterialSettings.chromeGlassStyle(
        base = GlassPreset.Default.style,
        isDark = !isLightTheme,
        fill = BarFill,
        tone = BrightLargeTone,
    )
    val barEffects: GlassEffectScope.() -> Unit =
        remember(glassBlur, glassEffectsOn, barGlassStyle) {
            {
                if (glassEffectsOn) {
                    blur(glassBlur.dp.toPx())
                    runtimeShaderEffect(
                        key = "${LIQUID_BAR_GLASS_KEY}_" +
                            "${size.width.toInt()}x${size.height.toInt()}_p${padding.toInt()}",
                        shaderString = SOFT_GLASS_LIVE_SHADER,
                        uniformShaderName = "content",
                    ) {
                        applySoftGlassLive(
                            style = barGlassStyle,
                            panelWidth = size.width,
                            panelHeight = size.height,
                            padding = padding,
                        )
                    }
                }
            }
        }
    val surface: DrawScope.() -> Unit = remember(containerColor) { { drawRect(containerColor) } }

    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
        val density = LocalDensity.current
        val densityScale = density.density
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - 8f.dp.toPx()) / tabsCount
        }

        val offsetAnimation = remember { androidx.compose.animation.core.Animatable(0f) }
        val panelOffset by remember(density) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth).fastCoerceIn(-1f, 1f)
                with(density) {
                    4f.dp.toPx() * fraction.sign * androidx.compose.animation.core.EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        val maxTabIndex = (tabsCount - 1).coerceAtLeast(0)
        val latestSelectedIndex by rememberUpdatedState(selectedTabIndex)
        val latestOnTabSelected by rememberUpdatedState(onTabSelected)
        var currentIndex by remember(tabsCount) {
            mutableIntStateOf(latestSelectedIndex().coerceIn(0, maxTabIndex))
        }
        val dampedDragAnimation = remember(animationScope, tabsCount) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = latestSelectedIndex().coerceIn(0, maxTabIndex).toFloat(),
                valueRange = 0f..maxTabIndex.toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 78f / 56f,
                onDragStarted = {},
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, maxTabIndex)
                    currentIndex = targetIndex
                    animateToValue(targetIndex.toFloat())
                    latestOnTabSelected(targetIndex)
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, androidx.compose.animation.core.spring(1f, 300f, 0.5f))
                    }
                },
                onDrag = { _, dragAmount ->
                    updateValue(
                        (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, maxTabIndex.toFloat()),
                    )
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                },
            )
        }
        // 外部切页（滑动 Pager）只同步视觉胶囊，不再回声调用 onTabSelected 抢滚 Pager。
        LaunchedEffect(tabsCount) {
            snapshotFlow { latestSelectedIndex() }
                .collectLatest { index ->
                    val target = index.coerceIn(0, maxTabIndex)
                    currentIndex = target
                    dampedDragAnimation.animateToValue(target.toFloat())
                }
        }

        val interactiveHighlight = remember(animationScope) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    val index = dampedDragAnimation.value
                    Offset(
                        if (isLtr) {
                            (index + 0.5f) * tabWidth + panelOffset
                        } else {
                            size.width - (index + 0.5f) * tabWidth + panelOffset
                        },
                        size.height / 2f,
                    )
                },
                isDark = { GlassEnvironment.isDark },
            )
        }

        val recordKey = remember(currentIndex, isLightTheme, glassBlur, glassEffectsOn) {
            listOf(currentIndex, isLightTheme, glassBlur, glassEffectsOn)
        }
        val recordProbe = remember { FloatArray(4) }
        // mustRecord 用 remember 固定引用，避免每次重组使 LayerBackdropElement.equals 不等而 markNeedsRecord；
        // 内部完整跟踪 value / press / highlight / offset 四个值，与原先逐像素等价、静止时绝不重录。
        val mustRecord: () -> Boolean = remember(dampedDragAnimation, interactiveHighlight, recordProbe) {
            var lastOffset = Float.NaN
            {
                val p = recordProbe
                val value = dampedDragAnimation.value
                val press = dampedDragAnimation.pressProgress
                val highlight = interactiveHighlight.pressProgress
                val offset = panelOffset
                val changed = value != p[0] || press != p[1] || highlight != p[2] || offset != lastOffset
                p[0] = value
                p[1] = press
                p[2] = highlight
                lastOffset = offset
                changed
            }
        }

        // 录制副本：与可见底栏同位置，仅它使用 tabsBackdrop；静止时绝不重录
        Box(
            Modifier
                .clearAndSetSemantics {}
                .graphicsLayer { translationX = panelOffset }
                .layerBackdrop(tabsBackdrop, recordKey, mustRecord)
                .height(barHeight)
                .fillMaxWidth(),
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = CAPTURE_GLASS_INSET_X, vertical = CAPTURE_GLASS_INSET_Y)
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = shape,
                        effects = barEffects,
                        onDrawSurface = if (glassEffectsOn) null else surface,
                    )
                    .then(interactiveHighlight.modifier),
            )
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CompositionLocalProvider(
                    LocalLiquidBottomTabScale provides {
                        lerp(1f, 1.2f, dampedDragAnimation.pressProgress)
                    },
                ) {
                    content()
                }
            }
        }

        // 可见底栏：玻璃按压时微微放大，图标保持原尺寸
        Row(
            Modifier
                .graphicsLayer { translationX = panelOffset }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = shape,
                    effects = barEffects,
                    shadow = null,
                    layerBlock = remember(dampedDragAnimation) {
                        {
                            val progress = dampedDragAnimation.pressProgress
                            val scale = lerp(1f, 1f + 16f.dp.toPx() / size.width, progress)
                            scaleX = scale
                            scaleY = scale
                        }
                    },
                    onDrawSurface = if (glassEffectsOn) null else surface,
                )
                .then(interactiveHighlight.modifier)
                .height(barHeight)
                .fillMaxWidth()
                .padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )

        if (!showSlider) return@BoxWithConstraints
        // 选中滑块：采样 combined(page, tabs)，按压进度做透镜 + 色散
        val sliderModifier = Modifier
            .padding(horizontal = 4.dp)
            .graphicsLayer {
                translationX = if (isLtr) {
                    dampedDragAnimation.value * tabWidth + panelOffset
                } else {
                    size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                }
            }
            .then(interactiveHighlight.gestureModifier)
            .then(dampedDragAnimation.modifier)
            .drawBackdrop(
                backdrop = sliderBackdrop,
                shape = shape,
                effects = remember(densityScale, dampedDragAnimation) {
                    {
                        val progress = dampedDragAnimation.pressProgress
                        liquidLens(
                            key = LIQUID_SLIDER_LENS_KEY,
                            heightPx = 10f * densityScale * progress,
                            amountPx = 14f * densityScale * progress,
                            dispersion = progress,
                        )
                    }
                },
                shadow = remember(dampedDragAnimation) {
                    {
                        val progress = dampedDragAnimation.pressProgress
                        if (progress > 0.001f) Shadow(alpha = progress) else null
                    }
                },
                layerBlock = remember(dampedDragAnimation) {
                    {
                        scaleX = dampedDragAnimation.scaleX
                        scaleY = dampedDragAnimation.scaleY
                        val velocity = dampedDragAnimation.velocity / 10f
                        scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                        scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                    }
                },
                onDrawSurface = {
                    val progress = dampedDragAnimation.pressProgress
                    drawRect(
                        if (isLightTheme) Color.Black.copy(alpha = 0.06f)
                        else Color.White.copy(alpha = 0.1f),
                        alpha = 1f - progress,
                    )
                    drawRect(Color.Black.copy(alpha = 0.03f * progress))
                },
            )
            .sliderBorder(
                width = 1.2.dp,
                color = if (isLightTheme) Color.White else Color.Gray,
                progress = { dampedDragAnimation.pressProgress },
                shape = ContinuousCapsule(),
            )
            .height(sliderHeight)
            .fillMaxWidth(1f / tabsCount)

        Box(sliderModifier)
    }
}

/** 液态档底栏 tab：点击选中 + 按下时随滑块一起放大。 */
internal val LocalLiquidBottomTabScale = staticCompositionLocalOf { { 1f } }

@Composable
fun RowScope.LiquidGlassBottomTab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scale = LocalLiquidBottomTabScale.current
    Column(
        modifier
            .clip(ContinuousCapsule())
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                val current = scale()
                scaleX = current
                scaleY = current
            },
        verticalArrangement = Arrangement.spacedBy(2f.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/** 液态档底栏 tab 的横排版本：图标在左、文字在右（手机横屏底栏用，参考 MGAide 横屏胶囊）。 */
@Composable
fun RowScope.LiquidGlassBottomTabRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val scale = LocalLiquidBottomTabScale.current
    Row(
        modifier
            .clip(ContinuousCapsule())
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                val current = scale()
                scaleX = current
                scaleY = current
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        content = content,
    )
}

private fun Modifier.sliderBorder(
    width: Dp,
    color: Color,
    progress: () -> Float,
    shape: Shape,
): Modifier = drawWithContent {
    drawContent()
    val alpha = 0.5f * progress()
    if (alpha <= 0.001f) return@drawWithContent
    val path = when (val outline = shape.createOutline(size, layoutDirection, this)) {
        is Outline.Generic -> outline.path
        is Outline.Rounded -> Path().apply { addRoundRect(outline.roundRect) }
        is Outline.Rectangle -> Path().apply { addRect(outline.rect) }
    }
    drawPath(path, color = color, alpha = alpha, style = Stroke(width.toPx()))
}

private val CAPTURE_GLASS_INSET_X = 2.5.dp
private val CAPTURE_GLASS_INSET_Y = 2.5.dp

private object LensCapCache {
    private const val MAX_ENTRIES = 4

    private val widths = FloatArray(MAX_ENTRIES)
    private val heights = FloatArray(MAX_ENTRIES)
    private val values = arrayOfNulls<G2CapsuleGeometry>(MAX_ENTRIES)
    private var count = 0
    private var cursor = 0
    private var hint = -1

    fun of(width: Float, height: Float): G2CapsuleGeometry {
        val last = hint
        if (last >= 0 && widths[last] == width && heights[last] == height) {
            return values[last]!!
        }
        for (i in 0 until count) {
            if (widths[i] == width && heights[i] == height) {
                hint = i
                return values[i]!!
            }
        }
        val geometry = G2CapsuleField.of(width, height)
        val slot = if (count < MAX_ENTRIES) count++ else (cursor++ % MAX_ENTRIES)
        widths[slot] = width
        heights[slot] = height
        values[slot] = geometry
        hint = slot
        return geometry
    }
}

private fun GlassEffectScope.liquidLens(
    key: String,
    heightPx: Float,
    amountPx: Float,
    dispersion: Float,
) {
    runtimeShaderEffect(
        key = key,
        shaderString = LIQUID_LENS_SHADER,
        uniformShaderName = "content",
    ) {
        val cap = LensCapCache.of(size.width, size.height)
        setFloatUniform("size", size.width, size.height)
        setFloatUniform("uCapEdge", cap.edgeUniform)
        setFloatUniform("uCapR", cap.radiusUniform)
        setFloatUniform("uCapBez", cap.bezierUniform)
        setFloatUniform("uCapA", cap.arcStartUniform)
        setFloatUniform("refractionHeight", heightPx)
        setFloatUniform("refractionAmount", -amountPx)
        setFloatUniform("depthEffect", 1f)
        setFloatUniform("dispersion", dispersion)
    }
}

internal val LIQUID_LENS_SHADER = """
uniform shader content;
uniform float2 size;
uniform float refractionHeight;
uniform float refractionAmount;
uniform float depthEffect;
uniform float dispersion;
uniform float uCapEdge;
uniform float4 uCapBez;
uniform float2 uCapA;
uniform float uCapR;
""" + G2SdfCommon.HELPERS_GLSL + G2CapsuleField.SDF_GLSL + """
float lensSd(float2 p, float2 halfSize, out float2 nrm) {
    float2 q = float2(halfSize.x - uCapR - abs(p.x), abs(p.y));
    float2 ln;
    float sd = capsuleEndSd(q, ln);
    nrm = float2(p.x < 0.0 ? ln.x : -ln.x, p.y < 0.0 ? -ln.y : ln.y);
    return sd;
}

float circleMap(float x) {
    return 1.0 - sqrt(max(1.0 - x * x, 0.0));
}

half4 main(float2 coord) {
    float2 halfSize = size * 0.5;
    float2 centered = coord - halfSize;
    float h = max(refractionHeight, 1e-3);

    float2 nrm;
    float sd = lensSd(centered, halfSize, nrm);
    if (-sd >= h) {
        return content.eval(coord);
    }

    float ramp = circleMap(clamp(1.0 + sd / h, 0.0, 1.0));
    float d = ramp * refractionAmount;
    float2 dir = nrm + depthEffect * centered / max(length(centered), 1e-4);
    dir = dir / max(length(dir), 1e-4);
    float2 uv = coord + d * dir;

    if (dispersion <= 0.0) {
        return content.eval(uv);
    }

    float2 spread = d * dir * (dispersion * centered.x * centered.y /
        max(halfSize.x * halfSize.y, 1e-3));
    half4 color = half4(0.0);
    half4 s0 = content.eval(uv + spread);
    color.r += s0.r / 3.5; color.a += s0.a / 7.0;
    half4 s1 = content.eval(uv + spread * (2.0 / 3.0));
    color.r += s1.r / 3.5; color.g += s1.g / 7.0; color.a += s1.a / 7.0;
    half4 s2 = content.eval(uv + spread * (1.0 / 3.0));
    color.r += s2.r / 3.5; color.g += s2.g / 3.5; color.a += s2.a / 7.0;
    half4 s3 = content.eval(uv);
    color.g += s3.g / 3.5; color.a += s3.a / 7.0;
    half4 s4 = content.eval(uv - spread * (1.0 / 3.0));
    color.g += s4.g / 3.5; color.b += s4.b / 3.0; color.a += s4.a / 7.0;
    half4 s5 = content.eval(uv - spread * (2.0 / 3.0));
    color.b += s5.b / 3.0; color.a += s5.a / 7.0;
    half4 s6 = content.eval(uv - spread);
    color.r += s6.r / 7.0; color.b += s6.b / 3.0; color.a += s6.a / 7.0;
    return color;
}
"""
