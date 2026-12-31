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
import com.nexio.pixiv.ui.components.KindSegmentHeight
import com.nexio.pixiv.ui.components.tabletNavRailStartPadding
import kotlin.math.abs

internal val HomeFilterGap = 8.dp
private val PinnedFilterGap = MainHeaderMetrics.TopPadding

/** 首项里主分段和胶囊一起滚动。单列和瀑布流的 scrollEdge 都从首项起点计算位移。 */
private fun Density.filterThresholdPx(hasSegments: Boolean): Int {
    val above = if (hasSegments) MainHeaderMetrics.RowHeight.roundToPx() + HomeFilterGap.roundToPx() else 0
    return above + HomeContentTopGap.roundToPx() - PinnedFilterGap.roundToPx()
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
    feed: FeedViewModel,
    backdrop: GlassBackdrop,
) {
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
            }
            .padding(horizontal = 16.dp),
    ) {
        content()
    }
}
