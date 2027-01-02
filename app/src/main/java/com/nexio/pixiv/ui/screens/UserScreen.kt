package com.nexio.pixiv.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.dropdown.MorphDropdownShadowPadding
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.More
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.ExternalOpen
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.data.UserRelationKind
import com.nexio.pixiv.ui.DetailBrowse
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.UserTab
import com.nexio.pixiv.ui.UserViewModel
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.EditSelectAllIcon
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.IllustEditBottomBar
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.KindSegmentedControl
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NovelCard
import com.nexio.pixiv.ui.components.ResampleOnChange
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.TopBarEditIconButton
import com.nexio.pixiv.ui.components.followLoadMore
import com.nexio.pixiv.ui.components.rememberIllustEditActionSet
import com.nexio.pixiv.ui.components.rememberIllustMultiSelectState
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.ui.components.smoothScrollToTop
import com.nexio.pixiv.ui.components.stateItem
import com.nexio.pixiv.ui.components.topBarClickToTop
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * 画师主页：
 * - 头部资料卡（封面图 / 高清头像 / 名字·@account·UID / 状态徽章 / 统计条 / 可展开完整简介与翻译 / 关注与屏蔽）；
 * - 动态分类栏（插画 / 漫画 / 漫画系列 / 小说 / 小说系列 / 公开收藏 / 约稿 / 资料），仅展示该作者拥有的分类并按需懒加载；
 * - 结构遵循 Pexiov 二级页规范：DetailPageBackdrop + 渐进模糊折叠顶栏 + 下拉刷新 + 多选编辑底栏 + 页面级弹层。
 */
