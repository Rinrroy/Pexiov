package com.nexio.pixiv.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.PressFeedbackType
import com.haooz.nexioui.cardexpand.CardExpand
import com.haooz.nexioui.scrolledge.scrollEdge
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
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.PixShaftArtistRank
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.RankingMode
import com.nexio.pixiv.data.RecommendedTag
import com.nexio.pixiv.ui.FeaturedRanking
import com.nexio.pixiv.ui.MainRankingNormalModes
import com.nexio.pixiv.ui.RankingViewModel
import com.nexio.pixiv.ui.components.EditBarAction
import com.nexio.pixiv.ui.components.EditBarHost
import com.nexio.pixiv.ui.components.HomeIllustEditHeader
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.LoadingCaption
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.ReportIllustEditBar
import com.nexio.pixiv.ui.components.StateCard
import com.nexio.pixiv.ui.components.TileSkeleton
import com.nexio.pixiv.ui.components.TopBarDateRow
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import com.nexio.pixiv.ui.components.formatCount
import com.nexio.pixiv.ui.components.landscapeColumns
import com.nexio.pixiv.ui.components.rememberIllustEditActionSet
import com.nexio.pixiv.ui.components.rememberIllustMultiSelectState
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged

private val R18Modes = RankingMode.entries.filter { it.r18 }

