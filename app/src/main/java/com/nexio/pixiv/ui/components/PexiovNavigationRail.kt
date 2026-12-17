package com.nexio.pixiv.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.Promotions
import com.haooz.nexioui.icon.extended.Settings
import com.haooz.nexioui.icon.extended.Sort
import com.haooz.nexioui.tabletnav.TabletNavItem
import com.haooz.nexioui.tabletnav.TabletNavState
import com.haooz.nexioui.tabletnav.TabletNavigation
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.PrefsKeys
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop

/** 展开侧栏占位宽度占屏宽比例（上游 TabletNavSideWidthFraction）。 */
const val TabletNavSideWidthFraction = 0.22f

/** 展开态侧栏面板最小宽度（不含左缘间距）。 */
val TabletNavSideExpandedMinWidth = 200.dp

/** 折叠态遮罩（玻璃）宽度。 */
val TabletNavIconRailWidth = 84.dp

/** 遮罩相对屏幕左缘的间距。 */
val TabletNavSideInset = 12.dp

private const val KEY_SIDEBAR_EXPANDED = PrefsKeys.TABLET_SIDEBAR_EXPANDED
private const val KEY_TOP_BAR_MODE = PrefsKeys.TABLET_TOP_BAR_MODE

/** 展开态侧栏总宽（含左缘间距）：屏宽比例与保底取大者。 */
fun tabletNavExpandedWidthDp(screenWidthDp: Float): Dp =
    maxOf(
        screenWidthDp.dp * TabletNavSideWidthFraction,
        TabletNavSideExpandedMinWidth + TabletNavSideInset,
    )

/**
 * 应用侧平板导航状态：全局单例，供内容避让与侧栏共用。
 * 构造值直接取落盘偏好，首帧就是上次离开的样子。
 */
val TabletNavSideState: TabletNavState by lazy {
    val store = runCatching { AppSettings.prefs() }.getOrNull()
    fun read(key: String): Boolean? = store?.let {
        if (it.contains(key)) it.getBoolean(key, false) else null
    }
    TabletNavState(
        expanded = read(KEY_SIDEBAR_EXPANDED) ?: true,
        topBarMode = read(KEY_TOP_BAR_MODE) ?: false,
    )
}

private fun savedExpanded(): Boolean? {
    val store = runCatching { AppSettings.prefs() }.getOrNull() ?: return null
    return if (store.contains(KEY_SIDEBAR_EXPANDED)) store.getBoolean(KEY_SIDEBAR_EXPANDED, false) else null
}

private fun saveNavState(expanded: Boolean, topBarMode: Boolean) {
    try {
        AppSettings.prefs().edit()
            .putBoolean(KEY_SIDEBAR_EXPANDED, expanded)
            .putBoolean(KEY_TOP_BAR_MODE, topBarMode)
            .apply()
    } catch (_: RuntimeException) {
        // prefs 还没初始化时存不下，导航状态退回默认即可，不该因此崩掉
    }
}

/** 库在竖屏首帧会把侧栏折掉；开头几帧把存档顶回去，之后才记录用户的新选择。 */
private const val TABLET_NAV_RESTORE_FRAMES = 8

@Composable
fun rememberTabletNavStatePersistence() {
    LaunchedEffect(Unit) {
        val saved = savedExpanded()
        if (saved != null) {
            val target = if (saved) 1f else 0f
            repeat(TABLET_NAV_RESTORE_FRAMES) {
                if (TabletNavSideState.expanded != saved) TabletNavSideState.expanded = saved
                TabletNavSideState.expandProgress.floatValue = target
                withFrameNanos { }
            }
            if (TabletNavSideState.expanded != saved) TabletNavSideState.expanded = saved
            TabletNavSideState.expandProgress.floatValue = target
        }
        snapshotFlow { TabletNavSideState.expanded to TabletNavSideState.topBarMode }
            .drop(1)
            .collect { (expanded, topBarMode) -> saveNavState(expanded, topBarMode) }
    }
}

/** 横移进度：不夹上界，保留弹簧过冲。 */
private fun tabletNavSlideProgress(): Float =
    TabletNavSideState.morphProgress.floatValue.coerceAtLeast(0f)

/**
 * 顶栏糊层的采样轨道（侧栏展开 / 形变进度之和，单调量）。
 * 传给 ProgressiveBlurTopBar.sampleTrack：侧栏形态变化过程中糊层逐帧失效重绘，跟手重采样。
 * 只在绘制期调用，不进组合。
 */
val tabletNavExpandSampleTrack: () -> Float = {
    TabletNavSideState.expandProgress.floatValue + TabletNavSideState.morphProgress.floatValue
}

/**
 * 主页采样层的录制判据：下列任一变化就补录一帧（闭包自带上一帧比较，绘制期求值不触发重组）。
 * - 侧栏展开 / 折叠 morph 进度变化（内容随形态横移）；
 * - 列表滚动、折叠顶栏位移、过滚动回弹；
 * - 切页转场（pager 滑动中）、滚动进行中；
 * - 续录帧（[forceRecordFrames]）与采样指纹变化（[resampleEpoch]）。
 */