@Composable
fun UserScreen(
    userId: Long,
    onBack: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
    modifier: Modifier = Modifier,
    onOpenNovel: (Novel) -> Unit = {},
    onOpenSeries: (SeriesRef) -> Unit = {},
    onOpenUser: (Long) -> Unit = {},
    onOpenUserRelations: (Long, String, UserRelationKind) -> Unit = { _, _, _ -> },
    onOpenLogin: () -> Unit = {},
    /** 收藏仓库：长按多选编辑底栏的「收藏」动作用；null 时收藏置灰。 */
    favorites: com.nexio.pixiv.data.FavoritesStore? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val viewModel: UserViewModel = viewModel(key = "user-$userId") { UserViewModel(userId) }

    val loggedIn = AuthManager.isLoggedIn
    val authUid = AuthManager.userId
    LaunchedEffect(loggedIn, authUid) {
        viewModel.onAuthChanged(loggedIn, authUid)
    }

    val profile = viewModel.profile
    val tabs = viewModel.visibleTabs
    val tabCounts = viewModel.tabCounts
    val activeTab = viewModel.activeTab
    val bookmarkKind = viewModel.bookmarkKind

    var showMore by remember(userId) { mutableStateOf(false) }
    val moreFraction = remember(userId) { Animatable(0f) }
    val moreSlotTopPx = remember { mutableFloatStateOf(0f) }
    val moreSlotRightPx = remember { mutableFloatStateOf(0f) }
    val moreOverlayLeftPx = remember { mutableFloatStateOf(0f) }
    val moreOverlayTopPx = remember { mutableFloatStateOf(0f) }
    val moreOverlayWidthPx = remember { mutableFloatStateOf(0f) }
    var imagePreview by remember(userId) { mutableStateOf<UserImagePreview?>(null) }
    val viewerHost = remember(userId) { ViewerOverlayState() }
    LaunchedEffect(viewerHost) {
        snapshotFlow { viewerHost.session == null }.collect { none ->
            if (none) imagePreview = null
        }
    }
    fun openPreview(preview: UserImagePreview) {
        if (preview.url.isBlank()) return
        val aspect = preview.aspectRatio.takeIf { it.isFinite() && it > 0.05f } ?: 1f
        imagePreview = preview
        val resolver = ViewerOriginResolver().apply {
            ratioProvider = { aspect }
            cropProvider = { preview.cropped }
            cornerRadiusProvider = { preview.cornerRadiusPx }
            putContainer(0, preview.originRect)
        }
        viewerHost.open(
            ViewerRequest(
                urls = listOf(preview.url),
                startIndex = 0,
                aspectRatio = aspect,
                thumbs = listOf(preview.url),
                title = preview.title,
                userName = profile?.name.orEmpty(),
            ),
            originResolver = resolver,
        )
    }
    // 看图会话结束时同一帧恢复源图，避免查看器关闭与源图显隐差一帧闪空
    val hiddenPreviewUrl = if (viewerHost.session != null) imagePreview?.url else null

    val gridState = rememberLazyStaggeredGridState()
    val resampleEpoch = remember { mutableIntStateOf(0) }
    val muted = MuteStore.hiddenUser(userId)

    // 沉浸式顶部：主视觉滑出后切换顶栏材质与标题，分类条滚到折叠顶栏下方时吸顶
    val topInset = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val density = LocalDensity.current
    val toolbarEdgePx = with(density) { (topInset + 46.dp).roundToPx() }
    // 顶栏按钮高 42dp；分类条自身上下各 4dp 内边距，胶囊顶点落在 topInset+50dp，距按钮 8dp
    val pinnedTabsTopPx = with(density) { (topInset + 46.dp).roundToPx() }
    val tabFillHeight = with(density) { LocalWindowInfo.current.containerSize.height.toDp() }
    val tabStateTopPadding = tabFillHeight * 0.2f
    val heroHeightPx = remember { mutableIntStateOf(0) }
    val heroVersion = remember { mutableIntStateOf(0) }
    val heroMustRecord = remember(heroVersion) {
        var last = -1
        {
            val current = heroVersion.intValue
            val changed = current != last
            last = current
            changed
        }
    }
    val pastHero by remember(gridState, toolbarEdgePx) {
        derivedStateOf {
            val visible = gridState.layoutInfo.visibleItemsInfo
            val heroItem = visible.firstOrNull { it.index == 0 }
            if (heroItem == null) {
                visible.isNotEmpty()
            } else {
                val mediaHeight = heroHeightPx.intValue
                mediaHeight > 0 && heroItem.offset.y + mediaHeight <= toolbarEdgePx
            }
        }
    }
    // 分类栏不再先铺 3 段默认占位再跳成真实分类：资料未就绪时只显示无字骨架
    val tabsReady = profile != null || viewModel.catalog != null ||
        (!viewModel.profileLoading && viewModel.error != null)
    // 吸顶和回落时交接同一个横向列表，只有分类变化才主动滚到选中项。
    val tabIndex = tabs.indexOf(activeTab)
    val tabRowState = rememberLazyListState(initialFirstVisibleItemIndex = tabIndex.coerceAtLeast(0))
    LaunchedEffect(tabIndex, tabs.size, tabsReady) {
        if (tabsReady && tabs.size > 3 && tabIndex >= 0) tabRowState.animateScrollToItem(tabIndex)
    }
    val tabsPinned by remember(gridState, pinnedTabsTopPx) {
        derivedStateOf {
            val info = gridState.layoutInfo
            val tabsItem = info.visibleItemsInfo.firstOrNull { it.key == TabsItemKey }
            when {
                tabsItem != null -> tabsItem.offset.y <= pinnedTabsTopPx
                else -> pastHero
            }
        }
    }
    UserScreenSystemBars(pastHero = pastHero, viewerHost = viewerHost)
    val topBarMaterial = rememberTopBarMaterialState(pastHero)
    val displayName = profile?.name?.takeIf { it.isNotBlank() } ?: t(R.string.artist)

    val shownIllusts = if (muted) emptyList() else rememberVisibleWorks(viewModel.illustFeed.items)
    val shownManga = if (muted) emptyList() else rememberVisibleWorks(viewModel.mangaFeed.items)
    val shownNovels = if (muted) emptyList() else rememberVisibleNovels(viewModel.novelFeed.items, userId)
    val shownBookmarkIllusts = rememberVisibleWorks(viewModel.bookmarkIllustFeed.items)
    val shownBookmarkNovels = remember(
        viewModel.bookmarkNovelFeed.items,
        MuteStore.version,
        AppSettings.r18Enabled,
        AppSettings.r18gEnabled,
        AppSettings.r18Scope,
        AppSettings.showAi,
    ) {
        ContentFilter.visibleNovels(viewModel.bookmarkNovelFeed.items)
    }
    val shownMangaSeries = if (muted) emptyList() else viewModel.mangaSeriesFeed.items
    val shownNovelSeries = if (muted) emptyList() else viewModel.novelSeriesFeed.items
    val shownRequests = if (muted) emptyList() else viewModel.requestPlans
    val shownRelated = remember(viewModel.relatedArtists, MuteStore.version) {
        viewModel.relatedArtists.filterNot { MuteStore.hiddenUser(it.userId) }
    }

    // 多选编辑态：支持插画、漫画、收藏（插画·漫画）三类瀑布流卡片长按批量操作
    val editableWorks = when {
        activeTab == UserTab.ILLUST -> shownIllusts
        activeTab == UserTab.MANGA -> shownManga
        activeTab == UserTab.BOOKMARKS && bookmarkKind == 0 -> shownBookmarkIllusts
        else -> emptyList()
    }
    val selection = rememberIllustMultiSelectState()
    LaunchedEffect(activeTab, bookmarkKind) {
        if (selection.editing) selection.exit()
    }
    val selectedWorks = remember(selection.selectedIds, editableWorks) { selection.selectedFrom(editableWorks) }
    val actionSet = rememberIllustEditActionSet(selectedWorks, favorites, onFavorited = selection::exit)

    ResampleOnChange(
        resampleEpoch,
        { gridState.isScrollInProgress },
        { activeTab },
        { bookmarkKind },
        { shownIllusts.size },
        { shownManga.size },
        { shownNovels.size },
        { shownMangaSeries.size },
        { shownNovelSeries.size },
        { shownBookmarkIllusts.size },
        { shownBookmarkNovels.size },
        { shownRequests.size },
        { shownRelated.size },
        { MuteStore.version },
    )

    fun copyText(label: String, value: String, toastMessage: String) {
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(label, value)))
            Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
        }
    }

    fun downloadAllWorks() {
        if (viewModel.downloadingAll) return
        Toast.makeText(context, t(R.string.download_artist_all_started), Toast.LENGTH_SHORT).show()
        scope.launch {
            val added = viewModel.downloadAllWorks()
            val message = when {
                added == null -> t(R.string.download_artist_all_sign_in)
                added == 0 -> t(R.string.pages_already_queued)
                else -> I18n.quantity(R.plurals.queue_pages, added)
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    fun shareArtist() {
        val name = profile?.name?.takeIf { it.isNotBlank() } ?: t(R.string.artist_with_id).format(userId)
        val text = "$name (UID $userId)\nhttps://www.pixiv.net/users/$userId"
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        try {
            context.startActivity(Intent.createChooser(send, t(R.string.user_profile_share)))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, t(R.string.local_ui_0048), Toast.LENGTH_SHORT).show()
        }
    }

    // R-18 请求口径变了：画师页各分页是旧 filter 拉的，整体重拉
    OnR18FeedModeChange { viewModel.refresh() }
    // 过滤（R-18 限制 / AI / 屏蔽）把当前分页整页滤空时自动往后补页
    val autoRawCount = when (activeTab) {
        UserTab.ILLUST -> viewModel.illustFeed.items.size
        UserTab.MANGA -> viewModel.mangaFeed.items.size
        UserTab.MANGA_SERIES -> viewModel.mangaSeriesFeed.items.size
        UserTab.NOVEL -> viewModel.novelFeed.items.size
        UserTab.NOVEL_SERIES -> viewModel.novelSeriesFeed.items.size
        UserTab.BOOKMARKS -> if (bookmarkKind == 0) viewModel.bookmarkIllustFeed.items.size else viewModel.bookmarkNovelFeed.items.size
        UserTab.REQUESTS -> viewModel.requestPlans.size
        UserTab.PROFILE -> viewModel.relatedArtists.size
    }
    val autoShownCount = when (activeTab) {
        UserTab.ILLUST -> shownIllusts.size
        UserTab.MANGA -> shownManga.size
        UserTab.MANGA_SERIES -> shownMangaSeries.size
        UserTab.NOVEL -> shownNovels.size
        UserTab.NOVEL_SERIES -> shownNovelSeries.size
        UserTab.BOOKMARKS -> if (bookmarkKind == 0) shownBookmarkIllusts.size else shownBookmarkNovels.size
        UserTab.REQUESTS -> shownRequests.size
        UserTab.PROFILE -> shownRelated.size
    }
    AutoRefillWhenHidden(
        key = Triple(activeTab, bookmarkKind, userId),
        rawCount = autoRawCount,
        shownCount = autoShownCount,
        canLoadMore = viewModel.activeCanLoadMore && !viewModel.activeLoadingMore &&
            !viewModel.activeFeedFailed && !viewModel.refreshing,
        onLoadMore = viewModel::loadMoreActiveTab,
    )

    val worksCount = if (viewModel.totalWorks > 0) {
        viewModel.totalWorks
    } else {
        viewModel.illustFeed.items.size + viewModel.mangaFeed.items.size + viewModel.novelFeed.items.size
    }

    Box(modifier = modifier.fillMaxSize()) {
        DetailPageBackdrop(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent { if (!viewerHost.detailCovered) drawContent() },
            extraMustRecord = heroMustRecord,
            overlayTopBar = false,
            headerBlur = { scrollBehavior, backdrop ->
                ProgressiveBlurTopBar(
                    backdrop = backdrop,
                    height = if (topInset > 0.dp) topInset + 96.dp else Dp.Unspecified,
                    tintIntensity = 0.8f,
                    resampleKey = resampleEpoch.intValue,
                    sampleTrack = {
                        scrollBehavior.edge.scrolledPx + scrollBehavior.edge.overScrollPx
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .graphicsLayer { alpha = topBarMaterial.alpha() },
                ) {}
            },
            recordKey = listOf(
                activeTab,
                bookmarkKind,
                tabs.size,
                shownIllusts.size,
                shownManga.size,
                shownNovels.size,
                shownMangaSeries.size,
                shownNovelSeries.size,
                shownBookmarkIllusts.size,
                shownBookmarkNovels.size,
                shownRequests.size,
                shownRelated.size,
                selection.editing,
                selection.selectedIds.size,
                showMore,
                imagePreview != null,
            ),
            content = { scrollBehavior, _ ->
                val columns = if (rememberIsPhoneLandscape()) 4 else 2
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(columns),
                    state = gridState,
                    modifier = Modifier
                        .fillMaxSize()
                        .scrollEdge(gridState, scrollBehavior)
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .followLoadMore(
                            enabled = viewModel.activeCanLoadMore,
                            loading = viewModel.activeLoadingMore,
                            onLoadMore = viewModel::loadMoreActiveTab,
                            resetKey = listOf(activeTab, bookmarkKind),
                        ),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 0.dp,
                        bottom = SubPageBottomPadding,
                    ),
                    verticalItemSpacing = 10.dp,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "author", span = StaggeredGridItemSpan.FullLine) {
                        UserProfileHeaderCard(
                            userId = userId,
                            profile = profile,
                            worksCount = worksCount,
                            modifier = Modifier.bleedArtwork(16.dp),
                            onCopyUid = {
                                copyText("uid", userId.toString(), t(R.string.user_profile_uid_copied))
                            },
                            onPreviewImage = { openPreview(it) },
                            hiddenPreviewUrl = hiddenPreviewUrl,
                            onOpenBookmarks = { viewModel.selectTab(UserTab.BOOKMARKS) },
                            onOpenRequests = { viewModel.selectTab(UserTab.REQUESTS) },
                            onOpenRelation = { kind ->
                                onOpenUserRelations(
                                    userId,
                                    profile?.name?.takeIf { it.isNotBlank() } ?: t(R.string.artist_with_id).format(userId),
                                    kind,
                                )
                            },
                            onMediaHeightChanged = { heroHeightPx.intValue = it },
                            onHeroLoaded = { heroVersion.intValue++ },
                        )
                    }

                    item(key = TabsItemKey, span = StaggeredGridItemSpan.FullLine) {
                        if (tabsPinned) {
                            Spacer(Modifier.height(UserTabBarHeight))
                        } else if (tabsReady) {
                            UserTabBar(
                                rowState = tabRowState,
                                tabs = tabs,
                                selected = activeTab,
                                counts = tabCounts,
                                onSelect = { viewModel.selectTab(it) },
                            )
                        } else {
                            UserTabBarSkeleton()
                        }
                    }

                    if (activeTab == UserTab.BOOKMARKS) {
                        item(key = "bookmark-kind", span = StaggeredGridItemSpan.FullLine) {
                            KindSegmentedControl(
                                selectedIndex = bookmarkKind,
                                onSelect = viewModel::selectBookmarkKind,
                                options = listOf(
                                    t(R.string.user_profile_bookmark_illust_manga),
                                    t(R.string.novel),
                                ),
                                modifier = Modifier.padding(bottom = 2.dp),
                            )
                        }
                    }

                    when (activeTab) {
                        UserTab.ILLUST -> emitIllustTab(
                            works = shownIllusts,
                            rawNotEmpty = viewModel.illustFeed.items.isNotEmpty(),
                            loading = viewModel.profileLoading || viewModel.illustFeed.loading,
                            failed = viewModel.illustFeed.failed,
                            error = viewModel.error,
                            muted = muted,
                            emptyText = t(R.string.local_ui_0123),
                            gridState = gridState,
                            selection = selection,
                            favorites = favorites,
                            onOpenDetail = onOpenDetail,
                            onOpenLogin = onOpenLogin,
                            onRetry = viewModel::retryActiveTab,
                            keyPrefix = "i",
                            stateHeight = tabFillHeight,
                            stateTopPadding = tabStateTopPadding,
                        )

                        UserTab.MANGA -> emitIllustTab(
                            works = shownManga,
                            rawNotEmpty = viewModel.mangaFeed.items.isNotEmpty(),
                            loading = viewModel.mangaFeed.loading,
                            failed = viewModel.mangaFeed.failed,
                            error = viewModel.error,
                            muted = muted,
                            emptyText = t(R.string.user_profile_empty_manga),
                            gridState = gridState,
                            selection = selection,
                            favorites = favorites,
                            onOpenDetail = onOpenDetail,
                            onOpenLogin = onOpenLogin,
                            onRetry = viewModel::retryActiveTab,
                            keyPrefix = "m",
                            stateHeight = tabFillHeight,
                            stateTopPadding = tabStateTopPadding,
                        )

                        UserTab.MANGA_SERIES -> {
                            if (shownMangaSeries.isEmpty()) {
                                userStateItem("state-ms", tabFillHeight, tabStateTopPadding) {
                                    when {
                                        viewModel.mangaSeriesFeed.loading -> LoadingNote()
                                        viewModel.mangaSeriesFeed.failed -> LoadFailure(
                                            viewModel.error,
                                            onRetry = viewModel::retryActiveTab,
                                        )
                                        else -> EmptyState(
                                            text = if (muted) {
                                                t(R.string.this_artist_muted_this_device)
                                            } else {
                                                t(R.string.user_profile_empty_series)
                                            },
                                        )
                                    }
                                }
                            } else {
                                items(
                                    count = shownMangaSeries.size,
                                    key = { index -> "ms-${shownMangaSeries[index].id}" },
                                    span = { StaggeredGridItemSpan.FullLine },
                                ) { index ->
                                    val series = shownMangaSeries[index]
                                    UserMangaSeriesCard(
                                        series = series,
                                        onClick = { onOpenSeries(series.ref) },
                                    )
                                }
                            }
                        }

                        UserTab.NOVEL -> emitNovelTab(
                            novels = shownNovels,
                            rawNotEmpty = viewModel.novelFeed.items.isNotEmpty(),
                            loading = viewModel.novelFeed.loading,
                            failed = viewModel.novelFeed.failed,
                            error = viewModel.error,
                            muted = muted,
                            emptyText = t(R.string.local_ui_0121),
                            requireLogin = false,
                            gridState = gridState,
                            onOpenNovel = onOpenNovel,
                            onOpenLogin = onOpenLogin,
                            onRetry = viewModel::retryActiveTab,
                            keyPrefix = "n",
                            stateHeight = tabFillHeight,
                            stateTopPadding = tabStateTopPadding,
                        )

                        UserTab.NOVEL_SERIES -> {
                            if (shownNovelSeries.isEmpty()) {
                                userStateItem("state-ns", tabFillHeight, tabStateTopPadding) {
                                    when {
                                        viewModel.novelSeriesFeed.loading -> LoadingNote()
                                        viewModel.novelSeriesFeed.failed -> LoadFailure(
                                            viewModel.error,
                                            onRetry = viewModel::retryActiveTab,
                                        )
                                        else -> EmptyState(
                                            text = if (muted) {
                                                t(R.string.this_artist_muted_this_device)
                                            } else {
                                                t(R.string.user_profile_empty_series)
                                            },
                                        )
                                    }
                                }
                            } else {
                                items(
                                    count = shownNovelSeries.size,
                                    key = { index -> "ns-${shownNovelSeries[index].id}" },
                                    span = { StaggeredGridItemSpan.FullLine },
                                ) { index ->
                                    val series = shownNovelSeries[index]
                                    UserNovelSeriesCard(
                                        series = series,
                                        onClick = { onOpenSeries(series.ref) },
                                    )
                                }
                            }
                        }

                        UserTab.BOOKMARKS -> {
                            if (!AuthManager.isLoggedIn) {
                                userStateItem("state-bm-login", tabFillHeight, tabStateTopPadding) {
                                    EmptyState(text = t(R.string.user_profile_sign_in_bookmarks)) {
                                        FlatTextButton(
                                            text = t(R.string.sign_in),
                                            onClick = onOpenLogin,
                                            colors = ButtonDefaults.textButtonColorsPrimary(),
                                        )
                                    }
                                }
                            } else if (bookmarkKind == 0) {
                                emitIllustTab(
                                    works = shownBookmarkIllusts,
                                    rawNotEmpty = viewModel.bookmarkIllustFeed.items.isNotEmpty(),
                                    loading = viewModel.bookmarkIllustFeed.loading,
                                    failed = viewModel.bookmarkIllustFeed.failed,
                                    error = null,
                                    muted = false,
                                    emptyText = t(R.string.user_profile_empty_bookmarks),
                                    gridState = gridState,
                                    selection = selection,
                                    favorites = favorites,
                                    onOpenDetail = onOpenDetail,
                                    onOpenLogin = onOpenLogin,
                                    onRetry = viewModel::retryActiveTab,
                                    keyPrefix = "bi",
                                    stateHeight = tabFillHeight,
                                    stateTopPadding = tabStateTopPadding,
                                )
                            } else {
                                emitNovelTab(
                                    novels = shownBookmarkNovels,
                                    rawNotEmpty = viewModel.bookmarkNovelFeed.items.isNotEmpty(),
                                    loading = viewModel.bookmarkNovelFeed.loading,
                                    failed = viewModel.bookmarkNovelFeed.failed,
                                    error = null,
                                    muted = false,
                                    emptyText = t(R.string.user_profile_empty_bookmarks),
                                    requireLogin = true,
                                    gridState = gridState,
                                    onOpenNovel = onOpenNovel,
                                    onOpenLogin = onOpenLogin,
                                    onRetry = viewModel::retryActiveTab,
                                    keyPrefix = "bn",
                                    stateHeight = tabFillHeight,
                                    stateTopPadding = tabStateTopPadding,
                                )
                            }
                        }

                        UserTab.REQUESTS -> {
                            if (!AuthManager.isLoggedIn) {
                                userStateItem("state-req-login", tabFillHeight, tabStateTopPadding) {
                                    EmptyState(text = t(R.string.user_profile_sign_in_requests)) {
                                        FlatTextButton(
                                            text = t(R.string.sign_in),
                                            onClick = onOpenLogin,
                                            colors = ButtonDefaults.textButtonColorsPrimary(),
                                        )
                                    }
                                }
                            } else if (shownRequests.isEmpty()) {
                                userStateItem("state-req", tabFillHeight, tabStateTopPadding) {
                                    when {
                                        viewModel.requestsLoading -> LoadingNote()
                                        viewModel.requestsFailed -> LoadFailure(null, onRetry = viewModel::retryActiveTab)
                                        else -> EmptyState(
                                            text = if (muted) {
                                                t(R.string.this_artist_muted_this_device)
                                            } else {
                                                t(R.string.user_profile_empty_requests)
                                            },
                                        )
                                    }
                                }
                            } else {
                                items(
                                    count = shownRequests.size,
                                    key = { index -> "req-${shownRequests[index].id}" },
                                    span = { StaggeredGridItemSpan.FullLine },
                                ) { index ->
                                    val plan = shownRequests[index]
                                    UserRequestPlanCard(
                                        plan = plan,
                                        onClick = {
                                            ExternalOpen.open(
                                                context,
                                                "https://www.pixiv.net/request/plans/${plan.id}",
                                            )
                                        },
                                    )
                                }
                            }
                        }

                        UserTab.PROFILE -> when {
                            profile == null && viewModel.profileLoading -> {
                                userStateItem("state-profile", tabFillHeight, tabStateTopPadding) { LoadingNote() }
                            }
                            profile == null && viewModel.error != null -> {
                                userStateItem("state-profile", tabFillHeight, tabStateTopPadding) {
                                    LoadFailure(viewModel.error, onRetry = viewModel::load)
                                }
                            }
                            else -> userProfileInfoItems(
                                userId = userId,
                                profile = profile,
                                relatedArtists = shownRelated,
                                relatedLoading = viewModel.relatedLoading,
                                relatedFailed = viewModel.relatedFailed,
                                onRetryRelated = viewModel::retryActiveTab,
                                onPreviewImage = { openPreview(it) },
                                hiddenPreviewUrl = hiddenPreviewUrl,
                                onOpenUser = onOpenUser,
                                onOpenRelation = { kind ->
                                    onOpenUserRelations(
                                        userId,
                                        profile?.name?.takeIf { it.isNotBlank() } ?: t(R.string.artist_with_id).format(userId),
                                        kind,
                                    )
                                },
                            )
                        }
                    }
                    // 空态 / 加载 / 失败本身占一屏高（内容落在 0.2 屏位置）；
                    // 有内容的分类不在底部追加空白屏，滚到底即内容结束。
                    val activeTabShowsState = when (activeTab) {
                        UserTab.ILLUST -> shownIllusts.isEmpty()
                        UserTab.MANGA -> shownManga.isEmpty()
                        UserTab.MANGA_SERIES -> shownMangaSeries.isEmpty()
                        UserTab.NOVEL -> shownNovels.isEmpty()
                        UserTab.NOVEL_SERIES -> shownNovelSeries.isEmpty()
                        UserTab.BOOKMARKS ->
                            !AuthManager.isLoggedIn ||
                                (if (bookmarkKind == 0) shownBookmarkIllusts.isEmpty() else shownBookmarkNovels.isEmpty())
                        UserTab.REQUESTS -> !AuthManager.isLoggedIn || shownRequests.isEmpty()
                        UserTab.PROFILE -> profile == null
                    }
                    val activeTabPaginates = when (activeTab) {
                        UserTab.ILLUST, UserTab.MANGA, UserTab.MANGA_SERIES,
                        UserTab.NOVEL, UserTab.NOVEL_SERIES,
                        -> true
                        UserTab.BOOKMARKS -> AuthManager.isLoggedIn
                        UserTab.REQUESTS, UserTab.PROFILE -> false
                    }
                    if (!activeTabShowsState && activeTabPaginates && (viewModel.activeFeedFailed || viewModel.activeEndReached)) {
                        item(
                            key = "tab-tail-${activeTab.name}-$bookmarkKind",
                            span = StaggeredGridItemSpan.FullLine,
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (viewModel.activeFeedFailed) {
                                    RetryNote(onRetry = viewModel::loadMoreActiveTab)
                                } else {
                                    NexioText(
                                        text = t(R.string.local_ui_0031),
                                        style = NexioTheme.textStyles.footnote2,
                                        fontSize = 14.sp,
                                        color = NexioTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            overlay = { _, backdrop ->
                UserTopBar(
                    title = displayName,
                    showTitle = pastHero || selection.editing,
                    solid = topBarMaterial.alpha(),
                    backdrop = backdrop,
                    editing = selection.editing,
                    allSelected = selection.allSelected(editableWorks),
                    onBack = onBack,
                    onExitEditing = selection::exit,
                    onToggleSelectAll = { selection.toggleAll(editableWorks) },
                    onMoreSlotPositioned = { top, right ->
                        moreSlotTopPx.floatValue = top
                        moreSlotRightPx.floatValue = right
                    },
                    onReturnToTop = {
                        scope.launch { gridState.smoothScrollToTop(density) }
                    },
                )
                if (tabsPinned) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(top = 46.dp),
                    ) {
                        if (tabsReady) {
                            UserTabBar(
                                rowState = tabRowState,
                                tabs = tabs,
                                selected = activeTab,
                                counts = tabCounts,
                                onSelect = { viewModel.selectTab(it) },
                                bleed = 0.dp,
                                horizontalPadding = 16.dp,
                                contentPadding = 16.dp,
                                glassBackdrop = backdrop,
                            )
                        } else {
                            UserTabBarSkeleton(horizontalPadding = 16.dp, glassBackdrop = backdrop)
                        }
                    }
                }
                IllustEditBottomBar(
                    selection = selection,
                    actionSet = actionSet,
                    backdrop = backdrop,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
                if (!selection.editing) {
                    if (showMore) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .zIndex(2f)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) { showMore = false },
                        )
                    }
                    // 右上角更多：按顶栏更多槽位定位 MorphDropdownMenu，收起态视觉仍由顶栏圆钮呈现
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zIndex(2f)
                            .onGloballyPositioned {
                                val pos = it.positionInRoot()
                                moreOverlayLeftPx.floatValue = pos.x
                                moreOverlayTopPx.floatValue = pos.y
                                moreOverlayWidthPx.floatValue = it.size.width.toFloat()
                            }
                            .graphicsLayer {
                                clip = false
                                val shadowPaddingPx = MorphDropdownShadowPadding.toPx()
                                val measured = moreSlotTopPx.floatValue - moreOverlayTopPx.floatValue - shadowPaddingPx
                                translationY = if (measured > 0f) measured else 0f
                            }
                            .offset {
                                IntOffset(
                                    x = (
                                        moreSlotRightPx.floatValue -
                                            (moreOverlayLeftPx.floatValue + moreOverlayWidthPx.floatValue)
                                        ).roundToInt() + MorphDropdownShadowPadding.roundToPx(),
                                    y = 0,
                                )
                            },
                        contentAlignment = Alignment.TopEnd,
                    ) {
                        UserMoreMenu(
                            show = showMore,
                            backdrop = backdrop,
                            fraction = moreFraction,
                            solid = topBarMaterial.alpha(),
                            onDismiss = { showMore = false },
                            onExpand = { showMore = true },
                            onShare = {
                                showMore = false
                                shareArtist()
                            },
                            onCopyUid = {
                                showMore = false
                                copyText("uid", userId.toString(), t(R.string.user_profile_uid_copied))
                            },
                            onCopyLink = {
                                showMore = false
                                copyText("url", "https://www.pixiv.net/users/$userId", t(R.string.link_copied))
                            },
                            onOpenBrowser = {
                                showMore = false
                                ExternalOpen.open(context, "https://www.pixiv.net/users/$userId")
                            },
                            onRefresh = {
                                showMore = false
                                viewModel.refresh()
                            },
                            onDownloadAll = {
                                showMore = false
                                downloadAllWorks()
                            },
                        )
                    }
                }
            },
        )
        ViewerOverlayHost(state = viewerHost, onOpenAi = {})
    }
}

