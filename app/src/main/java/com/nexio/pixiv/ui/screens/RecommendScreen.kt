package com.nexio.pixiv.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.melt.GlassMeltConfig
import com.haooz.softglass.melt.GlassMeltGroup
import com.nexio.pixiv.data.AppHttp
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.PixivisionItem
import com.nexio.pixiv.ui.RecommendViewModel
import com.nexio.pixiv.ui.components.EditBarHost
import com.nexio.pixiv.ui.components.HomeIllustEditHeader
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.LoadingCaption
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NovelCard
import com.nexio.pixiv.ui.components.PixivisionCarousel
import com.nexio.pixiv.ui.components.ReportIllustEditBar
import com.nexio.pixiv.ui.components.StateCard
import com.nexio.pixiv.ui.components.TileSkeleton
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import com.nexio.pixiv.ui.components.landscapeColumns
import com.nexio.pixiv.ui.components.rememberIllustEditActionSet
import com.nexio.pixiv.ui.components.rememberIllustMultiSelectState
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState

private val PullRefreshTexts = listOf("下拉刷新", "松手刷新", "刷新中…", "刷新完成")

/**
 * 首页推荐（照官方 App 主页分三栏）：插画 / 漫画 / 小说，都是按账号口味的推荐。
 * 未登录时提示去登录，不请求接口。
 * 下拉刷新走 miuix PullToRefresh 标准动画；首屏未回来时先铺脉冲占位格（高 = 宽 × 2）。
 *
 * 分段切换（插画 / 漫画 / 小说）是列表首项，随内容一起滚动、滚出屏幕上缘（同排行页日期行）；
 * 切分类回到顶部，列表状态仍由主界面持有。
 */
