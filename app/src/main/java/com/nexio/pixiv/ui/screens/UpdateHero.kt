package com.nexio.pixiv.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.material.NexioGlassStyle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.glass.BrightTone
import com.haooz.softglass.glass.CustomizeFill
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.ThemeFill
import com.haooz.softglass.glass.applySoftGlass
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.AppIcon
import com.nexio.pixiv.ui.data.ChangelogEntry
import com.nexio.pixiv.ui.glass.AppMaterialSettings

/** 卡片表面：中性底色、顶部微光、掠过的高光与细描边，正反两面共用。 */
@Composable
internal fun HeroCardFace(
    sheenOnEnter: Boolean = false,
    highlighted: Boolean = false,
    /** 浮层替身卡不重播进场动效。 */
    replayEnter: Boolean = true,
    content: @Composable (glass: GlassBackdrop?) -> Unit,
) {
    val shape = remember { ContinuousRoundedRectangle(20.dp) }
    val isDark = NexioTheme.isDark
    val baseCardColor = CardDefaults.defaultColors().color
    val primary = NexioTheme.colorScheme.primary
    // 掺入主色，使高光在浅色底上可见。
    val cardColor = remember(baseCardColor, primary, isDark) {
        lerp(baseCardColor, primary, if (isDark) 0.12f else 0.08f)
    }
    val onCard = NexioTheme.colorScheme.onSurface
    val cardBackdrop = rememberLayerBackdrop()
    val recordKey = remember(isDark, cardColor) { listOf(isDark, cardColor) }
    // 首次进场掠过一道高光，之后约每 9 秒重复一次。
    val sheen = remember { Animatable(0f) }
    LaunchedEffect(sheenOnEnter) {
        if (sheenOnEnter) {
            sheen.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
            while (true) {
                kotlinx.coroutines.delay(8000)
                sheen.snapTo(0f)
                sheen.animateTo(1f, tween(1200, easing = LinearEasing))
            }
        } else {
            sheen.snapTo(1f)
        }
    }
    // 格线随首次高光逐条显影；浮层替身卡直接落到终态，避免翻转期间逐帧重绘。
    val gridReveal = remember { Animatable(if (replayEnter) 0f else 1f) }
    LaunchedEffect(replayEnter) {
        if (replayEnter) {
            gridReveal.animateTo(1f, tween(1000, delayMillis = 100, easing = LinearEasing))
        }
    }
    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                // 内容同样裁切，避免方形 ripple 溢出圆角。
                .clip(shape),
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .layerBackdrop(cardBackdrop, recordKey = recordKey)
                    .clip(shape)
                    .background(cardColor)
                    .drawBehind {
                        // 顶部叠加极淡白色，模拟玻璃受光。
                        drawRect(
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = if (isDark) 0.045f else 0.06f),
                                0.55f to Color.Transparent,
                            ),
                        )
                        // 格线从右上角向卡片内部渐隐。
                        val gridBrush = Brush.linearGradient(
                            colors = listOf(
                                onCard.copy(alpha = if (isDark) 0.05f else 0.035f),
                                Color.Transparent,
                            ),
                            start = Offset(size.width, 0f),
                            end = Offset(size.width * 0.34f, size.height * 0.92f),
                        )
                        val gridLeft = size.width * 0.46f
                        val gridBottom = size.height * 0.78f
                        val step = 20.dp.toPx()
                        // 格线随首次高光逐条显影：竖线从左到右，横线从上到下。
                        fun lineReveal(t: Float): Float =
                            ((gridReveal.value - t * 0.45f) / 0.55f).coerceIn(0f, 1f)
                        var gridX = gridLeft
                        while (gridX < size.width) {
                            val t = ((gridX - gridLeft) / (size.width - gridLeft)).coerceIn(0f, 1f)
                            drawLine(
                                brush = gridBrush,
                                start = Offset(gridX, 0f),
                                end = Offset(gridX, gridBottom),
                                strokeWidth = 0.6.dp.toPx(),
                                alpha = lineReveal(t),
                            )
                            gridX += step
                        }
                        var gridY = 0f
                        while (gridY < gridBottom) {
                            drawLine(
                                brush = gridBrush,
                                start = Offset(gridLeft, gridY),
                                end = Offset(size.width, gridY),
                                strokeWidth = 0.6.dp.toPx(),
                                alpha = lineReveal((gridY / gridBottom).coerceIn(0f, 1f)),
                            )
                            gridY += step
                        }
                        if (sheenOnEnter && sheen.value < 1f) {
                            val band = size.width * 0.55f
                            val startX = -band + (size.width + band * 2f) * sheen.value
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = if (isDark) 0.06f else 0.10f),
                                        Color.Transparent,
                                    ),
                                    startX = startX,
                                    endX = startX + band,
                                ),
                            )
                        }
                        // 顶边高光，比四周描边更亮。
                        drawLine(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = if (isDark) 0.16f else 0.40f),
                                    Color.Transparent,
                                ),
                            ),
                            start = Offset(size.width * 0.06f, 0.5.dp.toPx()),
                            end = Offset(size.width * 0.94f, 0.5.dp.toPx()),
                            strokeWidth = 0.8.dp.toPx(),
                        )
                    }
                    .border(
                        width = 0.8.dp,
                        color = onCard.copy(alpha = if (isDark) 0.10f else 0.06f),
                        shape = shape,
                    ),
            )
            content(cardBackdrop)
        }
        // 有新版本时外圈主色描边缓慢呼吸。
        if (highlighted) {
            val pulse = rememberInfiniteTransition(label = "updateBorderPulse")
            val borderAlpha by pulse.animateFloat(
                initialValue = 0.12f,
                targetValue = 0.32f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1800, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "updateBorderAlpha",
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .border(
                        width = 1.dp,
                        color = NexioTheme.colorScheme.primary.copy(alpha = borderAlpha),
                        shape = shape,
                    ),
            )
        }
    }
}

