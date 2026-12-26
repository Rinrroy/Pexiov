package com.nexio.pixiv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.softglass.backdrop.GlassBackdrop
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
import com.nexio.pixiv.data.SeriesApi
import com.nexio.pixiv.data.SeriesEntry
import com.nexio.pixiv.data.SeriesFilter
import com.nexio.pixiv.data.SeriesLibrary
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.data.SeriesStore
import com.nexio.pixiv.data.WatchSeries
import com.nexio.pixiv.ui.FeedViewModel
import com.nexio.pixiv.ui.components.EditBarHost
import com.nexio.pixiv.ui.components.HomeIllustEditHeader
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.IllustMultiSelectState
import com.nexio.pixiv.ui.components.IllustSelectedScrim
import com.nexio.pixiv.ui.components.IllustSelectionCheck
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NovelCard
import com.nexio.pixiv.ui.components.ReportIllustEditBar
import com.nexio.pixiv.ui.components.bookmarkGesture
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import com.nexio.pixiv.ui.components.landscapeColumns
import com.nexio.pixiv.ui.components.rememberIllustEditActionSet
import com.nexio.pixiv.ui.components.rememberIllustMultiSelectState
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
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
 *
 * 分段切换（主标签 + 好P友 / 最新的二级分段）是列表首项，随内容一起滚动、滚出屏幕上缘
 * （同排行页日期行）；切标签回到顶部，列表状态仍由主界面持有。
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
    /** 动态页编辑底栏宿主（主界面底栏槽位统一绘制玻璃编辑底栏）。 */
    editBar: EditBarHost? = null,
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
                LoadingNote()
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
        val surface = NexioTheme.colorScheme.surface
        // 追更列表 / 好P友 / 最新 全关时只剩「关注者」一栏，主分段不画（关注者的「插画·漫画 / 小说」
        // 二级分段仍然要画）
        val showTabs = feedTabs().size > 1 || viewModel.tab == 0
        // 分段控件的采样层：永不录制的空层 → 实色玻璃观感，与排行页日期行 / 分段同一套。
        val tabsBackdrop = rememberLayerBackdrop()
        val bottom = bottomBarContentPadding()
        // 手机横屏（参考 MGAide）：至少 2 列
        val columns = AppSettings.feedColumns.let { if (rememberIsPhoneLandscape()) landscapeColumns(it, 2, 4) else it }
        val tab = viewModel.tab
        val followSub = viewModel.followSub
        val listItemGap = if (tab == 0) 14.dp else 10.dp
        val listState = viewModel.scroll
        val gridState = rememberLazyStaggeredGridState()
        val scope = rememberCoroutineScope()

        // 切标签回到顶部（与排行页切榜单一致）；切主页 tab 回来时 remember 重新初始化，不会误重置
        var lastTab by remember { mutableIntStateOf(tab) }
        LaunchedEffect(tab) {
            if (tab != lastTab) {
                lastTab = tab
                if (columns <= 1) listState.scrollToItem(0) else gridState.scrollToItem(0)
            }
        }

        // ── 关注者 ────────────────────────────────────────────
        val page = viewModel.page
        val entries = remember(page, MuteStore.version, AppSettings.r18Enabled, AppSettings.r18gEnabled, AppSettings.showAi) {
            page?.entries.orEmpty().filter { ContentFilter.visible(it.work) }
        }
        val failure = viewModel.failedOffset
        val next = page?.nextOffset
        // 关注者 · 小说：和推荐 / 好P友 / 最新 的小说过滤口径一致（只按屏蔽过滤）
        val followNovels = remember(viewModel.followNovels, MuteStore.version) {
            viewModel.followNovels.filterNot { MuteStore.hidden(it.id, it.userId, it.tags, novel = true) }
        }

        // ── 追更列表 ──────────────────────────────────────────
        val shelfOwner = SeriesApi.owner
        val shelfFilter = SeriesFilter.current()
        val shelfEntries by SeriesStore.state.collectAsState()
        val shelfBusy by SeriesStore.busy.collectAsState()
        val shelfIssues by SeriesStore.issues.collectAsState()
        val shelfRows = remember(shelfOwner, shelfFilter, shelfEntries) {
            SeriesLibrary.shelf(shelfEntries.values, shelfOwner, shelfFilter)
        }
        LaunchedEffect(tab, shelfOwner, shelfFilter) {
            if (tab == 1 && shelfOwner > 0) viewModel.ensureCloudWatchLoaded()
            if (tab == 1 && shelfOwner > 0 && shelfRows.isNotEmpty()) SeriesStore.checkUpdates()
        }
        // ── 追更列表 · pixiv 云端追更 ─────────────────────────
        val cloudWatch = viewModel.cloudWatch
        val cloudWatchLoading = viewModel.cloudWatchLoading
        val cloudWatchError = viewModel.cloudWatchError

        // ── 好P友 / 最新：切到对应标签才拉首屏 ────────────────
        LaunchedEffect(tab, followSub, viewModel) {
            if (tab == 0 && followSub == 1) viewModel.ensureFollowNovelsLoaded()
            if (tab == 2) viewModel.ensureMypixivLoaded()
            if (tab == 3) viewModel.ensureNewLoaded()
        }
        val mypixivSub = viewModel.mypixivTab
        val mypixivWorks = remember(
            viewModel.mypixivWorks,
            MuteStore.version,
            AppSettings.r18Enabled,
            AppSettings.r18gEnabled,
            AppSettings.showAi,
        ) {
            ContentFilter.visible(viewModel.mypixivWorks)
        }
        val mypixivNovels = remember(viewModel.mypixivNovels, MuteStore.version) {
            viewModel.mypixivNovels.filterNot { MuteStore.hidden(it.id, it.userId, it.tags, novel = true) }
        }
        val mypixivLoading = if (mypixivSub == 0) viewModel.mypixivWorksLoading else viewModel.mypixivNovelsLoading
        val mypixivLoadingMore = if (mypixivSub == 0) viewModel.mypixivWorksLoadingMore else viewModel.mypixivNovelsLoadingMore
        val mypixivEnd = if (mypixivSub == 0) viewModel.mypixivWorksEnd else viewModel.mypixivNovelsEnd
        val mypixivEmpty = if (mypixivSub == 0) mypixivWorks.isEmpty() else mypixivNovels.isEmpty()

        val newSub = viewModel.newTab
        val newWorks = remember(
            viewModel.newWorks,
            MuteStore.version,
            AppSettings.r18Enabled,
            AppSettings.r18gEnabled,
            AppSettings.showAi,
        ) {
            ContentFilter.visible(viewModel.newWorks)
        }
        val newNovels = remember(viewModel.newNovels, MuteStore.version) {
            viewModel.newNovels.filterNot { MuteStore.hidden(it.id, it.userId, it.tags, novel = true) }
        }

        // 触底续页：列表 / 瀑布流各看各的可见范围（关注者走尾部自动加载，不在这里触发）
        LaunchedEffect(listState, tab) {
            snapshotFlow {
                val info = listState.layoutInfo
                (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
            }.distinctUntilChanged().collect { (last, total) ->
                if (total > 0 && last >= total - 3) {
                    if (tab == 0 && viewModel.followSub == 1) viewModel.loadMoreFollowNovels()
                    if (tab == 2) viewModel.loadMoreMypixiv()
                    if (tab == 3) viewModel.loadMoreNew()
                }
            }
        }
        LaunchedEffect(gridState, columns, tab) {
            snapshotFlow {
                val info = gridState.layoutInfo
                (info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1) to info.totalItemsCount
            }.distinctUntilChanged().collect { (last, total) ->
                if (total > 0 && last >= total - columns * 2) {
                    if (tab == 0 && viewModel.followSub == 1) viewModel.loadMoreFollowNovels()
                    if (tab == 2) viewModel.loadMoreMypixiv()
                    if (tab == 3) viewModel.loadMoreNew()
                }
            }
        }

        // 多选编辑态（与星标 / 排行同一套编辑底栏）：长按关注者 / 好P友 / 最新的插画·漫画卡片进入（追更架、小说不参与）。
        val selection = rememberIllustMultiSelectState()
        // 切主标签或二级分页时退出编辑，避免选中集混到另一份列表里
        LaunchedEffect(tab, followSub, mypixivSub, newSub) { if (selection.editing) selection.exit() }
        BackHandler(enabled = selection.editing) { selection.exit() }
        val feedWorks = remember(entries) { entries.map { it.work } }
        val selectableWorks = when (tab) {
            0 -> if (followSub == 0) feedWorks else emptyList()
            2 -> if (mypixivSub == 0) mypixivWorks else emptyList()
            3 -> if (newSub == 0) newWorks else emptyList()
            else -> emptyList()
        }
        val selectedWorks = remember(selection.selectedIds, selectableWorks) { selection.selectedFrom(selectableWorks) }
        val actionSet = rememberIllustEditActionSet(selectedWorks, favorites, onFavorited = selection::exit)
        ReportIllustEditBar(editBar, selection, actionSet)
        Column(modifier = Modifier.fillMaxSize()) {
            if (selection.editing) {
                HomeIllustEditHeader(
                    scrollBehavior = scrollBehavior,
                    count = selectedWorks.size,
                    allSelected = selection.allSelected(selectableWorks),
                    onCancel = selection::exit,
                    onToggleAll = { selection.toggleAll(selectableWorks) },
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth().background(surface)) {
                PullToRefresh(
                    isRefreshing = when (tab) {
                        0 -> if (followSub == 0) viewModel.refreshing else viewModel.followNovelsRefreshing
                        1 -> shelfBusy
                        2 -> viewModel.mypixivRefreshing
                        3 -> viewModel.newRefreshing
                        else -> false
                    },
                    onRefresh = {
                        when (tab) {
                            0 -> if (followSub == 0) viewModel.refresh() else viewModel.refreshFollowNovels()
                            1 -> scope.launch { SeriesStore.checkUpdates() }
                            2 -> viewModel.refreshMypixiv()
                            3 -> viewModel.refreshNew()
                            else -> Unit
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    pullToRefreshState = rememberPullToRefreshState(),
                    contentPadding = homePadding(scrollBehavior),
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
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .scrollEdge(listState, scrollBehavior)
                                .nestedScroll(scrollBehavior.nestedScrollConnection),
                            contentPadding = if (selection.editing) {
                                // 编辑态页顶固定编辑头已占掉顶栏高度，列表只留 10dp 顶距（同收藏页编辑态）
                                PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = bottom)
                            } else {
                                homePadding(scrollBehavior, 16.dp, bottom)
                            },
                            verticalArrangement = Arrangement.spacedBy(listItemGap),
                            horizontalAlignment = if (tab == 0) Alignment.CenterHorizontally else Alignment.Start,
                        ) {
                            if (showTabs) {
                                item(key = "tabs") { FeedGlassTabs(viewModel = viewModel, backdrop = tabsBackdrop) }
                            } else {
                                // 分段不画时也要有个 0 高度锚点，避免列表从空变有内容时被尾部项钉住跳到末尾
                                item(key = "top-anchor") { Box(Modifier.height(0.dp)) }
                            }
                            feedItems(
                                emit = LazyEmit(list = this),
                                tab = tab,
                                columns = columns,
                                viewModel = viewModel,
                                favorites = favorites,
                                selection = selection,
                                entries = entries,
                                followNovels = followNovels,
                                followSub = followSub,
                                failure = failure,
                                next = next,
                                shelfRows = shelfRows,
                                cloudWatch = cloudWatch,
                                cloudWatchLoading = cloudWatchLoading,
                                cloudWatchError = cloudWatchError,
                                shelfBusy = shelfBusy,
                                shelfIssues = shelfIssues,
                                mypixivWorks = mypixivWorks,
                                mypixivNovels = mypixivNovels,
                                mypixivSub = mypixivSub,
                                mypixivLoading = mypixivLoading,
                                mypixivLoadingMore = mypixivLoadingMore,
                                mypixivEnd = mypixivEnd,
                                mypixivEmpty = mypixivEmpty,
                                newWorks = newWorks,
                                newNovels = newNovels,
                                newSub = newSub,
                                onOpenDetail = onOpenDetail,
                                onOpenUser = onOpenUser,
                                onOpenNovel = onOpenNovel,
                                onOpenSeries = onOpenSeries,
                            )
                        }
                    } else {
                        LazyVerticalStaggeredGrid(
                            columns = StaggeredGridCells.Fixed(columns),
                            state = gridState,
                            modifier = Modifier
                                .fillMaxSize()
                                .scrollEdge(gridState, scrollBehavior)
                                .nestedScroll(scrollBehavior.nestedScrollConnection),
                            contentPadding = if (selection.editing) {
                                // 编辑态页顶固定编辑头已占掉顶栏高度，列表只留 10dp 顶距（同收藏页编辑态）
                                PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = bottom)
                            } else {
                                homePadding(scrollBehavior, 16.dp, bottom)
                            },
                            verticalItemSpacing = 10.dp,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (showTabs) {
                                item(key = "tabs", span = StaggeredGridItemSpan.FullLine) {
                                    FeedGlassTabs(viewModel = viewModel, backdrop = tabsBackdrop)
                                }
                            } else {
                                // 分段不画时也要有个 0 高度锚点，避免列表从空变有内容时被尾部项钉住跳到末尾
                                item(key = "top-anchor", span = StaggeredGridItemSpan.FullLine) { Box(Modifier.height(0.dp)) }
                            }
                            feedItems(
                                emit = LazyEmit(grid = this),
                                tab = tab,
                                columns = columns,
                                viewModel = viewModel,
                                favorites = favorites,
                                selection = selection,
                                entries = entries,
                                followNovels = followNovels,
                                followSub = followSub,
                                failure = failure,
                                next = next,
                                shelfRows = shelfRows,
                                cloudWatch = cloudWatch,
                                cloudWatchLoading = cloudWatchLoading,
                                cloudWatchError = cloudWatchError,
                                shelfBusy = shelfBusy,
                                shelfIssues = shelfIssues,
                                mypixivWorks = mypixivWorks,
                                mypixivNovels = mypixivNovels,
                                mypixivSub = mypixivSub,
                                mypixivLoading = mypixivLoading,
                                mypixivLoadingMore = mypixivLoadingMore,
                                mypixivEnd = mypixivEnd,
                                mypixivEmpty = mypixivEmpty,
                                newWorks = newWorks,
                                newNovels = newNovels,
                                newSub = newSub,
                                onOpenDetail = onOpenDetail,
                                onOpenUser = onOpenUser,
                                onOpenNovel = onOpenNovel,
                                onOpenSeries = onOpenSeries,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 动态页列表首项的分段切换（NexioUI SegmentedControl 玻璃材质）：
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
            if (tabs.size > 1) {
                SegmentedControl(
                    options = tabs.map { it.second },
                    selectedIndex = mainIndex,
                    onSelect = { index -> viewModel.selectTab(tabs.getOrNull(index)?.first ?: 0) },
                    backdrop = backdrop,
                    surfaceAlpha = 0f,
                    selectOnPress = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val subSelected = when (viewModel.tab) {
                0 -> viewModel.followSub
                2 -> viewModel.mypixivTab
                3 -> viewModel.newTab
                else -> -1
            }
            if (subSelected >= 0) {
                SegmentedControl(
                    options = listOf("插画·漫画", "小说"),
                    selectedIndex = subSelected,
                    onSelect = { index ->
                        when (viewModel.tab) {
                            0 -> viewModel.selectFollowSub(index)
                            2 -> viewModel.selectMypixivTab(index)
                            else -> viewModel.selectNewTab(index)
                        }
                    },
                    backdrop = backdrop,
                    surfaceAlpha = 0f,
                    selectOnPress = true,
                    modifier = Modifier.fillMaxWidth(0.58f),
                )
            }
        }
    }
}

/** 动态页四个标签的条目：同一份代码既进 LazyColumn 也进瀑布流（跨列项由 [LazyEmit] 补 fullSpan）。 */
@Suppress("LongParameterList")
private fun feedItems(
    emit: LazyEmit,
    tab: Int,
    columns: Int,
    viewModel: FeedViewModel,
    favorites: FavoritesStore,
    selection: IllustMultiSelectState,
    entries: List<FeedEntry>,
    followNovels: List<Novel>,
    followSub: Int,
    failure: Int?,
    next: Int?,
    shelfRows: List<SeriesEntry>,
    cloudWatch: List<WatchSeries>?,
    cloudWatchLoading: Boolean,
    cloudWatchError: String?,
    shelfBusy: Boolean,
    shelfIssues: Map<String, String>,
    mypixivWorks: List<Illust>,
    mypixivNovels: List<Novel>,
    mypixivSub: Int,
    mypixivLoading: Boolean,
    mypixivLoadingMore: Boolean,
    mypixivEnd: Boolean,
    mypixivEmpty: Boolean,
    newWorks: List<Illust>,
    newNovels: List<Novel>,
    newSub: Int,
    onOpenDetail: (Illust) -> Unit,
    onOpenUser: (Long) -> Unit,
    onOpenNovel: (Novel) -> Unit,
    onOpenSeries: (SeriesRef) -> Unit,
) {
    when (tab) {
        0 -> if (followSub == 1) {
            emit.items(followNovels, key = { "fn-${it.id}" }, fullSpan = true) { novel ->
                NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
            }
            emit.item(key = "follow-novel-tail", fullSpan = true) {
                FollowNovelTail(viewModel, empty = followNovels.isEmpty())
            }
        } else {
            if (failure == 0) {
                emit.item(key = "retry-first", fullSpan = true) { FeedRetry(viewModel::retry) }
            }
            emit.items(entries, key = { it.work.id }) { entry ->
                val work = entry.work
                if (columns <= 1) {
                    FeedCard(
                        entry = entry,
                        favorites = favorites,
                        onOpenDetail = onOpenDetail,
                        onOpenUser = onOpenUser,
                        selectionMode = selection.editing,
                        selected = work.id in selection.selectedIds,
                        onToggle = { selection.toggle(work.id) },
                        onLongClick = { selection.onLongPress(work) },
                    )
                } else {
                    IllustTile(
                        illust = work,
                        favorites = favorites,
                        onClick = { selection.onTap(work) { onOpenDetail(work) } },
                        selectionMode = selection.editing,
                        selected = work.id in selection.selectedIds,
                        onLongClick = { selection.onLongPress(work) },
                    )
                }
            }
            if (failure != 0) {
                emit.item(key = "tail-$next", fullSpan = true) {
                    FollowTail(viewModel, entries, failure, next)
                }
            }
        }

        1 -> {
            if (shelfRows.isEmpty()) {
                emit.item(key = "shelf-empty", fullSpan = true) {
                    NexioText(
                        text = I18n.t("架子还空着喵。在漫画或小说的系列目录点「追更」，就能放到这里啦"),
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                emit.item(key = "shelf-summary", fullSpan = true) {
                    SeriesShelfSummary(
                        rows = shelfRows,
                        busy = shelfBusy,
                        issues = shelfIssues,
                        onCheckUpdates = { SeriesStore.checkUpdates() },
                    )
                }
                emit.items(shelfRows, key = { it.key }, fullSpan = true) { row ->
                    SeriesShelfCard(row = row, onOpenSeries = onOpenSeries)
                }
            }
            emit.item(key = "cloud-watch-header", fullSpan = true) {
                CloudWatchHeader(viewModel, cloudWatch, cloudWatchLoading, cloudWatchError)
            }
            cloudWatch.orEmpty().forEach { series ->
                emit.item(key = "cloud-watch-${series.ref.id}", fullSpan = true) {
                    CloudWatchCard(series, onOpenSeries)
                }
            }
        }

        2 -> {
            if (mypixivSub == 0) {
                emit.items(mypixivWorks, key = { it.id }) { work ->
                    if (columns <= 1) {
                        IllustCard(
                            illust = work,
                            favorites = favorites,
                            onClick = { selection.onTap(work) { onOpenDetail(work) } },
                            selectionMode = selection.editing,
                            selected = work.id in selection.selectedIds,
                            onLongClick = { selection.onLongPress(work) },
                        )
                    } else {
                        IllustTile(
                            illust = work,
                            favorites = favorites,
                            onClick = { selection.onTap(work) { onOpenDetail(work) } },
                            selectionMode = selection.editing,
                            selected = work.id in selection.selectedIds,
                            onLongClick = { selection.onLongPress(work) },
                        )
                    }
                }
            } else {
                emit.items(mypixivNovels, key = { "n-${it.id}" }, fullSpan = true) { novel ->
                    NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
                }
            }
            emit.item(key = "mypixiv-tail", fullSpan = true) {
                MyPixivTail(
                    loading = mypixivLoading,
                    loadingMore = mypixivLoadingMore,
                    end = mypixivEnd,
                    empty = mypixivEmpty,
                    onMore = viewModel::loadMoreMypixiv,
                )
            }
        }

        else -> {
            if (newSub == 0) {
                emit.items(newWorks, key = { it.id }) { work ->
                    if (columns <= 1) {
                        IllustCard(
                            illust = work,
                            favorites = favorites,
                            onClick = { selection.onTap(work) { onOpenDetail(work) } },
                            selectionMode = selection.editing,
                            selected = work.id in selection.selectedIds,
                            onLongClick = { selection.onLongPress(work) },
                        )
                    } else {
                        IllustTile(
                            illust = work,
                            favorites = favorites,
                            onClick = { selection.onTap(work) { onOpenDetail(work) } },
                            selectionMode = selection.editing,
                            selected = work.id in selection.selectedIds,
                            onLongClick = { selection.onLongPress(work) },
                        )
                    }
                }
            } else {
                emit.items(newNovels, key = { "n-${it.id}" }, fullSpan = true) { novel ->
                    NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
                }
            }
            emit.item(key = "new-tail", fullSpan = true) {
                NewTail(viewModel, newSub, empty = if (newSub == 0) newWorks.isEmpty() else newNovels.isEmpty())
            }
        }
    }
}

/** 关注者列表尾部：失败重试 / 加载中 / 到底提示 / 手动加载更多 / 自动续页。 */
@Composable
private fun FollowTail(
    viewModel: FeedViewModel,
    entries: List<FeedEntry>,
    failure: Int?,
    next: Int?,
) {
    val color = NexioTheme.colorScheme.onSurfaceVariant
    Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
        when {
            failure != null -> FeedRetry(viewModel::retry)
            viewModel.page == null || viewModel.loadingMore -> LoadingMoreNote()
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

/** 追更架顶部：未读统计 + 检查更新按钮。 */
@Composable
private fun SeriesShelfSummary(
    rows: List<SeriesEntry>,
    busy: Boolean,
    issues: Map<String, String>,
    onCheckUpdates: suspend () -> Unit,
) {
    val scope = rememberCoroutineScope()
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
                onClick = { scope.launch { onCheckUpdates() } },
            )
        }
    }
}

@Composable
private fun SeriesShelfCard(row: SeriesEntry, onOpenSeries: (SeriesRef) -> Unit) {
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

/** pixiv 云端追更（小说系列）的标题与状态行。 */
@Composable
private fun CloudWatchHeader(
    viewModel: FeedViewModel,
    list: List<WatchSeries>?,
    loading: Boolean,
    error: String?,
) {
    val color = NexioTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        NexioText(
            text = "pixiv 云端追更" + (list?.let { " · ${it.size} 部" } ?: ""),
            style = NexioTheme.textStyles.body2,
            fontWeight = FontWeight.Bold,
        )
        when {
            error != null -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                NexioText(error, style = NexioTheme.textStyles.footnote2, color = color)
                FlatTextButton(text = "重试", onClick = { viewModel.refreshCloudWatch() })
            }
            loading || list == null -> NexioText(
                text = "正在读取 pixiv 云端追更喵…",
                style = NexioTheme.textStyles.footnote2,
                color = color,
            )
            list.isEmpty() -> NexioText(
                text = "pixiv 账号里还没有追更的小说系列喵",
                style = NexioTheme.textStyles.footnote2,
                color = color,
            )
            else -> NexioText(
                text = "来自 pixiv 账号的追更列表，和官网保持同步喵",
                style = NexioTheme.textStyles.footnote2,
                color = color,
            )
        }
    }
}

/** pixiv 云端追更里的一部小说系列。 */
@Composable
private fun CloudWatchCard(series: WatchSeries, onOpenSeries: (SeriesRef) -> Unit) {
    val color = NexioTheme.colorScheme.onSurfaceVariant
    Card(
        onClick = { onOpenSeries(series.ref) },
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            NexioText(text = "小说  ·  云端追更", style = NexioTheme.textStyles.footnote2, color = color)
            NexioText(
                text = series.ref.title.ifBlank { "小说系列 #${series.ref.id}" },
                style = NexioTheme.textStyles.body1,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            series.latest?.let { latest ->
                val tail = if (latest.date.isNotBlank()) " · ${latest.date.take(10)}" else ""
                NexioText(
                    text = latest.title.ifBlank { "#${latest.id}" } + tail,
                    style = NexioTheme.textStyles.footnote2,
                    color = color,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 关注者 · 小说的尾部：失败 / 加载中 / 到底 / 加载更多（同好P友 / 最新的尾巴口径）。 */
@Composable
private fun FollowNovelTail(viewModel: FeedViewModel, empty: Boolean) {
    val loading = viewModel.followNovelsLoading || viewModel.followNovelsLoadingMore
    Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
        when {
            loading && empty -> LoadingMoreNote()
            viewModel.followNovelsEnd -> NexioText(
                text = if (empty) "关注的人暂时没有新小说喵" else "关注者的新小说都看完啦喵",
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            loading -> LoadingMoreNote()
            else -> FlatTextButton(text = "加载更多", onClick = viewModel::loadMoreFollowNovels)
        }
    }
}

/** 动态页主标签：追更列表 / 好P友 / 最新 可以在设置→动态里单独关掉；三个全关时只剩「关注者」，不再画分段控件。 */
internal fun feedTabs(): List<Pair<Int, String>> = buildList {
    add(0 to "关注者")
    if (AppSettings.feedShowShelf) add(1 to "追更列表")
    if (AppSettings.feedShowUsers) add(2 to "好P友")
    if (AppSettings.feedShowNew) add(3 to "最新")
}

@Composable
private fun MyPixivTail(loading: Boolean, loadingMore: Boolean, end: Boolean, empty: Boolean, onMore: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
        when {
            (loading || loadingMore) && empty -> LoadingMoreNote()
            end -> NexioText(
                text = if (empty) "好P友还没有新作品喵" else "好P友的新作都看完啦喵",
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            loadingMore -> LoadingMoreNote()
            else -> FlatTextButton(text = "加载更多", onClick = onMore)
        }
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
            loading && empty -> LoadingMoreNote()
            end -> NexioText(
                text = if (empty) "暂时没有最新作品，晚点再来喵" else "最新作品都看完啦喵",
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            loading -> LoadingMoreNote()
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
private fun FeedCard(
    entry: FeedEntry,
    favorites: FavoritesStore,
    onOpenDetail: (Illust) -> Unit,
    onOpenUser: (Long) -> Unit,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onToggle: () -> Unit = {},
    onLongClick: (() -> Unit)? = null,
) {
    val work = entry.work
    val morphBounds = rememberMorphSourceBounds()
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
    Box(modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth()) {
        Card(
            // 整卡点击：编辑态切换选中，平时进详情并登记形变源；长按进入多选编辑
            onClick = {
                if (selectionMode) {
                    onToggle()
                } else {
                    morphBounds.register(work.id)
                    onOpenDetail(work)
                }
            },
            onLongPress = onLongClick,
            modifier = Modifier
                .fillMaxWidth()
                .hiddenWhileMorphSource(work.id)
                .morphSourceBounds(morphBounds),
            insideMargin = PaddingValues(0.dp),
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f)
                            .clickable { if (selectionMode) onToggle() else onOpenUser(work.userId) }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier.size(40.dp).clip(CircleShape).background(colors.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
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
                    if (selectionMode) {
                        // 编辑态把收藏星标换成勾选圈
                        IllustSelectionCheck(selected = selected, modifier = Modifier.padding(end = 12.dp))
                    } else {
                        Icon(
                            imageVector = if (starred) NexioIcons.FavoritesFill else NexioIcons.Favorites,
                            contentDescription = I18n.t(if (starred) "取消星标" else "加星标"),
                            modifier = Modifier.size(48.dp).clip(CircleShape).bookmarkGesture(favorites, work).padding(12.dp),
                            tint = if (starred) colors.primary else colors.onSurfaceVariant,
                        )
                    }
                }
                Column(Modifier.fillMaxWidth()) {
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
        IllustSelectedScrim(selected = selectionMode && selected)
    }
}

private fun feedText(hans: String, hant: String, en: String, ja: String): String = when (I18n.locale.language) {
    "en" -> en
    "ja" -> ja
    "zh" -> if (I18n.locale.country in listOf("TW", "HK", "MO") || I18n.locale.script == "Hant") hant else hans
    else -> hans
}
