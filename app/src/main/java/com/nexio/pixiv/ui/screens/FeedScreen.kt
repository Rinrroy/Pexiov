package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.melt.GlassMeltConfig
import com.haooz.softglass.melt.GlassMeltGroup
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.FeedEntry
import com.nexio.pixiv.data.FollowFeed
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.SeriesFilter
import com.nexio.pixiv.data.SeriesLibrary
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.data.SeriesStore
import com.nexio.pixiv.ui.FeedViewModel
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.NovelCard
import com.nexio.pixiv.ui.components.bookmarkGesture
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import com.nexio.pixiv.ui.components.rememberDocumentMustRecord
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState

/**
 * 动态页（照官方 App「最新」页）：关注者 / 追更列表 / 好P友 / 最新 四个下划线标签。
 *
 * - 关注者：关注画师的新作，单列大卡或多列瀑布流（列数由设置里的「动态页列数」单独决定）；
 * - 追更列表：系列追更架；
 * - 好P友：按账号口味推荐的用户；
 * - 最新：二级分类「插画·漫画 / 小说」，按最新 id 续页。
 */
@Composable
internal fun FeedScreen(
    viewModel: FeedViewModel,
    scrollBehavior: SharedScrollBehavior,
    favorites: FavoritesStore,
    onOpenDetail: (Illust) -> Unit,
    onOpenUser: (Long) -> Unit,
    onOpenLogin: () -> Unit,
    onOpenNovel: (Novel) -> Unit = {},
    onOpenSeries: (SeriesRef) -> Unit = {},
) {
    val owner = FollowFeed.owner
    val color = NexioTheme.colorScheme.onSurfaceVariant
    val top = topBarContentTopPadding(scrollBehavior)
    val bottom = bottomBarContentPadding()
    if (owner <= 0L || owner != viewModel.owner) {
        Box(Modifier.fillMaxSize().padding(top = top, bottom = bottom), contentAlignment = Alignment.Center) {
            if (owner <= 0L) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    NexioText(
                        text = feedText(
                            "登录后就能看到关注作者的新作喵",
                            "登入後就能看到追蹤作者的新作喵",
                            "Sign in to see new works from artists you follow",
                            "ログインしてフォロー中の作者の新作を表示",
                        ),
                        style = NexioTheme.textStyles.body2,
                        color = color,
                    )
                    FlatTextButton(text = I18n.t("登录"), onClick = onOpenLogin)
                }
            } else {
                CircularProgressIndicator()
            }
        }
        return
    }
    key(owner) {
        LaunchedEffect(viewModel, owner) { viewModel.ensureLoaded() }
        // 设置里关掉了当前所在的标签（追更列表 / 好P友 / 最新）：回到「关注者」
        LaunchedEffect(AppSettings.feedShowShelf, AppSettings.feedShowUsers, AppSettings.feedShowNew) {
            val visible = feedTabs().map { it.first }
            if (viewModel.tab !in visible) viewModel.selectTab(0)
        }
        val density = LocalDensity.current
        val surface = NexioTheme.colorScheme.surface
        val noneTier = AppMaterialSettings.isNoneTier()
        // 动态页自己的一层采样层：顶部分段切换是玻璃控件，画在这层之外采这层，才不会采到自己
        val feedBackdrop = rememberLayerBackdrop()
        val mustRecord = rememberDocumentMustRecord(scrollBehavior)
        val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        var tabsHeightPx by remember { mutableIntStateOf(0) }
        // 追更列表 / 好P友 / 最新 全关时只剩「关注者」一栏，分段控件就不画了
        val showTabs = feedTabs().size > 1
        val top = topBarContentTopPadding(scrollBehavior) +
            (if (showTabs) with(density) { tabsHeightPx.toDp() } + 8.dp else 0.dp)
        val bottom = bottomBarContentPadding()
        val tabsRecord = listOf(
            viewModel.tab,
            viewModel.mypixivTab,
            viewModel.newTab,
            AppSettings.feedShowShelf,
            AppSettings.feedShowUsers,
            AppSettings.feedShowNew,
            AppSettings.feedColumns,
            tabsHeightPx,
        )
        Box(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier.fillMaxSize().then(
                    if (noneTier) {
                        Modifier
                    } else {
                        Modifier.layerBackdrop(feedBackdrop, recordKey = tabsRecord, mustRecord = mustRecord)
                    },
                ),
            ) {
                Box(Modifier.fillMaxSize().background(surface)) {
                    when (viewModel.tab) {
                        0 -> FollowFeedTab(viewModel, scrollBehavior, favorites, onOpenDetail, onOpenUser, top, bottom)
                        1 -> SeriesShelfTab(viewModel, scrollBehavior, onOpenSeries, top, bottom)
                        2 -> MyPixivTab(viewModel, scrollBehavior, favorites, onOpenDetail, onOpenNovel, top, bottom)
                        else -> NewWorksTab(viewModel, scrollBehavior, favorites, onOpenDetail, onOpenNovel, top, bottom)
                    }
                }
            }
            // 玻璃分段切换：采样层之外，采 feedBackdrop（NexioUI 材质）
            if (showTabs) {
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
                    FeedGlassTabs(viewModel = viewModel, backdrop = feedBackdrop)
                }
            }
        }
    }
}