@Composable
internal fun HeroCardFront(
    version: String,
    entry: ChangelogEntry?,
    hasUpdate: Boolean,
    checking: Boolean = false,
    glass: GlassBackdrop? = null,
    animateIn: Boolean = true,
    onOpenChangelog: () -> Unit,
) {
    val onCard = NexioTheme.colorScheme.onSurface
    val summary = NexioTheme.colorScheme.onSurfaceVariantSummary
    val heroNumber = heroVersionText(version)
    // 内容晚于卡片落定；浮层替身卡直接落到终态，避免点击瞬间重新淡入。
    val lift = remember(animateIn) { Animatable(if (animateIn) 0f else 1f) }
    LaunchedEffect(animateIn) {
        if (animateIn) {
            lift.animateTo(1f, tween(520, delayMillis = 80, easing = FastOutSlowInEasing))
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp, vertical = 20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HeroMonogram()
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                NexioText(
                    text = t(R.string.app_name),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.1).sp,
                    color = onCard.copy(alpha = 0.90f),
                    maxLines = 1,
                )
                Spacer(modifier = Modifier.height(2.dp))
                NexioText(
                    text = displayVersion(version),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.3.sp,
                    color = summary,
                    maxLines = 1,
                )
            }
        }
        Spacer(modifier = Modifier.weight(1f))
        Column(
            modifier = Modifier.graphicsLayer {
                alpha = lift.value
                translationY = (1f - lift.value) * 8.dp.toPx()
            },
        ) {
            AnimatedHeroVersion(heroNumber = heroNumber, color = onCard, animateIn = animateIn)
            if (entry != null) {
                Spacer(modifier = Modifier.height(9.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NexioText(
                        text = entry.date,
                        fontSize = 12.sp,
                        letterSpacing = 0.4.sp,
                        color = onCard.copy(alpha = 0.42f),
                        maxLines = 1,
                    )
                    val changes = I18n.array(entry.changes)
                    if (changes.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(3.dp)
                                .clip(CircleShape)
                                .background(onCard.copy(alpha = 0.22f)),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        NexioText(
                            text = I18n.quantity(R.plurals.changes, changes.size),
                            fontSize = 12.sp,
                            color = onCard.copy(alpha = 0.42f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.weight(1f))

        // 底部：左侧状态胶囊（纯状态，不可点），右侧更新日志入口（翻开整页日志）。
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            UpdateStatusAction(
                hasUpdate = hasUpdate,
                checking = checking,
                glass = glass,
            )
            Spacer(modifier = Modifier.weight(1f))
            ChangelogLink(onClick = onOpenChangelog)
        }
    }
}

/** 版本号逐字上浮，按 30ms 错峰。 */
@Composable
internal fun AnimatedHeroVersion(heroNumber: String, color: Color, animateIn: Boolean = true) {
    val chars = remember(heroNumber) { heroNumber.toList() }
    val fontSize = heroVersionFontSize(heroNumber)
    Row(verticalAlignment = Alignment.Bottom) {
        NexioText(
            text = "V ",
            fontSize = 23.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.5.sp,
            color = color.copy(alpha = 0.34f),
            modifier = Modifier.alignByBaseline(),
        )
        chars.forEachIndexed { index, ch ->
            val rise = remember(heroNumber, index, animateIn) {
                Animatable(if (animateIn) 0f else 1f)
            }
            LaunchedEffect(heroNumber, index, animateIn) {
                if (animateIn) {
                    rise.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = 440,
                            delayMillis = 120 + index * 30,
                            easing = FastOutSlowInEasing,
                        ),
                    )
                }
            }
            NexioText(
                text = ch.toString(),
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-1.5).sp,
                color = color,
                modifier = Modifier
                    .alignByBaseline()
                    // 先按自身边界裁切，再位移形成上浮遮罩。
                    .clipToBounds()
                    .graphicsLayer {
                        translationY = (1f - rise.value) * 72.dp.toPx()
                        alpha = rise.value
                    },
            )
        }
    }
}

/** 左上角应用图标，裁成与卡片一致的连续圆角并加细描边。 */
@Composable
internal fun HeroMonogram() {
    val shape = remember { ContinuousRoundedRectangle(11.dp) }
    val isDark = NexioTheme.isDark
    val outline = if (isDark) {
        Color.White.copy(alpha = 0.16f)
    } else {
        NexioTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    }
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(shape)
            .border(width = 0.8.dp, color = outline, shape = shape),
    ) {
        AppIcon(size = 38.dp, modifier = Modifier.fillMaxSize())
    }
}