@Composable
fun RecommendScreen(
    viewModel: RecommendViewModel,
    listState: LazyListState,
    gridState: LazyStaggeredGridState,
    scrollBehavior: SharedScrollBehavior,
    onOpenDetail: (Illust) -> Unit,
    onOpenLogin: () -> Unit,
    onOpenPixivision: (PixivisionItem) -> Unit = {},
    favorites: com.nexio.pixiv.data.FavoritesStore? = null,
    onOpenNovel: (Novel) -> Unit = {},
    modifier: Modifier = Modifier,
    /** 推荐页编辑底栏宿主（主界面底栏槽位统一绘制玻璃编辑底栏）。 */
    editBar: EditBarHost? = null,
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

    // 手机横屏（参考 MGAide）：宽度变大后沿用竖屏列数会显得稀疏，至少 3 列
    val columns = AppSettings.gridColumns.let { if (rememberIsPhoneLandscape()) landscapeColumns(it, 3) else it }
    val tab = viewModel.tab
    val bottomPadding = bottomBarContentPadding()
    val scope = rememberCoroutineScope()
    // 列表内分段控件的采样层：永不录制的空层 → 实色玻璃观感，与排行页日期行 / 分段同一套。
    val tabsBackdrop = rememberLayerBackdrop()
    val selectTab: (Int) -> Unit = { index ->
        if (index != tab) {
            viewModel.selectTab(index)
            scope.launch {
                if (columns <= 1) listState.scrollToItem(0) else gridState.scrollToItem(0)
            }
        }
    }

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
    val surface = NexioTheme.colorScheme.surface

    // 当前分类的数据：插画 / 漫画共用一份取数，小说单独一份
    val items = if (tab == 0) shown else shownManga
    val loading = if (tab == 0) viewModel.loading else viewModel.mangaLoading
    val loaded = if (tab == 0) viewModel.loaded else viewModel.mangaLoaded
    val loadingMore = if (tab == 0) viewModel.loadingMore else viewModel.mangaLoadingMore
    val endReached = if (tab == 0) viewModel.endReached else viewModel.mangaEndReached
    val error = if (tab == 0) viewModel.error else viewModel.mangaError
    val refreshing = when (tab) {
        0 -> viewModel.refreshing
        1 -> viewModel.mangaRefreshing
        else -> viewModel.novelsRefreshing
    }

    // 多选编辑态（与星标 / 排行同一套编辑底栏）：长按插画 / 漫画卡片进入，点按切换选中；小说卡片不参与。
    val selection = rememberIllustMultiSelectState()
    // 切推荐分类（插画 / 漫画 / 小说）时退出编辑，避免选中集混到另一份列表里
    LaunchedEffect(viewModel.tab) { if (selection.editing) selection.exit() }
    BackHandler(enabled = selection.editing) { selection.exit() }
    val selectedWorks = remember(selection.selectedIds, items) { selection.selectedFrom(items) }
    val actionSet = rememberIllustEditActionSet(selectedWorks, favorites, onFavorited = selection::exit)
    ReportIllustEditBar(editBar, selection, actionSet)

    // 触底续页：列表和瀑布流各看各的可见范围，都交给 viewModel.loadMore()（内部按当前分类派发）
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) to info.totalItemsCount
        }.distinctUntilChanged().collect { (last, total) ->
            if (total > 0 && last >= total - 3) viewModel.loadMore()
        }
    }
    LaunchedEffect(gridState, columns) {
        snapshotFlow {
            val info = gridState.layoutInfo
            (info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1) to info.totalItemsCount
        }.distinctUntilChanged().collect { (last, total) ->
            if (total > 0 && last >= total - columns * 2) viewModel.loadMore()
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (selection.editing) {
            HomeIllustEditHeader(
                scrollBehavior = scrollBehavior,
                count = selectedWorks.size,
                allSelected = selection.allSelected(items),
                onCancel = selection::exit,
                onToggleAll = { selection.toggleAll(items) },
            )
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth().background(surface)) {
            PullToRefresh(
                isRefreshing = refreshing,
                onRefresh = { viewModel.refresh() },
                modifier = Modifier.fillMaxSize(),
                pullToRefreshState = rememberPullToRefreshState(),
                contentPadding = homePadding(scrollBehavior),
                color = refreshColor,
                refreshTexts = PullRefreshTexts,
                refreshTextStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = refreshColor),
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
                            PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = bottomPadding)
                        } else {
                            homePadding(scrollBehavior, 16.dp, bottomPadding)
                        },
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item(key = "tabs") { RecommendTabsHeader(tab, selectTab, tabsBackdrop) }
                        if (tab <= 1) {
                            if (error != null && items.isEmpty()) {
                                item(key = "error") { RecommendError(error) { if (tab == 0) viewModel.load() else viewModel.loadManga() } }
                            } else {
                                if (tab == 0 && viewModel.pixivision.isNotEmpty()) {
                                    item(key = "pixivision") {
                                        PixivisionCarousel(
                                            items = viewModel.pixivision,
                                            onOpen = onOpenPixivision,
                                            modifier = Modifier.padding(bottom = 6.dp),
                                        )
                                    }
                                }
                                if (items.isEmpty()) {
                                    item(key = "sk-note") { LoadingCaption(modifier = Modifier.fillMaxWidth()) }
                                    items(count = 4, key = { "sk-$it" }) { TileSkeleton() }
                                } else {
                                    items(items, key = { it.id }) { illust ->
                                        IllustCard(
                                            illust = illust,
                                            favorites = favorites,
                                            onClick = { selection.onTap(illust) { onOpenDetail(illust) } },
                                            selectionMode = selection.editing,
                                            selected = illust.id in selection.selectedIds,
                                            onLongClick = { selection.onLongPress(illust) },
                                        )
                                    }
                                    item(key = "recommend-footer") {
                                        RecommendFooter(loadingMore = loadingMore, loadMore = viewModel::loadMore, endReached = endReached)
                                    }
                                }
                            }
                        } else {
                            if (error != null && shownNovels.isEmpty()) {
                                item(key = "error") { RecommendError(error) { viewModel.loadNovels() } }
                            } else if (shownNovels.isEmpty() && (loading || !loaded)) {
                                item(key = "novels-loading") {
                                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                                        LoadingNote()
                                    }
                                }
                            } else if (shownNovels.isEmpty()) {
                                item(key = "novels-empty") { StateCard(text = "暂时没有推荐的小说，待会儿再来看看") }
                            } else {
                                items(shownNovels, key = { "n-${it.id}" }) { novel ->
                                    NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
                                }
                                item(key = "novels-footer") {
                                    RecommendFooter(loadingMore = loadingMore, loadMore = viewModel::loadMore, endReached = endReached)
                                }
                            }
                        }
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
                            PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = bottomPadding)
                        } else {
                            homePadding(scrollBehavior, 16.dp, bottomPadding)
                        },
                        verticalItemSpacing = 10.dp,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item(key = "tabs", span = StaggeredGridItemSpan.FullLine) {
                            RecommendTabsHeader(tab, selectTab, tabsBackdrop)
                        }
                        if (tab <= 1) {
                            if (error != null && items.isEmpty()) {
                                item(key = "error", span = StaggeredGridItemSpan.FullLine) {
                                    RecommendError(error) { if (tab == 0) viewModel.load() else viewModel.loadManga() }
                                }
                            } else {
                                if (tab == 0 && viewModel.pixivision.isNotEmpty()) {
                                    item(key = "pixivision", span = StaggeredGridItemSpan.FullLine) {
                                        PixivisionCarousel(
                                            items = viewModel.pixivision,
                                            onOpen = onOpenPixivision,
                                            modifier = Modifier.padding(bottom = 6.dp),
                                        )
                                    }
                                }
                                if (items.isEmpty() && !loaded) {
                                    item(key = "sk-note", span = StaggeredGridItemSpan.FullLine) {
                                        LoadingCaption(modifier = Modifier.fillMaxWidth())
                                    }
                                    items(count = columns * 4, key = { "sk-$it" }) { TileSkeleton() }
                                } else if (items.isEmpty()) {
                                    item(key = "empty", span = StaggeredGridItemSpan.FullLine) {
                                        StateCard(text = "暂时没有推荐，待会儿再来看看")
                                    }
                                } else {
                                    items(items, key = { it.id }) { illust ->
                                        IllustTile(
                                            illust = illust,
                                            favorites = favorites,
                                            onClick = { selection.onTap(illust) { onOpenDetail(illust) } },
                                            selectionMode = selection.editing,
                                            selected = illust.id in selection.selectedIds,
                                            onLongClick = { selection.onLongPress(illust) },
                                        )
                                    }
                                    item(key = "recommend-footer", span = StaggeredGridItemSpan.FullLine) {
                                        RecommendFooter(loadingMore = loadingMore, loadMore = viewModel::loadMore, endReached = endReached)
                                    }
                                }
                            }
                        } else {
                            if (error != null && shownNovels.isEmpty()) {
                                item(key = "error", span = StaggeredGridItemSpan.FullLine) {
                                    RecommendError(error) { viewModel.loadNovels() }
                                }
                            } else if (shownNovels.isEmpty() && (loading || !loaded)) {
                                item(key = "novels-loading", span = StaggeredGridItemSpan.FullLine) {
                                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                                        LoadingNote()
                                    }
                                }
                            } else if (shownNovels.isEmpty()) {
                                item(key = "novels-empty", span = StaggeredGridItemSpan.FullLine) {
                                    StateCard(text = "暂时没有推荐的小说，待会儿再来看看")
                                }
                            } else {
                                items(
                                    items = shownNovels,
                                    key = { "n-${it.id}" },
                                    span = { StaggeredGridItemSpan.FullLine },
                                ) { novel ->
                                    NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
                                }
                                item(key = "novels-footer", span = StaggeredGridItemSpan.FullLine) {
                                    RecommendFooter(loadingMore = loadingMore, loadMore = viewModel::loadMore, endReached = endReached)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 推荐页列表首项的分段切换：插画 / 漫画 / 小说。
 *
 * 右边跟一个「免代理直连（ECH）」快捷开关（仅 Android 17+ 显示）：
 * 设置 → 数据 → 网络 里藏得深，这里放显眼位置，点一下就能切换，
 * 切完只对新请求生效（同网络设置页的说明）。
 */
@Composable
private fun RecommendTabsHeader(
    selectedIndex: Int,
    onSelectTab: (Int) -> Unit,
    backdrop: GlassBackdrop,
) {
    GlassMeltGroup(
        modifier = Modifier.fillMaxWidth(),
        config = GlassMeltConfig(enabled = false),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SegmentedControl(
                options = listOf("插画", "漫画", "小说"),
                selectedIndex = selectedIndex.coerceIn(0, 2),
                onSelect = onSelectTab,
                backdrop = backdrop,
                surfaceAlpha = 0f,
                selectOnPress = true,
                modifier = Modifier.weight(1f),
            )
            if (AppHttp.supported) DirectQuickChip()
        }
    }
}

/** 推荐页的免代理直连（ECH）快捷开关：开 = 主色胶囊，关 = 浅底胶囊。 */
@Composable
private fun DirectQuickChip() {
    val context = LocalContext.current
    val scheme = NexioTheme.colorScheme
    val on = AppHttp.directEnabled
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (on) scheme.primary else scheme.primary.copy(alpha = 0.10f))
            .clickable(role = Role.Button) {
                AppHttp.setDirect(!on)
                Toast.makeText(
                    context,
                    if (!on) "免代理直连已开启，新请求走加密直连喵" else "免代理直连已关闭，改回普通连接喵",
                    Toast.LENGTH_SHORT,
                ).show()
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        NexioText(
            text = if (on) "直连·开" else "直连·关",
            style = NexioTheme.textStyles.footnote1,
            color = if (on) scheme.onPrimary else scheme.primary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun RecommendError(message: String, onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Column2(title = message, action = "重试", onAction = onRetry)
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
            loadingMore -> LoadingMoreNote()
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