/** 动态页主标签：追更列表 / 好P友 / 最新 可以在设置→动态里单独关掉；三个全关时只剩关注者，不再画分段控件。 */
private fun feedTabs(): List<Pair<Int, String>> = buildList {
    add(0 to "关注者")
    if (AppSettings.feedShowShelf) add(1 to "追更列表")
    if (AppSettings.feedShowUsers) add(2 to "好P友")
    if (AppSettings.feedShowNew) add(3 to "最新")
}

/**
 * 顶部分段切换（NexioUI SegmentedControl 玻璃材质）：
 * 主标签按设置里开着的动态排；好P友 / 最新 下面再挂一条二级分段（插画·漫画 / 小说）。
 */
@Composable
private fun FeedGlassTabs(
    viewModel: FeedViewModel,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
) {
    val tabs = feedTabs()
    val mainIndex = tabs.indexOfFirst { it.first == viewModel.tab }.coerceAtLeast(0)
    // 主/副两条分段控件挨得近：NexioUI 玻璃会「融球」粘在一起，这里关掉融球保持各自独立
    GlassMeltGroup(
        modifier = modifier.fillMaxWidth(),
        config = GlassMeltConfig(enabled = false),
    ) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SegmentedControl(
                options = tabs.map { it.second },
                selectedIndex = mainIndex,
                onSelect = { index -> viewModel.selectTab(tabs.getOrNull(index)?.first ?: 0) },
                backdrop = backdrop,
                surfaceAlpha = AppMaterialSettings.segmentedGlassAlpha(),
                selectOnPress = true,
                modifier = Modifier.fillMaxWidth(),
            )
            val subSelected = when (viewModel.tab) {
                2 -> viewModel.mypixivTab
                3 -> viewModel.newTab
                else -> -1
            }
            if (subSelected >= 0) {
                SegmentedControl(
                    options = listOf("插画·漫画", "小说"),
                    selectedIndex = subSelected,
                    onSelect = { index ->
                        if (viewModel.tab == 2) viewModel.selectMypixivTab(index) else viewModel.selectNewTab(index)
                    },
                    backdrop = backdrop,
                    surfaceAlpha = AppMaterialSettings.segmentedGlassAlpha(),
                    selectOnPress = true,
                    modifier = Modifier.fillMaxWidth(0.58f),
                )
            }
        }
    }
}

