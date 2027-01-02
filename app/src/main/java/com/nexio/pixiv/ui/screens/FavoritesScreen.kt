package com.nexio.pixiv.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.dropdown.MorphDropdownMenu
import com.haooz.nexioui.dropdown.MorphDropdownMenuItem
import com.haooz.nexioui.dropdown.MorphDropdownShadowPadding
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Filter
import com.haooz.nexioui.material.NexioGlassStyle
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.melt.GlassMeltConfig
import com.haooz.softglass.melt.GlassMeltGroup
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.BookmarkApi
import com.nexio.pixiv.data.BookmarkCursor
import com.nexio.pixiv.data.BookmarkPage
import com.nexio.pixiv.data.BookmarkQuery
import com.nexio.pixiv.data.BookmarkTag
import com.nexio.pixiv.data.BookmarkVisibility
import com.nexio.pixiv.data.DownloadQueue
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.NovelFavorites
import com.nexio.pixiv.data.WorkKind
import com.nexio.pixiv.ui.DetailBrowse
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.components.EditBarAction
import com.nexio.pixiv.ui.components.EditSelectAllIcon
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.KindSegmentedControl
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.NovelCard
import com.nexio.pixiv.ui.components.PagePullToRefresh
import com.nexio.pixiv.ui.components.PexiovEditBottomBar
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.TopBarEditIconButton
import com.nexio.pixiv.ui.components.followLoadMore
import com.nexio.pixiv.ui.components.landscapeColumns
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.ui.components.stateItem
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val UNTAGGED = "未分類"

/** 我的喜欢 插画 / 漫画 / 小说 切换：内容项淡入 / 淡出时长（分段行常驻不重建，不会整页重刷观感）。 */
private val KindSwitchFadeIn = tween<Float>(durationMillis = 220)
private val KindSwitchFadeOut = tween<Float>(durationMillis = 140)

/** 标签筛选与右上角菜单的锚点，按账号和可见性隔离。 */
@Stable
private class FavoritesHeaderState {
    var tag by mutableStateOf<String?>(null)
    var menuOpen by mutableStateOf(false)
    var pickerOpen by mutableStateOf(false)
    var slotTopPx by mutableFloatStateOf(0f)
    var slotRightPx by mutableFloatStateOf(0f)
    var materialAlpha by mutableFloatStateOf(1f)
}

private val allTags get() = t(R.string.bookmark_all_tags)
private val untagged get() = t(R.string.bookmark_untagged)
private val tagFilterLabel get() = bookmarkText("标签筛选", "標籤篩選", "Filter by tag", "タグで絞り込み")
private val moreTagsLabel get() = bookmarkText("更多标签…", "更多標籤…", "More tags…", "その他のタグ…")

/** 首屏和翻页共用状态。失败保留已读页与游标，重试不重复追加。 */
internal class BookmarkPages<T>(private val identity: (T) -> Any) {
    var page by mutableStateOf<BookmarkPage<T>?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    var appendStart by mutableStateOf<Int?>(null)
        private set

