package com.nexio.pixiv.ui.screens

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.More
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topbarmaterial.LocalTopBarMaterial
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.ExternalOpen
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.data.UserRelationKind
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
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NovelCard
import com.nexio.pixiv.ui.components.PagePullToRefresh
import com.nexio.pixiv.ui.components.ResampleOnChange
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.TopBarEditIconButton
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import com.nexio.pixiv.ui.components.rememberIllustEditActionSet
import com.nexio.pixiv.ui.components.rememberIllustMultiSelectState
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import com.nexio.pixiv.ui.components.stateItem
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
    var imagePreview by remember(userId) { mutableStateOf<UserImagePreview?>(null) }

    val gridState = rememberLazyStaggeredGridState()
    val resampleEpoch = remember { mutableIntStateOf(0) }
    val muted = MuteStore.hiddenUser(userId)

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
        if (gridState.firstVisibleItemIndex > 1) gridState.scrollToItem(1)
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
    val autoFeed = when (activeTab) {
        UserTab.ILLUST -> viewModel.illustFeed
        UserTab.MANGA -> viewModel.mangaFeed
        UserTab.NOVEL -> viewModel.novelFeed
        UserTab.BOOKMARKS -> if (bookmarkKind == 0) viewModel.bookmarkIllustFeed else viewModel.bookmarkNovelFeed
        else -> null
    }
    val autoShown = when (activeTab) {
        UserTab.ILLUST -> shownIllusts.size
        UserTab.MANGA -> shownManga.size
        UserTab.NOVEL -> shownNovels.size
        UserTab.BOOKMARKS -> if (bookmarkKind == 0) shownBookmarkIllusts.size else shownBookmarkNovels.size
        else -> 0
    }
    AutoRefillWhenHidden(
        key = Triple(activeTab, bookmarkKind, userId),
        rawCount = autoFeed?.items?.size ?: 0,
        shownCount = autoShown,
        canLoadMore = autoFeed != null && autoFeed.loaded && !autoFeed.loading && !autoFeed.loadingMore &&
            !autoFeed.endReached && !autoFeed.failed && !viewModel.refreshing,
        onLoadMore = viewModel::loadMoreActiveTab,
    )

    // 触底续页：按当前分页状态自动追加下一页
    LaunchedEffect(gridState, viewModel, activeTab, bookmarkKind) {
        snapshotFlow {
            val info = gridState.layoutInfo
            (info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1) to info.totalItemsCount
        }.distinctUntilChanged().collect { (last, total) ->
            if (total > 0 && last >= total - 5) {
                viewModel.loadMoreActiveTab()
            }
        }
    }

    val worksCount = if (viewModel.totalWorks > 0) {
        viewModel.totalWorks
    } else {
        viewModel.illustFeed.items.size + viewModel.mangaFeed.items.size + viewModel.novelFeed.items.size
    }

    DetailPageBackdrop(
        modifier = modifier,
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
            viewModel.illustFeed.loadingMore,
            viewModel.mangaFeed.loadingMore,
            viewModel.novelFeed.loadingMore,
            viewModel.bookmarkIllustFeed.loadingMore,
            viewModel.bookmarkNovelFeed.loadingMore,
            selection.editing,
            selection.selectedIds.size,
            showMore,
            imagePreview != null,
        ),
        content = { scrollBehavior, _ ->
            val topPadding = subPageTopPadding(hasSmallTitle = false)
            val columns = if (rememberIsPhoneLandscape()) 4 else 2
            PagePullToRefresh(
                isRefreshing = viewModel.refreshing,
                onRefresh = viewModel::refresh,
                contentPadding = PaddingValues(top = topPadding),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Fixed(columns),
                        state = gridState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .scrollEdge(gridState, scrollBehavior)
                            .collapsibleTopInset(scrollBehavior)
                            .nestedScroll(scrollBehavior.nestedScrollConnection),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = topPadding,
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
                                onCopyUid = {
                                    copyText("uid", userId.toString(), t(R.string.user_profile_uid_copied))
                                },
                                onPreviewImage = { imagePreview = it },
                                onOpenBookmarks = { viewModel.selectTab(UserTab.BOOKMARKS) },
                                onOpenRequests = { viewModel.selectTab(UserTab.REQUESTS) },
                                onOpenRelation = { kind ->
                                    onOpenUserRelations(
                                        userId,
                                        profile?.name?.takeIf { it.isNotBlank() } ?: t(R.string.artist_with_id).format(userId),
                                        kind,
                                    )
                                },
                            )
                        }

                        item(key = "tabs", span = StaggeredGridItemSpan.FullLine) {
                            UserTabBar(
                                tabs = tabs,
                                selected = activeTab,
                                counts = tabCounts,
                                onSelect = { viewModel.selectTab(it) },
                            )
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
                                loadingMore = viewModel.illustFeed.loadingMore,
                                failed = viewModel.illustFeed.failed,
                                endReached = viewModel.illustFeed.endReached && viewModel.illustFeed.loaded,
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
                            )

                            UserTab.MANGA -> emitIllustTab(
                                works = shownManga,
                                rawNotEmpty = viewModel.mangaFeed.items.isNotEmpty(),
                                loading = viewModel.mangaFeed.loading,
                                loadingMore = viewModel.mangaFeed.loadingMore,
                                failed = viewModel.mangaFeed.failed,
                                endReached = viewModel.mangaFeed.endReached && viewModel.mangaFeed.loaded,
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
                            )

                            UserTab.MANGA_SERIES -> {
                                if (shownMangaSeries.isEmpty()) {
                                    stateItem(gridState, "state-ms") {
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
                                    item(key = "tail-ms", span = StaggeredGridItemSpan.FullLine) {
                                        UserListTail(
                                            loadingMore = viewModel.mangaSeriesFeed.loadingMore,
                                            failed = viewModel.mangaSeriesFeed.failed,
                                            onRetry = viewModel::retryActiveTab,
                                            endReached = viewModel.mangaSeriesFeed.endReached && viewModel.mangaSeriesFeed.loaded,
                                            endText = t(R.string.local_ui_0031),
                                            moreText = t(R.string.local_ui_0011),
                                        )
                                    }
                                }
                            }

                            UserTab.NOVEL -> emitNovelTab(
                                novels = shownNovels,
                                rawNotEmpty = viewModel.novelFeed.items.isNotEmpty(),
                                loading = viewModel.novelFeed.loading,
                                loadingMore = viewModel.novelFeed.loadingMore,
                                failed = viewModel.novelFeed.failed,
                                endReached = viewModel.novelFeed.endReached && viewModel.novelFeed.loaded,
                                error = viewModel.error,
                                muted = muted,
                                emptyText = t(R.string.local_ui_0121),
                                requireLogin = false,
                                gridState = gridState,
                                onOpenNovel = onOpenNovel,
                                onOpenLogin = onOpenLogin,
                                onRetry = viewModel::retryActiveTab,
                                keyPrefix = "n",
                            )

                            UserTab.NOVEL_SERIES -> {
                                if (shownNovelSeries.isEmpty()) {
                                    stateItem(gridState, "state-ns") {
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
                                    item(key = "tail-ns", span = StaggeredGridItemSpan.FullLine) {
                                        UserListTail(
                                            loadingMore = viewModel.novelSeriesFeed.loadingMore,
                                            failed = viewModel.novelSeriesFeed.failed,
                                            onRetry = viewModel::retryActiveTab,
                                            endReached = viewModel.novelSeriesFeed.endReached && viewModel.novelSeriesFeed.loaded,
                                            endText = t(R.string.local_ui_0031),
                                            moreText = t(R.string.local_ui_0011),
                                        )
                                    }
                                }
                            }

                            UserTab.BOOKMARKS -> {
                                if (!AuthManager.isLoggedIn) {
                                    stateItem(gridState, "state-bm-login") {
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
                                        loadingMore = viewModel.bookmarkIllustFeed.loadingMore,
                                        failed = viewModel.bookmarkIllustFeed.failed,
                                        endReached = viewModel.bookmarkIllustFeed.endReached && viewModel.bookmarkIllustFeed.loaded,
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
                                    )
                                } else {
                                    emitNovelTab(
                                        novels = shownBookmarkNovels,
                                        rawNotEmpty = viewModel.bookmarkNovelFeed.items.isNotEmpty(),
                                        loading = viewModel.bookmarkNovelFeed.loading,
                                        loadingMore = viewModel.bookmarkNovelFeed.loadingMore,
                                        failed = viewModel.bookmarkNovelFeed.failed,
                                        endReached = viewModel.bookmarkNovelFeed.endReached && viewModel.bookmarkNovelFeed.loaded,
                                        error = null,
                                        muted = false,
                                        emptyText = t(R.string.user_profile_empty_bookmarks),
                                        requireLogin = true,
                                        gridState = gridState,
                                        onOpenNovel = onOpenNovel,
                                        onOpenLogin = onOpenLogin,
                                        onRetry = viewModel::retryActiveTab,
                                        keyPrefix = "bn",
                                    )
                                }
                            }

                            UserTab.REQUESTS -> {
                                if (!AuthManager.isLoggedIn) {
                                    stateItem(gridState, "state-req-login") {
                                        EmptyState(text = t(R.string.user_profile_sign_in_requests)) {
                                            FlatTextButton(
                                                text = t(R.string.sign_in),
                                                onClick = onOpenLogin,
                                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                            )
                                        }
                                    }
                                } else if (shownRequests.isEmpty()) {
                                    stateItem(gridState, "state-req") {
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
                                    stateItem(gridState, "state-profile") { LoadingNote() }
                                }
                                profile == null && viewModel.error != null -> {
                                    stateItem(gridState, "state-profile") {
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
                                    onCopyText = ::copyText,
                                    onPreviewImage = { imagePreview = it },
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
                    }
                }
            }
        },
        overlay = { scrollBehavior, backdrop ->
            val material = checkNotNull(LocalTopBarMaterial.current)
            ProgressiveBlurTopBar(
                backdrop = backdrop,
                height = documentTopBarBlurHeight(),
                tintIntensity = 0.8f,
                resampleKey = resampleEpoch.intValue,
                sampleTrack = {
                    scrollBehavior.state.heightOffset + scrollBehavior.edge.scrolledPx +
                        scrollBehavior.edge.overScrollPx
                },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                CollapsibleTopAppBar(
                    title = profile?.name?.takeIf { it.isNotBlank() } ?: t(R.string.artist),
                    largeTitle = profile?.name?.takeIf { it.isNotBlank() } ?: t(R.string.artist),
                    showLargeTitle = true,
                    titleModifier = Modifier.padding(horizontal = 56.dp),
                    scrollBehavior = scrollBehavior,
                    materialState = material,
                    startAction = { backdropAlpha, shadowAlpha ->
                        if (selection.editing) {
                            TopBarEditIconButton(
                                icon = PexiovIcons.Close,
                                contentDescription = t(R.string.cancel),
                                onClick = selection::exit,
                                backdrop = backdrop,
                                backdropAlpha = backdropAlpha,
                                shadowAlpha = shadowAlpha,
                            )
                        } else {
                            IconButton(
                                onClick = onBack,
                                backdrop = backdrop,
                                icon = NexioIcons.ChevronBackward,
                                contentDescription = t(R.string.back),
                                performHapticFeedback = false,
                                iconSize = 25.dp,
                                iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
                                backdropAlpha = backdropAlpha,
                                shadowAlpha = shadowAlpha,
                            )
                        }
                    },
                    endAction = { backdropAlpha, shadowAlpha ->
                        if (selection.editing) {
                            TopBarEditIconButton(
                                icon = EditSelectAllIcon,
                                contentDescription = t(
                                    if (selection.allSelected(editableWorks)) R.string.deselect_all else R.string.select_all,
                                ),
                                onClick = { selection.toggleAll(editableWorks) },
                                backdrop = backdrop,
                                backdropAlpha = backdropAlpha,
                                shadowAlpha = shadowAlpha,
                            )
                        } else {
                            IconButton(
                                onClick = { showMore = true },
                                backdrop = backdrop,
                                icon = NexioIcons.More,
                                contentDescription = t(R.string.more),
                                backdropAlpha = backdropAlpha,
                                shadowAlpha = shadowAlpha,
                            )
                        }
                    },
                )
            }
            IllustEditBottomBar(
                selection = selection,
                actionSet = actionSet,
                backdrop = backdrop,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
            UserMoreDialog(
                show = showMore,
                backdrop = backdrop,
                onDismiss = { showMore = false },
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
            )
            UserImagePreviewDialog(
                preview = imagePreview,
                backdrop = backdrop,
                onDismiss = { imagePreview = null },
                onOpenBrowser = { url ->
                    imagePreview = null
                    ExternalOpen.open(context, url)
                },
            )
        },
    )
}

private fun androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope.emitIllustTab(
    works: List<Illust>,
    rawNotEmpty: Boolean,
    loading: Boolean,
    loadingMore: Boolean,
    failed: Boolean,
    endReached: Boolean,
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
) {
    if (works.isEmpty()) {
        stateItem(gridState, "state-$keyPrefix") {
            when {
                loading || loadingMore -> LoadingNote()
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
            onClick = { selection.onTap(illust) { onOpenDetail(illust) } },
            selectionMode = selection.editing,
            selected = illust.id in selection.selectedIds,
            onLongClick = { selection.onLongPress(illust) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item(key = "tail-$keyPrefix", span = StaggeredGridItemSpan.FullLine) {
        UserListTail(
            loadingMore = loadingMore,
            failed = failed,
            onRetry = onRetry,
            endReached = endReached,
            endText = t(R.string.local_ui_0031),
            moreText = t(R.string.local_ui_0011),
        )
    }
}

private fun androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope.emitNovelTab(
    novels: List<Novel>,
    rawNotEmpty: Boolean,
    loading: Boolean,
    loadingMore: Boolean,
    failed: Boolean,
    endReached: Boolean,
    error: String?,
    muted: Boolean,
    emptyText: String,
    requireLogin: Boolean,
    gridState: androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState,
    onOpenNovel: (Novel) -> Unit,
    onOpenLogin: () -> Unit,
    onRetry: () -> Unit,
    keyPrefix: String,
) {
    if (novels.isEmpty()) {
        stateItem(gridState, "state-$keyPrefix") {
            when {
                loading || loadingMore -> LoadingNote()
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
    item(key = "tail-$keyPrefix", span = StaggeredGridItemSpan.FullLine) {
        UserListTail(
            loadingMore = loadingMore,
            failed = failed,
            onRetry = onRetry,
            endReached = endReached,
            endText = t(R.string.local_ui_0031),
            moreText = t(R.string.local_ui_0011),
        )
    }
}

/** 列表尾部：加载中 / 到底了 / 还能继续上滑。 */
@Composable
private fun UserListTail(
    loadingMore: Boolean,
    failed: Boolean,
    onRetry: () -> Unit,
    endReached: Boolean,
    endText: String,
    moreText: String,
) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            loadingMore -> LoadingMoreNote()
            failed -> RetryNote(onRetry = onRetry)
            endReached -> NexioText(
                text = endText,
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            else -> NexioText(
                text = moreText,
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