@Composable
private fun FollowFeedTab(
    viewModel: FeedViewModel,
    scrollBehavior: SharedScrollBehavior,
    favorites: FavoritesStore,
    onOpenDetail: (Illust) -> Unit,
    onOpenUser: (Long) -> Unit,
    top: Dp,
    bottom: Dp,
) {
    val color = NexioTheme.colorScheme.onSurfaceVariant
    val scroll = viewModel.scroll
    val page = viewModel.page
    val entries = remember(page, MuteStore.version, AppSettings.r18Enabled, AppSettings.r18gEnabled, AppSettings.showAi) {
        page?.entries.orEmpty().filter { ContentFilter.visible(it.work) }
    }
    val failure = viewModel.failedOffset
    val next = page?.nextOffset
    val columns = AppSettings.feedColumns
    PullToRefresh(
        isRefreshing = viewModel.refreshing,
        onRefresh = viewModel::refresh,
        modifier = Modifier.fillMaxSize(),
        pullToRefreshState = rememberPullToRefreshState(),
        contentPadding = PaddingValues(top = top),
        color = color,
        refreshTexts = listOf(
            feedText("下拉刷新", "下拉重新整理", "Pull to refresh", "引いて更新"),
            feedText("松手刷新", "放開以重新整理", "Release to refresh", "離して更新"),
            feedText("刷新中…", "重新整理中…", "Refreshing…", "更新中…"),
            feedText("刷新完成", "重新整理完成", "Refreshed", "更新完了"),
        ),
        refreshTextStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = color),
    ) {
        if (columns <= 1) {
            LazyColumn(
                state = scroll,
                modifier = Modifier.fillMaxSize().scrollEdge(scroll, scrollBehavior).nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top, bottom = bottom),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // 顶部锚点：列表从空变成有内容时，Lazy 会把第一个可见项（原本只有尾部提示）钉住，
                // 结果一加载完就跳到末尾；垫一个 0 高度的锚点把位置钉在最上面
                item(key = "top-anchor") { Spacer(Modifier.height(0.dp)) }
                if (failure == 0) item(key = "retry-first") { FeedRetry(viewModel::retry) }
                items(entries, key = { it.work.id }) { entry ->
                    FeedCard(entry, favorites, onOpenDetail, onOpenUser)
                }
                if (failure != 0) {
                    item(key = "tail-$next") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                            when {
                                failure != null -> FeedRetry(viewModel::retry)
                                page == null || viewModel.loadingMore -> CircularProgressIndicator()
                                viewModel.refreshing -> Unit
                                next == null -> NexioText(
                                    text = if (entries.isEmpty()) {
                                        feedText("暂时没看到新作，晚点再来喵", "暫時沒看到新作，晚點再來喵", "No new works to show yet", "表示できる新作はまだありません")
                                    } else {
                                        feedText("新作都看完啦，歇歇眼睛喵", "新作都看完啦，歇歇眼睛喵", "You’re all caught up", "すべての新作を表示しました")
                                    },
                                    style = NexioTheme.textStyles.footnote2,
                                    color = color,
                                )
                                viewModel.manualMore -> FlatTextButton(
                                    text = feedText("加载更多", "載入更多", "Load more", "もっと見る"),
                                    onClick = viewModel::loadMore,
                                )
                                else -> LaunchedEffect(next) { viewModel.loadMore() }
                            }
                        }
                    }
                }
            }
        } else {
            // 动态页自己的多列瀑布流：卡片按各自比例排，不再一行对齐留空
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
                modifier = Modifier.fillMaxSize().scrollEdge(gridState, scrollBehavior).nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top, bottom = bottom),
                verticalItemSpacing = 10.dp,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "top-anchor", span = StaggeredGridItemSpan.FullLine) { Spacer(Modifier.height(0.dp)) }
                if (failure == 0) item(key = "retry-first", span = StaggeredGridItemSpan.FullLine) { FeedRetry(viewModel::retry) }
                items(entries, key = { it.work.id }) { entry ->
                    IllustTile(illust = entry.work, favorites = favorites, onClick = { onOpenDetail(entry.work) })
                }
                item(key = "tail-$next", span = StaggeredGridItemSpan.FullLine) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                        when {
                            failure != null -> FeedRetry(viewModel::retry)
                            page == null || viewModel.loadingMore -> CircularProgressIndicator()
                            viewModel.refreshing -> Unit
                            next == null -> NexioText(
                                text = if (entries.isEmpty()) {
                                    feedText("暂时没看到新作，晚点再来喵", "暫時沒看到新作，晚點再來喵", "No new works to show yet", "表示できる新作はまだありません")
                                } else {
                                    feedText("新作都看完啦，歇歇眼睛喵", "新作都看完啦，歇歇眼睛喵", "You’re all caught up", "すべての新作を表示しました")
                                },
                                style = NexioTheme.textStyles.footnote2,
                                color = color,
                            )
                            viewModel.manualMore -> FlatTextButton(
                                text = feedText("加载更多", "載入更多", "Load more", "もっと見る"),
                                onClick = viewModel::loadMore,
                            )
                            else -> LaunchedEffect(next) { viewModel.loadMore() }
                        }
                    }
                }
            }
        }
    }
}