@Composable
fun RankingScreen(
    viewModel: RankingViewModel,
    listState: LazyListState,
    scrollBehavior: SharedScrollBehavior,
    onOpenDetail: (Illust) -> Unit,
    modifier: Modifier = Modifier,
    onDateSheetVisibilityChange: (Boolean) -> Unit = {},
    onOpenTag: (String) -> Unit = {},
    favorites: com.nexio.pixiv.data.FavoritesStore? = null,
    onOpenUser: (Long) -> Unit = {},
    onOpenBrowseSettings: () -> Unit = {},
    /** 排行页编辑底栏宿主（与收藏页共用主界面底栏槽位的编辑底栏）。 */
    editBar: EditBarHost? = null,
) {
    // 主分段已上移到标题栏组件下方（MainTopBar headerContent，采主页顶层采样源）；
    // 页内剩下的日期行 / 特色榜二级分段 / R-18 分段在内容采样层内，不能采 contentBackdrop
    // （录制层画进自己 → RenderNode 无限递归闪退）。给它们一个永不录制的空采样层：
    // 玻璃采到纯色 = 实色观感，与 Nexio 无壁纸时的 chrome 一致。
    val chromeBackdrop = rememberLayerBackdrop()
    val r18Modes = R18Modes
    // 手机横屏（参考 MGAide）：至少 3 列
    val columns = AppSettings.gridColumns.let { if (rememberIsPhoneLandscape()) landscapeColumns(it, 3) else it }
    val featured = viewModel.featured
    // 主分段（日 / 周 / 月 / 原创 / 特色榜）是列表首项，随内容一起滚出屏幕。
    // 在 R-18 / 特色榜等非普通榜单时记住上一次的普通榜单下标，分段滑块不乱跳。
    val directIndex = MainRankingNormalModes.indexOf(viewModel.mode)
    if (directIndex >= 0) viewModel.lastNormalIndex = directIndex
    val selectedIndex = if (directIndex >= 0) directIndex else viewModel.lastNormalIndex
    val rawItems = viewModel.shownItems
    val shown = rememberVisibleWorks(rawItems)
    val shownArtists = remember(viewModel.shownArtists, MuteStore.version) {
        viewModel.shownArtists.filter { artist ->
            val id = artist.artistId ?: 0L
            id <= 0L || !MuteStore.hiddenUser(id)
        }
    }
    // 排行页在滑向它的途中（还没过半所以还没切 tab、没触发 ensureLoaded）就会露出：
    // 首屏未加载成功且没有报错时按「加载中」画骨架，别落进「本页作品已被当前设置过滤」的空态。
    val loading = viewModel.shownLoading || (featured == null && !viewModel.loadedOnce && viewModel.error == null)
    val gridState = rememberLazyStaggeredGridState()
    // 多选编辑态（与收藏页同一套编辑底栏）：长按卡片进入，点按切换选中，底栏槽位浮出玻璃胶囊批量操作。
    val selection = rememberIllustMultiSelectState()
    // 切排行模式 / 日期 / 特色榜（列表整体换了一份）时退出编辑，避免选中集混到另一份列表里
    LaunchedEffect(viewModel.mode, viewModel.date, featured, viewModel.featuredFilter) {
        if (selection.editing) selection.exit()
    }
    val selectedWorks = remember(selection.selectedIds, shown) { selection.selectedFrom(shown) }
    val actionSet = rememberIllustEditActionSet(selectedWorks, favorites, onFavorited = selection::exit)
    ReportIllustEditBar(editBar, selection, actionSet)
    // 编辑态返回键先退出编辑，不把页面退回桌面 / 切走（ReportIllustEditBar 只上报，返回键由页面接管）
    BackHandler(enabled = selection.editing) { selection.exit() }
    // 整页被过滤时讲清楚是哪一项设置挡的（R-18 / R-18G / AI / 屏蔽规则），光说「被当前设置过滤」看不出来。
    val filteredHint = remember(rawItems, MuteStore.version, AppSettings.r18Enabled, AppSettings.r18gEnabled, AppSettings.showAi) {
        when {
            shown.isNotEmpty() || rawItems.isEmpty() -> null
            !AppSettings.r18Enabled && rawItems.any { ContentFilter.ratingOf(it) >= 1 } ->
                R.string.filtered_r18
            !AppSettings.r18gEnabled && rawItems.any { ContentFilter.ratingOf(it) >= 2 } ->
                R.string.filtered_r18g
            !AppSettings.showAi && rawItems.any { it.aiType == 2 } ->
                R.string.filtered_ai
            rawItems.any { MuteStore.hidden(it.id, it.userId, it.tags) } ->
                R.string.filtered_muted
            else -> null
        }
    }

    // 只在切模式 / 切日期 / 换特色榜筛选后滚顶；切 tab 回来页面重新组合时不重置滚动位置
    LaunchedEffect(viewModel.pendingScrollReset) {
        if (viewModel.pendingScrollReset) {
            listState.scrollToItem(0)
            gridState.scrollToItem(0)
            viewModel.consumeScrollReset()
        }
    }

    // 特色榜触底续页：单列与瀑布流哪个在用都看它（没在用的那个 total 为 0，不影响）
    LaunchedEffect(featured) {
        if (featured == null) return@LaunchedEffect
        snapshotFlow {
            val list = listState.layoutInfo
            val grid = gridState.layoutInfo
            val last = maxOf(
                list.visibleItemsInfo.lastOrNull()?.index ?: -1,
                grid.visibleItemsInfo.maxOfOrNull { it.index } ?: -1,
            )
            val total = maxOf(list.totalItemsCount, grid.totalItemsCount)
            last to total
        }.distinctUntilChanged().collect { (last, total) ->
            if (total > 0 && last >= total - 4) viewModel.loadMoreFeatured()
        }
    }

    val header: @Composable () -> Unit = {
        RankingHeader(
            viewModel = viewModel,
            normalModes = MainRankingNormalModes,
            selectedIndex = selectedIndex,
            r18Modes = r18Modes,
            backdrop = chromeBackdrop,
            onDateSheetVisibilityChange = onDateSheetVisibilityChange,
            // 少传这个，热门标签点了就像没反应（RankingHeader 里的默认值是空实现）
            onOpenTag = onOpenTag,
        )
    }

    val bottomPadding = bottomBarContentPadding()

    val listOnOpen: (Illust) -> Unit = { illust -> selection.onTap(illust) { onOpenDetail(illust) } }
    val listOnLongPress: (Illust) -> Unit = { illust -> selection.onLongPress(illust) }
    Column(modifier = modifier.fillMaxSize()) {
        if (selection.editing) {
            HomeIllustEditHeader(
                scrollBehavior = scrollBehavior,
                count = selectedWorks.size,
                allSelected = selection.allSelected(shown),
                onCancel = selection::exit,
                onToggleAll = { selection.toggleAll(shown) },
            )
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                featured == null && viewModel.error != null && viewModel.items.isEmpty() -> {
                    // 失败提示放页面正中间，下面给一个重试
                    Box(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.foundation.layout.Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            StateCard(text = viewModel.error ?: t(R.string.failed_load))
                            FlatTextButton(
                                text = t(R.string.try_again),
                                onClick = { viewModel.refresh() },
                            )
                        }
                    }
                }

                // 单列：沿用横向大卡
                columns <= 1 -> LazyColumn(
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
                    rankingItems(
                        emit = LazyEmit(list = this),
                        viewModel = viewModel,
                        header = header,
                        showHeader = !selection.editing,
                        featured = featured,
                        shown = shown,
                        artists = shownArtists,
                        loading = loading,
                        columns = columns,
                        selectionMode = selection.editing,
                        selectedIds = selection.selectedIds,
                        onLongPress = listOnLongPress,
                        onOpenDetail = listOnOpen,
                        onOpenUser = onOpenUser,
                        favorites = favorites,
                        filteredHint = filteredHint,
                        onOpenSettings = onOpenBrowseSettings,
                    )
                }

                // 多列：非对称瀑布流，格子高度跟原始宽高比走
                else -> LazyVerticalStaggeredGrid(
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
                    rankingItems(
                        emit = LazyEmit(grid = this),
                        gridState = gridState,
                        viewModel = viewModel,
                        header = header,
                        showHeader = !selection.editing,
                        featured = featured,
                        shown = shown,
                        artists = shownArtists,
                        loading = loading,
                        columns = columns,
                        selectionMode = selection.editing,
                        selectedIds = selection.selectedIds,
                        onLongPress = listOnLongPress,
                        onOpenDetail = listOnOpen,
                        onOpenUser = onOpenUser,
                        favorites = favorites,
                        filteredHint = filteredHint,
                        onOpenSettings = onOpenBrowseSettings,
                    )
                }
            }
        }
    }
}

