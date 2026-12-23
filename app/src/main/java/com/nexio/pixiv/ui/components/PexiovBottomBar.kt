package com.nexio.pixiv.ui.components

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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.bottombar.BottomBar
import com.haooz.nexioui.bottombar.BottomBarItem
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.ui.glass.AppMaterialSettings

/** 底栏高度。 */
val BottomBarHeight: Dp = 56.dp

/** 底栏与屏幕底边的间隙。 */
val BottomBarBottomGap: Dp = 8.dp

/** 沿用原四格底栏 84% 的总宽，五项共享同一视觉宽度与手势坐标。 */
private const val PillWidthFraction = 0.84f

/** 当前主界面是否有底栏（平板走侧栏时为 false）；列表底部留白按它算。 */
val LocalHasBottomBar = staticCompositionLocalOf { true }

/**
 * 列表最后一项的底部留白 = 底栏占位（高度 + 导航条 + 间隙）+ 卡片与底栏之间的间隙。
 * 各页 contentPadding.bottom 统一用它，不再硬编码；平板（无底栏）只留导航条 + 间隙。
 */
@Composable
fun bottomBarContentPadding(): Dp {
    val navBar = WindowInsets.navigationBars
        .asPaddingValues().calculateBottomPadding()
    if (!LocalHasBottomBar.current) return navBar + 12.dp
    // 手机横屏底栏（左下导航胶囊 + 右下搜索圆钮）比竖屏底栏略高、且贴边更紧
    if (rememberIsPhoneLandscape()) return landscapeContentBottomPadding()
    return BottomBarHeight + BottomBarBottomGap + navBar + 12.dp
}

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
) {
    if (items.isEmpty()) return
    val iconTint = NexioTheme.colorScheme.onSurfaceContainer.copy(alpha = 0.8f)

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
                modifier = Modifier.width(pillWidth).height(height),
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
        BottomBar(
            items = items,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            backdrop = backdrop,
            modifier = modifier,
            height = height,
            tabWidthFraction = pillWidthFraction / items.size,
            iconSize = iconSize,
            labelFontSize = labelFontSize,
            horizontalItems = horizontal,
        )
    }
}
