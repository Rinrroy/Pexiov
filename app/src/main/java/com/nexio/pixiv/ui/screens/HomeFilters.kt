package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.topappbar.CollapsibleTopAppBarDefaults
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.data.FollowFeed
import com.nexio.pixiv.data.HomeTab
import com.nexio.pixiv.ui.FeedViewModel
import com.nexio.pixiv.ui.MainHeaderMetrics
import com.nexio.pixiv.ui.PageSwitchState
import com.nexio.pixiv.ui.RankingBoardHeight
import com.nexio.pixiv.ui.RankingControls
import com.nexio.pixiv.ui.RankingControlsState
import com.nexio.pixiv.ui.RankingViewModel
import com.nexio.pixiv.ui.components.KindSegmentHeight
import com.nexio.pixiv.ui.components.tabletNavRailStartPadding
import kotlin.math.abs
import kotlin.math.roundToInt

internal val HomeFilterGap = 8.dp
private val PinnedFilterGap = MainHeaderMetrics.TopPadding

/** 首项里主分段和胶囊一起滚动。单列和瀑布流的 scrollEdge 都从首项起点计算位移。 */
private fun Density.filterThresholdPx(hasSegments: Boolean): Int {
    val above = if (hasSegments) MainHeaderMetrics.RowHeight.roundToPx() + HomeFilterGap.roundToPx() else 0
    return above + HomeContentTopGap.roundToPx() - PinnedFilterGap.roundToPx()
}

/** 主分段滑过折叠顶栏的过程中，标题和搜索同步淡出。 */
internal fun Density.rankingTitleAlpha(scrolledPx: Float): Float =
    ((filterThresholdPx(true) - scrolledPx) / MainHeaderMetrics.RowHeight.toPx()).coerceIn(0f, 1f)

/** 首项离屏后 scrolledPx 可能是很大的占位值。换周期时只保留页头实际滚过的部分。 */
internal fun Density.rankingPeriodOffsetPx(scrolledPx: Float): Int {
    val threshold = filterThresholdPx(true)
    return (scrolledPx.coerceIn(0f, threshold.toFloat()) + rankingBarShiftPx(scrolledPx)).roundToInt()
}

/** 榜名行离开列表后仍然跟手上移，直到它的中心与原顶栏标题中心重合。 */
internal fun Density.rankingBarShiftPx(scrolledPx: Float): Float {
    val travel = (CollapsibleTopAppBarDefaults.CollapsedHeight + RankingBoardHeight) / 2 + PinnedFilterGap
    return (scrolledPx - filterThresholdPx(true)).coerceIn(0f, travel.toPx())
}

@Composable
private fun filtersPinned(behavior: SharedScrollBehavior, hasSegments: Boolean): Boolean {
    val threshold = LocalDensity.current.filterThresholdPx(hasSegments)
    val pinned by remember(behavior, threshold) { derivedStateOf { behavior.edge.scrolledPx >= threshold } }
    return pinned
}

@Composable
internal fun InlineHomeFilters(
    behavior: SharedScrollBehavior,
    hasSegments: Boolean = true,
    height: Dp = KindSegmentHeight,
    content: @Composable () -> Unit,
) {
    if (filtersPinned(behavior, hasSegments)) {
        Spacer(Modifier.height(height))
    } else {
        content()
    }
}

/** 与顶栏同层，避免玻璃采样到自己。切页时胶囊随所属页平移，保留侧栏避让。 */
@Composable
internal fun PinnedHomeFilters(
    pager: PageSwitchState,
    behaviors: Map<HomeTab, SharedScrollBehavior>,
    ranking: RankingViewModel,
    rankingControls: RankingControlsState,
    rankingEditing: Boolean,
    feed: FeedViewModel,
    backdrop: GlassBackdrop,
) {
    PinnedFilterPage(
        pager,
        HomeTab.RANKING,
        behaviors.getValue(HomeTab.RANKING),
        hasSegments = true,
        takeOverBar = !rankingEditing,
    ) {
        RankingControls(ranking, rankingControls, backdrop)
    }
    if (feed.owner > 0L && feed.owner == FollowFeed.owner && feed.tab != 1) {
        PinnedFilterPage(pager, HomeTab.FEED, behaviors.getValue(HomeTab.FEED), hasSegments = feedTabs().size > 1) {
            FeedFilters(feed, backdrop)
        }
    }
}

@Composable
private fun PinnedFilterPage(
    pager: PageSwitchState,
    tab: HomeTab,
    behavior: SharedScrollBehavior,
    hasSegments: Boolean,
    takeOverBar: Boolean = false,
    content: @Composable () -> Unit,
) {
    val visible by remember(pager, tab) { derivedStateOf { abs(pager.visual - tab.ordinal) < 1f } }
    if (!visible || !filtersPinned(behavior, hasSegments)) return
    val inset = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    Box(
        Modifier.fillMaxWidth().tabletNavRailStartPadding().clipToBounds()
            .padding(top = inset + CollapsibleTopAppBarDefaults.CollapsedHeight + PinnedFilterGap, bottom = 36.dp)
            .graphicsLayer {
                translationX = (tab.ordinal - pager.visual) * size.width
                if (takeOverBar) translationY = -rankingBarShiftPx(behavior.edge.scrolledPx)
            }
            .padding(horizontal = 16.dp),
    ) {
        content()
    }
}