    suspend fun more(owner: Long, load: suspend (BookmarkCursor?) -> BookmarkPage<T>) {
        if (loading || (page != null && page?.next == null)) return
        loading = true
        failed = false
        try {
            val result = load(page?.next)
            BookmarkApi.checkOwner(owner)
            appendStart = page?.items?.size
            page = BookmarkPage((page?.items.orEmpty() + result.items).distinctBy(identity), result.next)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }

    /** 下拉刷新：从首屏重拉并替换列表，失败时保留旧内容。 */
    suspend fun refresh(owner: Long, load: suspend (BookmarkCursor?) -> BookmarkPage<T>) {
        if (loading) return
        loading = true
        failed = false
        try {
            val result = load(null)
            BookmarkApi.checkOwner(owner)
            appendStart = null
            page = result
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            if (page == null) failed = true
        } finally {
            loading = false
        }
    }
}

/** 收藏页可见性分段（本地 / 公开 / 私密）：屏幕内与标题栏下方头部共用同一份选项；设置里可隐藏「本地」页签。 */
internal fun favoritesVisibilityOptions(): List<String> =
    (if (AppSettings.effectiveFavoritesHideLocal) emptyList() else listOf(t(R.string.bookmark_local))) +
        BookmarkVisibility.entries.map { it.label }

/** 分段下标 → 可见性（null = 本地）；隐藏「本地」页签后下标整体前移一位。 */
internal fun favoritesVisibilityAt(index: Int, showLocal: Boolean = !AppSettings.effectiveFavoritesHideLocal): BookmarkVisibility? =
    if (showLocal) BookmarkVisibility.entries.getOrNull(index - 1) else BookmarkVisibility.entries.getOrNull(index)

@Composable
fun FavoritesScreen(
    favorites: FavoritesStore,
    onBack: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
    onOpenPrivate: (Illust) -> Unit,
    onOpenLogin: () -> Unit,
    onOpenNovel: (Novel) -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { NexioPopupHost() },
    ) {
        FavoritesContent(favorites, onBack, onOpenDetail, onOpenPrivate, onOpenLogin, onOpenNovel)
    }
}

