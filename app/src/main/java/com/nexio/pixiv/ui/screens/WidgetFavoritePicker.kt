package com.nexio.pixiv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.BookmarkApi
import com.nexio.pixiv.data.BookmarkQuery
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.KindSegmentedControl
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.followLoadMore
import com.nexio.pixiv.ui.components.landscapeColumns
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.ui.components.stateItem
import kotlinx.coroutines.launch

private const val WidgetFavoriteQueryMaxLength = 80

/** 收藏选择面板的搜索词与筛选页签：挂到设置页上，开关面板和配置变更后都能恢复。 */
@Stable
internal class WidgetFavoritePickerState(
    initialSource: Int = 0,
    initialKind: Int = 0,
    initialQuery: String = "",
) {
    var sourceIndex by mutableIntStateOf(initialSource)
    var kindIndex by mutableIntStateOf(initialKind)
    var query by mutableStateOf(initialQuery)

    companion object {
        val Saver: Saver<WidgetFavoritePickerState, Any> = listSaver<WidgetFavoritePickerState, Any>(
            save = { listOf(it.sourceIndex, it.kindIndex, it.query) },
            restore = { saved ->
                WidgetFavoritePickerState(
                    initialSource = (saved.getOrNull(0) as? Int) ?: 0,
                    initialKind = (saved.getOrNull(1) as? Int) ?: 0,
                    initialQuery = (saved.getOrNull(2) as? String).orEmpty(),
                )
            },
        )
    }
}

@Composable
internal fun rememberWidgetFavoritePickerState(): WidgetFavoritePickerState =
    rememberSaveable(saver = WidgetFavoritePickerState.Saver) { WidgetFavoritePickerState() }

private fun favoriteKindLabel(kind: WidgetFavoriteKind): String = when (kind) {
    WidgetFavoriteKind.ALL -> I18n.t(R.string.all)
    WidgetFavoriteKind.ILLUSTRATION -> I18n.t(R.string.illustration)
    WidgetFavoriteKind.MANGA -> I18n.t(R.string.manga)
}

/**
 * 小组件主图「从收藏选择」面板：安卓小组件页和小米小部件页共用。
 *
 * 本地页签直接复用 [FavoritesStore.items]；公开 / 私密页签走账号收藏的同一套 [BookmarkApi.works] 游标分页。
 * 搜索与作品类型只做本地筛选；选中后调用 [WidgetPidController.apply]，成功才关闭面板并刷新预览。
 */