/**
 * 排行页列表内容：pixiv 排行与 PixShaft 特色榜共用一份发射逻辑，
 * 单列（LazyColumn）与瀑布流（LazyStaggeredGrid）都走 [LazyEmit]。
 */
private fun rankingItems(
    emit: LazyEmit,
    gridState: LazyStaggeredGridState? = null,
    viewModel: RankingViewModel,
    header: @Composable () -> Unit,
    featured: FeaturedRanking?,
    shown: List<Illust>,
    artists: List<PixShaftArtistRank>,
    loading: Boolean,
    columns: Int,
    onOpenDetail: (Illust) -> Unit,
    onOpenUser: (Long) -> Unit,
    favorites: com.nexio.pixiv.data.FavoritesStore?,
    filteredHint: Int? = null,
    onOpenSettings: () -> Unit = {},
    /** 编辑态由页顶固定编辑头接管，列表里不再发排行头（日期行 / 热门标签 / 特色榜头）。 */
    showHeader: Boolean = true,
    selectionMode: Boolean = false,
    selectedIds: Set<Long> = emptySet(),
    onLongPress: (Illust) -> Unit = {},
) {
    if (showHeader) emit.item(key = "header", fullSpan = true) { header() }
    when {
        featured == FeaturedRanking.CONSISTENT -> {
            if (artists.isEmpty()) {
                if (loading) {
                    emit.item(key = "sk-note", fullSpan = true) {
                        LoadingCaption(modifier = Modifier.fillMaxWidth())
                    }
                    emit.count(count = columns * 4, key = { "sk-$it" }) { TileSkeleton() }
                } else {
                    emit.item(key = "featured-empty", fullSpan = true) { FeaturedStateCard(viewModel) }
                }
            } else {
                emit.items(artists, key = { "fa-${it.artistId ?: it.rank ?: 0}" }, fullSpan = true, contentType = "artist") { artist ->
                    ArtistRankCard(
                        artist = artist,
                        onClick = { (artist.artistId ?: 0L).takeIf { it > 0L }?.let(onOpenUser) },
                    )
                }
                emit.item(key = "featured-tail", fullSpan = true) { FeaturedFooter(viewModel) }
            }
        }

        shown.isEmpty() && loading -> {
            // 未加载：占位格（高 = 宽 × 2）+ 脉冲，与推荐页同款
            emit.item(key = "sk-note", fullSpan = true) {
                LoadingCaption(modifier = Modifier.fillMaxWidth())
            }
            emit.count(count = columns * 4, key = { "sk-$it" }) { TileSkeleton() }
        }

        shown.isEmpty() -> {
            if (featured != null) {
                emit.item(key = "featured-empty", fullSpan = true) { FeaturedStateCard(viewModel) }
            } else if (filteredHint != null) {
                emit.item(key = "filtered", fullSpan = true) {
                    FeedbackPlaceholder(
                        text = t(filteredHint),
                        actionText = t(R.string.open_settings),
                        onAction = onOpenSettings,
                    )
                }
            } else {
                emit.item(key = "filtered", fullSpan = true) { StateCard(text = t(R.string.filtered_by_settings)) }
            }
        }

        else -> {
            emit.items(shown, key = { it.id }) { illust ->
                if (columns <= 1) {
                    IllustCard(
                        illust = illust,
                        onClick = { onOpenDetail(illust) },
                        selectionMode = selectionMode,
                        selected = illust.id in selectedIds,
                        onLongClick = { onLongPress(illust) },
                    )
                } else {
                    IllustTile(
                        illust = illust,
                        gridState = gridState,
                        favorites = favorites,
                        onClick = { onOpenDetail(illust) },
                        selectionMode = selectionMode,
                        selected = illust.id in selectedIds,
                        onLongClick = { onLongPress(illust) },
                    )
                }
            }
            if (featured != null) emit.item(key = "featured-tail", fullSpan = true) { FeaturedFooter(viewModel) }
        }
    }
}