/** 追更列表：把系列追更架搬进动态页标签。 */
@Composable
private fun SeriesShelfTab(
    viewModel: FeedViewModel,
    scrollBehavior: SharedScrollBehavior,
    onOpenSeries: (SeriesRef) -> Unit,
    top: Dp,
    bottom: Dp,
) {
    val owner = com.nexio.pixiv.data.SeriesApi.owner
    val filter = SeriesFilter.current()
    val entries by SeriesStore.state.collectAsState()
    val busy by SeriesStore.busy.collectAsState()
    val issues by SeriesStore.issues.collectAsState()
    val rows = remember(owner, filter, entries) { SeriesLibrary.shelf(entries.values, owner, filter) }
    LaunchedEffect(owner, filter) {
        if (owner > 0 && rows.isNotEmpty()) SeriesStore.checkUpdates()
    }
    val scope = rememberCoroutineScope()
    val scroll = remember { androidx.compose.foundation.lazy.LazyListState() }
    LazyColumn(
        state = scroll,
        modifier = Modifier.fillMaxSize().scrollEdge(scroll, scrollBehavior).nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "top-anchor") { Spacer(Modifier.height(0.dp)) }
        if (rows.isEmpty()) {
            item(key = "shelf-empty") {
                NexioText(
                    text = I18n.t("架子还空着喵。在漫画或小说的系列目录点「追更」，就能放到这里啦"),
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@LazyColumn
        }
        item(key = "shelf-summary") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NexioText(
                    text = "${I18n.t("最新篇未读")} ${rows.count { it.unread }} / ${rows.size}  ·  ${I18n.t("未读排前面，再按更新排喵")}",
                    style = NexioTheme.textStyles.footnote2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                )
                when {
                    busy -> NexioText(
                        text = I18n.t("看看有没有新篇喵…"),
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> FlatTextButton(
                        text = I18n.t(if (rows.any { it.key in issues }) "重试检查更新" else "检查更新"),
                        onClick = { scope.launch { SeriesStore.checkUpdates() } },
                    )
                }
            }
        }
        items(rows, key = { it.key }) { row ->
            val kind = I18n.t(if (row.ref.novel) "小说" else "漫画")
            val status = when {
                row.latest == null -> I18n.t("暂无可显示的最新篇")
                row.unread -> I18n.t("最新篇未读")
                else -> I18n.t("最新篇已读")
            }
            Card(
                onClick = { onOpenSeries(row.ref) },
                modifier = Modifier.fillMaxWidth(),
                insideMargin = PaddingValues(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    NexioText(
                        text = "$kind  ·  $status  ${row.latest?.date.orEmpty().take(10)}",
                        style = NexioTheme.textStyles.footnote2,
                        color = if (row.unread) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    NexioText(
                        text = row.ref.title.ifBlank { "$kind #${row.ref.id}" },
                        style = NexioTheme.textStyles.body1,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    row.latest?.let { latest ->
                        NexioText(
                            text = latest.title.ifBlank { "#${latest.id}" },
                            style = NexioTheme.textStyles.footnote2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 好P友：MyPixiv 互关好友的新作（官方同款，不是「推荐用户」）。
 * 二级分类 插画·漫画 / 小说，各自走 `v2/illust/mypixiv` 与 `v1/novel/mypixiv` 的 next_url 续页。
 */
@Composable
private fun MyPixivTab(
    viewModel: FeedViewModel,
    scrollBehavior: SharedScrollBehavior,
    favorites: FavoritesStore,
    onOpenDetail: (Illust) -> Unit,
    onOpenNovel: (Novel) -> Unit,
    top: Dp,
    bottom: Dp,
) {
    LaunchedEffect(viewModel) { viewModel.ensureMypixivLoaded() }
    val subTab = viewModel.mypixivTab
    val works = remember(viewModel.mypixivWorks, MuteStore.version, AppSettings.r18Enabled, AppSettings.r18gEnabled, AppSettings.showAi) {
        ContentFilter.visible(viewModel.mypixivWorks)
    }
    val novels = remember(viewModel.mypixivNovels, MuteStore.version) {
        viewModel.mypixivNovels.filterNot { MuteStore.hidden(it.id, it.userId, it.tags, novel = true) }
    }
    val columns = AppSettings.feedColumns
    val scroll = remember { androidx.compose.foundation.lazy.LazyListState() }
    LaunchedEffect(scroll, subTab) {
        snapshotFlow {
            val info = scroll.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }.distinctUntilChanged().collect { (last, total) ->
            if (total > 0 && last >= total - 3) viewModel.loadMoreMypixiv()
        }
    }
    val loading = if (subTab == 0) viewModel.mypixivWorksLoading else viewModel.mypixivNovelsLoading
    val loadingMore = if (subTab == 0) viewModel.mypixivWorksLoadingMore else viewModel.mypixivNovelsLoadingMore
    val end = if (subTab == 0) viewModel.mypixivWorksEnd else viewModel.mypixivNovelsEnd
    val empty = if (subTab == 0) works.isEmpty() else novels.isEmpty()

    if (subTab == 0 && columns > 1) {
        val gridState = rememberLazyStaggeredGridState()
        LaunchedEffect(gridState, columns) {
            snapshotFlow {
                val info = gridState.layoutInfo
                (info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1) to info.totalItemsCount
            }.distinctUntilChanged().collect { (last, total) ->
                if (total > 0 && last >= total - columns * 2) viewModel.loadMoreMypixiv()
            }
        }
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize().scrollEdge(gridState, scrollBehavior).nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top, bottom = bottom),
            verticalItemSpacing = 10.dp,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "top-anchor", span = StaggeredGridItemSpan.FullLine) { Spacer(Modifier.height(0.dp)) }
            items(works, key = { it.id }) { work ->
                IllustTile(illust = work, favorites = favorites, onClick = { onOpenDetail(work) })
            }
            item(key = "mypixiv-tail", span = StaggeredGridItemSpan.FullLine) {
                MyPixivTail(loading = loading, loadingMore = loadingMore, end = end, empty = empty, onMore = viewModel::loadMoreMypixiv)
            }
        }
        return
    }
    LazyColumn(
        state = scroll,
        modifier = Modifier.fillMaxSize().scrollEdge(scroll, scrollBehavior).nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "top-anchor") { Spacer(Modifier.height(0.dp)) }
        if (subTab == 0) {
            items(works, key = { it.id }) { work ->
                IllustCard(illust = work, onClick = { onOpenDetail(work) })
            }
        } else {
            items(novels, key = { "n-${it.id}" }) { novel ->
                NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
            }
        }
        item(key = "mypixiv-tail") {
            MyPixivTail(loading = loading, loadingMore = loadingMore, end = end, empty = empty, onMore = viewModel::loadMoreMypixiv)
        }
    }
}

@Composable
private fun MyPixivTail(loading: Boolean, loadingMore: Boolean, end: Boolean, empty: Boolean, onMore: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
        when {
            (loading || loadingMore) && empty -> CircularProgressIndicator()
            end -> NexioText(
                text = if (empty) "好P友还没有新作品喵" else "好P友的新作都看完啦喵",
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            loadingMore -> CircularProgressIndicator()
            else -> FlatTextButton(text = "加载更多", onClick = onMore)
        }
    }
}

/** 最新：二级分类 插画·漫画 / 小说；插画·漫画按设置里的动态页列数排单列或多列瀑布流。 */
@Composable
private fun NewWorksTab(
    viewModel: FeedViewModel,
    scrollBehavior: SharedScrollBehavior,
    favorites: FavoritesStore,
    onOpenDetail: (Illust) -> Unit,
    onOpenNovel: (Novel) -> Unit,
    top: Dp,
    bottom: Dp,
) {
    val subTab = viewModel.newTab
    val works = remember(viewModel.newWorks, MuteStore.version, AppSettings.r18Enabled, AppSettings.r18gEnabled, AppSettings.showAi) {
        ContentFilter.visible(viewModel.newWorks)
    }
    val novels = remember(viewModel.newNovels, MuteStore.version) {
        viewModel.newNovels.filterNot { MuteStore.hidden(it.id, it.userId, it.tags, novel = true) }
    }
    val columns = AppSettings.feedColumns
    val scroll = remember { androidx.compose.foundation.lazy.LazyListState() }
    LaunchedEffect(scroll, subTab) {
        snapshotFlow {
            val info = scroll.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }.distinctUntilChanged().collect { (last, total) ->
            if (total > 0 && last >= total - 3) viewModel.loadMoreNew()
        }
    }
    if (subTab == 0 && columns > 1) {
        val gridState = rememberLazyStaggeredGridState()
        LaunchedEffect(gridState, columns) {
            snapshotFlow {
                val info = gridState.layoutInfo
                (info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1) to info.totalItemsCount
            }.distinctUntilChanged().collect { (last, total) ->
                if (total > 0 && last >= total - columns * 2) viewModel.loadMoreNew()
            }
        }
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(columns),
            state = gridState,
            modifier = Modifier.fillMaxSize().scrollEdge(gridState, scrollBehavior).nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top, bottom = bottom),
            verticalItemSpacing = 10.dp,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "top-anchor", span = StaggeredGridItemSpan.FullLine) { Spacer(Modifier.height(0.dp)) }
            items(works, key = { it.id }) { work ->
                IllustTile(illust = work, favorites = favorites, onClick = { onOpenDetail(work) })
            }
            item(key = "new-tail", span = StaggeredGridItemSpan.FullLine) {
                NewTail(viewModel, subTab, empty = works.isEmpty())
            }
        }
        return
    }
    LazyColumn(
        state = scroll,
        modifier = Modifier.fillMaxSize().scrollEdge(scroll, scrollBehavior).nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "top-anchor") { Spacer(Modifier.height(0.dp)) }
        if (subTab == 0) {
            items(works, key = { it.id }) { work ->
                IllustCard(illust = work, onClick = { onOpenDetail(work) })
            }
        } else {
            items(novels, key = { "n-${it.id}" }) { novel ->
                NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
            }
        }
        item(key = "new-tail") { NewTail(viewModel, subTab, empty = if (subTab == 0) works.isEmpty() else novels.isEmpty()) }
    }
}

@Composable
private fun NewTail(viewModel: FeedViewModel, subTab: Int, empty: Boolean) {
    val loading = if (subTab == 0) {
        viewModel.newWorksLoading || viewModel.newWorksLoadingMore
    } else {
        viewModel.newNovelsLoading || viewModel.newNovelsLoadingMore
    }
    val end = if (subTab == 0) viewModel.newWorksEnd else viewModel.newNovelsEnd
    Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
        when {
            loading && empty -> CircularProgressIndicator()
            end -> NexioText(
                text = if (empty) "暂时没有最新作品，晚点再来喵" else "最新作品都看完啦喵",
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            loading -> CircularProgressIndicator()
            else -> FlatTextButton(text = "加载更多", onClick = viewModel::loadMoreNew)
        }
    }
}

@Composable
private fun FeedRetry(onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        NexioText(
            text = feedText("动态加载失败", "動態載入失敗", "Couldn’t load the feed", "新作を読み込めませんでした"),
            style = NexioTheme.textStyles.body2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
        )
        FlatTextButton(text = I18n.t("重试"), onClick = onClick)
    }
}