@Composable
internal fun WidgetFavoritePicker(
    favorites: FavoritesStore,
    controller: WidgetPidController,
    state: WidgetFavoritePickerState,
    onBack: () -> Unit,
    onOpenLogin: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val grid = rememberLazyStaggeredGridState()
    val owner = BookmarkApi.owner
    val source = widgetFavoriteSource(state.sourceIndex)
    val visibility = source.bookmarkVisibility()
    val kind = widgetFavoriteKind(state.kindIndex)
    val accountRevision = if (visibility == null) 0L else favorites.accountRevision
    val pages = remember(source, visibility, owner, accountRevision) { BookmarkPages<Illust> { it.id } }
    val query = remember(owner, visibility) {
        if (owner > 0L && visibility != null) BookmarkQuery(owner, visibility) else null
    }

    fun loadMore() {
        val account = owner
        val bookmarkQuery = query ?: return
        if (account <= 0L) return
        scope.launch {
            pages.more(account) { cursor -> BookmarkApi.works(bookmarkQuery, cursor) }
        }
    }

    fun select(work: Illust) {
        if (controller.busy) return
        scope.launch {
            if (controller.apply(work.id, R.string.widget_favorite_apply_failed)) onBack()
        }
    }

    BackHandler {
        if (!controller.busy) onBack()
    }

    // 账号页签首屏加载一次；失败后由用户点重试，不自动重发。
    LaunchedEffect(pages, owner, visibility) {
        if (visibility != null && owner > 0L && pages.page == null && !pages.loading && !pages.failed) {
            loadMore()
        }
    }

    LaunchedEffect(source, kind, state.query) {
        grid.scrollToItem(0)
    }

    val raw = if (visibility == null) favorites.items else pages.page?.items.orEmpty()
    // 内容过滤（分级 / 屏蔽 / AI）先统一过一遍；类型与搜索词交给纯函数处理。
    val contentFiltered = rememberVisibleWorks(raw, null)
    val visible = remember(contentFiltered, state.query, kind) {
        filterWidgetFavoriteWorks(contentFiltered, state.query, kind)
    }
    val listState = widgetFavoriteListState(
        source = source,
        loggedIn = owner > 0L,
        pageLoaded = visibility == null || pages.page != null,
        failed = visibility != null && pages.failed,
        rawCount = raw.size,
        visibleCount = visible.size,
    )
    val hasNext = visibility != null && pages.page?.next != null
    val canAutoLoad = canAutoLoadMoreWidgetFavorites(
        hasVisibleContent = visible.isNotEmpty(),
        hasNext = hasNext,
        loading = pages.loading,
        failed = pages.failed,
    )
    val columns = AppSettings.gridColumns.let {
        if (rememberIsPhoneLandscape()) landscapeColumns(it, 3) else it
    }.coerceIn(1, 5)
    // 筛选后暂时没有匹配项但还有下一页时，提供手动续页入口（滚动自动续页此时没有内容可承载）。
    val moreAction: (@Composable () -> Unit)? = if (hasNext) {
        {
            if (pages.loading) {
                LoadingMoreNote()
            } else {
                FlatTextButton(
                    text = I18n.t(R.string.load_more),
                    onClick = ::loadMore,
                )
            }
        }
    } else {
        null
    }

    NexioSubPage(
        title = I18n.t(R.string.widget_favorite_pick),
        onBack = { if (!controller.busy) onBack() },
        recordKey = listOf(source, kind, listState, visible.size),
    ) { scrollBehavior, _, _ ->
        Box(modifier = Modifier.fillMaxSize()) {
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Fixed(columns),
                state = grid,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdge(grid, scrollBehavior)
                    .collapsibleTopInset(scrollBehavior)
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .followLoadMore(
                        enabled = canAutoLoad,
                        loading = pages.loading,
                        onLoadMore = ::loadMore,
                        resetKey = listOf(source, kind, state.query, owner),
                    ),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = subPageTopPadding(hasSmallTitle = false),
                    bottom = SubPageBottomPadding,
                ),
                verticalItemSpacing = 10.dp,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "filters", span = StaggeredGridItemSpan.FullLine) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextField(
                            value = state.query,
                            onValueChange = { input -> state.query = input.take(WidgetFavoriteQueryMaxLength) },
                            label = I18n.t(R.string.widget_favorite_search_hint),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        KindSegmentedControl(
                            selectedIndex = source.ordinal,
                            onSelect = { index ->
                                if (!controller.busy) {
                                    state.sourceIndex = index.coerceIn(0, WidgetFavoriteSource.entries.lastIndex)
                                }
                            },
                            options = favoritesVisibilityOptions(),
                        )
                        KindSegmentedControl(
                            selectedIndex = kind.ordinal,
                            onSelect = { index ->
                                if (!controller.busy) {
                                    state.kindIndex = index.coerceIn(0, WidgetFavoriteKind.entries.lastIndex)
                                }
                            },
                            options = WidgetFavoriteKind.entries.map(::favoriteKindLabel),
                        )
                    }
                }
                when (listState) {
                    WidgetFavoriteListState.CONTENT -> {
                        items(visible, key = { "favorite-${it.id}" }) { work ->
                            IllustTile(
                                illust = work,
                                gridState = grid,
                                favorites = favorites,
                                showRank = false,
                                selectionMode = false,
                                onClick = { select(work) },
                            )
                        }
                        item(key = "tail", span = StaggeredGridItemSpan.FullLine) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                when {
                                    pages.failed -> RetryNote(onRetry = ::loadMore)
                                    pages.loading -> LoadingMoreNote()
                                    hasNext -> FlatTextButton(
                                        text = I18n.t(R.string.load_more),
                                        onClick = ::loadMore,
                                    )
                                }
                            }
                        }
                    }
                    WidgetFavoriteListState.LOADING -> stateItem(grid, key = "state-loading") {
                        LoadingNote()
                    }
                    WidgetFavoriteListState.FAILED -> stateItem(grid, key = "state-failed") {
                        LoadFailure(onRetry = ::loadMore)
                    }
                    WidgetFavoriteListState.LOGIN_REQUIRED -> stateItem(grid, key = "state-login") {
                        EmptyState(
                            text = I18n.t(R.string.widget_favorite_account_required),
                            action = {
                                FlatTextButton(
                                    text = I18n.t(R.string.sign_in),
                                    onClick = onOpenLogin,
                                )
                            },
                        )
                    }
                    WidgetFavoriteListState.EMPTY_SOURCE -> stateItem(grid, key = "state-empty") {
                        if (source == WidgetFavoriteSource.LOCAL) {
                            EmptyState(
                                text = I18n.t(R.string.local_ui_0117),
                                detail = I18n.t(R.string.local_ui_0114),
                            )
                        } else {
                            EmptyState(text = I18n.t(R.string.widget_favorite_empty))
                        }
                    }
                    WidgetFavoriteListState.EMPTY_FILTERED -> stateItem(grid, key = "state-filtered") {
                        EmptyState(
                            text = I18n.t(R.string.widget_favorite_no_result),
                            detail = I18n.t(R.string.widget_favorite_no_result_hint),
                            action = moreAction,
                        )
                    }
                }
            }
            when {
                controller.busy -> Card(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    LoadingMoreNote(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        text = I18n.t(R.string.widget_favorite_applying),
                    )
                }
                controller.message != null -> Card(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    NexioText(
                        text = controller.message.orEmpty(),
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}