@Composable
private fun RankingHeader(
    viewModel: RankingViewModel,
    normalModes: List<RankingMode>,
    selectedIndex: Int,
    r18Modes: List<RankingMode>,
    backdrop: GlassBackdrop,
    onDateSheetVisibilityChange: (Boolean) -> Unit,
    onOpenTag: (String) -> Unit,
) {
    val featured = viewModel.featured
    Column {
        // 主分段（日 / 周 / 月 / 原创 / 特色榜）：列表首项，随内容一起滚出屏幕。
        // 关掉融球：顶栏右侧的搜索玻璃按钮离分段很近，不关会跟分段粘成一块（推荐 / 动态同款处理）
        GlassMeltGroup(
            modifier = Modifier.fillMaxWidth(),
            config = GlassMeltConfig(enabled = false),
        ) {
            SegmentedControl(
                options = normalModes.map { t(it.label) } + t(R.string.featured),
                selectedIndex = if (featured != null) normalModes.size else selectedIndex,
                onSelect = { index ->
                    if (index == normalModes.size) {
                        viewModel.selectFeatured(viewModel.featured ?: FeaturedRanking.CONVERSION)
                    } else {
                        viewModel.selectMode(normalModes[index])
                    }
                },
                backdrop = backdrop,
                surfaceAlpha = 0f,
                selectOnPress = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (featured == null) {
            TopBarDateRow(
                date = viewModel.date,
                backdrop = backdrop,
                onSelectDate = viewModel::selectDate,
                onSheetVisibilityChange = onDateSheetVisibilityChange,
            )
        }
        if (featured != null) {
            FeaturedRankingHeader(viewModel = viewModel, featured = featured, backdrop = backdrop)
        } else {
            HotTagRow(onOpenTag = onOpenTag)

            if (AuthManager.isLoggedIn && AppSettings.r18Enabled) {
                var r18Expanded by remember { mutableStateOf(viewModel.mode.r18) }
                val r18Body: @Composable () -> Unit = {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NexioText(
                            text = t(R.string.r_18_ranking),
                            style = NexioTheme.textStyles.body2,
                            color = if (viewModel.mode.r18) NexioTheme.colorScheme.primary
                            else NexioTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        NexioText(
                            text = if (viewModel.mode.r18) t(viewModel.mode.label) else t(R.string.collapsed),
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    CardExpand(visible = r18Expanded || viewModel.mode.r18) {
                        val r18Index = r18Modes.indexOf(viewModel.mode).coerceAtLeast(0)
                        GlassMeltGroup(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            config = GlassMeltConfig(enabled = false),
                        ) {
                            SegmentedControl(
                                options = r18Modes.map { t(it.label) },
                                selectedIndex = r18Index,
                                onSelect = {
                                    viewModel.selectMode(r18Modes[it])
                                    r18Expanded = false
                                },
                                backdrop = backdrop,
                                surfaceAlpha = 0f,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                Card(
                    onClick = { r18Expanded = !r18Expanded },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    pressFeedbackType = PressFeedbackType.Sink,
                ) { r18Body() }
            }
        }
    }
}

/** 特色榜（PixShaft）：第二排分段选榜单，下面一排小胶囊选该榜单的筛选。 */
@Composable
private fun FeaturedRankingHeader(
    viewModel: RankingViewModel,
    featured: FeaturedRanking,
    backdrop: GlassBackdrop,
) {
    Column {
        // 与上方主分段（日/周/月/原创/特色榜）留出间距：两排胶囊紧贴会糊成一整块白
        GlassMeltGroup(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp),
            config = GlassMeltConfig(enabled = false),
        ) {
            SegmentedControl(
                options = FeaturedRanking.entries.map { t(it.label) },
                selectedIndex = featured.ordinal,
                selectOnPress = true,
                onSelect = { viewModel.selectFeatured(FeaturedRanking.entries[it]) },
                backdrop = backdrop,
                surfaceAlpha = 0f,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            featured.options.forEachIndexed { index, rawLabel ->
                val label = t(rawLabel)
                val active = index == viewModel.featuredFilter
                NexioText(
                    text = label,
                    style = NexioTheme.textStyles.footnote2,
                    color = if (active) {
                        NexioTheme.colorScheme.onPrimaryContainer
                    } else {
                        NexioTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    modifier = Modifier
                        .continuousClip(12.dp)
                        .background(
                            if (active) {
                                NexioTheme.colorScheme.primaryContainer
                            } else {
                                NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            },
                        )
                        .clickable { viewModel.selectFeatureFilter(index) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** 特色榜空 / 失败态：失败给重试。 */
@Composable
private fun FeaturedStateCard(viewModel: RankingViewModel) {
    val error = viewModel.featuredError
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        StateCard(
            text = error ?: if (viewModel.featured == FeaturedRanking.CONSISTENT) {
                t(R.string.no_artists_here_yet)
            } else {
                t(R.string.no_works_here_yet)
            },
        )
        if (error != null) {
            FlatTextButton(text = t(R.string.try_again), onClick = { viewModel.refresh() })
        }
    }
}

/** 特色榜列表底部：加载中 / 失败重试 / 到底了。 */
@Composable
private fun FeaturedFooter(viewModel: RankingViewModel) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            viewModel.featuredLoadingMore -> LoadingMoreNote()
            viewModel.featuredError != null -> FlatTextButton(
                text = t(R.string.failed_load_tap_retry),
                onClick = { viewModel.loadMoreFeatured() },
            )
            viewModel.featuredEndReached -> NexioText(
                text = t(R.string.end_list),
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            else -> NexioText(
                text = t(R.string.keep_scrolling_more),
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 无废片画师榜的一张卡：名次、画师名、作品数与收藏统计；点进画师主页。 */
@Composable
private fun ArtistRankCard(artist: PixShaftArtistRank, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        pressFeedbackType = PressFeedbackType.Sink,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NexioText(
                    text = "#${artist.rank ?: 0}",
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.primary,
                )
                NexioText(
                    text = artist.artistName.orEmpty().ifBlank { t(R.string.untitled) },
                    style = NexioTheme.textStyles.body2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                NexioText(
                    text = t(R.string.artist_profile),
                    style = NexioTheme.textStyles.footnote2,
                    color = NexioTheme.colorScheme.primary,
                )
            }
            NexioText(
                text = artistRankStats(artist),
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 无废片画师卡第二行文案：作品数 · 收藏中位数 · 达标率 · 下四分位。 */
internal fun artistRankStats(artist: PixShaftArtistRank): String = listOfNotNull(
    artist.workCount?.let { t(R.string.artist_work_count, it) },
    artist.p50Bookmarks?.let { t(R.string.artist_median, formatCount(it)) },
    artist.hitRate?.let { t(R.string.artist_hit_rate_percent, (it * 100).roundToInt()) },
    artist.p25Bookmarks?.let { t(R.string.artist_lower_quartile, formatCount(it)) },
).joinToString(" · ")

/** 排行页顶部的热门标签横条：点一下按该标签 + 热度看高人气作品。 */
@Composable
private fun HotTagRow(onOpenTag: (String) -> Unit) {
    val repository = remember { PixivRepository() }
    var tags by remember { mutableStateOf<List<RecommendedTag>>(emptyList()) }
    LaunchedEffect(Unit) {
        tags = runCatching { repository.recommendedTags(10) }.getOrDefault(emptyList())
    }
    val visibleTags = tags.filterNot { MuteStore.hiddenTag(it.tag) }
    if (visibleTags.isEmpty()) return
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(vertical = 6.dp),
    ) {
        items(visibleTags.size) { index ->
            val tag = visibleTags[index]
            Card(
                onClick = { onOpenTag(tag.tag) },
                insideMargin = PaddingValues(0.dp),
            ) {
                NexioText(
                    text = "#${tag.tag}",
                    style = NexioTheme.textStyles.footnote2,
                    color = NexioTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    maxLines = 1,
                )
            }
        }
    }
}
