package com.nexio.pixiv.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.bottombar.BottomBarItem
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Search
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.morph.BottomDockBounds

/**
 * 横屏底栏相对竖屏的统一缩放比（与 MGAide 的 LandscapeContentScale 同值）。
 *
 * MGAide 的做法不是给横屏另做一套小控件，而是：控件设计尺寸与竖屏**完全同源**，
 * 外层套一层缩小后的 Density 整体按 0.78 绘制（竖屏 56dp 的底栏在横屏视觉约 44dp，
 * 与 MGAide 横屏胶囊 54dp×0.78≈42dp 基本一致）。这样转屏时尺寸关系恒定、不靠逐项改常数。
 */
const val LandscapeContentScale = 0.78f

/** 手机横屏底栏的**视觉**高度（缩放后）。布局尺寸 = 视觉尺寸，见 [ScaledByDensity]。 */
val LandscapeBarHeight: Dp = BottomBarHeight * LandscapeContentScale

/** 横屏底栏与屏幕底边的间隙（不含导航条），比竖屏 8dp 收紧到 MGAide 的 6dp。 */
val LandscapeBarBottomGap: Dp = 6.dp

/** 手机横屏底栏左右边距。 */
internal val LandscapeBarHorizontalPadding = 16.dp

/** 横屏每个页签的设计宽度（缩放前）：横排「图标+文字」需要更宽，96dp × 0.78 ≈ 75dp 视觉。 */
internal val LandscapeTabWidth = 96.dp

/** 横屏页签图标（设计值，×0.78 ≈ 23dp 视觉，与 MGAide 横屏 25dp 图标同档）。 */
private val LandscapeTabIconSize = 30.dp

/** 横屏页签文字（设计值，×0.78 ≈ 10sp 视觉，与 MGAide 的 13sp × 0.78 同档）。 */
private val LandscapeTabLabelSize = 13.sp

/**
 * 手机横屏底栏（布局参考 MGAide 的 MgLandscapeBottomBar：左下导航胶囊、右下圆钮）。
 *
 * 材质完全复用本程序自己的控件，不自绘：
 * - 左下导航胶囊直接是竖屏同款 [PexiovBottomBar]（液态档 LiquidGlassBottomBar 透镜滑块、
 *   其余档 NexioUI BottomBar 按 NexioMaterial 柔光 / 磨砂 / 无材质分档），只是限定宽度贴左；
 * - 右下搜索圆钮是顶栏同款 NexioUI [IconButton]，与胶囊同高、同一 backdrop 采样；
 * - 整组按 [LandscapeContentScale] 用缩小后的 Density 绘制（MGAide 同款），
 * 设计尺寸与竖屏同源，视觉尺寸 = 设计尺寸 × 0.78。
 */
@Composable
fun PexiovLandscapeBar(
    items: List<BottomBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onSearch: () -> Unit,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    /** 退场联动驱动（与竖屏底栏 / 编辑底栏同一组参数，见 [dockFadeBlur]）。 */
    dockProgress: () -> Float = { 0f },
    dockBlurPx: () -> Float = { 0f },
    dockScale: () -> Float = { 1f },
    dockFreezeContent: () -> Boolean = { false },
    /** 非空时把横屏胶囊与搜索圆钮的占位登记到 BottomDockBounds（一镜到底判断卡片是否压到底栏）。 */
    dockBoundsKey: String? = null,
) {
    if (items.isEmpty()) return
    val searchBoundsKey = dockBoundsKey?.let { "${it}_search" }
    DisposableEffect(searchBoundsKey) {
        onDispose { if (searchBoundsKey != null) BottomDockBounds.clear(searchBoundsKey) }
    }
    val currentDockProgress = rememberUpdatedState(dockProgress)
    val dockOffscreenState = remember { derivedStateOf { currentDockProgress.value() > 0.001f } }
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = LandscapeBarHorizontalPadding,
                end = LandscapeBarHorizontalPadding,
                bottom = navBar + LandscapeBarBottomGap,
            ),
    ) {
        ScaledByDensity(scale = LandscapeContentScale) {
            Box(modifier = Modifier.fillMaxWidth()) {
                // 左右两块各自以自身底边中心为锚点缩小 + 模糊 + 淡出（MGAide MgLandscapeBottomBar 同款），
                // 不是整条往一个锚点收；常态下 dockFadeBlur 直接 drawContent，玻璃材质照常实时采样。
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .dockFadeBlur(
                            dockProgress,
                            dockBlurPx,
                            dockScale,
                            originY = 1f,
                            freezeContent = dockFreezeContent,
                        ),
                ) {
                    Box(
                        modifier = Modifier.graphicsLayer {
                            compositingStrategy = if (dockOffscreenState.value) {
                                CompositingStrategy.Offscreen
                            } else {
                                CompositingStrategy.Auto
                            }
                        },
                    ) {
                        PexiovBottomBar(
                            items = items,
                            selectedIndex = selectedIndex,
                            onSelect = onSelect,
                            backdrop = backdrop,
                            // 外层已限定宽度，胶囊铺满这段（不再按屏宽 84% 居中）
                            pillWidthFraction = 1f,
                            // 横屏页签摆法和竖屏不同：图标在左、文字在右（MGAide 横屏胶囊同款），
                            // 不是把竖屏的「图标上、文字下」直接搬过来。
                            horizontal = true,
                            iconSize = LandscapeTabIconSize,
                            labelFontSize = LandscapeTabLabelSize,
                            modifier = Modifier.width(LandscapeTabWidth * items.size),
                            dockBoundsKey = dockBoundsKey,
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .dockFadeBlur(
                            dockProgress,
                            dockBlurPx,
                            dockScale,
                            originY = 1f,
                            freezeContent = dockFreezeContent,
                        )
                        .dockBoundsObserver(searchBoundsKey, fraction = 1f),
                ) {
                    Box(
                        modifier = Modifier.graphicsLayer {
                            compositingStrategy = if (dockOffscreenState.value) {
                                CompositingStrategy.Offscreen
                            } else {
                                CompositingStrategy.Auto
                            }
                        },
                    ) {
                        IconButton(
                            onClick = onSearch,
                            backdrop = backdrop,
                            icon = NexioIcons.Basic.Search,
                            contentDescription = t(R.string.search),
                            buttonHeight = BottomBarHeight,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 按比例缩放一块内容，**布局尺寸就是最终视觉尺寸**（对齐 MGAide 的 ScaledByDensity）。
 *
 * 不用 graphicsLayer：softglass 的 backdrop 采样坐标取自 LayoutCoordinates（布局坐标，
 * 不含 layer 变换），套 graphicsLayer 会出现「视觉被缩、采样窗口没缩」的模糊错位。
 * 改为在缩放容器内提供缩小后的 [Density]，子项内部所有 dp / sp 自动一起收，
 * 布局 == 视觉，采样坐标天然对齐。
 */
@Composable
internal fun ScaledByDensity(
    scale: Float,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val base = LocalDensity.current
    val scaled = remember(base, scale) {
        Density(density = base.density * scale, fontScale = base.fontScale)
    }
    CompositionLocalProvider(LocalDensity provides scaled) {
        Box(modifier = modifier) { content() }
    }
}
