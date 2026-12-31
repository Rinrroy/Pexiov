package com.nexio.pixiv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.PressFeedbackType
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.ArrowUpDown
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.segmentedcontrol.SegmentedControlDefaults
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.melt.GlassMeltConfig
import com.haooz.softglass.melt.GlassMeltGroup
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.NovelRankingMode
import com.nexio.pixiv.data.PixShaftArtistRank
import com.nexio.pixiv.data.R18Scope
import com.nexio.pixiv.data.RankingMode
import com.nexio.pixiv.ui.FeaturedMenuState
import com.nexio.pixiv.ui.FeaturedRanking
import com.nexio.pixiv.ui.MainNovelRankingModes
import com.nexio.pixiv.ui.MainRankingNormalModes
import com.nexio.pixiv.ui.OnPageVisibility
import com.nexio.pixiv.ui.RankingKind
import com.nexio.pixiv.ui.RankingKindSlot
import com.nexio.pixiv.ui.RankingMenuSlot
import com.nexio.pixiv.ui.RankingViewModel
import com.nexio.pixiv.ui.components.EditBarHost
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.KindSegmentedControl
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NovelCard
import com.nexio.pixiv.ui.components.RankBadge
import com.nexio.pixiv.ui.components.ReportIllustEditBar
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import com.nexio.pixiv.ui.components.followLoadMore
import com.nexio.pixiv.ui.components.formatCount
import com.nexio.pixiv.ui.components.landscapeColumns
import com.nexio.pixiv.ui.components.rememberIllustEditActionSet
import com.nexio.pixiv.ui.components.rememberIllustMultiSelectState
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.ui.novelRankingSegmentIndex
import com.nexio.pixiv.ui.rankingSegmentIndex
import com.nexio.pixiv.ui.shortLabel
import com.nexio.pixiv.ui.slotLabel
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
internal fun RankingScreen(
    viewModel: RankingViewModel,
    listState: LazyListState,
    scrollBehavior: SharedScrollBehavior,
    onOpenDetail: (Illust) -> Unit,
    featuredMenu: FeaturedMenuState,
    modifier: Modifier = Modifier,
    favorites: com.nexio.pixiv.data.FavoritesStore? = null,
    onOpenUser: (Long) -> Unit = {},
    onOpenBrowseSettings: () -> Unit = {},
    onOpenNovel: (Novel) -> Unit = {},
    /** 排行页编辑底栏宿主（与收藏页共用主界面底栏槽位的编辑底栏）。 */
    editBar: EditBarHost? = null,
) {
    val chromeBackdrop = rememberLayerBackdrop()
    // 手机横屏（参考 MGAide）：至少 3 列
    val columns = AppSettings.gridColumns.let { if (rememberIsPhoneLandscape()) landscapeColumns(it, 3) else it }
    val kind = viewModel.kind
    val featured = viewModel.featured
    val rawItems = viewModel.shownItems
    val followedIds = rememberFollowedIds()
    val followedActive = followedIds != null
    val followedEmptyText = if (followedIds.isNullOrEmpty()) R.string.followed_only_empty_hint else R.string.followed_only_no_matches
    val novelRefillAction: (@Composable () -> Unit)? = if (
        followedActive && viewModel.novelLoadedOnce && viewModel.novelHasMore &&
        !viewModel.novelLoading && !viewModel.novelLoadingMore && viewModel.novelError == null
    ) {
        { FlatTextButton(text = t(R.string.load_more), onClick = viewModel::loadMoreNovel) }
    } else {
        null
    }
    val shown = rememberVisibleWorks(rawItems, followed = true)
    val novelItems = viewModel.novelItems
    val shownNovels = rememberVisibleNovels(novelItems, followed = true)
    val novelLoading = viewModel.novelLoading || (!viewModel.novelLoadedOnce && viewModel.novelError == null)
    val shownArtists = remember(viewModel.shownArtists, MuteStore.version) {
        viewModel.shownArtists.filter { artist ->
            val id = artist.artistId ?: 0L
            id <= 0L || !MuteStore.hiddenUser(id)
        }
    }
    // 排行页在滑向它的途中（还没过半所以还没切 tab、没触发 ensureLoaded）就会露出：
    // 首屏未加载成功且没有报错时按「加载中」显示首屏进度，避免误显示已过滤的空态。
    val loading = viewModel.shownLoading || (featured == null && !viewModel.loadedOnce && viewModel.error == null)
    val gridState = rememberLazyStaggeredGridState()
    // 多选编辑态（与收藏页同一套编辑底栏）：长按卡片进入，点按切换选中，底栏槽位浮出玻璃胶囊批量操作。
    val selection = rememberIllustMultiSelectState()
    // 切排行模式 / 日期 / 特色榜 / 插画↔小说（列表整体换了一份）时退出编辑，避免选中集混到另一份列表里
    LaunchedEffect(kind, viewModel.mode, viewModel.date, featured, viewModel.featuredFilter) {
        if (selection.editing) selection.exit()
    }
    val selectedWorks = remember(selection.selectedIds, shown) { selection.selectedFrom(shown) }
    val actionSet = rememberIllustEditActionSet(selectedWorks, favorites, onFavorited = selection::exit)
    ReportIllustEditBar(
        editBar = editBar,
        selection = selection,
        actionSet = actionSet,
        allSelected = selection.allSelected(shown),
        onToggleAll = { selection.toggleAll(shown) },
    )
    // 编辑态返回键先退出编辑，不把页面退回桌面 / 切走（ReportIllustEditBar 只上报，返回键由页面接管）
    // 主页页签现在常驻不销毁：切走（含滑向别的页）时也要退出编辑态。
    OnPageVisibility(onHidden = { if (selection.editing) selection.exit() })
    BackHandler(enabled = selection.editing) { selection.exit() }
    // 整页被过滤时讲清楚是哪一项设置挡的（R-18 / R-18G / AI / 屏蔽规则），光说「被当前设置过滤」看不出来。
    val filteredHint = remember(
        rawItems,
        MuteStore.version,
        AppSettings.r18Enabled,
        AppSettings.r18gEnabled,
        AppSettings.r18Scope,
        AppSettings.showAi,
        followedIds,
    ) {
        val scope = com.nexio.pixiv.data.R18Scope.fromId(AppSettings.r18Scope)
        when {
            shown.isNotEmpty() || rawItems.isEmpty() -> null
            scope == com.nexio.pixiv.data.R18Scope.SAFE_ONLY && rawItems.any { ContentFilter.ratingOf(it) >= 1 } ->
                R.string.filtered_r18_safe_only
            scope == com.nexio.pixiv.data.R18Scope.R18_ONLY && rawItems.any { ContentFilter.ratingOf(it) == 0 } ->
                R.string.filtered_r18_only
            !AppSettings.r18Enabled && rawItems.any { ContentFilter.ratingOf(it) >= 1 } ->
                R.string.filtered_r18
            !AppSettings.r18gEnabled && rawItems.any { ContentFilter.ratingOf(it) >= 2 } ->
                R.string.filtered_r18g
            !AppSettings.showAi && rawItems.any { it.aiType == 2 } ->
                R.string.filtered_ai
            rawItems.any { MuteStore.hidden(it.id, it.userId, it.tags) } ->
                R.string.filtered_muted
            followedIds != null && rawItems.any { it.userId !in followedIds } ->
                if (followedIds.isEmpty()) R.string.followed_only_empty_hint else R.string.followed_only_no_matches
            else -> null
        }
    }

    // R-18 限制选「仅 R-18」时普通榜过滤后几乎为空：排行页自动切到对应的 R-18 榜，
    // 切回其他档时把 R-18 榜对回普通榜（只响应档位变化，不干扰手动选榜）
    val r18ScopeId = AppSettings.r18Scope
    var lastR18Scope by rememberSaveable { mutableIntStateOf(r18ScopeId) }
    LaunchedEffect(r18ScopeId) {
        val previous = lastR18Scope
        lastR18Scope = r18ScopeId
        if (!AuthManager.isLoggedIn || viewModel.featured != null) return@LaunchedEffect
        val mode = viewModel.mode
        val target = when {
            r18ScopeId == R18Scope.R18_ONLY.id && !mode.r18 -> when (mode) {
                RankingMode.DAILY -> RankingMode.DAILY_R18
                RankingMode.WEEKLY -> RankingMode.WEEKLY_R18
                // 没有 R-18 月榜 / 原创榜：取最接近的普通榜位对应的 R-18 榜
                RankingMode.MONTHLY -> RankingMode.WEEKLY_R18
                RankingMode.ORIGINAL -> RankingMode.DAILY_R18
                else -> null
            }
            previous == R18Scope.R18_ONLY.id && r18ScopeId != R18Scope.R18_ONLY.id && mode.r18 -> when (mode) {
                RankingMode.DAILY_R18 -> RankingMode.DAILY
                RankingMode.WEEKLY_R18 -> RankingMode.WEEKLY
                RankingMode.MALE_R18 -> RankingMode.MALE
                RankingMode.FEMALE_R18 -> RankingMode.FEMALE
                else -> null
            }
            else -> null
        }
        if (target != null) viewModel.selectMode(target)
    }

    // 特色榜分页列表被过滤整页滤空时自动往后补页
    AutoRefillWhenHidden(
        key = listOf("featured", featured, viewModel.featuredFilter, followedIds),
        rawCount = viewModel.featuredItems.size,
        shownCount = shown.size,
        canLoadMore = featured != null && !viewModel.featuredLoading && !viewModel.featuredLoadingMore &&
            !viewModel.featuredEndReached && viewModel.featuredError == null,
        fillPage = followedActive,
        onLoadMore = viewModel::loadMoreFeatured,
    )

    // 小说榜分页列表被过滤整页滤空时自动往后补页
    AutoRefillWhenHidden(
        key = listOf("novel", viewModel.novelMode, viewModel.novelDate, followedIds),
        rawCount = viewModel.novelItems.size,
        shownCount = shownNovels.size,
        canLoadMore = kind == RankingKind.NOVEL && viewModel.novelLoadedOnce && !viewModel.novelLoading &&
            !viewModel.novelLoadingMore && viewModel.novelHasMore && viewModel.novelError == null &&
            !viewModel.novelMoreFailed,
        fillPage = followedActive,
        onLoadMore = viewModel::loadMoreNovel,
    )

    // 只在切模式 / 切日期 / 换特色榜筛选 / 换插画或小说后滚顶；切 tab 回来页面重新组合时不重置滚动位置
    LaunchedEffect(viewModel.pendingScrollReset) {
        if (viewModel.pendingScrollReset) {
            if (kind == RankingKind.NOVEL || columns <= 1) listState.scrollToItem(0) else gridState.scrollToItem(0)
            scrollBehavior.state.heightOffset = 0f
            viewModel.consumeScrollReset()
        }
    }

    val header: @Composable () -> Unit = {
        val novelKind = kind == RankingKind.NOVEL
        // 主分段：日 / 周 / 月 + 类型切换（小说 ↔ 插画）+ 特色折叠段（第五格由右下角的箭头按钮覆盖）
        val labels = (if (novelKind) MainNovelRankingModes.map { it.shortLabel() } else MainRankingNormalModes.map { it.shortLabel() }) +
            t(if (novelKind) R.string.illustration else R.string.novel)
        val selected = if (novelKind) {
            novelRankingSegmentIndex(viewModel.novelMode, featuredMenu.expanded)
        } else {
            rankingSegmentIndex(viewModel.mode, featured, featuredMenu.expanded)
        }
        val extra = when {
            featuredMenu.expanded -> t(R.string.local_ui_0092)
            novelKind -> viewModel.novelMode.slotLabel()
            featured == null && viewModel.mode == RankingMode.ORIGINAL -> t(R.string.original)
            featured == null && viewModel.mode.r18 -> "R-18"
            else -> t(R.string.local_ui_0092)
        }
        GlassMeltGroup(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp), config = GlassMeltConfig(enabled = false)) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.fillMaxWidth()) {
                    // 保留原分段的滑选和弹簧。最后一段单独排版，给文字和矢量箭头同等的居中空间。
                    SegmentedControl(
                        options = labels + "",
                        selectedIndex = selected,
                        onSelect = { index ->
                            when {
                                index < 0 || index == RankingMenuSlot -> featuredMenu.expanded = true
                                index == RankingKindSlot ->
                                    viewModel.selectKind(if (novelKind) RankingKind.ILLUST else RankingKind.NOVEL)
                                novelKind -> viewModel.selectNovelMode(MainNovelRankingModes[index])
                                else -> viewModel.selectMode(MainRankingNormalModes[index])
                            }
                        },
                        backdrop = chromeBackdrop,
                        surfaceAlpha = 0f,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    val tint = NexioTheme.colorScheme.onSurface.copy(alpha = 0.8f)
                    Row(
                        Modifier.align(
                            Alignment.CenterEnd,
                        ).fillMaxWidth(1f / (labels.size + 1)).height(SegmentedControlDefaults.ContainerHeight)
                            .onGloballyPositioned {
                                val origin = it.positionInRoot()
                                featuredMenu.anchor = origin.copy(
                                    x = origin.x + it.size.width,
                                    y = origin.y + it.size.height,
                                )
                            }
                            .semantics(mergeDescendants = true) {
                                role = Role.Tab
                                this.selected = selected == RankingMenuSlot
                                onClick {
                                    featuredMenu.expanded = true
                                    true
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally),
                    ) {
                        NexioText(
                            extra,
                            modifier = Modifier.weight(1f, fill = false),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(NexioIcons.Basic.ArrowUpDown, null, Modifier.size(10.dp, 14.dp), tint = tint)
                    }
                }
                if (!novelKind && featured != null) {
                    KindSegmentedControl(
                        selectedIndex = viewModel.featuredFilter,
                        onSelect = viewModel::selectFeatureFilter,
                        options = featured.options.map { t(it) },
                    )
                }
            }
        }
    }

    val bottomPadding = bottomBarContentPadding()

    val listOnOpen: (Illust) -> Unit = { illust -> selection.onTap(illust) { onOpenDetail(illust) } }
    val listOnLongPress: (Illust) -> Unit = { illust -> selection.onLongPress(illust) }
    Column(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                // 小说榜：整页单列小说卡（名次徽标 + 字数/收藏），50 条一页，触底续第二页
                kind == RankingKind.NOVEL -> LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .scrollEdge(listState, scrollBehavior)
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .followLoadMore(
                            enabled = viewModel.novelLoadedOnce && viewModel.novelHasMore,
                            loading = viewModel.novelLoadingMore,
                            onLoadMore = viewModel::loadMoreNovel,
                            resetKey = viewModel.novelMode to viewModel.novelDate,
                        ),
                    contentPadding = homePadding(scrollBehavior, 16.dp, bottomPadding),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "header") { header() }
                    when {
                        shownNovels.isEmpty() -> item(key = "novel-state") {
                            when {
                                novelLoading -> LoadingNote()
                                viewModel.novelError != null -> LoadFailure(
                                    viewModel.novelError ?: t(R.string.failed_load),
                                    onRetry = viewModel::refreshNovel,
                                )
                                novelItems.isNotEmpty() -> EmptyState(
                                    text = t(if (followedActive) followedEmptyText else R.string.local_ui_0133),
                                    action = novelRefillAction,
                                )
                                else -> EmptyState(t(R.string.local_ui_0055))
                            }
                        }

                        else -> {
                            items(shownNovels, key = { "nr-${it.id}" }) { novel ->
                                NovelCard(novel = novel, rank = novel.rank, onClick = { onOpenNovel(novel) })
                            }
                            item(key = "novel-tail") { NovelRankingFooter(viewModel, followedActive) }
                        }
                    }
                }

                // 单列：沿用横向大卡
                columns <= 1 -> LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .scrollEdge(listState, scrollBehavior)
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .followLoadMore(
                            enabled = featured != null && !viewModel.featuredEndReached,
                            loading = viewModel.featuredLoadingMore,
                            onLoadMore = viewModel::loadMoreFeatured,
                            resetKey = featured to viewModel.mode,
                        ),
                    contentPadding = homePadding(scrollBehavior, 16.dp, bottomPadding),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rankingItems(
                        emit = LazyEmit(this, listState),
                        viewModel = viewModel,
                        header = header,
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
                        followedActive = followedActive,
                        followedEmptyText = followedEmptyText,
                    )
                }

                // 多列：非对称瀑布流，格子高度跟原始宽高比走
                else -> LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(columns),
                    state = gridState,
                    modifier = Modifier
                        .fillMaxSize()
                        .scrollEdge(gridState, scrollBehavior)
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .followLoadMore(
                            enabled = featured != null && !viewModel.featuredEndReached,
                            loading = viewModel.featuredLoadingMore,
                            onLoadMore = viewModel::loadMoreFeatured,
                            resetKey = featured to viewModel.mode,
                        ),
                    contentPadding = homePadding(scrollBehavior, 16.dp, bottomPadding),
                    verticalItemSpacing = 10.dp,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rankingItems(
                        emit = LazyEmit(this, gridState),
                        gridState = gridState,
                        viewModel = viewModel,
                        header = header,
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
                        followedActive = followedActive,
                        followedEmptyText = followedEmptyText,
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
    followedActive: Boolean = false,
    followedEmptyText: Int = R.string.followed_only_no_matches,
    selectionMode: Boolean = false,
    selectedIds: Set<Long> = emptySet(),
    onLongPress: (Illust) -> Unit = {},
) {
    emit.item(key = "header", fullSpan = true) { header() }
    when {
        featured == FeaturedRanking.CONSISTENT -> {
            if (artists.isEmpty()) {
                emit.stateItem {
                    if (loading) LoadingNote() else FeaturedStateCard(viewModel)
                }
            } else {
                emit.items(artists, key = { "fa-${it.artistId ?: it.rank ?: 0}" }, fullSpan = true, contentType = "artist") { artist ->
                    ArtistRankCard(
                        artist = artist,
                        onClick = { (artist.artistId ?: 0L).takeIf { it > 0L }?.let(onOpenUser) },
                    )
                }
                emit.item(key = "featured-tail", fullSpan = true) { FeaturedFooter(viewModel, followedActive) }
            }
        }

        shown.isEmpty() -> emit.stateItem {
            when {
                loading || viewModel.featuredLoadingMore -> LoadingNote()
                featured != null -> FeaturedStateCard(
                    viewModel = viewModel,
                    followedActive = followedActive,
                    followedEmptyText = followedEmptyText,
                    action = if (
                        followedActive && !viewModel.featuredLoading && !viewModel.featuredLoadingMore &&
                        !viewModel.featuredEndReached && viewModel.featuredError == null
                    ) {
                        { FlatTextButton(text = t(R.string.load_more), onClick = viewModel::loadMoreFeatured) }
                    } else {
                        null
                    },
                )
                viewModel.error != null -> LoadFailure(viewModel.error ?: t(R.string.failed_load), onRetry = viewModel::refresh)
                filteredHint != null -> EmptyState(t(filteredHint)) {
                    FlatTextButton(text = t(R.string.open_settings), onClick = onOpenSettings)
                }
                viewModel.shownItems.isEmpty() -> EmptyState(t(R.string.local_ui_0055))
                else -> EmptyState(t(R.string.local_ui_0133))
            }
        }

        else -> {
            emit.items(shown, key = { it.id }) { illust ->
                if (columns <= 1) {
                    IllustCard(
                        illust = illust,
                        favorites = favorites,
                        rankBadge = true,
                        onClick = { onOpenDetail(illust) },
                        selectionMode = selectionMode,
                        selected = illust.id in selectedIds,
                        onLongClick = { onLongPress(illust) },
                        scrollState = emit.scrollState,
                    )
                } else {
                    IllustTile(
                        illust = illust,
                        rankBadge = true,
                        gridState = gridState,
                        favorites = favorites,
                        onClick = { onOpenDetail(illust) },
                        selectionMode = selectionMode,
                        selected = illust.id in selectedIds,
                        onLongClick = { onLongPress(illust) },
                    )
                }
            }
            if (featured != null) emit.item(key = "featured-tail", fullSpan = true) { FeaturedFooter(viewModel, followedActive) }
        }
    }
}