/**
 * 正面状态胶囊：发现新版本 / 检查中 / 暂无更新，三态同尺寸，避免版式跳动。
 *
 * 纯状态展示，不接收点击；跳日志页走右侧 [ChangelogLink]。
 */
@Composable
internal fun UpdateStatusAction(
    hasUpdate: Boolean,
    checking: Boolean,
    glass: GlassBackdrop?,
) {
    val colorScheme = NexioTheme.colorScheme
    val isDark = NexioTheme.isDark
    val actionable = hasUpdate && !checking
    val isLightTheme = !isDark
    val tint = if (actionable) Color.White else colorScheme.onSurface.copy(alpha = 0.85f)
    val label = when {
        checking -> t(R.string.checking)
        hasUpdate -> t(R.string.update_available)
        else -> t(R.string.up_to_date)
    }
    val containerColor = if (actionable) {
        colorScheme.primary.copy(
            alpha = AppMaterialSettings.solidSurfaceAlpha(if (isLightTheme) 0.72f else 0.62f),
        )
    } else if (isLightTheme) {
        Color(0xFFFAFAFA).copy(AppMaterialSettings.glassSurfaceAlpha(0.76f, isLight = true))
    } else {
        Color(0xFF242424).copy(AppMaterialSettings.glassSurfaceAlpha(0.84f, isLight = false))
    }
    val solidSurface: DrawScope.() -> Unit = remember(containerColor) {
        { drawRect(containerColor) }
    }
    val capsule = remember { ContinuousCapsule() }
    val effectsOn = AppMaterialSettings.glassEffectsEnabled()
    val glassBlur = AppMaterialSettings.glassBlurDp()
    val glassStyle = AppMaterialSettings.chromeGlassStyle(
        base = NexioGlassStyle,
        isDark = isDark,
        // 与顶栏按钮同一 fill：中性用 ThemeFill，有新版本用 CustomizeFill(primary)。
        fill = if (actionable) CustomizeFill(colorScheme.primary) else ThemeFill,
        tone = BrightTone,
    )
    val effects: GlassEffectScope.() -> Unit = remember(effectsOn, glassBlur, glassStyle) {
        {
            if (effectsOn) {
                blur(glassBlur.dp.toPx())
                runtimeShaderEffect(
                    key = HeroPillGlassKey,
                    shaderString = SOFT_GLASS_LIVE_SHADER,
                    uniformShaderName = "content",
                ) {
                    applySoftGlass(style = glassStyle, width = size.width, height = size.height)
                }
            }
        }
    }
    val surfaceModifier = if (glass != null) {
        Modifier.drawBackdrop(
            backdrop = glass,
            shape = { capsule },
            effects = effects,
            layerBlock = {},
            // 开 shader 时表面交给 fill，避免底色盖住折射；无材质档必须保留容器色。
            onDrawSurface = if (effectsOn) null else solidSurface,
        )
    } else {
        Modifier
            .clip(capsule)
            .background(containerColor)
    }
    Row(
        modifier = surfaceModifier.padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(
            pulsing = checking,
            tint = when {
                actionable -> Color.White
                checking -> colorScheme.primary
                else -> colorScheme.onSurface.copy(alpha = 0.30f)
            },
        )
        Spacer(modifier = Modifier.width(7.dp))
        NexioText(
            text = label,
            fontSize = 14.sp,
            fontWeight = if (actionable) FontWeight.Medium else FontWeight.Normal,
            color = tint,
            maxLines = 1,
        )
    }
}

/** 状态点：检查中扩散涟漪；三种状态宽度一致，避免胶囊宽度跳动。 */
@Composable
internal fun StatusDot(
    pulsing: Boolean,
    tint: Color,
) {
    Box(
        modifier = Modifier.size(5.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (pulsing) {
            val transition = rememberInfiniteTransition(label = "heroStatusPulse")
            val pulse by transition.animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(1200, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Restart,
                ),
                label = "heroStatusPulseRing",
            )
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .graphicsLayer {
                        val scale = 1f + pulse * 1.8f
                        scaleX = scale
                        scaleY = scale
                        alpha = (1f - pulse) * 0.42f
                    }
                    .clip(CircleShape)
                    .background(tint),
            )
        }
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(tint),
        )
    }
}

/** 底部「更新日志」入口，整块圆角区域可点击。 */
@Composable
internal fun ChangelogLink(onClick: () -> Unit) {
    val summary = NexioTheme.colorScheme.onSurfaceVariantSummary
    Row(
        modifier = Modifier
            .clip(ContinuousRoundedRectangle(12.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NexioText(
            text = t(R.string.changelog),
            fontSize = 13.5.sp,
            color = summary,
            maxLines = 1,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = NexioIcons.ChevronForward,
            contentDescription = null,
            modifier = Modifier.size(13.dp),
            tint = summary,
        )
    }
}
