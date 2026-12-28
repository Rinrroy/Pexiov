package com.nexio.pixiv.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.bottombar.BottomBar
import com.haooz.nexioui.bottombar.BottomBarItem
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.melt.GlassMeltConfig
import com.haooz.softglass.melt.GlassMeltGroup
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import com.nexio.pixiv.ui.morph.BottomDockBounds

/** 底栏高度。 */
val BottomBarHeight: Dp = 56.dp

/**
 * 底部悬浮元素距屏幕底部的统一间距（同 NexioSchedule bottomFloatingPadding）：
 * 有系统安全区 = 导航条 inset + 2dp；无安全区 = 22dp 硬下限。
 * 首页底栏、编辑底栏、横屏悬浮件共用，避免各写常量错位。
 */
@Composable
internal fun bottomFloatingPadding(): Dp {
    val navBarBottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return maxOf(navBarBottomInset + 2.dp, 22.dp)
}

/** 底栏占可用宽度的 84%，各项共享同一视觉宽度与手势坐标。 */
internal const val PillWidthFraction = 0.84f

/** 当前主界面是否有底栏（平板走侧栏时为 false）；列表底部留白按它算。 */
val LocalHasBottomBar = staticCompositionLocalOf { true }

/**
 * 主界面各页列表的底部留白，统一 120dp（覆盖底栏、导航条与卡片间隙；横竖屏/平板同值）。
 * 各页 contentPadding.bottom 与个人页内边距统一用它。
 */
@Composable
fun bottomBarContentPadding(): Dp = 120.dp

/**
 * 底栏（NexioSchedule 同款分档）：
 * - 液态档 → [LiquidGlassBottomBar]：可见栏 + 滑块共用录制层，滑块带透镜折射与色散，按压放大；
 * - 其余档 → NexioUI 库内 [BottomBar]：材质由 [com.haooz.nexioui.material.NexioMaterial] 门面统一决定
 *   （柔光保留折射与边光、磨砂关折射只留模糊、无材质退实色）。
 */
@Composable
fun PexiovBottomBar(
    items: List<BottomBarItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    height: Dp = BottomBarHeight,
    /** 胶囊占可用宽度的比例；手机横屏底栏外层已限定宽度，传 1f 让胶囊铺满那一段。 */
    pillWidthFraction: Float = PillWidthFraction,
    /** 页签内容改为「图标在左、文字在右」横排（参考 MGAide 横屏导航胶囊）。 */
    horizontal: Boolean = false,
    iconSize: Dp = 24.dp,
    labelFontSize: TextUnit = 11.sp,
    /** 非空时把胶囊实际占位登记到 [BottomDockBounds]（主界面底栏用，供一镜到底判断卡片是否与底栏重叠）。 */
    dockBoundsKey: String? = null,
) {
    if (items.isEmpty()) return
    val iconTint = NexioTheme.colorScheme.onSurfaceContainer.copy(alpha = 0.8f)
    DisposableEffect(dockBoundsKey) {
        onDispose { if (dockBoundsKey != null) BottomDockBounds.clear(dockBoundsKey) }
    }

    // 主界面底栏关闭融球：把整条底栏放进禁用融球的玻璃组，NexioUI BottomBar
    // 内部即便按材质档传了 melt，也不会与页面里的其它玻璃控件融合轮廓。
    GlassMeltGroup(config = GlassMeltConfig(enabled = false)) {
        if (AppMaterialSettings.isLiquidTier()) {
            BoxWithConstraints(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val pillWidth = maxWidth * pillWidthFraction
                LiquidGlassBottomBar(
                    selectedTabIndex = { selectedIndex },
                    onTabSelected = onSelect,
                    backdrop = backdrop,
                    tabsCount = items.size,
                    barHeight = height,
                    sliderHeight = height - 8.dp,
                    modifier = Modifier
                        .width(pillWidth)
                        .height(height)
                        .dockBoundsObserver(dockBoundsKey, fraction = 1f),
                ) {
                    items.forEachIndexed { index, item ->
                        if (horizontal) {
                            // 横屏：图标在左、文字在右，省掉上下两行的竖向占位（MGAide 同款摆法）
                            LiquidGlassBottomTabRow(onClick = { onSelect(index) }) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.contentDescription,
                                    modifier = Modifier.size(iconSize),
                                    tint = iconTint,
                                )
                                NexioText(
                                    text = item.label,
                                    fontSize = labelFontSize,
                                    color = iconTint,
                                    maxLines = 1,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                                )
                            }
                        } else {
                            LiquidGlassBottomTab(onClick = { onSelect(index) }) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.contentDescription,
                                    modifier = Modifier.size(iconSize),
                                    tint = iconTint,
                                )
                                NexioText(text = item.label, fontSize = labelFontSize, color = iconTint, maxLines = 1)
                            }
                        }
                    }
                }
            }
        } else {
            // 库内 BottomBar 的外框铺满整行、胶囊在中间按 pillWidthFraction 居中：
            // 量外框矩形后按比例算出胶囊矩形再登记。
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .height(height)
                    .dockBoundsObserver(dockBoundsKey, fraction = pillWidthFraction),
            ) {
                BottomBar(
                    items = items,
                    selectedIndex = selectedIndex,
                    onSelect = onSelect,
                    backdrop = backdrop,
                    modifier = Modifier.fillMaxWidth(),
                    height = height,
                    tabWidthFraction = pillWidthFraction / items.size,
                    iconSize = iconSize,
                    labelFontSize = labelFontSize,
                    horizontalItems = horizontal,
                )
            }
        }
    }
}

/**
 * 把本节点的根坐标矩形（或按 [fraction] 居中收窄后的子矩形）登记给 [BottomDockBounds]。
 * [fraction] = 1 表示节点本身就是可见胶囊（液态档 / 横屏胶囊 / 搜索圆钮）。
 */
internal fun Modifier.dockBoundsObserver(key: String?, fraction: Float): Modifier {
    if (key == null) return this
    return this.onGloballyPositioned { coords ->
        val bounds = coords.boundsInRoot()
        val width = bounds.width * fraction
        val left = bounds.left + (bounds.width - width) / 2f
        BottomDockBounds.put(key, Rect(left, bounds.top, left + width, bounds.bottom))
    }
}