/** 特色榜空 / 失败态：失败给重试；已关注筛选无结果时可手动继续补页。 */
@Composable
private fun FeaturedStateCard(
    viewModel: RankingViewModel,
    followedActive: Boolean = false,
    followedEmptyText: Int = R.string.followed_only_no_matches,
    action: (@Composable () -> Unit)? = null,
) {
    val error = viewModel.featuredError
    when {
        error != null -> LoadFailure(error, onRetry = viewModel::refresh)
        viewModel.featured == FeaturedRanking.CONSISTENT -> EmptyState(t(R.string.local_ui_0063))
        followedActive -> EmptyState(t(followedEmptyText), action = action)
        else -> EmptyState(t(R.string.local_ui_0055))
    }
}

/** 特色榜列表底部：加载中 / 失败重试 / 到底了；只看已关注时允许手动继续补页。 */
@Composable
private fun FeaturedFooter(viewModel: RankingViewModel, followedActive: Boolean = false) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            viewModel.featuredError != null -> RetryNote(onRetry = viewModel::loadMoreFeatured)
            viewModel.featuredEndReached -> NexioText(
                text = t(R.string.local_ui_0031),
                style = NexioTheme.textStyles.footnote2,
                fontSize = 14.sp,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            followedActive && !viewModel.featuredLoading && !viewModel.featuredLoadingMore ->
                FlatTextButton(text = t(R.string.load_more), onClick = viewModel::loadMoreFeatured)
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
                artist.rank?.let { RankBadge(it) }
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
    artist.workCount?.let { I18n.quantity(R.plurals.artist_work_count, it) },
    artist.p50Bookmarks?.let { t(R.string.artist_median).format(formatCount(it)) },
    artist.hitRate?.let { t(R.string.artist_hit_rate_percent).format((it * 100).roundToInt()) },
    artist.p25Bookmarks?.let { t(R.string.artist_lower_quartile).format(formatCount(it)) },
).joinToString(" · ")
