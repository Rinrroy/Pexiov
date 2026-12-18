package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.ui.RecommendViewModel
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.PixivisionCarousel
import com.nexio.pixiv.ui.components.StateCard
import com.nexio.pixiv.ui.components.TileSkeleton
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import kotlinx.coroutines.flow.distinctUntilChanged
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState

private val PullRefreshTexts = listOf("下拉刷新", "松手刷新", "刷新中…", "刷新完成")

/**
 * 首页推荐：登录后取 v1/illust/recommended（按账号口味）。
 * 未登录时提示去登录，不请求接口。
 * 下拉刷新走 miuix PullToRefresh 标准动画；首屏未回来时先铺脉冲占位格（高 = 宽 × 2）。
 */
@Composable
fun RecommendScreen(
    viewModel: RecommendViewModel,
    listState: LazyListState,
    scrollBehavior: SharedScrollBehavior,
    onOpenDetail: (Illust) -> Unit,
    onOpenLogin: () -> Unit,
    onOpenPixivision: (com.nexio.pixiv.data.PixivisionItem) -> Unit = {},
    favorites: com.nexio.pixiv.data.FavoritesStore? = null,
    modifier: Modifier = Modifier,
) {
    // 数据在 ViewModel 里跨页面切换存活：切 tab / 从二级页回来直接复用，不重新请求
    LaunchedEffect(AuthManager.isLoggedIn) {
        if (AuthManager.isLoggedIn) viewModel.ensureLoaded() else viewModel.clear()
    }

    val uriHandler = LocalUriHandler.current
    val columns = AppSettings.gridColumns
    val shown = remember(viewModel.items, MuteStore.version, AppSettings.r18Enabled, AppSettings.r18gEnabled, AppSettings.showAi) {
        com.nexio.pixiv.data.ContentFilter.visible(viewModel.items)
    }
    val topPadding = topBarContentTopPadding(scrollBehavior)
    val bottomPadding = bottomBarContentPadding()

    when {
        !AuthManager.isLoggedIn -> Box(
            modifier = modifier.fillMaxSize().padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column2(
                title = "登录后查看专属推荐",
                action = "去登录",
                onAction = onOpenLogin,
            )
        }

        viewModel.error != null && viewModel.items.isEmpty() -> Box(
            modifier = modifier.fillMaxSize().padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column2(
                title = viewModel.error ?: "加载失败",
                action = "重试",
                onAction = { viewModel.load() },
            )
        }

        else -> {
            val pullState = rememberPullToRefreshState()
            val refreshColor = NexioTheme.colorScheme.onSurfaceVariant
            PullToRefresh(
                isRefreshing = viewModel.refreshing,
                onRefresh = { viewModel.refresh() },
                modifier = modifier.fillMaxSize(),
                pullToRefreshState = pullState,
                // 刷新头落点只由 contentPadding.top 决定：落在折叠顶栏下方
                contentPadding = PaddingValues(top = topPadding),
                color = refreshColor,
                refreshTexts = PullRefreshTexts,
                refreshTextStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = refreshColor),
            ) {
                when {
                    viewModel.items.isEmpty() && viewModel.loaded -> Box(
                        modifier = Modifier.fillMaxSize().padding(20.dp),
                    ) {
                        StateCard(text = "暂时没有推荐，待会儿再来看看")
                    }

                    columns <= 1 -> {
                        // 上滑接近底部时自动续接下一页（不要求回到顶部刷新）
                        LaunchedEffect(listState) {
                            snapshotFlow {
                                val info = listState.layoutInfo
                                (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
                            }.distinctUntilChanged().collect { (last, total) ->
                                if (total > 0 && last >= total - 3) viewModel.loadMore()
                            }
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .scrollEdge(listState, scrollBehavior)
                                .nestedScroll(scrollBehavior.nestedScrollConnection),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = topPadding,
                                bottom = bottomPadding,
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (viewModel.pixivision.isNotEmpty()) {
                                item(key = "pixivision") {
                                    PixivisionCarousel(
                                        items = viewModel.pixivision,
                                        onOpen = onOpenPixivision,
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                }
                            }
                            if (viewModel.items.isEmpty()) {
                                items(count = 4, key = { "sk-$it" }) { TileSkeleton() }
                            } else {
                                items(shown, key = { it.id }) { illust ->
                                    IllustCard(illust = illust, onClick = { onOpenDetail(illust) })
                                }
                                item(key = "recommend-footer") {
                                    RecommendFooter(
                                        loadingMore = viewModel.loadingMore,
                                        loadMore = viewModel::loadMore,
                                        endReached = viewModel.endReached,
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        val gridState = rememberLazyStaggeredGridState()
                        LaunchedEffect(gridState, columns) {
                            snapshotFlow {
                                val info = gridState.layoutInfo
                                (info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1) to info.totalItemsCount
                            }.distinctUntilChanged().collect { (last, total) ->
                                if (total > 0 && last >= total - columns * 2) viewModel.loadMore()
                            }
                        }
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Fixed(columns),
                            state = gridState,
                            modifier = Modifier
                                .fillMaxSize()
                                .scrollEdge(gridState, scrollBehavior)
                                .nestedScroll(scrollBehavior.nestedScrollConnection),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = topPadding,
                                bottom = bottomPadding,
                            ),
                            verticalItemSpacing = 10.dp,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (viewModel.pixivision.isNotEmpty()) {
                                item(key = "pixivision", span = StaggeredGridItemSpan.FullLine) {
                                    PixivisionCarousel(
                                        items = viewModel.pixivision,
                                        onOpen = onOpenPixivision,
                                        modifier = Modifier.padding(bottom = 6.dp),
                                    )
                                }
                            }
                            if (viewModel.items.isEmpty()) {
                                // 首屏未回来：直接铺占位格（高 = 宽 × 2）+ 脉冲
                                items(count = columns * 4, key = { "sk-$it" }) { TileSkeleton() }
                            } else {
                                items(shown, key = { it.id }) { illust ->
                                    IllustTile(illust = illust, favorites = favorites, onClick = { onOpenDetail(illust) })
                                }
                                item(key = "recommend-footer", span = StaggeredGridItemSpan.FullLine) {
                                    RecommendFooter(
                                        loadingMore = viewModel.loadingMore,
                                        loadMore = viewModel::loadMore,
                                        endReached = viewModel.endReached,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendFooter(
    loadingMore: Boolean,
    loadMore: () -> Unit,
    endReached: Boolean,
) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            loadingMore -> CircularProgressIndicator()
            endReached -> NexioText(
                text = "没有更多推荐了",
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            else -> FlatTextButton(text = "加载更多", onClick = loadMore)
        }
    }
}

@Composable
private fun Column2(
    title: String,
    action: String,
    onAction: () -> Unit,
) {
    androidx.compose.foundation.layout.Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        NexioText(
            text = title,
            style = NexioTheme.textStyles.body2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
        )
        FlatTextButton(text = action, onClick = onAction)
    }
}
