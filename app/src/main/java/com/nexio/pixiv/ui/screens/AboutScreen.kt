package com.nexio.pixiv.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode as ComposeBlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.background.BgEffectBackground
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.cardexpand.CardExpand
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.navstack.LocalContentFrozen
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.scrollhaptic.scrollEndHaptic
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.rememberSharedScrollBehavior
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.nexioui.window.isTabletWidth
import com.haooz.softglass.backdrop.backdrops.layerBackdrop as liquidGlassLayerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.platform.isRuntimeShaderSupported
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.AppIcon
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurBlendMode
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop as rememberMiuixBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur

/** 顶部留白高度（图标/名称/版本号区域下方） */
private val AboutLogoSpacerHeight = 340.dp

/** 关于页玻璃卡片采样（NexioSchedule 同款）：无 runtime shader 时退回实色卡。 */
@Composable
private fun rememberAboutBlurBackdrop(): LayerBackdrop? {
    if (!isRuntimeShaderSupported()) return null
    val surfaceColor = NexioTheme.colorScheme.surface
    return rememberMiuixBackdrop {
        drawRect(surfaceColor)
        drawContent()
    }
}

/**
 * 关于页（结构样式照 NexioSchedule 关于页）：
 * 折叠顶栏 + 动态流光背景 + 顶部大图标/名称/版本（随滚动淡出）+ 卡片列表 + 可展开致谢 + 底部版权。
 */