@Composable
private fun FeedCard(entry: FeedEntry, favorites: FavoritesStore, onOpenDetail: (Illust) -> Unit, onOpenUser: (Long) -> Unit) {
    val work = entry.work
    val colors = NexioTheme.colorScheme
    val locale = I18n.locale
    val date = remember(work.createDate, locale) {
        runCatching {
            OffsetDateTime.parse(work.createDate).atZoneSameInstant(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale))
        }.getOrDefault(work.createDateLabel)
    }
    val starred = favorites.contains(work.id)
    val ratio = if (work.width > 0 && work.height > 0) (work.width.toFloat() / work.height).coerceIn(0.6f, 3f) else 1f
    Card(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
        Column {
            Row(modifier = Modifier.fillMaxWidth().padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier.weight(1f).clickable { onOpenUser(work.userId) }.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(colors.primaryContainer), contentAlignment = Alignment.Center) {
                        NexioText(
                            text = work.userName.take(work.userName.offsetByCodePoints(0, 1)),
                            style = NexioTheme.textStyles.body1,
                            color = colors.onPrimaryContainer,
                        )
                        if (entry.avatarUrl.isNotEmpty()) {
                            AsyncImage(entry.avatarUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        NexioText(work.userName, style = NexioTheme.textStyles.body1, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (date.isNotEmpty()) {
                            NexioText(date, style = NexioTheme.textStyles.footnote2, color = colors.onSurfaceVariant, maxLines = 1)
                        }
                    }
                }
                Icon(
                    imageVector = if (starred) NexioIcons.FavoritesFill else NexioIcons.Favorites,
                    contentDescription = I18n.t(if (starred) "取消星标" else "加星标"),
                    modifier = Modifier.size(48.dp).clip(CircleShape).bookmarkGesture(favorites, work).padding(12.dp),
                    tint = if (starred) colors.primary else colors.onSurfaceVariant,
                )
            }
            Column(Modifier.fillMaxWidth().clickable { onOpenDetail(work) }) {
                Box(Modifier.fillMaxWidth().aspectRatio(ratio).background(colors.onSurfaceVariant.copy(alpha = 0.06f))) {
                    AsyncImage(
                        model = if (AppSettings.masterImage) work.masterUrl else work.coverUrl,
                        contentDescription = work.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                    work.pageLabel?.let { label ->
                        NexioText(
                            text = label,
                            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp).background(Color.Black.copy(0.5f), CircleShape)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            style = NexioTheme.textStyles.footnote2,
                            color = Color.White,
                        )
                    }
                }
                NexioText(
                    text = work.title.ifBlank { "ID ${work.id}" },
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    style = NexioTheme.textStyles.body1,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun feedText(hans: String, hant: String, en: String, ja: String): String = when (I18n.locale.language) {
    "en" -> en
    "ja" -> ja
    "zh" -> if (I18n.locale.country in listOf("TW", "HK", "MO") || I18n.locale.script == "Hant") hant else hans
    else -> hans
}