@Composable
private fun FavoritesContent(
    favorites: FavoritesStore,
    onBack: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
    onOpenPrivate: (Illust) -> Unit,
    onOpenLogin: () -> Unit,
    onOpenNovel: (Novel) -> Unit,
) {
    val owner = BookmarkApi.owner
    key(owner) {
        val showLocal = !AppSettings.effectiveFavoritesHideLocal
        var selected by remember(showLocal) { mutableIntStateOf(0) }
        var kind by remember(selected) { mutableIntStateOf(0) }
        val header = remember(selected) { FavoritesHeaderState() }
        val tag = header.tag
        val visibility = favoritesVisibilityAt(selected, showLocal)
        val version = if (visibility != null) favorites.accountRevision else 0L
        val scope = rememberCoroutineScope()
        val grid = rememberLazyStaggeredGridState()
        val context = LocalContext.current
        // 多选编辑态（移植 MGAide 编辑底栏）：长按作品进入，点按切换选中，底栏槽位浮出玻璃胶囊批量操作。
        var editing by remember { mutableStateOf(false) }
        var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
        var busy by remember { mutableStateOf(false) }
        var refreshing by remember { mutableStateOf(false) }
        fun exitEdit() {
            editing = false
            selectedIds = emptySet()
        }
        fun back() {
            when {
                header.menuOpen -> header.menuOpen = false
                editing -> if (!busy) exitEdit()
                else -> onBack()
            }
        }
        BackHandler(enabled = editing || header.menuOpen, onBack = ::back)
        val menuAvailable = owner > 0 && visibility != null && kind != WorkKind.NOVEL && !editing
        LaunchedEffect(menuAvailable) {
            if (!menuAvailable) {
                header.menuOpen = false
                header.pickerOpen = false
            }
        }
        // 只重建数据源与列表内容，不重建整棵列表：分段控件保持同一组合实例，
        // 胶囊滑块的点按/拖动弹簧动画才不会被 key(selected) 打断而跳变。
        val pages = remember(selected, tag, version) { BookmarkPages<Illust> { it.id } }
        // 小说分页状态也留在这层：插画 / 漫画 / 小说来回切不重新拉取，切回时列表还在原处。
        val novelPages = remember(visibility) { NovelBookmarkPages() }
        val query = remember(owner, visibility, tag) {
            if (owner > 0 && visibility != null) BookmarkQuery(owner, visibility, tag) else null
        }
        fun load() {
            if (query == null) return
            scope.launch {
                pages.more(owner) { cursor ->
                    BookmarkApi.works(query, cursor)
                }
            }
        }
        fun loadNovels() {
            if (owner <= 0 || visibility == null) return
            scope.launch { novelPages.more(owner, visibility) }
        }
        LaunchedEffect(selected, kind, tag, version) {
            grid.scrollToItem(0)
        }
        fun pullRefresh() {
            if (refreshing) return
            refreshing = true
            scope.launch {
                try {
                    when {
                        visibility == null || owner <= 0 -> Unit
                        kind == WorkKind.NOVEL -> novelPages.refresh(owner, visibility)
                        query != null -> pages.refresh(owner) { cursor -> BookmarkApi.works(query, cursor) }
                    }
                } finally {
                    refreshing = false
                }
            }
        }
        LaunchedEffect(kind, owner, visibility, novelPages) {
            if (kind == WorkKind.NOVEL) loadNovels()
        }
        LaunchedEffect(pages, kind, owner, visibility) {
            if (kind != WorkKind.NOVEL && owner > 0 && visibility != null && pages.page == null) load()
        }
        // 标签选择：常规标签在右上角 MorphDropdownMenu 里直接选，「更多标签…」才回退到完整标签选择弹层。
        if (owner > 0 && header.pickerOpen && visibility != null) {
            BookmarkTagPicker(
                owner = owner,
                visibility = visibility,
                filtering = true,
                onDismiss = { header.pickerOpen = false },
            ) {
                header.tag = it
                header.pickerOpen = false
            }
        }
        val raw = if (visibility == null) favorites.items else pages.page?.items.orEmpty()
        val visible = rememberVisibleWorks(raw, kind)
        // 云端插画和漫画共用游标。追加一页仍没有新可见项时，交给用户决定是否继续。
        val manualMore = remember(pages.appendStart, raw, visible) {
            val start = pages.appendStart
            start != null && raw.subList(start, raw.size).none { it === visible.lastOrNull() }
        }
        val selectedWorks = remember(selectedIds, visible) {
            val ids = selectedIds
            if (ids.isEmpty()) emptyList() else visible.filter { it.id in ids }
        }
        fun toggle(id: Long) {
            selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
        }
        // 取消收藏：本地页签只移本机星标（pixiv 收藏不动）；公开 / 私密页签逐条从 pixiv 删除。
        fun removeSelected() {
            if (busy || selectedWorks.isEmpty()) return
            val works = selectedWorks
            if (visibility == null) {
                works.forEach { favorites.removeLocal(owner, it.id) }
                Toast.makeText(context, "${t(R.string.removed_from_bookmarks)} ${works.size}", Toast.LENGTH_SHORT).show()
                exitEdit()
                return
            }
            busy = true
            scope.launch {
                val failed = favorites.removeAccountBookmarks(works.map { it.id })
                busy = false
                val done = works.size - failed.size
                val message = if (failed.isEmpty()) {
                    "${t(R.string.removed_from_bookmarks)} $done"
                } else {
                    "${t(R.string.removed_from_bookmarks)} $done · ${t(R.string.failed)} ${failed.size}"
                }
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                if (failed.isEmpty()) exitEdit() else selectedIds = failed.toSet()
            }
        }
        // 下载：选中的作品整页入队（动图走 GIF 任务），已入队的页自动去重。
        fun downloadSelected() {
            if (busy || selectedWorks.isEmpty()) return
            var added = 0
            selectedWorks.forEach { work ->
                added += if (work.isUgoira) {
                    DownloadQueue.enqueueUgoiraGif(work)
                } else {
                    DownloadQueue.enqueue(work, (0 until work.pageCount.coerceAtLeast(1)).toList())
                }
            }
            val message = when {
                DownloadQueue.errorMessage.value != null -> t(R.string.download_history_retry)
                added == 0 -> t(R.string.pages_already_queued)
                DownloadQueue.state.value.paused -> I18n.quantity(R.plurals.queue_pages, added) + " · " + t(R.string.paused)
                else -> I18n.quantity(R.plurals.queue_pages, added)
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
        val actionsEnabled = selectedWorks.isNotEmpty() && !busy
        val editActions = remember(actionsEnabled) {
            listOf(
                EditBarAction(t(R.string.unlike), PexiovIcons.Heart, actionsEnabled),
                EditBarAction(t(R.string.download), PexiovIcons.Downloads, actionsEnabled),
            )
        }
        val allSelected = visible.isNotEmpty() && selectedWorks.size == visible.size
        val toggleAll: () -> Unit = {
            selectedIds = if (visible.isNotEmpty() && selectedWorks.size == visible.size) {
                emptySet()
            } else {
                visible.mapTo(HashSet()) { it.id }
            }
        }
        val rowsBackdrop = rememberLayerBackdrop()
        NexioSubPage(
            title = if (editing) I18n.quantity(R.plurals.selected_items, selectedWorks.size) else t(R.string.local_ui_0040),
            onBack = ::back,
            recordKey = Triple(selected, kind, editing),
            endAction = { backdrop, backdropAlpha, shadowAlpha ->
                if (editing) {
                    TopBarEditIconButton(
                        icon = EditSelectAllIcon,
                        contentDescription = t(if (allSelected) R.string.deselect_all else R.string.select_all),
                        onClick = toggleAll,
                        backdrop = backdrop,
                        enabled = !busy,
                        backdropAlpha = backdropAlpha,
                        shadowAlpha = shadowAlpha,
                    )
                } else if (menuAvailable) {
                    SideEffect { header.materialAlpha = backdropAlpha }
                    Box(
                        modifier = Modifier.size(42.dp).onGloballyPositioned {
                            val bounds = it.boundsInRoot()
                            header.slotTopPx = bounds.top
                            header.slotRightPx = bounds.right
                        },
                    )
                }
            },
            bottomOverlay = { _, backdrop ->
                if (menuAvailable) {
                    FavoritesTagFilterMenu(header, owner, visibility, backdrop)
                }
                PexiovEditBottomBar(
                    visible = editing,
                    actions = editActions,
                    onAction = { index ->
                        when (index) {
                            0 -> removeSelected()
                            1 -> downloadSelected()
                        }
                    },
                    backdrop = backdrop,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            },
        ) { scrollBehavior, _, _ ->
            val top = subPageTopPadding(hasSmallTitle = false)
            PagePullToRefresh(
                isRefreshing = refreshing,
                onRefresh = ::pullRefresh,
                contentPadding = PaddingValues(top = top),
            ) {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(
                        AppSettings.gridColumns.let { if (rememberIsPhoneLandscape()) landscapeColumns(it, 3) else it }.coerceIn(1, 5),
                    ),
                    state = grid,
                    modifier = Modifier
                        .fillMaxSize()
                        .scrollEdge(grid, scrollBehavior)
                        .collapsibleTopInset(scrollBehavior)
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .followLoadMore(
                            enabled = when {
                                visibility == null || owner <= 0 -> false
                                kind == WorkKind.NOVEL ->
                                    novelPages.page?.items.orEmpty().isNotEmpty() && novelPages.page?.next != null
                                else -> visible.isNotEmpty() && pages.page?.next != null
                            },
                            loading = if (kind == WorkKind.NOVEL) novelPages.loading else pages.loading,
                            onLoadMore = { if (kind == WorkKind.NOVEL) loadNovels() else load() },
                            resetKey = listOf(selected, kind, tag, version),
                        ),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = top, bottom = SubPageBottomPadding),
                    verticalItemSpacing = 10.dp,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item(key = "switch-rows", span = StaggeredGridItemSpan.FullLine) {
                        FavoritesSwitchRows(
                            selected = selected,
                            onSelectVisibility = {
                                if (!busy && it != selected) {
                                    exitEdit()
                                    selected = it
                                }
                            },
                            kind = kind,
                            onKindChange = {
                                if (!busy && it != kind) {
                                    exitEdit()
                                    kind = it
                                }
                            },
                            backdrop = rowsBackdrop,
                        )
                    }
                    if (menuAvailable && tag != null) {
                        item(key = "active-tag", span = StaggeredGridItemSpan.FullLine) {
                            Row(
                                modifier = Modifier.continuousClip(14.dp)
                                    .background(NexioTheme.colorScheme.primary.copy(alpha = 0.10f))
                                    .clickable(onClickLabel = allTags) { header.tag = null }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                NexioText(
                                    text = if (tag == UNTAGGED) untagged else "#$tag",
                                    modifier = Modifier.weight(1f),
                                    color = NexioTheme.colorScheme.primary,
                                    style = NexioTheme.textStyles.body2,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Icon(PexiovIcons.Close, allTags, Modifier.size(18.dp), tint = NexioTheme.colorScheme.primary)
                            }
                        }
                    }
                    if (kind == WorkKind.NOVEL) {
                        // 小说：本地 = 喜欢的小说；公开 / 私密 = pixiv 小说收藏。
                        // 和插画共用这一份列表：分段行常驻不重建，切换只是下面的内容淡入淡出。
                        if (visibility == null) {
                            val liked = NovelFavorites.items
                            if (liked.isEmpty()) {
                                stateItem(grid) {
                                    EmptyState(
                                        t(R.string.local_ui_0126),
                                        detail = t(R.string.local_ui_0115),
                                    )
                                }
                            } else {
                                items(liked, key = { "n-${it.id}" }, span = { StaggeredGridItemSpan.FullLine }) { novel ->
                                    NovelCard(
                                        novel = novel,
                                        onClick = { onOpenNovel(novel) },
                                        modifier = Modifier.animateItem(fadeInSpec = KindSwitchFadeIn, fadeOutSpec = KindSwitchFadeOut),
                                    )
                                }
                            }
                        } else if (owner <= 0) {
                            stateItem(grid) {
                                EmptyState(t(R.string.local_ui_0094)) {
                                    FlatTextButton(text = t(R.string.sign_in), onClick = onOpenLogin)
                                }
                            }
                        } else {
                            val novels = novelPages.page?.items.orEmpty()
                            items(novels, key = { "n-${it.id}" }, span = { StaggeredGridItemSpan.FullLine }) { novel ->
                                NovelCard(
                                    novel = novel,
                                    onClick = { onOpenNovel(novel) },
                                    modifier = Modifier.animateItem(fadeInSpec = KindSwitchFadeIn, fadeOutSpec = KindSwitchFadeOut),
                                )
                            }
                            bookmarkTail(grid, novels.isEmpty(), "n-tail-${novelPages.page?.next}") {
                                Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                                    when {
                                        novelPages.failed -> if (novels.isEmpty()) {
                                            LoadFailure(onRetry = ::loadNovels)
                                        } else {
                                            RetryNote(onRetry = ::loadNovels)
                                        }
                                        novelPages.page == null ||
                                            (novels.isEmpty() && novelPages.page?.next != null) -> {
                                            if (novelPages.page?.next != null) {
                                                LaunchedEffect(novelPages, novelPages.page?.next) { loadNovels() }
                                            }
                                            LoadingNote()
                                        }
                                        novels.isEmpty() -> EmptyState(
                                            t(R.string.local_ui_0118),
                                            detail = t(R.string.local_ui_0115),
                                        )
                                    }
                                }
                            }
                        }
                    } else if (visibility != null && owner <= 0) {
                        stateItem(grid) {
                            EmptyState(t(R.string.local_ui_0098)) {
                                FlatTextButton(text = t(R.string.sign_in), onClick = onOpenLogin)
                            }
                        }
                    } else {
                        items(visible, key = { "i-${it.id}" }) { work ->
                            IllustTile(
                                illust = work,
                                gridState = grid,
                                modifier = Modifier.animateItem(fadeInSpec = KindSwitchFadeIn, fadeOutSpec = KindSwitchFadeOut),
                                favorites = favorites,
                                showRank = false,
                                selectionMode = editing,
                                selected = work.id in selectedIds,
                                onLongClick = {
                                    // 长按进入编辑态并选中当前作品；已在编辑态则切换选中
                                    if (!editing) {
                                        editing = true
                                        selectedIds = setOf(work.id)
                                    } else {
                                        toggle(work.id)
                                    }
                                },
                                onClick = {
                                    if (editing) {
                                        toggle(work.id)
                                    } else if (owner == BookmarkApi.owner) {
                                        DetailBrowse.setList(visible)
                                        if (visibility == BookmarkVisibility.PRIVATE) onOpenPrivate(work) else onOpenDetail(work)
                                    }
                                },
                            )
                        }
                        bookmarkTail(grid, visible.isEmpty(), "i-tail-${pages.page?.next}") {
                            Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                                when {
                                    pages.failed -> if (visible.isEmpty()) {
                                        LoadFailure(onRetry = ::load)
                                    } else {
                                        RetryNote(onRetry = ::load)
                                    }
                                    visible.isEmpty() && visibility != null &&
                                        (pages.page == null || (pages.page?.next != null && !manualMore)) -> {
                                        if (pages.page?.next != null) {
                                            LaunchedEffect(pages, pages.page?.next) { load() }
                                        }
                                        LoadingNote()
                                    }
                                    visible.isEmpty() -> when {
                                        raw.any { WorkKind.accepts(kind, it) } -> EmptyState(t(R.string.local_ui_0133))
                                        tag != null -> EmptyState(t(R.string.local_ui_0081), detail = t(R.string.local_ui_0043))
                                        else -> EmptyState(t(R.string.local_ui_0117), detail = t(R.string.local_ui_0114))
                                    }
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
 * 我的喜欢右上角标签筛选菜单：替代页面内的「所有标签 / 未分类 / 当前标签」筛选按钮。
 * 收起态即顶栏右上角的玻璃圆钮；展开后直接列出常用标签，标签过多时提供「更多标签…」回到完整选择弹层。
 */
@Composable
private fun FavoritesTagFilterMenu(
    header: FavoritesHeaderState,
    owner: Long,
    visibility: BookmarkVisibility,
    backdrop: GlassBackdrop,
) {
    val shadowPaddingPx = with(LocalDensity.current) { MorphDropdownShadowPadding.toPx() }
    val fraction = remember { Animatable(0f) }
    val overlayLeftPx = remember { mutableFloatStateOf(0f) }
    val overlayTopPx = remember { mutableFloatStateOf(0f) }
    val overlayWidthPx = remember { mutableFloatStateOf(0f) }
    val query = remember(owner, visibility) { BookmarkQuery(owner, visibility, listTags = true) }
    val pages = remember(query) { BookmarkPages<BookmarkTag> { it.name } }
    val scope = rememberCoroutineScope()
    LaunchedEffect(header.menuOpen, query) {
        if (header.menuOpen && pages.page == null && !pages.loading && !pages.failed) {
            pages.more(owner) { cursor -> BookmarkApi.tags(query, cursor) }
        }
    }
    val tags = pages.page?.items.orEmpty().filter { it.name != UNTAGGED }
    val screenHeightDp = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp().value.roundToInt() }
    // 菜单项高度约 41dp；按屏高限制直接展示的标签数，避免 MorphDropdownMenu 面板超出屏幕。
    val tagLimit = (((screenHeightDp - 140) / 46).coerceAtLeast(4) - 3).coerceIn(3, 12)
    val shownTags = tags.take(tagLimit)
    val hasMore = pages.page?.next != null || tags.size > tagLimit
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned {
                overlayLeftPx.floatValue = it.positionInRoot().x
                overlayTopPx.floatValue = it.positionInRoot().y
                overlayWidthPx.floatValue = it.size.width.toFloat()
            },
    ) {
        if (header.menuOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                    ) { header.menuOpen = false },
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val measured = header.slotTopPx - overlayTopPx.floatValue - shadowPaddingPx
                    translationY = if (measured > 0f) measured else 0f
                }
                .then(
                    Modifier.layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val shiftX = (header.slotRightPx - (overlayLeftPx.floatValue + overlayWidthPx.floatValue)).roundToInt() +
                            MorphDropdownShadowPadding.roundToPx()
                        layout(placeable.width, placeable.height) {
                            placeable.place(shiftX, 0)
                        }
                    },
                ),
            contentAlignment = Alignment.TopEnd,
        ) {
            MorphDropdownMenu(
                show = header.menuOpen,
                backdrop = backdrop,
                fraction = fraction,
                onDismiss = { header.menuOpen = false },
                onExpand = { header.menuOpen = true },
                triggerIcon = NexioIcons.Filter,
                triggerContentDescription = tagFilterLabel,
                materialAlpha = header.materialAlpha,
                baseStyle = NexioGlassStyle,
            ) {
                MorphDropdownMenuItem(
                    text = allTags,
                    selected = header.tag == null,
                    onClick = {
                        header.tag = null
                        header.menuOpen = false
                    },
                )
                MorphDropdownMenuItem(
                    text = untagged,
                    selected = header.tag == UNTAGGED,
                    onClick = {
                        header.tag = UNTAGGED
                        header.menuOpen = false
                    },
                )
                shownTags.forEach { tag ->
                    MorphDropdownMenuItem(
                        text = tag.name,
                        summary = tag.count.toString(),
                        selected = header.tag == tag.name,
                        onClick = {
                            header.tag = tag.name
                            header.menuOpen = false
                        },
                    )
                }
                when {
                    // 不渲染「加载中…」占位行：菜单每次打开先显示固定项，标签到达后直接补齐，避免闪一下
                    shownTags.isEmpty() && pages.failed -> MorphDropdownMenuItem(
                        text = t(R.string.local_ui_0139),
                        onClick = {
                            scope.launch { pages.more(owner) { cursor -> BookmarkApi.tags(query, cursor) } }
                        },
                    )
                    hasMore -> MorphDropdownMenuItem(
                        text = moreTagsLabel,
                        onClick = {
                            header.menuOpen = false
                            header.pickerOpen = true
                        },
                    )
                }
            }
        }
    }
}

/** 同一个尾项负责首屏和翻页请求，仅在没有可见作品时居中。 */
private fun LazyStaggeredGridScope.bookmarkTail(
    grid: LazyStaggeredGridState,
    empty: Boolean,
    key: String,
    content: @Composable () -> Unit,
) {
    if (empty) stateItem(grid, key, content = content) else item(key = key, span = StaggeredGridItemSpan.FullLine) { content() }
}

/**
 * 收藏页列表首项的两行切换：本地 / 公开 / 私密 胶囊分段 + 插画 / 漫画 / 小说 胶囊分段（左对齐）。
 * 跟着列表一起滚，滚到顶栏模糊带下面就和内容一起淡出（同排行页日期行）。
 */
@Composable
private fun FavoritesSwitchRows(
    selected: Int,
    onSelectVisibility: (Int) -> Unit,
    kind: Int,
    onKindChange: (Int) -> Unit,
    backdrop: GlassBackdrop,
) {
    val options = favoritesVisibilityOptions()
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // 关掉融球：两行挨得近，玻璃会粘成一块（排行 / 动态同款处理）
        GlassMeltGroup(
            modifier = Modifier.fillMaxWidth(),
            config = GlassMeltConfig(enabled = false),
        ) {
            SegmentedControl(
                options = options,
                selectedIndex = selected.coerceIn(0, options.lastIndex),
                onSelect = onSelectVisibility,
                backdrop = backdrop,
                surfaceAlpha = 0f,
                selectOnPress = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        KindSegmentedControl(selectedIndex = kind, onSelect = onKindChange)
    }
}

/** 我的喜欢的小说收藏分页状态（只保留游标，不重复追加）。 */
private class NovelBookmarkPages {
    var page by mutableStateOf<BookmarkPage<Novel>?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    suspend fun more(owner: Long, visibility: BookmarkVisibility) {
        if (loading || (page != null && page?.next == null)) return
        loading = true
        failed = false
        try {
            val result = BookmarkApi.novelWorks(owner, visibility, page?.next)
            BookmarkApi.checkOwner(owner)
            page = BookmarkPage((page?.items.orEmpty() + result.items).distinctBy { it.id }, result.next)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }

    suspend fun refresh(owner: Long, visibility: BookmarkVisibility) {
        if (loading) return
        loading = true
        failed = false
        try {
            val result = BookmarkApi.novelWorks(owner, visibility, null)
            BookmarkApi.checkOwner(owner)
            page = result
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            if (page == null) failed = true
        } finally {
            loading = false
        }
    }
}

@Composable
internal fun BookmarkTagPicker(
    owner: Long,
    visibility: BookmarkVisibility,
    filtering: Boolean,
    onDismiss: () -> Unit,
    /** 弹层开始显示 / 开始退场（点取消、选标签、点蒙层或返回）时回调，不等退场动画结束。 */
    onShowingChange: (Boolean) -> Unit = {},
    onPick: (String?) -> Unit,
) {
    val query = remember(owner, visibility) { BookmarkQuery(owner, visibility, listTags = true) }
    val pages = remember(query) { BookmarkPages<BookmarkTag> { it.name } }
    val scope = rememberCoroutineScope()
    fun more() {
        scope.launch { pages.more(owner) { BookmarkApi.tags(query, it) } }
    }
    LaunchedEffect(pages) { more() }
    var showing by remember(query) { mutableStateOf(true) }
    // 一关闭就通知（退场动画进行中），外层据此立刻恢复底栏
    LaunchedEffect(showing) { onShowingChange(showing) }
    var selection by remember(query) { mutableStateOf<String?>(null) }
    var picked by remember(query) { mutableStateOf(false) }
    fun choose(tag: String?) {
        if (!showing) return
        selection = tag
        picked = true
        showing = false
    }
    OverlayDialog(
        show = showing,
        onDismissRequest = { showing = false },
        onDismissFinished = {
            if (picked && owner == BookmarkApi.owner) onPick(selection) else onDismiss()
        },
        renderInRootScaffold = false,
    ) {
        Column(Modifier.fillMaxWidth()) {
            SmallTitle(text = "${visibility.label} · ${bookmarkText("收藏标签", "收藏標籤", "Bookmark tags", "ブックマークタグ")}")
            val tagItems = remember(pages.page) {
                pages.page?.items.orEmpty().filter { it.name != UNTAGGED }
            }
            LazyColumn(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .weight(1f, fill = false)
                    .followLoadMore(
                        enabled = pages.page?.next != null,
                        loading = pages.loading,
                        onLoadMore = ::more,
                        resetKey = query,
                    ),
            ) {
                if (filtering) {
                    item { TagChoice(allTags) { choose(null) } }
                    item { TagChoice(untagged) { choose(UNTAGGED) } }
                }
                items(tagItems, key = { it.name }) { item ->
                    TagChoice(item.name, item.count) { choose(item.name) }
                }
                item {
                    Box(Modifier.fillMaxWidth().padding(10.dp), contentAlignment = Alignment.Center) {
                        when {
                            pages.failed -> RetryNote(t(R.string.failed_load), ::more)
                            pages.page == null ||
                                (tagItems.isEmpty() && pages.page?.next != null) -> {
                                if (pages.page?.next != null) {
                                    LaunchedEffect(pages, pages.page?.next) { more() }
                                }
                                LoadingNote()
                            }
                            pages.page?.items.isNullOrEmpty() -> EmptyState(
                                t(R.string.local_ui_0128),
                                detail = t(R.string.local_ui_0101),
                            )
                        }
                    }
                }
            }
            FlatTextButton(text = t(R.string.cancel), onClick = { showing = false }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TagChoice(name: String, count: Int? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NexioText(
            name,
            style = NexioTheme.textStyles.body2,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (count != null) BookmarkNote(count.toString())
    }
}