@Composable
internal fun AboutScreen(
    onBack: () -> Unit,
    onOpenSecret: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val liquidGlassBackdrop = rememberLayerBackdrop()
    val hapticFeedback = LocalHapticFeedback.current
    val scrollBehavior = rememberSharedScrollBehavior()
    val uriHandler = LocalUriHandler.current
    val isInDark = NexioTheme.isDark
    val layoutDirection = LocalLayoutDirection.current
    val isTablet = isTabletWidth()
    val tabletHorizontalPadding = if (isTablet) 4.dp else 0.dp
    val scope = rememberCoroutineScope()

    val backdrop = rememberAboutBlurBackdrop()
    // 无材质档玻璃全关：卡片退回标准实色，纹理模糊一并停用（采样层此时没挂，采不到东西）
    val noneTier = AppMaterialSettings.isNoneTier()
    val glassCards = backdrop != null && !noneTier
    val lazyListState = rememberLazyListState()

    // 顶部留白高度：spacer 与滚动进度共用同一个来源
    val logoSpacerHeightPx = with(LocalDensity.current) { AboutLogoSpacerHeight.toPx() }
    val scrollProgress by remember(lazyListState, logoSpacerHeightPx) {
        derivedStateOf {
            if (lazyListState.firstVisibleItemIndex > 0) {
                1f
            } else {
                (lazyListState.firstVisibleItemScrollOffset / logoSpacerHeightPx).coerceIn(0f, 1f)
            }
        }
    }

    // 背景动效常开，但被上层页面盖住 / 转场冻结时必须停：动画循环不受 skipDrawWhen 约束
    val dynamicBackground = LocalPageVisible.current && !LocalContentFrozen.current

    val logoBlend = remember(isInDark) {
        if (isInDark) {
            listOf(
                BlendColorEntry(Color(0xe6a1a1a1), BlurBlendMode.ColorDodge),
                BlendColorEntry(Color(0x4de6e6e6), BlurBlendMode.LinearLight),
                BlendColorEntry(Color(0xff1af500), BlurBlendMode.Lab),
            )
        } else {
            listOf(
                BlendColorEntry(Color(0xcc4a4a4a), BlurBlendMode.ColorBurn),
                BlendColorEntry(Color(0xff4f4f4f), BlurBlendMode.LinearLight),
                BlendColorEntry(Color(0xff1af200), BlurBlendMode.Lab),
            )
        }
    }

    val cardBlend = remember(isInDark) {
        if (isInDark) {
            listOf(
                BlendColorEntry(Color(0x4DA9A9A9), BlurBlendMode.Luminosity),
                BlendColorEntry(Color(0x1A9C9C9C), BlurBlendMode.PlusDarker),
            )
        } else {
            listOf(
                BlendColorEntry(Color(0x340034F9), BlurBlendMode.Overlay),
                BlendColorEntry(Color(0xB3FFFFFF), BlurBlendMode.HardLight),
            )
        }
    }

    val material = rememberTopBarMaterialState(scrollBehavior)
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            ProgressiveBlurTopBar(
                backdrop = liquidGlassBackdrop,
                maskAlpha = material.alpha,
            ) {
                CollapsibleTopAppBar(
                    title = t(R.string.about_pexiov),
                    showLargeTitle = false,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                    scrollBehavior = scrollBehavior,
                    materialState = material,
                    contentPadding = {},
                    startAction = { backdropAlpha, shadowAlpha ->
                        IconButton(
                            onClick = onBack,
                            backdrop = liquidGlassBackdrop,
                            icon = NexioIcons.ChevronBackward,
                            contentDescription = t(R.string.back),
                            performHapticFeedback = false,
                            iconSize = 24.dp,
                            iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    },
                )
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(NexioTheme.colorScheme.background)
                .then(
                    // 无材质档：玻璃全关，采样录屏层不挂
                    if (noneTier) Modifier
                    else Modifier.liquidGlassLayerBackdrop(
                        liquidGlassBackdrop,
                        recordKey = true,
                        mustRecord = { dynamicBackground },
                    ),
                ),
        ) {
            BgEffectBackground(
                dynamicBackground = dynamicBackground,
                isDark = isInDark,
                isFullSize = true,
                modifier = Modifier.fillMaxSize(),
                // 背景特效采的是内容模糊录屏层，无材质档一并停录
                bgModifier = if (backdrop != null && !noneTier) {
                    Modifier.layerBackdrop(backdrop)
                } else Modifier,
                alpha = { 1f - scrollProgress },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            top = innerPadding.calculateTopPadding() + 72.dp,
                            start = innerPadding.calculateStartPadding(layoutDirection),
                            end = innerPadding.calculateEndPadding(layoutDirection),
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(100.dp)
                            .graphicsLayer {
                                val iconProgress = ((scrollProgress - 0.35f) / 0.15f).coerceIn(0f, 1f)
                                alpha = 1 - iconProgress
                                scaleX = 1 - (iconProgress * 0.05f)
                                scaleY = 1 - (iconProgress * 0.05f)
                            },
                    ) {
                        AppIcon(
                            size = 88.dp,
                            modifier = Modifier
                                .clip(ContinuousRoundedRectangle(22.dp))
                                // 长按入口：按住计时，松手即取消
                                .pointerInput(Unit) {
                                    detectTapGestures(
                                        onPress = {
                                            val job = scope.launch {
                                                delay(5_000)
                                                onOpenSecret()
                                            }
                                            tryAwaitRelease()
                                            job.cancel()
                                        },
                                    )
                                },
                        )
                    }
                    NexioText(
                        modifier = Modifier
                            .padding(top = 12.dp, bottom = 5.dp)
                            .graphicsLayer {
                                val nameProgress = ((scrollProgress - 0.20f) / 0.15f).coerceIn(0f, 1f)
                                alpha = 1 - nameProgress
                                scaleX = 1 - (nameProgress * 0.05f)
                                scaleY = 1 - (nameProgress * 0.05f)
                            }
                            .then(
                                if (glassCards) {
                                    Modifier.textureBlur(
                                        backdrop = backdrop!!,
                                        shape = ContinuousRoundedRectangle(16.dp),
                                        blurRadius = 150f,
                                        colors = BlurDefaults.blurColors(blendColors = logoBlend),
                                        contentBlendMode = ComposeBlendMode.DstIn,
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                        text = "Pexiov",
                        color = NexioTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold,
                        fontSize = 35.sp,
                    )
                    NexioText(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val verProgress = ((scrollProgress - 0.05f) / 0.15f).coerceIn(0f, 1f)
                                alpha = 1 - verProgress
                                scaleX = 1 - (verProgress * 0.05f)
                                scaleY = 1 - (verProgress * 0.05f)
                            },
                        color = NexioTheme.colorScheme.onSurfaceVariantSummary,
                        text = "v${com.nexio.pixiv.BuildConfig.VERSION_NAME}",
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            LazyColumn(
                state = lazyListState,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdge(lazyListState, scrollBehavior)
                    .scrollEndHaptic(
                        hapticFeedbackType = HapticFeedbackType.TextHandleMove,
                    )
                    .then(
                        Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                    ),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() +
                        if (WindowInsets.statusBars.asPaddingValues().calculateTopPadding() > 0.dp) (-8).dp else (-20).dp,
                    start = innerPadding.calculateStartPadding(layoutDirection) + tabletHorizontalPadding,
                    end = innerPadding.calculateEndPadding(layoutDirection) + tabletHorizontalPadding,
                ),
            ) {
                item(key = "logoSpacer") {
                    Spacer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(AboutLogoSpacerHeight),
                    )
                }
                item(key = "about") {
                    Card(
                        modifier = Modifier
                            .padding(start = 16.dp, end = 16.dp, top = 16.dp)
                            .then(
                                if (glassCards) {
                                    Modifier.textureBlur(
                                        backdrop = backdrop!!,
                                        shape = ContinuousRoundedRectangle(20.dp),
                                        blurRadius = 60f,
                                        colors = BlurDefaults.blurColors(blendColors = cardBlend),
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                        colors = if (glassCards) {
                            CardDefaults.defaultColors(Color.Transparent, Color.Transparent)
                        } else {
                            CardDefaults.defaultColors()
                        },
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            ArrowPreference(
                                title = t(R.string.developer),
                                summary = "Rinrroy",
                                onClick = { uriHandler.openUri("https://github.com/Rinrroy") },
                            )
                            ArrowPreference(
                                title = t(R.string.source_repository),
                                onClick = { uriHandler.openUri("https://github.com/Rinrroy/Pexiov") },
                            )
                            ArrowPreference(
                                title = t(R.string.open_source_license),
                                endActions = {
                                    NexioText(
                                        text = "AGPL-3.0",
                                        fontSize = 14.5.sp,
                                        color = NexioTheme.colorScheme.onSurfaceVariantActions,
                                        textAlign = TextAlign.End,
                                    )
                                },
                                onClick = { uriHandler.openUri("https://www.gnu.org/licenses/agpl-3.0.html") },
                            )
                            ArrowPreference(
                                title = t(R.string.data_sources),
                                endActions = {
                                    NexioText(
                                        text = "pixiv.net",
                                        fontSize = 14.5.sp,
                                        color = NexioTheme.colorScheme.onSurfaceVariantActions,
                                        textAlign = TextAlign.End,
                                    )
                                },
                                onClick = { uriHandler.openUri("https://www.pixiv.net") },
                            )
                        }
                    }
                }

                item(key = "thanks") {
                    Column(
                        modifier = Modifier
                            .padding(
                                bottom = WindowInsets.navigationBars.asPaddingValues()
                                    .calculateBottomPadding(),
                            )
                            .fillParentMaxHeight(),
                    ) {
                        var expanded by remember { mutableStateOf(true) }
                        val rotation by animateFloatAsState(
                            targetValue = if (expanded) 90f else -90f,
                            animationSpec = tween(durationMillis = 200),
                            label = "thanksRotation",
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Card(
                            modifier = Modifier
                                .padding(horizontal = 16.dp)
                                .clip(ContinuousRoundedRectangle(20.dp))
                                .clickable { expanded = !expanded }
                                .then(
                                    if (glassCards) {
                                        Modifier.textureBlur(
                                            backdrop = backdrop!!,
                                            shape = ContinuousRoundedRectangle(20.dp),
                                            blurRadius = 60f,
                                            colors = BlurDefaults.blurColors(blendColors = cardBlend),
                                        )
                                    } else {
                                        Modifier
                                    },
                                ),
                            colors = if (glassCards) {
                                CardDefaults.defaultColors(Color.Transparent, Color.Transparent)
                            } else {
                                CardDefaults.defaultColors()
                            },
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = 18.dp,
                                        end = 18.dp,
                                        top = 20.dp,
                                        bottom = 17.dp,
                                    ),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    NexioText(
                                        text = t(R.string.special_thanks),
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = NexioTheme.colorScheme.onSurface,
                                    )
                                    Icon(
                                        imageVector = NexioIcons.ChevronForward,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .graphicsLayer {
                                                rotationZ = rotation
                                            },
                                        tint = NexioTheme.colorScheme.onSurfaceVariantActions,
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                CardExpand(visible = expanded) {
                                    Column {
                                        Spacer(modifier = Modifier.height(16.dp))
                                        ThanksRow(t(R.string.icon_design), "Alittlejelly") {
                                            uriHandler.openUri("https://github.com/Alittlejelly")
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        ThanksRow(t(R.string.features_data_layer_reference), "Hikari-Pixiv") {
                                            uriHandler.openUri("https://github.com/silorny/Hikari-Pixiv")
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        ThanksRow(t(R.string.ui_landscape_adaptation), "Sennagi") {
                                            uriHandler.openUri("https://github.com/Sennagi")
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        ThanksRow(t(R.string.onboarding_design_credit), "NexioSchedule") {
                                            uriHandler.openUri("https://github.com/HaoZai000/NexioSchedule")
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        ThanksRow("NexioUI", "HaoZai000") {
                                            uriHandler.openUri("https://github.com/HaoZai000/NexioUI")
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        ThanksRow("SoftGlass", "HaoZai000") {
                                            uriHandler.openUri("https://github.com/HaoZai000/SoftGlass")
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        ThanksRow("Miuix", "Yukonga") {
                                            uriHandler.openUri("https://github.com/compose-miuix-ui/miuix")
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        ThanksRow("OkHttp", "Square") {
                                            uriHandler.openUri("https://github.com/square/okhttp")
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        ThanksRow("Coil", "Coil-kt") {
                                            uriHandler.openUri("https://github.com/coil-kt/coil")
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        ThanksRow(t(R.string.technical_support), "SoxiaLiSA") {
                                            uriHandler.openUri("https://github.com/SoxiaLiSA")
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        ThanksRow(t(R.string.community_contributions), "suiren0219 · tanxue0118 · SystemTemp") {
                                            uriHandler.openUri("https://github.com/Rinrroy/Pexiov/graphs/contributors")
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        ThanksRow("Gson", "Google") {
                                            uriHandler.openUri("https://github.com/google/gson")
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        ThanksRow("kotlinx-datetime", "JetBrains") {
                                            uriHandler.openUri("https://github.com/Kotlin/kotlinx-datetime")
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        ThanksRow("AndroidX / Jetpack Compose", "Google") {
                                            uriHandler.openUri("https://developer.android.com/jetpack/androidx")
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.defaultColors(
                                color = Color.Transparent,
                            ),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                NexioText(
                                    text = "© 2026 Pexiov",
                                    fontSize = 13.sp,
                                    color = NexioTheme.colorScheme.onSurfaceVariantActions,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThanksRow(name: String, author: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NexioText(
            text = name,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = NexioTheme.colorScheme.primary,
            modifier = Modifier.clickable(onClick = onClick),
        )
        NexioText(
            text = author,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = NexioTheme.colorScheme.onSurfaceVariantActions,
        )
    }
}