@Composable
fun rememberMainContentMustRecord(
    scrollBehavior: SharedScrollBehavior,
    listState: LazyListState,
    pagerState: PagerState,
    forceRecordFrames: IntArray,
    resampleEpoch: IntState,
): () -> Boolean {
    val latestScroll = rememberUpdatedState(scrollBehavior)
    val latestEpoch = rememberUpdatedState(resampleEpoch)
    return remember(scrollBehavior, listState, pagerState, forceRecordFrames) {
        var lastExpand = Float.NaN
        var lastMorph = Float.NaN
        var lastHeightOffset = Float.NaN
        var lastScrolled = Float.NaN
        var lastOverScroll = Float.NaN
        var lastEpoch = -1
        {
            val expand = TabletNavSideState.expandProgress.floatValue
            val morph = TabletNavSideState.morphProgress.floatValue
            val navMoved = expand != lastExpand || morph != lastMorph
            lastExpand = expand
            lastMorph = morph

            val sb = latestScroll.value
            val heightOffset = sb.state.heightOffset
            val scrolled = sb.edge.scrolledPx
            val overScroll = sb.edge.overScrollPx
            val scrollMoved = heightOffset != lastHeightOffset || scrolled != lastScrolled ||
                overScroll != lastOverScroll || overScroll != 0f
            lastHeightOffset = heightOffset
            lastScrolled = scrolled
            lastOverScroll = overScroll

            val epoch = latestEpoch.value.intValue
            val epochBumped = epoch != lastEpoch
            lastEpoch = epoch

            val force = forceRecordFrames[0] > 0
            if (force) forceRecordFrames[0] -= 1

            navMoved || scrollMoved || epochBumped || force ||
                listState.isScrollInProgress ||
                pagerState.isScrollInProgress ||
                pagerState.currentPage != pagerState.settledPage
        }
    }
}

/**
 * 内容区左侧的避让宽度（上游 tabletNavRailStartPadding 口径）：
 * 竖屏：展开是纯叠层，内容恒按折叠轨避让；横屏：展开仍让位给侧栏。
 */
@Composable
fun tabletNavRailStartPadding(): Modifier {
    val config = LocalConfiguration.current
    val widthDp = config.screenWidthDp
    if (widthDp < 600) return Modifier
    val isPortrait = config.screenHeightDp > widthDp
    val density = LocalDensity.current
    val collapsedTotalPx = with(density) { (TabletNavSideInset + TabletNavIconRailWidth).toPx() }
    val expandedWidthPx = with(density) { tabletNavExpandedWidthDp(widthDp.toFloat()).toPx() }
    if (isPortrait) {
        return TabletNavRailTargetPaddingElement(collapsedTotalPx, collapsedTotalPx)
            .offset {
                val morph = tabletNavSlideProgress()
                val layoutPad = if (TabletNavSideState.topBarMode) 0f else collapsedTotalPx
                IntOffset(
                    (collapsedTotalPx * (1f - morph).coerceAtLeast(0f) - layoutPad).roundToInt(),
                    0,
                )
            }
    }
    return TabletNavRailTargetPaddingElement(collapsedTotalPx, expandedWidthPx)
        .offset {
            val p = TabletNavSideState.expandProgress.floatValue
            val basePad = if (TabletNavSideState.expanded) expandedWidthPx else collapsedTotalPx
            val layoutPad = if (TabletNavSideState.topBarMode) 0f else basePad
            val morph = tabletNavSlideProgress()
            IntOffset(
                (
                    (lerp(collapsedTotalPx, expandedWidthPx, p) - basePad) +
                        (basePad * (1f - morph).coerceAtLeast(0f) - layoutPad)
                    ).roundToInt(),
                0,
            )
        }
}

private class TabletNavRailTargetPaddingElement(
    private val collapsedTotalPx: Float,
    private val expandedWidthPx: Float,
) : androidx.compose.ui.layout.LayoutModifier {

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val padPx = if (TabletNavSideState.topBarMode) {
            0f
        } else if (TabletNavSideState.expanded) {
            expandedWidthPx
        } else {
            collapsedTotalPx
        }
        val padInt = padPx.roundToInt().coerceAtLeast(0)
        val placeable = measurable.measure(
            constraints.copy(
                minWidth = (constraints.minWidth - padInt).coerceAtLeast(0),
                maxWidth = (constraints.maxWidth - padInt).coerceAtLeast(0),
            ),
        )
        val width = (placeable.width + padInt).coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = placeable.height.coerceIn(constraints.minHeight, constraints.maxHeight)
        return layout(width, height) {
            placeable.placeRelative(padInt, 0)
        }
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is TabletNavRailTargetPaddingElement) return false
        return collapsedTotalPx == other.collapsedTotalPx && expandedWidthPx == other.expandedWidthPx
    }

    override fun hashCode(): Int {
        var result = collapsedTotalPx.hashCode()
        result = 31 * result + expandedWidthPx.hashCode()
        return result
    }
}

/**
 * 平板侧栏导航（照搬 NexioSchedule LiquidNavigationRail）：
 * 侧栏与顶栏胶囊由 NexioUI 的 [TabletNavigation] 统一绘制，应用只提供导航项与文案。
 */
@Composable
fun PexiovNavigationRail(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    items: List<TabletNavItem> = listOf(
        TabletNavItem(icon = NexioIcons.Promotions, label = "推荐", inTopBar = true),
        TabletNavItem(icon = NexioIcons.Sort, label = "排行", inTopBar = true),
        TabletNavItem(icon = NexioIcons.FavoritesFill, label = "星标", inTopBar = true),
        TabletNavItem(icon = NexioIcons.Settings, label = "设置", inTopBar = true),
    ),
) {
    rememberTabletNavStatePersistence()

    TabletNavigation(
        items = items,
        selectedIndex = selectedTab,
        onSelect = onTabSelected,
        backdrop = backdrop,
        state = TabletNavSideState,
        // 左缘安全区由窗口 insets 给（横屏摄像孔区）；侧栏本身的 12dp 边距库内已画
        // （TabletNavDefaults.SideInset），这里不再额外叠加，否则左边距翻倍。
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Left)),
        screenCornerRadiusPx = 0f,
        navigationLabel = "导航",
        backToNow = null,
    )
}
