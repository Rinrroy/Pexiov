package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.melt.GlassMeltConfig
import com.haooz.softglass.melt.GlassMeltGroup
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.PixivisionItem
import com.nexio.pixiv.ui.RecommendViewModel
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.NovelCard
import com.nexio.pixiv.ui.components.PixivisionCarousel
import com.nexio.pixiv.ui.components.StateCard
import com.nexio.pixiv.ui.components.TileSkeleton
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import com.nexio.pixiv.ui.components.rememberDocumentMustRecord
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState

private val PullRefreshTexts = listOf("下拉刷新", "松手刷新", "刷新中…", "刷新完成")

/**
 * 首页推荐（照官方 App 主页分三栏）：插画 / 漫画 / 小说，都是按账号口味的推荐。
 * 未登录时提示去登录，不请求接口。
 * 下拉刷新走 miuix PullToRefresh 标准动画；首屏未回来时先铺脉冲占位格（高 = 宽 × 2）。
 * 三栏各用各的游标续页，第一次切到某栏才拉首屏。
 */
@Composable
fun RecommendScreen(
    viewModel: RecommendViewModel,
    listState: LazyListState,
    scrollBehavior: SharedScrollBehavior,
    onOpenDetail: (Illust) -> Unit,
    onOpenLogin: () -> Unit,
    onOpenPixivision: (PixivisionItem) -> Unit = {},
    favorites: com.nexio.pixiv.data.FavoritesStore? = null,
    onOpenNovel: (Novel) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // 数据在 ViewModel 里跨页面切换存活：切 tab / 从二级页回来直接复用，不重新请求
    LaunchedEffect(AuthManager.isLoggedIn, viewModel.tab) {
        if (AuthManager.isLoggedIn) {
            when (viewModel.tab) {
                0 -> viewModel.ensureLoaded()
                1 -> viewModel.ensureMangaLoaded()
                else -> viewModel.ensureNovelsLoaded()
            }
        } else {
            viewModel.clear()
        }
    }

    val columns = AppSettings.gridColumns
    val tab = viewModel.tab
    val topPadding = topBarContentTopPadding(scrollBehavior)
    val bottomPadding = bottomBarContentPadding()

    if (!AuthManager.isLoggedIn) {
        Box(
            modifier = modifier.fillMaxSize().padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column2(
                title = "登录后查看专属推荐",
                action = "去登录",
                onAction = onOpenLogin,
            )
        }
        return
    }

    val shown = remember(viewModel.items, MuteStore.version, AppSettings.r18Enabled, AppSettings.r18gEnabled, AppSettings.showAi) {
        ContentFilter.visible(viewModel.items)
    }
    val shownManga = remember(
        viewModel.mangaItems,
        MuteStore.version,
        AppSettings.r18Enabled,
        AppSettings.r18gEnabled,
        AppSettings.showAi,
    ) {
        ContentFilter.visible(viewModel.mangaItems)
    }
    val shownNovels = remember(
        viewModel.novels,
        MuteStore.version,
        AppSettings.r18Enabled,
        AppSettings.r18gEnabled,
        AppSettings.showAi,
    ) {
        viewModel.novels.filterNot { MuteStore.hidden(it.id, it.userId, it.tags, novel = true) }
    }

    val refreshColor = NexioTheme.colorScheme.onSurfaceVariant
    val density = LocalDensity.current
    val surface = NexioTheme.colorScheme.surface
    val noneTier = AppMaterialSettings.isNoneTier()
    // 推荐页自己的一层采样层：顶部分段切换是 NexioUI 玻璃控件，画在这层之外采这层
    val pageBackdrop = rememberLayerBackdrop()
    val mustRecord = rememberDocumentMustRecord(scrollBehavior)
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var tabsHeightPx by remember { mutableIntStateOf(0) }
    val contentTop = topPadding + with(density) { tabsHeightPx.toDp() } + 8.dp
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().then(
                if (noneTier) {
                    Modifier
                } else {
                    Modifier.layerBackdrop(
                        pageBackdrop,
                        recordKey = listOf(tab, tabsHeightPx, columns, shown.size, shownManga.size, shownNovels.size),
                        mustRecord = mustRecord,
                    )
                },
            ),
        ) {
            Box(Modifier.fillMaxSize().background(surface)) {
                PullToRefresh(
                    isRefreshing = when (tab) {
                        0 -> viewModel.refreshing
                        1 -> viewModel.mangaRefreshing
                        else -> viewModel.novelsRefreshing
                    },
                    onRefresh = { viewModel.refresh() },
                    modifier = Modifier.fillMaxSize(),
                    pullToRefreshState = rememberPullToRefreshState(),
                    // 刷新头落点只由 contentPadding.top 决定：落在折叠顶栏下方
                    contentPadding = PaddingValues(top = topPadding),
                    color = refreshColor,
                    refreshTexts = PullRefreshTexts,
                    refreshTextStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = refreshColor),
                ) {
                    when (tab) {
                        0 -> IllustRecommendTab(
                            items = shown,
                            loading = viewModel.loading,
                            loaded = viewModel.loaded,
                            loadingMore = viewModel.loadingMore,
                            endReached = viewModel.endReached,
                            error = viewModel.error,
                            columns = columns,
                            listState = listState,
                            scrollBehavior = scrollBehavior,
                            topPadding = contentTop,
                            bottomPadding = bottomPadding,
                            pixivision = viewModel.pixivision,
                            onOpenPixivision = onOpenPixivision,
                            onOpenDetail = onOpenDetail,
                            loadMore = viewModel::loadMore,
                            reload = { viewModel.load() },
                            tab = viewModel.tab,
                            onSelectTab = viewModel::selectTab,
                        )

                        1 -> IllustRecommendTab(
                            items = shownManga,
                            loading = viewModel.mangaLoading,
                            loaded = viewModel.mangaLoaded,
                            loadingMore = viewModel.mangaLoadingMore,
                            endReached = viewModel.mangaEndReached,
                            error = viewModel.mangaError,
                            columns = columns,
                            listState = listState,
                            scrollBehavior = scrollBehavior,
                            topPadding = contentTop,
                            bottomPadding = bottomPadding,
                            pixivision = emptyList(),
                            onOpenPixivision = onOpenPixivision,
                            onOpenDetail = onOpenDetail,
                            loadMore = viewModel::loadMore,
                            reload = { viewModel.loadManga() },
                            tab = viewModel.tab,
                            onSelectTab = viewModel::selectTab,
                        )

                        else -> NovelRecommendTab(
                            novels = shownNovels,
                            loading = viewModel.novelsLoading,
                            loaded = viewModel.novelsLoaded,
                            loadingMore = viewModel.novelsLoadingMore,
                            endReached = viewModel.novelsEndReached,
                            error = viewModel.novelsError,
                            scrollBehavior = scrollBehavior,
                            topPadding = contentTop,
                            bottomPadding = bottomPadding,
                            tab = viewModel.tab,
                            onSelectTab = viewModel::selectTab,
                            onOpenNovel = onOpenNovel,
                            loadMore = viewModel::loadMore,
                            reload = { viewModel.loadNovels() },
                        )
                    }
                }
            }
        }
        // 玻璃分段切换（NexioUI SegmentedControl）：插画 / 漫画 / 小说，采样层之外
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .offset {
                    IntOffset(
                        0,
                        (with(this) { statusBar.toPx() } + scrollBehavior.currentHeightPx + 8.dp.toPx())
                            .roundToInt(),
                    )
                }
                .padding(horizontal = 16.dp)
                .onSizeChanged { tabsHeightPx = it.height },
        ) {
            GlassMeltGroup(
                modifier = Modifier.fillMaxWidth(),
                config = GlassMeltConfig(enabled = false),
            ) {
                SegmentedControl(
                    options = listOf("插画", "漫画", "小说"),
                    selectedIndex = viewModel.tab.coerceIn(0, 2),
                    onSelect = viewModel::selectTab,
                    backdrop = pageBackdrop,
                    surfaceAlpha = AppMaterialSettings.segmentedGlassAlpha(),
                    selectOnPress = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** 插画 / 漫画共用的推荐列表：单列大卡或 N 列瀑布流，顶部是分类标签栏。 */
@Composable
private fun IllustRecommendTab(
    items: List<Illust>,
    loading: Boolean,
    loaded: Boolean,
    loadingMore: Boolean,
    endReached: Boolean,
    error: String?,
    columns: Int,
    listState: LazyListState,
    scrollBehavior: SharedScrollBehavior,
    topPadding: androidx.compose.ui.unit.Dp,
    bottomPadding: androidx.compose.ui.unit.Dp,
    pixivision: List<PixivisionItem>,
    onOpenPixivision: (PixivisionItem) -> Unit,
    onOpenDetail: (Illust) -> Unit,
    loadMore: () -> Unit,
    reload: () -> Unit,
    tab: Int,
    onSelectTab: (Int) -> Unit,
) {
    if (error != null && items.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column2(title = error, action = "重试", onAction = reload)
        }
        return
    }
    when {
        columns <= 1 -> {
            // 上滑接近底部时自动续接下一页（不要求回到顶部刷新）
            LaunchedEffect(listState) {
                snapshotFlow {
                    val info = listState.layoutInfo
                    (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
                }.distinctUntilChanged().collect { (last, total) ->
                    if (total > 0 && last >= total - 3) loadMore()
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
                // 顶部锚点：避免列表从空变为有内容时被尾部项钉住而跳到末尾
                item(key = "top-anchor") { Spacer(Modifier.height(0.dp)) }
                if (pixivision.isNotEmpty()) {
                    item(key = "pixivision") {
                        PixivisionCarousel(
                            items = pixivision,
                            onOpen = onOpenPixivision,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                }
                if (items.isEmpty()) {
                    items(count = 4, key = { "sk-$it" }) { TileSkeleton() }
                } else {
                    items(items, key = { it.id }) { illust ->
                        IllustCard(illust = illust, onClick = { onOpenDetail(illust) })
                    }
                    item(key = "recommend-footer") {
                        RecommendFooter(loadingMore = loadingMore, loadMore = loadMore, endReached = endReached)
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
                    if (total > 0 && last >= total - columns * 2) loadMore()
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
                item(key = "top-anchor", span = StaggeredGridItemSpan.FullLine) { Spacer(Modifier.height(0.dp)) }
                if (pixivision.isNotEmpty()) {
                    item(key = "pixivision", span = StaggeredGridItemSpan.FullLine) {
                        PixivisionCarousel(
                            items = pixivision,
                            onOpen = onOpenPixivision,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                }
                if (items.isEmpty() && !loaded) {
                    items(count = columns * 4, key = { "sk-$it" }) { TileSkeleton() }
                } else if (items.isEmpty()) {
                    item(key = "empty", span = StaggeredGridItemSpan.FullLine) {
                        StateCard(text = "暂时没有推荐，待会儿再来看看")
                    }
                } else {
                    items(items, key = { it.id }) { illust ->
                        IllustTile(illust = illust, favorites = null, onClick = { onOpenDetail(illust) })
                    }
                    item(key = "recommend-footer", span = StaggeredGridItemSpan.FullLine) {
                        RecommendFooter(loadingMore = loadingMore, loadMore = loadMore, endReached = endReached)
                    }
                }
            }
        }
    }
    // loading 仅用于防止未使用的告警；首屏骨架在 items 为空时已铺
    if (loading && items.isNotEmpty()) Unit
}

/** 推荐页 · 小说栏：NovelCard 列表，顶部是分类标签栏。 */
@Composable
private fun NovelRecommendTab(
    novels: List<Novel>,
    loading: Boolean,
    loaded: Boolean,
    loadingMore: Boolean,
    endReached: Boolean,
    error: String?,
    scrollBehavior: SharedScrollBehavior,
    topPadding: androidx.compose.ui.unit.Dp,
    bottomPadding: androidx.compose.ui.unit.Dp,
    tab: Int,
    onSelectTab: (Int) -> Unit,
    onOpenNovel: (Novel) -> Unit,
    loadMore: () -> Unit,
    reload: () -> Unit,
) {
    if (error != null && novels.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column2(title = error, action = "重试", onAction = reload)
        }
        return
    }
    val listState = rememberLazyListState()
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }.distinctUntilChanged().collect { (last, total) ->
            if (total > 0 && last >= total - 3) loadMore()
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
        item(key = "top-anchor") { Spacer(Modifier.height(0.dp)) }
        when {
            novels.isEmpty() && (loading || !loaded) -> item(key = "novels-loading") {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            novels.isEmpty() -> item(key = "novels-empty") {
                StateCard(text = "暂时没有推荐的小说，待会儿再来看看")
            }
            else -> {
                items(novels, key = { "n-${it.id}" }) { novel ->
                    NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
                }
                item(key = "novels-footer") {
                    RecommendFooter(loadingMore = loadingMore, loadMore = loadMore, endReached = endReached)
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
    Column(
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
