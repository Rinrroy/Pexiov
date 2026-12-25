package com.nexio.pixiv.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Download
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.Filter
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.melt.GlassMeltConfig
import com.haooz.softglass.melt.GlassMeltGroup
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.BookmarkApi
import com.nexio.pixiv.data.BookmarkCursor
import com.nexio.pixiv.data.BookmarkPage
import com.nexio.pixiv.data.BookmarkQuery
import com.nexio.pixiv.data.BookmarkTag
import com.nexio.pixiv.data.BookmarkVisibility
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.DownloadQueue
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.NovelFavorites
import com.nexio.pixiv.ui.components.EditBarAction
import com.nexio.pixiv.ui.components.EditBarHost
import com.nexio.pixiv.ui.components.IllustEditHeader
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.NovelCard
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import com.nexio.pixiv.ui.components.landscapeColumns
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val UNTAGGED = "未分類"

private val allTags get() = bookmarkText("所有标签", "全部標籤", "All tags", "すべてのタグ")
private val untagged get() = bookmarkText("未分类", "未分類", "Untagged", "未分類")

/** 首屏和翻页共用状态。失败保留已读页与游标，重试不重复追加。 */
private class BookmarkPages<T>(private val identity: (T) -> Any) {
    var page by mutableStateOf<BookmarkPage<T>?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    suspend fun more(owner: Long, load: suspend (BookmarkCursor?) -> BookmarkPage<T>) {
        if (loading || (page != null && page?.next == null)) return
        loading = true
        failed = false
        try {
            val result = load(page?.next)
            BookmarkApi.checkOwner(owner)
            page = BookmarkPage((page?.items.orEmpty() + result.items).distinctBy(identity), result.next)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }
}

/** 收藏页可见性分段（本地 / 公开 / 私密）：屏幕内与标题栏下方头部共用同一份选项。 */
internal fun favoritesVisibilityOptions(): List<String> =
    listOf(bookmarkText("本地", "本機", "Local", "端末")) + BookmarkVisibility.entries.map { it.label }

@Composable
fun FavoritesScreen(
    favorites: FavoritesStore,
    scrollBehavior: SharedScrollBehavior,
    selected: Int,
    onOpenDetail: (Illust) -> Unit,
    onOpenPrivate: (Illust) -> Unit,
    modifier: Modifier = Modifier,
    /** 本地 / 公开 / 私密 页签（列表首项胶囊分段）：状态提到主界面，切走再回来不丢。 */
    onSelectVisibility: (Int) -> Unit = {},
    /** 「插画 / 小说」页签（列表首项文字标签）：同样提到主界面。 */
    kind: Int = 0,
    onKindChange: (Int) -> Unit = {},
    onOpenLogin: (() -> Unit)? = null,
    onOpenNovel: (Novel) -> Unit = {},
    /**
     * 编辑底栏宿主：编辑底栏画在主界面底栏槽位（与主页底栏同层、同采样 contentBackdrop），
     * 本页只上报显隐与动作，不在页内自绘。
     */
    editBar: EditBarHost? = null,
) {
    val owner = BookmarkApi.owner
    key(owner) {
        var tag by remember(selected) { mutableStateOf<String?>(null) }
        var picker by remember(selected) { mutableStateOf(false) }
        var refresh by remember { mutableIntStateOf(0) }
        val visibility = BookmarkVisibility.entries.getOrNull(selected - 1)
        val version = if (visibility != null) favorites.accountRevision else 0L
        val scope = rememberCoroutineScope()
        val grid = rememberLazyStaggeredGridState()
        val context = LocalContext.current
        // 多选编辑态（移植 MGAide 编辑底栏）：长按作品进入，点按切换选中，底栏槽位浮出玻璃胶囊批量操作。
        var editing by remember { mutableStateOf(false) }
        var selectedIds by remember { mutableStateOf(emptySet<Long>()) }
        var busy by remember { mutableStateOf(false) }
        fun exitEdit() {
            editing = false
            selectedIds = emptySet()
        }
        DisposableEffect(editBar) { onDispose { editBar?.visible = false } }
        // 编辑态返回键先退出编辑，不把页面退回桌面 / 切走
        BackHandler(enabled = editing) { if (!busy) exitEdit() }
        // 切页签（本地 / 公开 / 私密）时退出编辑，避免选中集混到另一份列表里
        LaunchedEffect(selected) { if (editing) exitEdit() }
        // 切可见性页签时回到「插画」分类（与之前页内分段 remember(selected) 的口径一致）
        LaunchedEffect(selected) { if (kind != 0) onKindChange(0) }
        // 只重建数据源与列表内容，不重建整棵列表：分段控件保持同一组合实例，
        // 胶囊滑块的点按/拖动弹簧动画才不会被 key(selected) 打断而跳变。
        val pages = remember(selected, tag, refresh, version) { BookmarkPages<Illust> { it.id } }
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
        LaunchedEffect(selected, tag, refresh, version) {
            grid.scrollToItem(0)
        }
        if (owner > 0 && picker && visibility != null) {
            BookmarkTagPicker(owner, visibility, filtering = true, onDismiss = { picker = false }) {
                tag = it
                picker = false
            }
        }
        val raw = if (visibility == null) favorites.items else pages.page?.items.orEmpty()
        val visible = remember(raw, MuteStore.version, AppSettings.r18Enabled, AppSettings.r18gEnabled, AppSettings.r18Only, AppSettings.showAi) {
            ContentFilter.visible(raw)
        }
        val selectedWorks = remember(selectedIds, visible) { visible.filter { it.id in selectedIds } }
        fun toggle(id: Long) {
            selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
        }
        // 取消收藏：本地页签只移本机星标（pixiv 收藏不动）；公开 / 私密页签逐条从 pixiv 删除。
        fun removeSelected() {
            if (busy || selectedWorks.isEmpty()) return
            val works = selectedWorks
            if (visibility == null) {
                works.forEach { favorites.removeLocal(owner, it.id) }
                Toast.makeText(context, "${t("已取消收藏")} ${works.size}", Toast.LENGTH_SHORT).show()
                exitEdit()
                return
            }
            busy = true
            scope.launch {
                val failed = favorites.removeAccountBookmarks(works.map { it.id })
                busy = false
                val done = works.size - failed.size
                val message = if (failed.isEmpty()) {
                    "${t("已取消收藏")} $done"
                } else {
                    "${t("已取消收藏")} $done · ${t("失败")} ${failed.size}"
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
                DownloadQueue.errorMessage.value != null -> t("下载记录异常，请在下载队列中重试")
                added == 0 -> t("所选页已在下载记录中")
                DownloadQueue.state.value.paused -> "${t("已加入下载队列")} · $added ${t("页")} · ${t("已暂停")}"
                else -> "${t("已加入下载队列")} · $added ${t("页")}"
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
        // 上报编辑底栏：显隐 + 纯展示动作；点击分发器每次重组实时覆盖为最新闭包，
        // 避免动作回调被缓存成进入编辑态那一刻的旧选中集（点按静默失效）。
        val actionsEnabled = selectedWorks.isNotEmpty() && !busy
        val editActions = remember(actionsEnabled) {
            listOf(
                EditBarAction(t("取消收藏"), NexioIcons.Favorites, actionsEnabled),
                EditBarAction(t("下载"), NexioIcons.Download, actionsEnabled),
            )
        }
        SideEffect {
            editBar?.visible = editing
            editBar?.actions = editActions
            editBar?.onAction = { index ->
                when (index) {
                    0 -> removeSelected()
                    1 -> downloadSelected()
                }
            }
        }
        // 两行切换（本地/公开/私密胶囊 + 插画/小说文字标签）是列表首项，随内容一起滚动、滚出屏幕上缘
        // （同排行页日期行）；两个列表用 AnimatedContent 淡入 + 轻微横移切换。
        // 切换行的采样层：永不录制的空层 → 实色玻璃观感，与排行页日期行 / 分段同一套。
        val rowsBackdrop = rememberLayerBackdrop()
        // 顶距与列表 contentPadding 同源；折叠顶栏高度在布局期读，滚动时不重组整页。
        val headerPadding = homePadding(scrollBehavior, 16.dp, bottomBarContentPadding())
        // 非编辑态：列表铺满整页，滚到顶栏后面才有渐进模糊；
        // 编辑态：页顶固定编辑头占掉顶栏高度，列表只留 10dp 顶距（同推荐页）。
        val listPadding = if (editing) {
            PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = bottomBarContentPadding())
        } else {
            homePadding(scrollBehavior, 16.dp, bottomBarContentPadding())
        }
        val layoutDirection = LocalLayoutDirection.current
        Column(modifier = modifier.fillMaxSize()) {
            if (editing) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .layout { measurable, constraints ->
                            val left = headerPadding.calculateLeftPadding(layoutDirection).roundToPx()
                            val top = headerPadding.calculateTopPadding().roundToPx()
                            val width = constraints.maxWidth
                            val placeable = measurable.measure(
                                constraints.copy(
                                    minWidth = 0,
                                    maxWidth = (width - left * 2).coerceAtLeast(0),
                                ),
                            )
                            layout(width, placeable.height + top) {
                                placeable.place(left, top)
                            }
                        },
                ) {
                    // 编辑态头部：取消 / 已选计数 / 全选
                    IllustEditHeader(
                        count = selectedWorks.size,
                        allSelected = visible.isNotEmpty() && selectedWorks.size == visible.size,
                        onCancel = ::exitEdit,
                        onToggleAll = {
                            selectedIds = if (visible.isNotEmpty() && selectedWorks.size == visible.size) {
                                emptySet()
                            } else {
                                visible.mapTo(HashSet()) { it.id }
                            }
                        },
                        busy = busy,
                    )
                }
            }
            AnimatedContent(
                targetState = kind,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                transitionSpec = {
                    val dir = if (targetState > initialState) 1 else -1
                    (fadeIn(tween(190)) + slideInHorizontally(tween(240)) { width -> width * dir / 14 }) togetherWith
                        (fadeOut(tween(130)) + slideOutHorizontally(tween(200)) { width -> -width * dir / 14 })
                },
                label = "favoritesKindContent",
            ) { current ->
                if (current == 1) {
                    FavoritesNovelPane(
                        owner = owner,
                        visibility = visibility,
                        scrollBehavior = scrollBehavior,
                        contentPadding = listPadding,
                        rowsBackdrop = rowsBackdrop,
                        selected = selected,
                        onSelectVisibility = onSelectVisibility,
                        kind = kind,
                        onKindChange = onKindChange,
                        onOpenLogin = onOpenLogin,
                        onOpenNovel = onOpenNovel,
                    )
                } else {
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Fixed(
                            AppSettings.gridColumns.let { if (rememberIsPhoneLandscape()) landscapeColumns(it, 3) else it }.coerceIn(1, 5),
                        ),
                        state = grid,
                        modifier = Modifier
                            .fillMaxSize()
                            .scrollEdge(grid, scrollBehavior)
                            .nestedScroll(scrollBehavior.nestedScrollConnection),
                        contentPadding = listPadding,
                        verticalItemSpacing = 10.dp,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (!editing) {
                            item(key = "switch-rows", span = StaggeredGridItemSpan.FullLine) {
                                FavoritesSwitchRows(
                                    selected = selected,
                                    onSelectVisibility = onSelectVisibility,
                                    kind = kind,
                                    onKindChange = onKindChange,
                                    backdrop = rowsBackdrop,
                                )
                            }
                        }
                        if (visibility != null && owner <= 0) {
                            item(key = "login", span = StaggeredGridItemSpan.FullLine) {
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        BookmarkNote(
                                            bookmarkText(
                                                "登录后就能给收藏分标签，找起来更快喵",
                                                "登入後就能幫收藏分標籤，找起來更快喵",
                                                "Sign in to manage your bookmarks by tag.",
                                                "ログインするとタグ別に管理できます。",
                                            ),
                                        )
                                        if (onOpenLogin != null) FlatTextButton(text = t("登录"), onClick = onOpenLogin)
                                    }
                                }
                            }
                            return@LazyVerticalStaggeredGrid
                        }
                        if (visibility != null && !editing) {
                            item(key = "filter", span = StaggeredGridItemSpan.FullLine) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Row(
                                        Modifier.weight(1f, fill = false).clip(CircleShape)
                                            .clickable(role = Role.Button) { picker = true }
                                            .heightIn(min = 40.dp).padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(NexioIcons.Filter, null, Modifier.size(18.dp), tint = NexioTheme.colorScheme.primary)
                                        NexioText(
                                            text = when (tag) {
                                                null -> allTags
                                                UNTAGGED -> untagged
                                                else -> "#${tag.orEmpty()}"
                                            },
                                            style = NexioTheme.textStyles.footnote1,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            color = NexioTheme.colorScheme.primary,
                                        )
                                    }
                                    Icon(
                                        imageVector = NexioIcons.Refresh,
                                        contentDescription = bookmarkText("刷新", "重新整理", "Refresh", "更新"),
                                        tint = NexioTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(42.dp).clip(CircleShape)
                                            .clickable(enabled = !pages.loading, role = Role.Button) { refresh++ }.padding(11.dp),
                                    )
                                }
                            }
                        }
                        items(visible, key = { it.id }) { work ->
                            IllustTile(
                                illust = work,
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
                                        if (visibility == BookmarkVisibility.PRIVATE) onOpenPrivate(work) else onOpenDetail(work)
                                    }
                                },
                            )
                        }
                        item(key = "tail-${pages.page?.next}", span = StaggeredGridItemSpan.FullLine) {
                            Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                                when {
                                    pages.failed -> BookmarkRetry(::load)
                                    visibility != null && (pages.page == null || pages.page?.next != null) -> {
                                        LaunchedEffect(pages, pages.page?.next) { load() }
                                        LoadingMoreNote()
                                    }
                                    visible.isEmpty() -> BookmarkNote(
                                        when {
                                            raw.isNotEmpty() -> bookmarkText(
                                                "按你的偏好，这些作品先藏起来了喵",
                                                "依照你的偏好，這些作品先藏起來了喵",
                                                "Hidden by your content filters",
                                                "表示設定により非表示です",
                                            )
                                            visibility == null -> bookmarkText(
                                                "还没收藏作品喵，轻点封面左上角的爱心试试",
                                                "還沒收藏作品喵，輕點封面左上角的愛心試試",
                                                "No local favorites yet",
                                                "端末のお気に入りはありません",
                                            )
                                            else -> bookmarkText(
                                                "没找到匹配的收藏，换个标签试试喵",
                                                "沒找到符合的收藏，換個標籤試試喵",
                                                "No matching bookmarks",
                                                "該当するブックマークはありません",
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 收藏页的「插画 / 小说」切换选项（列表首项第二行，文字标签下划线样式）。 */
internal fun favoritesKindOptions(): List<String> = listOf(
    bookmarkText("插画", "插畫", "Illustrations", "イラスト"),
    bookmarkText("小说", "小說", "Novels", "小説"),
)

/**
 * 收藏页列表首项的两行切换：本地 / 公开 / 私密 胶囊分段 + 插画 / 小说 文字标签。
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
        BookmarkOptions(
            options = favoritesKindOptions(),
            index = kind,
            onSelect = onKindChange,
        )
    }
}

/** 星标页的小说收藏：本地 = 喜欢的小说；公开/私密 = 登录后的 pixiv 小说收藏。 */
@Composable
private fun FavoritesNovelPane(
    owner: Long,
    visibility: BookmarkVisibility?,
    scrollBehavior: SharedScrollBehavior,
    contentPadding: PaddingValues,
    rowsBackdrop: GlassBackdrop,
    selected: Int,
    onSelectVisibility: (Int) -> Unit,
    kind: Int,
    onKindChange: (Int) -> Unit,
    onOpenLogin: (() -> Unit)?,
    onOpenNovel: (Novel) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    val padding = contentPadding
    val rows: @Composable () -> Unit = {
        FavoritesSwitchRows(
            selected = selected,
            onSelectVisibility = onSelectVisibility,
            kind = kind,
            onKindChange = onKindChange,
            backdrop = rowsBackdrop,
        )
    }
    if (visibility == null) {
        val liked = NovelFavorites.items
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().scrollEdge(list, scrollBehavior).nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "switch-rows") { rows() }
            if (liked.isEmpty()) {
                item(key = "empty") {
                    BookmarkNote(
                        bookmarkText(
                            "还没有喜欢的小说，点列表或详情里的爱心就能收藏喵",
                            "還沒有喜歡的小說，點列表或詳情裡的愛心就能收藏喵",
                            "No liked novels yet — tap the heart on a novel card or detail page.",
                            "好きな小説はまだありません。ハートを押して追加できます。",
                        ),
                    )
                }
            } else {
                items(liked, key = { it.id }) { novel ->
                    NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
                }
            }
        }
        return
    }
    val pages = remember(owner, visibility) { NovelBookmarkPages() }
    fun load() {
        if (owner > 0) scope.launch { pages.more(owner, visibility) }
    }
    LaunchedEffect(owner, visibility) { load() }
    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().scrollEdge(list, scrollBehavior).nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "switch-rows") { rows() }
        if (owner <= 0) {
            item(key = "login") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        BookmarkNote(
                            bookmarkText(
                                "登录后就能同步 pixiv 里收藏的小说喵",
                                "登入後就能同步 pixiv 裡收藏的小說喵",
                                "Sign in to see your Pixiv novel bookmarks.",
                                "ログインすると pixiv の小説ブックマークを表示できます。",
                            ),
                        )
                        if (onOpenLogin != null) FlatTextButton(text = t("登录"), onClick = onOpenLogin)
                    }
                }
            }
        } else {
            val novels = pages.page?.items.orEmpty()
            items(novels, key = { it.id }) { novel ->
                NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
            }
            item(key = "tail-${pages.page?.next}") {
                Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
                    when {
                        pages.failed -> BookmarkRetry(::load)
                        pages.page == null || pages.page?.next != null -> {
                            LaunchedEffect(pages, pages.page?.next) { load() }
                            LoadingMoreNote()
                        }
                        novels.isEmpty() -> BookmarkNote(
                            bookmarkText(
                                "还没有收藏小说喵，点小说卡片的爱心就能喜欢喵",
                                "還沒有收藏小說喵，點小說卡片的愛心就能喜歡喵",
                                "No novel bookmarks yet.",
                                "小説のブックマークはまだありません。",
                            ),
                        )
                    }
                }
            }
        }
    }
}