/** 作者页系统栏样式；看图器打开 / 退出时重置一次，退出后恢复自己的状态栏图标。 */
@Composable
private fun UserScreenSystemBars(pastHero: Boolean, viewerHost: ViewerOverlayState) {
    val viewerActive = viewerHost.session != null
    ArtworkSystemBars(
        lightStatusIcons = !pastHero || NexioTheme.isDark,
        resetKey = viewerActive,
    )
}

/** 作者页空态 / 加载 / 失败项：自身占满一屏高，内容放在距顶 0.2 屏处，切页后不会被滚出屏幕。 */
private fun androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope.userStateItem(
    key: Any,
    height: Dp,
    topPadding: Dp,
    content: @Composable () -> Unit,
) {
    item(key = key, span = StaggeredGridItemSpan.FullLine) {
        Box(
            modifier = Modifier.fillMaxWidth().height(height).padding(top = topPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            content()
        }
    }
}

private fun androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope.emitIllustTab(
    works: List<Illust>,
    rawNotEmpty: Boolean,
    loading: Boolean,
    failed: Boolean,
    error: String?,
    muted: Boolean,
    emptyText: String,
    gridState: androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState,
    selection: com.nexio.pixiv.ui.components.IllustMultiSelectState,
    favorites: com.nexio.pixiv.data.FavoritesStore?,
    onOpenDetail: (Illust) -> Unit,
    onOpenLogin: () -> Unit,
    onRetry: () -> Unit,
    keyPrefix: String,
    stateHeight: Dp,
    stateTopPadding: Dp,
) {
    if (works.isEmpty()) {
        userStateItem("state-$keyPrefix", stateHeight, stateTopPadding) {
            when {
                loading -> LoadingNote()
                failed || error != null -> LoadFailure(error, onRetry = onRetry)
                else -> EmptyState(
                    text = when {
                        muted -> t(R.string.this_artist_muted_this_device)
                        rawNotEmpty -> t(R.string.local_ui_0133)
                        else -> emptyText
                    },
                ) {
                    if (!muted && !AuthManager.isLoggedIn && !rawNotEmpty) {
                        FlatTextButton(
                            text = t(R.string.sign_in),
                            onClick = onOpenLogin,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                        )
                    }
                }
            }
        }
        return
    }
    items(
        count = works.size,
        key = { index -> "$keyPrefix-${works[index].id}" },
    ) { index ->
        val illust = works[index]
        IllustTile(
            illust = illust,
            favorites = favorites,
            gridState = gridState,
            onClick = {
                selection.onTap(illust) {
                    DetailBrowse.setList(works)
                    onOpenDetail(illust)
                }
            },
            selectionMode = selection.editing,
            selected = illust.id in selection.selectedIds,
            onLongClick = { selection.onLongPress(illust) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope.emitNovelTab(
    novels: List<Novel>,
    rawNotEmpty: Boolean,
    loading: Boolean,
    failed: Boolean,
    error: String?,
    muted: Boolean,
    emptyText: String,
    requireLogin: Boolean,
    gridState: androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState,
    onOpenNovel: (Novel) -> Unit,
    onOpenLogin: () -> Unit,
    onRetry: () -> Unit,
    keyPrefix: String,
    stateHeight: Dp,
    stateTopPadding: Dp,
) {
    if (novels.isEmpty()) {
        userStateItem("state-$keyPrefix", stateHeight, stateTopPadding) {
            when {
                loading -> LoadingNote()
                failed || error != null -> LoadFailure(error, onRetry = onRetry)
                else -> EmptyState(
                    text = when {
                        muted -> t(R.string.this_artist_muted_this_device)
                        rawNotEmpty -> t(R.string.local_ui_0133)
                        else -> emptyText
                    },
                ) {
                    if (requireLogin && !AuthManager.isLoggedIn) {
                        FlatTextButton(
                            text = t(R.string.sign_in),
                            onClick = onOpenLogin,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                        )
                    }
                }
            }
        }
        return
    }
    items(
        count = novels.size,
        key = { index -> "$keyPrefix-${novels[index].id}" },
        span = { StaggeredGridItemSpan.FullLine },
    ) { index ->
        val novel = novels[index]
        NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
    }
}

private const val TabsItemKey = "tabs"

/** 顶栏：主视觉上为半透明黑底白图标，滚过后过渡为顶部渐变模糊 + NexioUI 玻璃材质并显示标题。 */
@Composable
private fun UserTopBar(
    title: String,
    showTitle: Boolean,
    solid: Float,
    backdrop: GlassBackdrop,
    editing: Boolean,
    allSelected: Boolean,
    onBack: () -> Unit,
    onExitEditing: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onMoreSlotPositioned: (top: Float, right: Float) -> Unit,
    onReturnToTop: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .zIndex(1f)
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .topBarClickToTop(t(R.string.back_top), onReturnToTop)
            .padding(start = 16.dp, end = 16.dp, bottom = (16f - 12f * solid).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (editing) {
            TopBarEditIconButton(
                icon = PexiovIcons.Close,
                contentDescription = t(R.string.cancel),
                onClick = onExitEditing,
                backdrop = backdrop,
                backdropAlpha = solid,
                shadowAlpha = solid,
            )
        } else {
            ImmersiveTopBarAction(
                icon = NexioIcons.ChevronBackward,
                description = t(R.string.back),
                onClick = onBack,
                backdrop = backdrop,
                solid = solid,
                iconSize = 25.dp,
                iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
                performHapticFeedback = false,
            )
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Crossfade(
                targetState = showTitle,
                animationSpec = tween(durationMillis = 220),
                label = "userTopBarTitle",
            ) { visible ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (visible) {
                        Row(
                            Modifier.heightIn(min = 42.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            NexioText(
                                text = title,
                                modifier = Modifier.weight(1f, fill = false),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        if (editing) {
            TopBarEditIconButton(
                icon = EditSelectAllIcon,
                contentDescription = t(if (allSelected) R.string.deselect_all else R.string.select_all),
                onClick = onToggleSelectAll,
                backdrop = backdrop,
                backdropAlpha = solid,
                shadowAlpha = solid,
            )
        } else {
            // 更多按钮本体由浮层中的 MorphDropdownMenu 绘制（触发器随形变连续过渡）；
            // 顶栏这里只保留 42dp 占位槽并上报位置。
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .onGloballyPositioned {
                        val pos = it.positionInRoot()
                        onMoreSlotPositioned(pos.y, pos.x + it.size.width)
                    },
            )
        }
    }
}
