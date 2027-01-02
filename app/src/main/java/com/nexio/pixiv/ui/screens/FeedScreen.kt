package com.nexio.pixiv.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.ScrollableState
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.melt.GlassMeltConfig
import com.haooz.softglass.melt.GlassMeltGroup
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.FeedEntry
import com.nexio.pixiv.data.FollowFeed
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.SeriesApi
import com.nexio.pixiv.data.SeriesEntry
import com.nexio.pixiv.data.SeriesFilter
import com.nexio.pixiv.data.SeriesLibrary
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.data.SeriesStore
import com.nexio.pixiv.data.SeriesSync
import com.nexio.pixiv.data.WatchSeries
import com.nexio.pixiv.data.WorkKind
import com.nexio.pixiv.ui.DetailBrowse
import com.nexio.pixiv.ui.FeedViewModel
import com.nexio.pixiv.ui.OnPageVisibility
import com.nexio.pixiv.ui.components.AuthorIdentity
import com.nexio.pixiv.ui.components.DefaultKindOrder
import com.nexio.pixiv.ui.components.EditBarHost
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.IllustMultiSelectState
import com.nexio.pixiv.ui.components.IllustSelectedScrim
import com.nexio.pixiv.ui.components.IllustSelectionCheck
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.KindSegmentedControl
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NovelCard
import com.nexio.pixiv.ui.components.PageCountBadge
import com.nexio.pixiv.ui.components.PagePullToRefresh
import com.nexio.pixiv.ui.components.ReportIllustEditBar
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.ScrollablePageState
import com.nexio.pixiv.ui.components.WorkArt
import com.nexio.pixiv.ui.components.WorkCover
import com.nexio.pixiv.ui.components.WorkHeart
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import com.nexio.pixiv.ui.components.coverBand
import com.nexio.pixiv.ui.components.followLoadMore
import com.nexio.pixiv.ui.components.landscapeColumns
import com.nexio.pixiv.ui.components.quietClick
import com.nexio.pixiv.ui.components.rememberIllustEditActionSet
import com.nexio.pixiv.ui.components.rememberIllustMultiSelectState
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * 动态页（照官方 App「最新」页）：关注者 / 追更列表 / 好P友 / 最新 四个下划线标签。
 *
 * - 关注者：关注画师的新作，单列大卡或多列瀑布流（列数由设置里的「动态页列数」单独决定）；
 * - 追更列表：系列追更架；
 * - 好P友：按账号口味推荐的用户；
 * - 最新：二级分类「插画 / 漫画 / 小说」，按最新 id 续页。
 *
 * 主分段随首项滚走，作品类型胶囊吸附到顶栏下方。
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
    if (owner <= 0L || owner != viewModel.owner) {
        ScrollablePageState(behavior = scrollBehavior, padding = homePadding(scrollBehavior, 16.dp, bottomBarContentPadding())) {
            if (owner <= 0L) {
                EmptyState(I18n.t(R.string.local_ui_0096)) {
                    FlatTextButton(text = I18n.t(R.string.sign_in), onClick = onOpenLogin)
                }
            } else {
                LoadingNote()
            }
        }
        return
    }
    key(owner) {
        // 预热挂载的屏外页不提前发请求：进入视口后才拉首屏。
        OnPageVisibility(visibleKeys = owner to viewModel) { viewModel.ensureLoaded() }
        // 设置里关掉了当前所在的标签（追更列表 / 好P友 / 最新）：回到「关注者」
        LaunchedEffect(AppSettings.feedShowShelf, AppSettings.feedShowUsers, AppSettings.feedShowNew) {
            val visible = feedTabs().map { it.first }
            if (viewModel.tab !in visible) viewModel.selectTab(0)
        }
        // 关注者分类顺序设置变了：回到新顺序里的第一项（小说优先 → 小说）
        LaunchedEffect(AppSettings.feedNovelFirst) {
            viewModel.selectFollowSub(WorkKind.followingDefault(AppSettings.feedNovelFirst))
        }
        val surface = NexioTheme.colorScheme.surface
        // 追更列表 / 好P友 / 最新 全关时只剩「关注者」一栏，主分段不画（关注者的「插画 / 漫画 / 小说」
        // 二级分段仍然要画）
        val showTabs = feedTabs().size > 1 || viewModel.tab == 0
        // 分段控件的采样层：永不录制的空层 → 实色玻璃观感，与排行页日期行 / 分段同一套。
        val tabsBackdrop = rememberLayerBackdrop()
        val bottom = bottomBarContentPadding()
        // 手机横屏（参考 MGAide）：至少 2 列
        val columns = AppSettings.feedColumns.let { if (rememberIsPhoneLandscape()) landscapeColumns(it, 2, 4) else it }
        val tab = viewModel.tab
        val followSub = viewModel.followSub
        val sub = when (tab) {
            0 -> followSub
            2 -> viewModel.mypixivTab
            3 -> viewModel.newTab
            else -> -1
        }
        val listItemGap = if (tab == 0) 14.dp else 10.dp
        val listState = viewModel.scroll
        val gridState = rememberLazyStaggeredGridState()
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        // 云端追更取消：写 pixiv 网页追更接口，成功后再刷新列表。
        val unwatchCloud: (SeriesRef) -> Unit = remember(scope, context, viewModel) {
            { ref ->
                scope.launch {
                    val outcome = SeriesSync.push(ref, watched = false)
                    Toast.makeText(
                        context.applicationContext,
                        SeriesSync.pushMessage(outcome, watched = false),
                        Toast.LENGTH_SHORT,
                    ).show()
                    if (outcome == SeriesSync.PushOutcome.SYNCED) viewModel.refreshCloudWatch()
                }
            }
        }
        // 切标签回到顶部（与排行页切榜单一致）；切主页 tab 回来时 remember 重新初始化，不会误重置
        var lastTab by remember { mutableIntStateOf(tab) }
        var lastSub by remember { mutableIntStateOf(sub) }
        LaunchedEffect(tab, sub) {
            if (tab != lastTab || sub != lastSub) {
                lastSub = sub
                lastTab = tab
                if (columns <= 1) listState.scrollToItem(0) else gridState.scrollToItem(0)
            }
        }

        // ── 关注者 ────────────────────────────────────────────
        val page = viewModel.page
        val entries = rememberVisibleEntries(page?.entries.orEmpty(), followSub)
        val failure = viewModel.failedOffset
        val next = page?.nextOffset
        // 关注者 · 小说：和推荐 / 好P友 / 最新 的小说过滤口径一致（只按屏蔽过滤）
        val followNovels = rememberVisibleNovels(viewModel.followNovels)

        // ── 追更列表 ──────────────────────────────────────────
        val shelfOwner = SeriesApi.owner
        val shelfFilter = SeriesFilter.current()
        val shelfEntries by SeriesStore.state.collectAsState()
        val shelfBusy by SeriesStore.busy.collectAsState()
        val shelfIssues by SeriesStore.issues.collectAsState()
        // 关闭「本地追更」后追更列表只走 pixiv 云端：本地追更架不读、不检查更新。
        val localSeries = AppSettings.effectiveLocalSeries
        val shelfRows = remember(shelfOwner, shelfFilter, shelfEntries, localSeries) {
            if (localSeries) SeriesLibrary.shelf(shelfEntries.values, shelfOwner, shelfFilter) else emptyList()
        }
        LaunchedEffect(tab, shelfOwner, shelfFilter, localSeries) {
            if (tab == 1 && shelfOwner > 0) viewModel.ensureCloudWatchLoaded()
            if (tab == 1 && localSeries && shelfOwner > 0 && shelfRows.isNotEmpty()) SeriesStore.checkUpdates()
        }
        // ── 追更列表 · pixiv 云端追更 ─────────────────────────
        val cloudWatchAll = viewModel.cloudWatch
        val cloudWatchLoading = viewModel.cloudWatchLoading
        val cloudWatchError = viewModel.cloudWatchError
        // 追更按漫画 / 小说分开：只看当前选中的那类
        val shelfNovel = viewModel.shelfNovel
        val shelfKindRows = remember(shelfRows, shelfNovel) { shelfRows.filter { it.ref.novel == shelfNovel } }
        val cloudWatch = remember(cloudWatchAll, shelfNovel) { cloudWatchAll?.filter { it.ref.novel == shelfNovel } }
        val showShelfTabs = shelfRows.isNotEmpty() || !cloudWatchAll.isNullOrEmpty()

        // ── 好P友 / 最新：切到对应标签才拉首屏 ────────────────
        LaunchedEffect(tab, followSub, viewModel) {
            if (tab == 0 && followSub == WorkKind.NOVEL) viewModel.ensureFollowNovelsLoaded()
            if (tab == 2) viewModel.ensureMypixivLoaded()
            if (tab == 3) viewModel.ensureNewLoaded()
        }
        val mypixivSub = viewModel.mypixivTab
        val mypixivWorks = rememberVisibleWorks(viewModel.mypixivWorks, mypixivSub)
        val mypixivNovels = rememberVisibleNovels(viewModel.mypixivNovels)
        val mypixivLoading = if (mypixivSub != WorkKind.NOVEL) viewModel.mypixivWorksLoading else viewModel.mypixivNovelsLoading
        val mypixivLoadingMore = if (mypixivSub != WorkKind.NOVEL) viewModel.mypixivWorksLoadingMore else viewModel.mypixivNovelsLoadingMore
        val mypixivEnd = if (mypixivSub != WorkKind.NOVEL) viewModel.mypixivWorksEnd else viewModel.mypixivNovelsEnd
        val mypixivEmpty = if (mypixivSub != WorkKind.NOVEL) mypixivWorks.isEmpty() else mypixivNovels.isEmpty()

        val newSub = viewModel.newTab
        val newWorks = rememberVisibleWorks(viewModel.newWorks, newSub)
        val newNovels = rememberVisibleNovels(viewModel.newNovels)

        // R-18 请求口径变了：旧列表是旧 filter 拉的，按当前标签重拉
        OnR18FeedModeChange {
            when (tab) {
                0 -> if (viewModel.followSub == WorkKind.NOVEL) viewModel.refreshFollowNovels() else viewModel.refresh()
                2 -> viewModel.refreshMypixiv()
                3 -> viewModel.refreshNew()
            }
        }
        // 过滤（R-18 限制 / AI / 屏蔽）把整页滤空时自动往后补页，四个标签各算各的
        AutoRefillWhenHidden(
            key = listOf(0, followSub, viewModel.owner),
            rawCount = page?.entries?.size ?: 0,
            shownCount = entries.size,
            canLoadMore = tab == 0 && followSub != WorkKind.NOVEL && next != null && failure == null &&
                !viewModel.loadingMore && !viewModel.refreshing,
            onLoadMore = viewModel::loadMore,
        )
        AutoRefillWhenHidden(
            key = listOf(1, 0, viewModel.owner),
            rawCount = viewModel.followNovels.size,
            shownCount = followNovels.size,
            canLoadMore = tab == 0 && followSub == WorkKind.NOVEL && viewModel.followNovelsLoaded &&
                !viewModel.followNovelsLoading && !viewModel.followNovelsLoadingMore &&
                !viewModel.followNovelsEnd && !viewModel.followNovelsFailed && !viewModel.followNovelsRefreshing,
            onLoadMore = viewModel::loadMoreFollowNovels,
        )
        val mypixivLoaded = if (mypixivSub != WorkKind.NOVEL) viewModel.mypixivWorksLoaded else viewModel.mypixivNovelsLoaded
        val mypixivFailed = if (mypixivSub != WorkKind.NOVEL) viewModel.mypixivWorksFailed else viewModel.mypixivNovelsFailed
        AutoRefillWhenHidden(
            key = listOf(2, mypixivSub, viewModel.owner),
            rawCount = if (mypixivSub != WorkKind.NOVEL) viewModel.mypixivWorks.size else viewModel.mypixivNovels.size,
            shownCount = if (mypixivSub != WorkKind.NOVEL) mypixivWorks.size else mypixivNovels.size,
            canLoadMore = tab == 2 && mypixivLoaded && !mypixivLoading && !mypixivLoadingMore &&
                !mypixivEnd && !mypixivFailed && !viewModel.mypixivRefreshing,
            onLoadMore = viewModel::loadMoreMypixiv,
        )
        val newLoaded = if (newSub != WorkKind.NOVEL) viewModel.newWorksLoaded else viewModel.newNovelsLoaded
        val newFailed = if (newSub != WorkKind.NOVEL) viewModel.newWorksFailed else viewModel.newNovelsFailed
        val newLoading = if (newSub != WorkKind.NOVEL) viewModel.newWorksLoading else viewModel.newNovelsLoading
        val newLoadingMore = if (newSub != WorkKind.NOVEL) viewModel.newWorksLoadingMore else viewModel.newNovelsLoadingMore
        val newEnd = if (newSub != WorkKind.NOVEL) viewModel.newWorksEnd else viewModel.newNovelsEnd
        AutoRefillWhenHidden(
            key = listOf(3, newSub, viewModel.owner),
            rawCount = if (newSub != WorkKind.NOVEL) viewModel.newWorks.size else viewModel.newNovels.size,
            shownCount = if (newSub != WorkKind.NOVEL) newWorks.size else newNovels.size,
            canLoadMore = tab == 3 && newLoaded && !newLoading && !newLoadingMore &&
                !newEnd && !newFailed && !viewModel.newRefreshing,
            onLoadMore = viewModel::loadMoreNew,
        )

        val tabFollowLoadingMore = when (tab) {
            0 -> if (followSub == WorkKind.NOVEL) viewModel.followNovelsLoadingMore else viewModel.loadingMore
            2 -> mypixivLoadingMore
            3 -> if (newSub == WorkKind.NOVEL) viewModel.newNovelsLoadingMore else viewModel.newWorksLoadingMore
            else -> false
        }
        val tabFollowEnabled = when (tab) {
            0 -> if (followSub == WorkKind.NOVEL) {
                followNovels.isNotEmpty() && !viewModel.followNovelsEnd
            } else {
                entries.isNotEmpty() && next != null
            }
            2 -> (if (mypixivSub == WorkKind.NOVEL) mypixivNovels.isNotEmpty() else mypixivWorks.isNotEmpty()) && !mypixivEnd
            3 -> (if (newSub == WorkKind.NOVEL) newNovels.isNotEmpty() else newWorks.isNotEmpty()) &&
                if (newSub == WorkKind.NOVEL) !viewModel.newNovelsEnd else !viewModel.newWorksEnd
            else -> false
        }
        val loadMoreForTab: () -> Unit = {
            when (tab) {
                0 -> if (viewModel.followSub == WorkKind.NOVEL) viewModel.loadMoreFollowNovels() else viewModel.loadMore()
                2 -> viewModel.loadMoreMypixiv()
                3 -> viewModel.loadMoreNew()
                else -> Unit
            }
        }

        // 多选编辑态（与星标 / 排行同一套编辑底栏）：长按关注者 / 好P友 / 最新的插画·漫画卡片进入（追更架、小说不参与）。
        val selection = rememberIllustMultiSelectState()
        // 切主标签或二级分页时退出编辑，避免选中集混到另一份列表里
        LaunchedEffect(tab, followSub, mypixivSub, newSub) { if (selection.editing) selection.exit() }
        // 主页页签现在常驻不销毁：切走（含滑向别的页）时也要退出编辑态。
        OnPageVisibility(visibleKeys = owner, onHidden = { if (selection.editing) selection.exit() })
        BackHandler(enabled = selection.editing) { selection.exit() }
        val feedWorks = remember(entries) { entries.map { it.work } }
        val selectableWorks = when (tab) {
            0 -> if (followSub != WorkKind.NOVEL) feedWorks else emptyList()
            2 -> if (mypixivSub != WorkKind.NOVEL) mypixivWorks else emptyList()
            3 -> if (newSub != WorkKind.NOVEL) newWorks else emptyList()
            else -> emptyList()
        }
        val selectedWorks = remember(selection.selectedIds, selectableWorks) { selection.selectedFrom(selectableWorks) }
        val actionSet = rememberIllustEditActionSet(selectedWorks, favorites, onFavorited = selection::exit)
        ReportIllustEditBar(
            editBar = editBar,
            selection = selection,
            actionSet = actionSet,
            allSelected = selection.allSelected(selectableWorks),
            onToggleAll = { selection.toggleAll(selectableWorks) },
        )
        Column(modifier = Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth().background(surface)) {
                PagePullToRefresh(
                    isRefreshing = when (tab) {
                        0 -> if (followSub != WorkKind.NOVEL) viewModel.refreshing else viewModel.followNovelsRefreshing
                        1 -> shelfBusy || cloudWatchLoading
                        2 -> viewModel.mypixivRefreshing
                        3 -> viewModel.newRefreshing
                        else -> false
                    },
                    onRefresh = {
                        when (tab) {
                            0 -> if (followSub != WorkKind.NOVEL) viewModel.refresh() else viewModel.refreshFollowNovels()
                            1 -> scope.launch {
                                // 下拉刷新既要重拉 pixiv 云端追更，也要检查本地追更架更新。
                                viewModel.refreshCloudWatch()
                                if (localSeries) SeriesStore.checkUpdates()
                            }
                            2 -> viewModel.refreshMypixiv()
                            3 -> viewModel.refreshNew()
                            else -> Unit
                        }
                    },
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
                                    enabled = tabFollowEnabled,
                                    loading = tabFollowLoadingMore,
                                    onLoadMore = loadMoreForTab,
                                    resetKey = listOf(tab, followSub, mypixivSub, newSub),
                                ),
                            contentPadding = homePadding(scrollBehavior, 16.dp, bottom),
                            verticalArrangement = Arrangement.spacedBy(listItemGap),
                            horizontalAlignment = if (tab == 0) Alignment.CenterHorizontally else Alignment.Start,
                        ) {
                            if (showTabs) {
                                item(key = "tabs") { FeedGlassTabs(viewModel, tabsBackdrop, scrollBehavior) }
                            } else {
                                // 分段不画时也要有个 0 高度锚点，避免列表从空变有内容时被尾部项钉住跳到末尾
                                item(key = "top-anchor") { Box(Modifier.height(0.dp)) }
                            }
                            feedItems(
                                emit = LazyEmit(this, listState),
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
                                shelfRows = shelfKindRows,
                                shelfNovel = shelfNovel,
                                onShelfNovel = { viewModel.shelfNovel = it },
                                showShelfTabs = showShelfTabs,
                                localSeries = localSeries,
                                onUnwatchCloud = unwatchCloud,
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
                                .nestedScroll(scrollBehavior.nestedScrollConnection)
                                .followLoadMore(
                                    enabled = tabFollowEnabled,
                                    loading = tabFollowLoadingMore,
                                    onLoadMore = loadMoreForTab,
                                    resetKey = listOf(tab, followSub, mypixivSub, newSub),
                                ),
                            contentPadding = homePadding(scrollBehavior, 16.dp, bottom),
                            verticalItemSpacing = 10.dp,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (showTabs) {
                                item(key = "tabs", span = StaggeredGridItemSpan.FullLine) {
                                    FeedGlassTabs(viewModel, tabsBackdrop, scrollBehavior)
                                }
                            } else {
                                // 分段不画时也要有个 0 高度锚点，避免列表从空变有内容时被尾部项钉住跳到末尾
                                item(key = "top-anchor", span = StaggeredGridItemSpan.FullLine) { Box(Modifier.height(0.dp)) }
                            }
                            feedItems(
                                emit = LazyEmit(this, gridState),
                                gridState = gridState,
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
                                shelfRows = shelfKindRows,
                                shelfNovel = shelfNovel,
                                onShelfNovel = { viewModel.shelfNovel = it },
                                showShelfTabs = showShelfTabs,
                                localSeries = localSeries,
                                onUnwatchCloud = unwatchCloud,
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

@Composable
private fun FeedGlassTabs(
    viewModel: FeedViewModel,
    backdrop: GlassBackdrop,
    scrollBehavior: SharedScrollBehavior,
) {
    val tabs = feedTabs()
    val hasSegments = tabs.size > 1
    GlassMeltGroup(modifier = Modifier.fillMaxWidth(), config = GlassMeltConfig(enabled = false)) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(HomeFilterGap)) {
            if (hasSegments) {
                SegmentedControl(
                    options = tabs.map { it.second },
                    selectedIndex = tabs.indexOfFirst { it.first == viewModel.tab }.coerceAtLeast(0),
                    onSelect = { index -> viewModel.selectTab(tabs.getOrNull(index)?.first ?: 0) },
                    backdrop = backdrop,
                    surfaceAlpha = 0f,
                    selectOnPress = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (viewModel.tab != 1) {
                InlineHomeFilters(scrollBehavior, hasSegments) { FeedFilters(viewModel) }
            }
        }
    }
}

@Composable
internal fun FeedFilters(viewModel: FeedViewModel, backdrop: GlassBackdrop? = null) {
    val selected = when (viewModel.tab) {
        0 -> viewModel.followSub
        2 -> viewModel.mypixivTab
        3 -> viewModel.newTab
        else -> return
    }
    KindSegmentedControl(
        selectedIndex = selected,
        onSelect = { index ->
            when (viewModel.tab) {
                0 -> viewModel.selectFollowSub(index)
                2 -> viewModel.selectMypixivTab(index)
                3 -> viewModel.selectNewTab(index)
            }
        },
        order = if (viewModel.tab == 0) WorkKind.followingOrder(AppSettings.feedNovelFirst) else DefaultKindOrder,
        glassBackdrop = backdrop,
    )
}

/** 动态页四个标签的条目：同一份代码既进 LazyColumn 也进瀑布流（跨列项由 [LazyEmit] 补 fullSpan）。 */
@Suppress("LongParameterList")
private fun feedItems(
    emit: LazyEmit,
    gridState: LazyStaggeredGridState? = null,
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
    shelfNovel: Boolean,
    onShelfNovel: (Boolean) -> Unit,
    showShelfTabs: Boolean,
    localSeries: Boolean,
    onUnwatchCloud: (SeriesRef) -> Unit,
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
        0 -> if (followSub == WorkKind.NOVEL) {
            emit.items(followNovels, key = { "fn-${it.id}" }, fullSpan = true, contentType = "novel") { novel ->
                NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
            }
            emit.feedTail(
                empty = followNovels.isEmpty(),
                failed = viewModel.followNovelsFailed,
                loading = viewModel.followNovelsLoading && !viewModel.followNovelsRefreshing,
                loadingMore = viewModel.followNovelsLoadingMore,
                end = viewModel.followNovelsEnd,
                emptyText = R.string.no_new_novels_from_artists,
                onMore = viewModel::loadMoreFollowNovels,
            )
        } else {
            if (entries.isEmpty()) {
                emit.stateItem {
                    when {
                        failure != null -> LoadFailure(title = I18n.t(R.string.feed_couldnt_load_feed), onRetry = viewModel::retry)
                        viewModel.page == null || viewModel.loadingMore || viewModel.refreshing -> LoadingNote()
                        next == null -> EmptyState(I18n.t(R.string.local_ui_0061))
                        viewModel.manualMore -> EmptyState(I18n.t(R.string.local_ui_0061)) {
                            FlatTextButton(text = I18n.t(R.string.load_more), onClick = viewModel::loadMore)
                        }
                        !viewModel.refreshing -> {
                            LaunchedEffect(next) { viewModel.loadMore() }
                            LoadingNote()
                        }
                    }
                }
                return
            }
            if (failure == 0) {
                emit.item(key = "retry-first", fullSpan = true) { FeedRetry(viewModel::retry) }
            }
            val followWorks = entries.map { it.work }
            emit.items(entries, key = { it.work.id }) { entry ->
                val work = entry.work
                if (columns <= 1) {
                    FeedCard(
                        entry = entry,
                        favorites = favorites,
                        onOpenDetail = { picked ->
                            DetailBrowse.setList(followWorks)
                            onOpenDetail(picked)
                        },
                        onOpenUser = onOpenUser,
                        selectionMode = selection.editing,
                        selected = work.id in selection.selectedIds,
                        onToggle = { selection.toggle(work.id) },
                        onLongClick = { selection.onLongPress(work) },
                        scrollState = emit.scrollState,
                    )
                } else {
                    IllustTile(
                        illust = work,
                        gridState = gridState,
                        favorites = favorites,
                        onClick = {
                            selection.onTap(work) {
                                DetailBrowse.setList(followWorks)
                                onOpenDetail(work)
                            }
                        },
                        selectionMode = selection.editing,
                        selected = work.id in selection.selectedIds,
                        onLongClick = { selection.onLongPress(work) },
                    )
                }
            }
            if (failure != 0) {
                emit.item(key = "tail-$next", fullSpan = true) {
                    FollowTail(viewModel, failure, next)
                }
            }
        }

        1 -> {
            if (showShelfTabs) {
                emit.item(key = "shelf-kind-tabs", fullSpan = true) {
                    SeriesShelfKindTabs(novel = shelfNovel, onSelect = onShelfNovel)
                }
            }
            if (shelfRows.isEmpty() && cloudWatch.isNullOrEmpty()) {
                emit.stateItem {
                    if (cloudWatchError != null) {
                        LoadFailure(cloudWatchError, onRetry = viewModel::refreshCloudWatch)
                    } else if (cloudWatchLoading || cloudWatch == null) {
                        LoadingNote()
                    } else if (localSeries) {
                        EmptyState(I18n.t(R.string.local_ui_0131), detail = I18n.t(R.string.local_ui_0029))
                    } else {
                        EmptyState(I18n.t(R.string.local_ui_0130))
                    }
                }
                return
            }
            // 本地追更关闭时本地追更架整块不显示，只读 pixiv 云端追更。
            if (localSeries) {
                if (shelfRows.isEmpty()) {
                    emit.item(key = "shelf-empty", fullSpan = true) { EmptyState(I18n.t(R.string.local_ui_0072)) }
                } else {
                    emit.item(key = "shelf-summary", fullSpan = true) {
                        SeriesShelfSummary(
                            rows = shelfRows,
                            busy = shelfBusy,
                            issues = shelfIssues,
                            onCheckUpdates = { SeriesStore.checkUpdates() },
                        )
                    }
                    emit.items(shelfRows, key = { it.key }, fullSpan = true, contentType = "series") { row ->
                        SeriesShelfCard(row = row, issue = shelfIssues[row.key], onOpenSeries = onOpenSeries)
                    }
                }
            }
            if (!cloudWatch.isNullOrEmpty() || cloudWatchLoading || cloudWatchError != null) {
                emit.item(key = "cloud-watch-header", fullSpan = true) {
                    CloudWatchHeader(viewModel, cloudWatch, cloudWatchLoading, cloudWatchError, localSeries)
                }
                cloudWatch.orEmpty().forEach { series ->
                    emit.item(key = "cloud-watch-${series.ref.key}", fullSpan = true, contentType = "watch") {
                        CloudWatchCard(series, onOpenSeries, onUnwatch = { onUnwatchCloud(series.ref) })
                    }
                }
            }
        }

        2 -> {
            if (mypixivSub != WorkKind.NOVEL) {
                emit.items(mypixivWorks, key = { it.id }) { work ->
                    if (columns <= 1) {
                        IllustCard(
                            illust = work,
                            favorites = favorites,
                            onClick = {
                                selection.onTap(work) {
                                    DetailBrowse.setList(mypixivWorks)
                                    onOpenDetail(work)
                                }
                            },
                            selectionMode = selection.editing,
                            selected = work.id in selection.selectedIds,
                            onLongClick = { selection.onLongPress(work) },
                            scrollState = emit.scrollState,
                        )
                    } else {
                        IllustTile(
                            illust = work,
                            gridState = gridState,
                            favorites = favorites,
                            onClick = {
                                selection.onTap(work) {
                                    DetailBrowse.setList(mypixivWorks)
                                    onOpenDetail(work)
                                }
                            },
                            selectionMode = selection.editing,
                            selected = work.id in selection.selectedIds,
                            onLongClick = { selection.onLongPress(work) },
                        )
                    }
                }
            } else {
                emit.items(mypixivNovels, key = { "n-${it.id}" }, fullSpan = true, contentType = "novel") { novel ->
                    NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
                }
            }
            emit.feedTail(
                empty = mypixivEmpty,
                failed = if (mypixivSub == WorkKind.NOVEL) viewModel.mypixivNovelsFailed else viewModel.mypixivWorksFailed,
                loading = mypixivLoading && !viewModel.mypixivRefreshing,
                loadingMore = mypixivLoadingMore,
                end = mypixivEnd,
                emptyText = R.string.my_pixiv_friends_havent_posted,
                onMore = viewModel::loadMoreMypixiv,
            )
        }

        else -> {
            val isNovel = newSub == WorkKind.NOVEL
            if (!isNovel) {
                emit.items(newWorks, key = { it.id }) { work ->
                    if (columns <= 1) {
                        IllustCard(
                            illust = work,
                            favorites = favorites,
                            onClick = {
                                selection.onTap(work) {
                                    DetailBrowse.setList(newWorks)
                                    onOpenDetail(work)
                                }
                            },
                            selectionMode = selection.editing,
                            selected = work.id in selection.selectedIds,
                            onLongClick = { selection.onLongPress(work) },
                            scrollState = emit.scrollState,
                        )
                    } else {
                        IllustTile(
                            illust = work,
                            gridState = gridState,
                            favorites = favorites,
                            onClick = {
                                selection.onTap(work) {
                                    DetailBrowse.setList(newWorks)
                                    onOpenDetail(work)
                                }
                            },
                            selectionMode = selection.editing,
                            selected = work.id in selection.selectedIds,
                            onLongClick = { selection.onLongPress(work) },
                        )
                    }
                }
            } else {
                emit.items(newNovels, key = { "n-${it.id}" }, fullSpan = true, contentType = "novel") { novel ->
                    NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
                }
            }
            val loading = if (isNovel) viewModel.newNovelsLoading else viewModel.newWorksLoading
            emit.feedTail(
                empty = if (!isNovel) newWorks.isEmpty() else newNovels.isEmpty(),
                failed = if (isNovel) viewModel.newNovelsFailed else viewModel.newWorksFailed,
                loading = !viewModel.newRefreshing && loading,
                loadingMore = if (!isNovel) viewModel.newWorksLoadingMore else viewModel.newNovelsLoadingMore,
                end = if (!isNovel) viewModel.newWorksEnd else viewModel.newNovelsEnd,
                emptyText = R.string.local_ui_0061,
                onMore = viewModel::loadMoreNew,
            )
        }
    }
}

/** 关注者列表尾部：失败重试 / 加载中 / 到底提示 / 手动加载更多 / 自动续页。 */
@Composable
private fun FollowTail(
    viewModel: FeedViewModel,
    failure: Int?,
    next: Int?,
) {
    val color = NexioTheme.colorScheme.onSurfaceVariant
    Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
        when {
            failure != null -> FeedRetry(viewModel::retry)
            next == null -> NexioText(
                text = I18n.t(R.string.local_ui_0031),
                style = NexioTheme.textStyles.footnote2,
                fontSize = 14.sp,
                color = color,
            )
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
            text = "${I18n.t(R.string.latest_chapter_unread)} ${rows.count {
                it.unread
            }} / ${rows.size}  ·  ${I18n.t(R.string.local_ui_0071)}",
            style = NexioTheme.textStyles.footnote2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
        )
        when {
            busy -> NexioText(
                text = I18n.t(R.string.let_me_check_new_chapters),
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            else -> FlatTextButton(
                text = I18n.t(if (rows.any { it.key in issues }) R.string.check_again else R.string.check_updates),
                onClick = { scope.launch { onCheckUpdates() } },
            )
        }
    }
}

/** 追更卡片封面的统一小缩略图：有图显示封面，没图用主题占位底色。 */
@Composable
internal fun SeriesCoverThumb(url: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.continuousClip(9.dp).background(NexioTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (url.isNotBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun SeriesShelfCard(row: SeriesEntry, issue: String?, onOpenSeries: (SeriesRef) -> Unit) {
    val kind = I18n.t(if (row.ref.novel) R.string.novel else R.string.manga)
    val failed = row.latest == null && issue != null
    val status = when {
        row.latest != null -> I18n.t(if (row.unread) R.string.latest_chapter_unread else R.string.latest_chapter_read)
        failed -> I18n.t(R.string.series_unavailable)
        else -> I18n.t(R.string.latest_chapter_unavailable)
    }
    Card(
        onClick = { onOpenSeries(row.ref) },
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SeriesCoverThumb(
                url = row.latest?.coverUrl.orEmpty(),
                modifier = Modifier.width(58.dp).height(76.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                NexioText(
                    text = "$kind  ·  $status  ${row.latest?.date.orEmpty().take(10)}",
                    style = NexioTheme.textStyles.footnote2,
                    color = if (row.unread) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                NexioText(
                    text = row.ref.title.ifBlank { "$kind #${row.ref.id}" },
                    style = NexioTheme.textStyles.body1,
                    color = NexioTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                NexioText(
                    text = when {
                        issue != null && row.latest == null -> "${I18n.t(R.string.i_couldnt_refresh_this_time)} · $issue"
                        row.latest != null -> row.latest.title.ifBlank { "#${row.latest.id}" }
                        else -> I18n.t(R.string.latest_chapter_unavailable)
                    },
                    style = NexioTheme.textStyles.footnote2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** pixiv 云端追更（小说 / 漫画系列）的标题与状态行。 */
@Composable
private fun CloudWatchHeader(
    viewModel: FeedViewModel,
    list: List<WatchSeries>?,
    loading: Boolean,
    error: String?,
    localSeries: Boolean = true,
) {
    val color = NexioTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        NexioText(
            text = "pixiv 云端追更" + (list?.let { " · ${it.size} 部" } ?: ""),
            style = NexioTheme.textStyles.body2,
            fontWeight = FontWeight.Bold,
        )
        when {
            error != null -> RetryNote(error) { viewModel.refreshCloudWatch() }
            loading || list == null -> LoadingNote()
            list.isEmpty() -> EmptyState(I18n.t(R.string.local_ui_0130))
            else -> NexioText(
                text = if (localSeries) {
                    "来自 pixiv 账号的追更列表，和官网保持同步喵"
                } else {
                    "本地追更已关闭，这里直接读取 pixiv 云端追更，可随时取消追更喵"
                },
                style = NexioTheme.textStyles.footnote2,
                color = color,
            )
        }
    }
}

/** pixiv 云端追更里的一部系列（小说 / 漫画）。 */
@Composable
private fun CloudWatchCard(
    series: WatchSeries,
    onOpenSeries: (SeriesRef) -> Unit,
    onUnwatch: (() -> Unit)? = null,
) {
    val color = NexioTheme.colorScheme.onSurfaceVariant
    val kind = I18n.t(if (series.ref.novel) R.string.novel else R.string.manga)
    val fallback = I18n.t(if (series.ref.novel) R.string.novel_series else R.string.manga_series)
    Card(
        onClick = { onOpenSeries(series.ref) },
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SeriesCoverThumb(
                url = series.coverUrl.ifBlank { series.latest?.coverUrl.orEmpty() },
                modifier = Modifier.width(58.dp).height(76.dp),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                NexioText(
                    text = "$kind  ·  ${I18n.t(R.string.series_cloud_watch)}",
                    style = NexioTheme.textStyles.footnote2,
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                NexioText(
                    text = when {
                        series.unavailable -> I18n.t(R.string.series_unavailable)
                        series.ref.title.isNotBlank() -> series.ref.title
                        else -> "$fallback #${series.ref.id}"
                    },
                    style = NexioTheme.textStyles.body1,
                    color = if (series.unavailable) color else NexioTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val latest = series.latest
                val tail = if (latest != null && latest.date.isNotBlank()) " · ${latest.date.take(10)}" else ""
                NexioText(
                    text = when {
                        series.unavailable -> I18n.t(R.string.series_unavailable_hint)
                        latest != null -> latest.title.ifBlank { "#${latest.id}" } + tail
                        else -> I18n.t(R.string.latest_chapter_unavailable)
                    },
                    style = NexioTheme.textStyles.footnote2,
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onUnwatch != null) {
                FlatTextButton(
                    text = I18n.t(R.string.unfollow_series),
                    onClick = onUnwatch,
                    minHeight = 34.dp,
                    insideMargin = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** 没有可见数据时使用整页状态，已有内容时只在末尾提示翻页。 */
private fun LazyEmit.feedTail(
    empty: Boolean,
    failed: Boolean,
    loading: Boolean,
    loadingMore: Boolean,
    end: Boolean,
    emptyText: Int,
    canMore: Boolean = false,
    onMore: () -> Unit,
) {
    if (empty) {
        stateItem {
            if (loading || loadingMore) {
                LoadingNote()
            } else if (failed) {
                LoadFailure(onRetry = onMore)
            } else if (canMore) {
                EmptyState(I18n.t(emptyText)) {
                    FlatTextButton(text = I18n.t(R.string.load_more), onClick = onMore)
                }
            } else {
                EmptyState(I18n.t(emptyText))
            }
        }
    } else {
        item(key = "feed-tail", fullSpan = true) {
            Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                when {
                    failed -> RetryNote(onRetry = onMore)
                    canMore && loadingMore -> LoadingNote()
                    end -> NexioText(
                        text = I18n.t(R.string.local_ui_0031),
                        style = NexioTheme.textStyles.footnote2,
                        fontSize = 14.sp,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                    canMore -> FlatTextButton(text = I18n.t(R.string.load_more), onClick = onMore)
                }
            }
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
private fun FeedRetry(onClick: () -> Unit) {
    RetryNote(onRetry = onClick)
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
    scrollState: ScrollableState? = null,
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
    val master = AppSettings.masterImage
    val art = remember(work.thumbUrl, master) { WorkArt(if (master) work.masterUrl else work.coverUrl) }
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
                .morphSourceBounds(morphBounds, scrollState),
            insideMargin = PaddingValues(0.dp),
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AuthorIdentity(
                        name = work.userName,
                        avatarUrl = entry.avatarUrl,
                        subtitle = date,
                        avatarSize = 40.dp,
                        modifier = Modifier.weight(1f)
                            .quietClick { if (selectionMode) onToggle() else onOpenUser(work.userId) }
                            .padding(12.dp),
                    )
                    if (selectionMode) {
                        // 编辑态把收藏星标换成勾选圈
                        IllustSelectionCheck(selected = selected, modifier = Modifier.padding(end = 12.dp))
                    } else {
                        WorkHeart(work, favorites, Modifier.size(48.dp))
                    }
                }
                Column(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().aspectRatio(ratio).background(colors.onSurfaceVariant.copy(alpha = 0.06f))) {
                        WorkCover(art, work.title, Modifier.fillMaxSize(), scale = ContentScale.Fit, allowRetry = !selectionMode)
                        PageCountBadge(work.pageCount, Modifier.align(Alignment.TopEnd).padding(10.dp))
                    }
                    NexioText(
                        text = work.title.ifBlank { "ID ${work.id}" },
                        modifier = Modifier.fillMaxWidth().coverBand(art).padding(horizontal = 16.dp, vertical = 14.dp),
                        color = Color.White,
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