/** 星标页的小说收藏分页状态（只保留游标，不重复追加）。 */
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
}

@Composable
private fun BookmarkRetry(retry: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BookmarkNote(bookmarkText("加载失败，请重试。", "載入失敗，請重試。", "Couldn’t load. Try again.", "読み込みに失敗しました。"))
        FlatTextButton(text = t("重试"), onClick = retry)
    }
}

@Composable
internal fun BookmarkTagPicker(
    owner: Long,
    visibility: BookmarkVisibility,
    filtering: Boolean,
    onDismiss: () -> Unit,
    onPick: (String?) -> Unit,
) {
    val query = remember(owner, visibility) { BookmarkQuery(owner, visibility, listTags = true) }
    val pages = remember(query) { BookmarkPages<BookmarkTag> { it.name } }
    val scope = rememberCoroutineScope()
    fun more() {
        scope.launch { pages.more(owner) { BookmarkApi.tags(query, it) } }
    }
    var showing by remember(query) { mutableStateOf(true) }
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
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp).weight(1f, fill = false)) {
                if (filtering) {
                    item { TagChoice(allTags) { choose(null) } }
                    item { TagChoice(untagged) { choose(UNTAGGED) } }
                }
                items(pages.page?.items.orEmpty().filter { it.name != UNTAGGED }, key = { it.name }) { item ->
                    TagChoice(item.name, item.count) { choose(item.name) }
                }
                item {
                    Box(Modifier.fillMaxWidth().padding(10.dp), contentAlignment = Alignment.Center) {
                        when {
                            pages.failed -> BookmarkRetry(::more)
                            pages.page == null || pages.page?.next != null -> {
                                LaunchedEffect(pages, pages.page?.next) { more() }
                                LoadingMoreNote()
                            }
                            pages.page?.items.isNullOrEmpty() -> BookmarkNote(
                                bookmarkText("还没贴标签喵，编辑收藏时就能加", "還沒貼標籤，編輯收藏時就能加喵", "No bookmark tags yet", "タグはありません"),
                            )
                        }
                    }
                }
            }
            FlatTextButton(text = t("取消"), onClick = { showing = false }, modifier = Modifier.fillMaxWidth())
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
