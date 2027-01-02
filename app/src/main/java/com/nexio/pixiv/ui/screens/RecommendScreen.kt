package com.nexio.pixiv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.melt.GlassMeltConfig
import com.haooz.softglass.melt.GlassMeltGroup
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.PixivisionItem
import com.nexio.pixiv.ui.DetailBrowse
import com.nexio.pixiv.ui.OnPageVisibility
import com.nexio.pixiv.ui.RecommendViewModel
import com.nexio.pixiv.ui.components.EditBarHost
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NovelCard
import com.nexio.pixiv.ui.components.PagePullToRefresh
import com.nexio.pixiv.ui.components.PixivisionCarousel
import com.nexio.pixiv.ui.components.ReportIllustEditBar
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.ScrollablePageState
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import com.nexio.pixiv.ui.components.followLoadMore
import com.nexio.pixiv.ui.components.landscapeColumns
import com.nexio.pixiv.ui.components.rememberIllustEditActionSet
import com.nexio.pixiv.ui.components.rememberIllustMultiSelectState
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.ui.components.stateItem
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * 首页推荐（照官方 App 主页分三栏）：插画 / 漫画 / 小说，都是按账号口味的推荐。
 * 未登录时提示去登录，不请求接口。
 * 首屏状态随列表滚动，已有内容时仅保留顶部下拉反馈。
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
    modifier: Modifier = Modifier,
    onOpenPixivision: (PixivisionItem) -> Unit = {},
    onOpenPixivisionArchive: () -> Unit = {},
    favorites: com.nexio.pixiv.data.FavoritesStore? = null,
    onOpenNovel: (Novel) -> Unit = {},
    /** 推荐页编辑底栏宿主（主界面底栏槽位统一绘制玻璃编辑底栏）。 */
    editBar: EditBarHost? = null,
) {
    val account = viewModel.currentAccount
    // 等待 ViewModel 清完旧账号缓存再挂载列表，避免首帧显示上一个账号的推荐。
    if (account != viewModel.owner) return
    // 预热挂载的屏外页不提前发请求：真正进入视口（含隔壁页滑入途中）才拉首屏。
    OnPageVisibility(visibleKeys = account to viewModel.tab) {
        if (account > 0L) {
            if (viewModel.consumeScrollReset()) {
                listState.requestScrollToItem(0)
                gridState.requestScrollToItem(0)
            }
            viewModel.selectTab(viewModel.tab)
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

    if (account <= 0L) {
        ScrollablePageState(modifier, scrollBehavior, homePadding(scrollBehavior, 16.dp, bottomPadding)) {
            EmptyState(t(R.string.local_ui_0095)) {
                FlatTextButton(text = t(R.string.sign_in), onClick = onOpenLogin)
            }
        }
        return
    }

    val surface = NexioTheme.colorScheme.surface

    // 当前分类的数据：插画 / 漫画共用一份取数，小说单独一份
    val items = when (tab) {
        0 -> rememberVisibleWorks(viewModel.items)
        1 -> rememberVisibleWorks(viewModel.mangaItems)
        else -> emptyList()
    }
    val shownNovels = if (tab == 2) rememberVisibleNovels(viewModel.novels) else emptyList()
    val loading = when (tab) {
        0 -> viewModel.loading
        1 -> viewModel.mangaLoading
        else -> viewModel.novelsLoading
    }
    val loaded = when (tab) {
        0 -> viewModel.loaded
        1 -> viewModel.mangaLoaded
        else -> viewModel.novelsLoaded
    }
    val loadingMore = when (tab) {
        0 -> viewModel.loadingMore
        1 -> viewModel.mangaLoadingMore
        else -> viewModel.novelsLoadingMore
    }
    val endReached = when (tab) {
        0 -> viewModel.endReached
        1 -> viewModel.mangaEndReached
        else -> viewModel.novelsEndReached
    }
    val error = when (tab) {
        0 -> viewModel.error
        1 -> viewModel.mangaError
        else -> viewModel.novelsError
    }
    val refreshing = when (tab) {
        0 -> viewModel.refreshing
        1 -> viewModel.mangaRefreshing
        else -> viewModel.novelsRefreshing
    }

    val empty = if (tab == 2) shownNovels.isEmpty() else items.isEmpty()
    // R-18 请求口径（filter=for_ios / for_android）变了：旧列表是旧口径拉的要重拉
    OnR18FeedModeChange {
        when (tab) {
            0 -> viewModel.load()
            1 -> viewModel.loadManga()
            else -> viewModel.loadNovels()
        }
    }
    // R-18 限制等过滤把整页滤空时自动往后补页，直到屏上有可见内容
    AutoRefillWhenHidden(
        key = listOf(tab, account),
        rawCount = when (tab) {
            0 -> viewModel.items.size
            1 -> viewModel.mangaItems.size
            else -> viewModel.novels.size
        },
        shownCount = if (tab == 2) shownNovels.size else items.size,
        canLoadMore = loaded && !loading && !loadingMore && !refreshing && !endReached && error == null && !viewModel.moreFailed,
        onLoadMore = viewModel::loadMore,
    )
    val stateContent: @Composable () -> Unit = {
        when {
            loading || (error == null && !loaded) || (empty && loadingMore) -> LoadingNote()
            error != null -> LoadFailure(error) {
                when (tab) {
                    0 -> viewModel.load()
                    1 -> viewModel.loadManga()
                    else -> viewModel.loadNovels()
                }
            }
            tab == 2 -> EmptyState(t(R.string.local_ui_0060))
            else -> EmptyState(t(R.string.local_ui_0058))
        }
    }

    // 多选编辑态（与星标 / 排行同一套编辑底栏）：长按插画 / 漫画卡片进入，点按切换选中；小说卡片不参与。
    val selection = key(account) { rememberIllustMultiSelectState() }
    // 切推荐分类（插画 / 漫画 / 小说）时退出编辑，避免选中集混到另一份列表里
    LaunchedEffect(viewModel.tab) { if (selection.editing) selection.exit() }
    // 主页页签现在常驻不销毁：切走（含滑向别的页）时也要退出编辑态，
    // 否则隐藏页的返回键拦截仍会生效，回来时还残留上次的选中集。
    OnPageVisibility(visibleKeys = account, onHidden = { if (selection.editing) selection.exit() })
    BackHandler(enabled = selection.editing) { selection.exit() }
    val selectedWorks = remember(selection.selectedIds, items) { selection.selectedFrom(items) }
    val actionSet = rememberIllustEditActionSet(selectedWorks, favorites, onFavorited = selection::exit)
    ReportIllustEditBar(
        editBar = editBar,
        selection = selection,
        actionSet = actionSet,
        allSelected = selection.allSelected(items),
        onToggleAll = { selection.toggleAll(items) },
    )

    Column(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth().background(surface)) {
            PagePullToRefresh(
                isRefreshing = refreshing,
                onRefresh = { viewModel.refresh() },
                contentPadding = homePadding(scrollBehavior),
            ) {
                if (columns <= 1) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .scrollEdge(listState, scrollBehavior)
                            .nestedScroll(scrollBehavior.nestedScrollConnection)
                            .followLoadMore(
                                enabled = !empty && !endReached,
                                loading = loadingMore,
                                onLoadMore = { viewModel.loadMore() },
                                resetKey = tab,
                            ),
                        contentPadding = homePadding(scrollBehavior, 16.dp, bottomPadding),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item(key = "tabs") { RecommendTabsHeader(tab, selectTab, tabsBackdrop) }
                        if (tab == 0 && viewModel.pixivision.isNotEmpty() && (!empty || error == null)) {
                            item(key = "pixivision") {
                                Column(
                                    modifier = Modifier
                                        // 顶部轮播不受列表 16dp 横向内边距约束：全宽铺满，翻页时卡片滑到屏幕边缘不再被裁
                                        .fullBleedHorizontal(16.dp)
                                        .padding(bottom = 6.dp),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(onClick = onOpenPixivisionArchive)
                                            .padding(horizontal = 16.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        NexioText(
                                            text = "pixivision",
                                            style = NexioTheme.textStyles.footnote1,
                                            color = NexioTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Spacer(Modifier.weight(1f))
                                        NexioText(
                                            text = t(R.string.pixivision_archive),
                                            style = NexioTheme.textStyles.footnote1,
                                            color = NexioTheme.colorScheme.primary,
                                        )
                                        Icon(
                                            imageVector = NexioIcons.ChevronForward,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = NexioTheme.colorScheme.primary,
                                        )
                                    }
                                    PixivisionCarousel(
                                        items = viewModel.pixivision,
                                        onOpen = onOpenPixivision,
                                    )
                                }
                            }
                        }
                        when {
                            empty -> stateItem(listState, content = stateContent)
                            tab == 2 -> items(shownNovels, key = { "n-${it.id}" }) { novel ->
                                NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
                            }
                            else -> items(items, key = { it.id }) { illust ->
                                IllustCard(
                                    illust = illust,
                                    favorites = favorites,
                                    onClick = {
                                        selection.onTap(illust) {
                                            DetailBrowse.setList(items)
                                            onOpenDetail(illust)
                                        }
                                    },
                                    selectionMode = selection.editing,
                                    selected = illust.id in selection.selectedIds,
                                    onLongClick = { selection.onLongPress(illust) },
                                    scrollState = listState,
                                )
                            }
                        }
                        if (!empty) item(key = "recommend-footer") {
                            RecommendFooter(viewModel::loadMore, endReached, viewModel.moreFailed)
                        }
                    }
                } else {
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Fixed(columns),
                        state = gridState,
                        modifier = Modifier
                            .fillMaxSize()
                            .scrollEdge(gridState, scrollBehavior)
                            .nestedScroll(scrollBehavior.nestedScrollConnection)
                            .followLoadMore(
                                enabled = !empty && !endReached,
                                loading = loadingMore,
                                onLoadMore = { viewModel.loadMore() },
                                resetKey = tab,
                            ),
                        contentPadding = homePadding(scrollBehavior, 16.dp, bottomPadding),
                        verticalItemSpacing = 10.dp,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        item(key = "tabs", span = StaggeredGridItemSpan.FullLine) {
                            RecommendTabsHeader(tab, selectTab, tabsBackdrop)
                        }
                        if (tab == 0 && viewModel.pixivision.isNotEmpty() && (!empty || error == null)) {
                            item(key = "pixivision", span = StaggeredGridItemSpan.FullLine) {
                                PixivisionCarousel(
                                    items = viewModel.pixivision,
                                    onOpen = onOpenPixivision,
                                    modifier = Modifier
                                        // 顶部轮播不受列表 16dp 横向内边距约束：全宽铺满，翻页时卡片滑到屏幕边缘不再被裁
                                        .fullBleedHorizontal(16.dp)
                                        .padding(bottom = 6.dp),
                                )
                            }
                        }
                        when {
                            empty -> stateItem(gridState, content = stateContent)
                            tab == 2 -> items(shownNovels, key = { "n-${it.id}" }, span = { StaggeredGridItemSpan.FullLine }) { novel ->
                                NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
                            }
                            else -> items(items, key = { it.id }) { illust ->
                                IllustTile(
                                    illust = illust,
                                    gridState = gridState,
                                    favorites = favorites,
                                    onClick = {
                                        selection.onTap(illust) {
                                            DetailBrowse.setList(items)
                                            onOpenDetail(illust)
                                        }
                                    },
                                    selectionMode = selection.editing,
                                    selected = illust.id in selection.selectedIds,
                                    onLongClick = { selection.onLongPress(illust) },
                                )
                            }
                        }
                        if (!empty) item(key = "recommend-footer", span = StaggeredGridItemSpan.FullLine) {
                            RecommendFooter(viewModel::loadMore, endReached, viewModel.moreFailed)
                        }
                    }
                }
            }
        }
    }
}

/** 在保持父布局占位宽度不变的前提下，把内容横向扩展到父约束外 [inset]（用于列表内边距中的全宽轮播）。 */
private fun Modifier.fullBleedHorizontal(inset: Dp): Modifier = layout { measurable, constraints ->
    if (!constraints.hasBoundedWidth) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
    val bleed = inset.roundToPx()
    val expandedWidth = constraints.maxWidth + bleed * 2
    val placeable = measurable.measure(
        constraints.copy(minWidth = expandedWidth, maxWidth = expandedWidth),
    )
    layout(constraints.maxWidth, placeable.height) {
        placeable.place(-bleed, 0)
    }
}

/** 推荐页列表首项的分段切换：插画 / 漫画 / 小说。 */
@Composable
private fun RecommendTabsHeader(
    selectedIndex: Int,
    onSelectTab: (Int) -> Unit,
    backdrop: GlassBackdrop,
) {
    GlassMeltGroup(
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        config = GlassMeltConfig(enabled = false),
    ) {
        SegmentedControl(
            options = listOf(t(R.string.illustration), t(R.string.manga), t(R.string.novel)),
            selectedIndex = selectedIndex.coerceIn(0, 2),
            onSelect = onSelectTab,
            backdrop = backdrop,
            surfaceAlpha = 0f,
            selectOnPress = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun RecommendFooter(
    loadMore: () -> Unit,
    endReached: Boolean,
    failed: Boolean,
) {
    when {
        failed -> Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) { RetryNote(onRetry = loadMore) }
        endReached -> Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            NexioText(
                text = t(R.string.local_ui_0031),
                style = NexioTheme.textStyles.footnote2,
                fontSize = 14.sp,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
