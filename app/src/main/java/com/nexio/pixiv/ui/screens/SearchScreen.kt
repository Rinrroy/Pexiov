package com.nexio.pixiv.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ceui.pixiv.nana7mi.session.BorrowTelemetryFlow
import ceui.pixiv.nana7mi.session.BorrowedSession
import ceui.pixiv.nana7mi.session.PixShaftAccountPayload
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.dropdown.MorphDropdownShadowPadding
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.searchbar.InputField
import com.haooz.nexioui.searchbar.SearchBar
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.CollapsibleTopAppBarDefaults
import com.haooz.nexioui.topbarmaterial.TopBarMaterialThreshold
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.PixShaftArtist
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.PixivUser
import com.nexio.pixiv.data.SearchHistory
import com.nexio.pixiv.data.SearchQuery
import com.nexio.pixiv.data.UserPreviewThumb
import com.nexio.pixiv.ui.DetailBrowse
import com.nexio.pixiv.ui.PagedItems
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.EditSelectAllIcon
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.IllustEditBottomBar
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.LocalScrollToTopController
import com.nexio.pixiv.ui.components.NovelCard
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.ScrollablePageState
import com.nexio.pixiv.ui.components.TagInfoCard
import com.nexio.pixiv.ui.components.TopBarEditIconButton
import com.nexio.pixiv.ui.components.UserPreviewCard
import com.nexio.pixiv.ui.components.followLoadMore
import com.nexio.pixiv.ui.components.landscapeColumns
import com.nexio.pixiv.ui.components.rememberIllustEditActionSet
import com.nexio.pixiv.ui.components.rememberIllustMultiSelectState
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.ui.components.stateItem
import com.nexio.pixiv.ui.rankedIllustPages
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * 搜索页状态放在外面：详情页会把二级页盖住，回来时页面会重建，
 * 用 remember 存的话搜索词和结果都会丢。
 */
internal object SearchSession {
    var query by mutableStateOf("")

    /** 从其它页面带过来的待搜索词（如排行页点了热门标签），进页面后自动执行。 */
    var pendingQuery by mutableStateOf<String?>(null)
    var lastQuery by mutableStateOf("")
    var searched by mutableStateOf(false)
    val resultPages = rankedIllustPages()
    val results: List<Illust> get() = resultPages.items
    var users by mutableStateOf<List<PixivUser>>(emptyList())
    /** 「画师」分类里按题材找的 PixShaft 代表画师。 */
    var topicArtists by mutableStateOf<List<PixShaftArtist>>(emptyList())
    /** 小说搜索结果（searchType == 2）。 */
    val novelPages = PagedItems(Novel::id)
    val novels: List<Novel> get() = novelPages.items
    var page by mutableIntStateOf(1)
    /** 会员热度分页游标（响应 next_url），为空时按页码翻。 */
    var nextUrl by mutableStateOf<String?>(null)
    var endReached by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    /** 0 作品 / 1 画师。 */
    var searchType by mutableIntStateOf(0)

    /** 当前这次热度搜索绑定的借号会话；每次新搜索重建，翻页复用，取消 / 重置时清空。 */
    var borrowSession: BorrowedSession<PixShaftAccountPayload>? = null

    /** 当前这次热度搜索绑定的借号遥测流；与 borrowSession 同生命周期。 */
    var borrowTelemetry: BorrowTelemetryFlow? = null

    /** 本次热度搜索是否通过借号会话（实时借号或共享缓存）成功拉取。 */
    var usedBorrow by mutableStateOf(false)

    /** 借号翻页途中是否因会话失效 / 续期失败而提前收尾。 */
    var borrowPaginationEnded by mutableStateOf(false)

    /** 借号没成功（额度用完 / 没抢到号等）降级回热门预览时的轻提示。 */
    var borrowFallbackNotice by mutableStateOf<String?>(null)

    fun resetResults() {
        searched = false
        lastQuery = ""
        resultPages.clear()
        users = emptyList()
        topicArtists = emptyList()
        novelPages.clear()
        error = null
        page = 1
        nextUrl = null
        endReached = false
        borrowSession = null
        borrowTelemetry = null
        usedBorrow = false
        borrowPaginationEnded = false
        borrowFallbackNotice = null
    }

    /** 清空当前搜索回到搜索首页（标签墙）。 */
    fun clearSearch() {
        query = ""
        resetResults()
    }

    /** 一次搜索的完整状态快照：从搜索结果里的详情再点标签搜索时保存，返回时恢复。 */
    private data class Snapshot(
        val query: String,
        val lastQuery: String,
        val searched: Boolean,
        val results: List<Illust>,
        val users: List<PixivUser>,
        val topicArtists: List<PixShaftArtist>,
        val novels: List<Novel>,
        val page: Int,
        val nextUrl: String?,
        val endReached: Boolean,
        val error: String?,
        val searchType: Int,
        val borrowSession: BorrowedSession<PixShaftAccountPayload>?,
        val borrowTelemetry: BorrowTelemetryFlow?,
        val usedBorrow: Boolean,
        val borrowPaginationEnded: Boolean,
        val borrowFallbackNotice: String?,
    )

    private val snapshots = ArrayDeque<Snapshot>()

    fun pushSnapshot() {
        snapshots.addLast(
            Snapshot(
                query = query,
                lastQuery = lastQuery,
                searched = searched,
                results = results,
                users = users,
                topicArtists = topicArtists,
                novels = novels,
                page = page,
                nextUrl = nextUrl,
                endReached = endReached,
                error = error,
                searchType = searchType,
                borrowSession = borrowSession,
                borrowTelemetry = borrowTelemetry,
                usedBorrow = usedBorrow,
                borrowPaginationEnded = borrowPaginationEnded,
                borrowFallbackNotice = borrowFallbackNotice,
            ),
        )
    }

    /** 恢复上一次搜索；没有快照时返回 false，由调用方正常退出搜索页。 */
    fun restoreSnapshot(): Boolean {
        val snapshot = snapshots.removeLastOrNull() ?: return false
        pendingQuery = null
        query = snapshot.query
        lastQuery = snapshot.lastQuery
        searched = snapshot.searched
        resultPages.replace(snapshot.results, keepAsIs = true)
        users = snapshot.users
        topicArtists = snapshot.topicArtists
        novelPages.replace(snapshot.novels, keepAsIs = true)
        page = snapshot.page
        nextUrl = snapshot.nextUrl
        endReached = snapshot.endReached
        error = snapshot.error
        searchType = snapshot.searchType
        borrowSession = snapshot.borrowSession
        borrowTelemetry = snapshot.borrowTelemetry
        usedBorrow = snapshot.usedBorrow
        borrowPaginationEnded = snapshot.borrowPaginationEnded
        borrowFallbackNotice = snapshot.borrowFallbackNotice
        return true
    }

    fun clearSnapshots() {
        snapshots.clear()
    }
}

/**
 * 搜索页：类型 + 排序 + 筛选面板 + 标签墙 + 滚动加载。
 *
 * 框架与详情页同构（DetailPageBackdrop）：
 * - 内容（结果列表 / 标签墙 / 空态）画在采样层内，页底色也在层内，顶部玻璃控件才糊得到下方内容；
 * - 搜索框 / 分段控件 / 筛选弹层是玻璃控件，画在采样层之外（headerOverlay）采内容层，
 *   不会采到录制层自己（RenderNode 递归闪退）；
 * - 内容列表按 headerOverlay 的实测高度留出顶部内边距，滚动时内容从玻璃控件下面穿过。
 */
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
    modifier: Modifier = Modifier,
    onOpenNovel: (Novel) -> Unit = {},
    /** 点画师行进应用内画师主页（不再甩到浏览器）。 */
    onOpenUser: (Long) -> Unit = {},
    /** 结果卡片左上角的收藏按钮；null 时不显示。 */
    favorites: com.nexio.pixiv.data.FavoritesStore? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { PixivRepository() }
    val history = remember { SearchHistory(context.applicationContext) }
    val tagFavorites = remember { com.nexio.pixiv.data.TagFavorites.get(context) }
    val focus = LocalFocusManager.current
    val density = LocalDensity.current

    var editing by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var showFilter by remember { mutableStateOf(false) }
    var headerHeightPx by remember { mutableIntStateOf(0) }
    // 右上角筛选槽位与浮层定位（MorphDropdownMenu 触发器由浮层按槽位坐标绘制）
    val filterFraction = remember { Animatable(0f) }
    val filterSlotTopPx = remember { mutableFloatStateOf(0f) }
    val filterSlotRightPx = remember { mutableFloatStateOf(0f) }
    val overlayLeftPx = remember { mutableFloatStateOf(0f) }
    val overlayTopPx = remember { mutableFloatStateOf(0f) }
    val overlayWidthPx = remember { mutableFloatStateOf(0f) }
    val shadowPaddingPx = with(density) { MorphDropdownShadowPadding.toPx() }
    // 搜索框内右部类型胶囊下拉（插画 / 小说 / 用户）：复用 MorphDropdownMenu 面板，
    // 按胶囊占位槽定位到胶囊下方
    var kindMenuOpen by remember { mutableStateOf(false) }
    val kindFraction = remember { Animatable(0f) }
    val kindSlotBottomPx = remember { mutableFloatStateOf(0f) }
    val kindSlotRightPx = remember { mutableFloatStateOf(0f) }
    val kindOverlayLeftPx = remember { mutableFloatStateOf(0f) }
    val kindOverlayTopPx = remember { mutableFloatStateOf(0f) }
    val kindOverlayWidthPx = remember { mutableFloatStateOf(0f) }
    val kindMenuGapPx = with(density) { 4.dp.toPx() }
    // 搜索历史管理态：图标点开变「全部删除 | 完成」，每条历史右侧出叉号
    var historyDeleteMode by remember { mutableStateOf(false) }
    // 我的标签同款管理态
    var favoriteDeleteMode by remember { mutableStateOf(false) }
    // 搜索流程（发起搜索、翻页、借号会话、标签墙 / 推荐用户加载）在 SearchController 里；
    // 界面只读它暴露的状态、调它的方法，不再直接写网络流程。
    val latestOnOpenDetail = rememberUpdatedState(onOpenDetail)
    val controller = remember(scope) {
        SearchController(
            scope = scope,
            repository = repository,
            history = history,
            onOpenDetail = { latestOnOpenDetail.value(it) },
            onStartSearch = {
                editing = false
                expanded = false
                kindMenuOpen = false
                focus.clearFocus()
            },
        )
    }
    val loading = controller.loading
    val loadingMore = controller.loadingMore
    val loadMoreFailed = controller.loadMoreFailed
    val tags = controller.tags
    val novelTags = controller.novelTags
    val tagInfo = controller.tagInfo
    val recUsers = controller.recUsers
    val recUsersLoading = controller.recUsersLoading
    val recUsersEnd = controller.recUsersEnd
    // 手机横屏（参考 MGAide）：宽度变大后沿用竖屏列数会显得稀疏，至少 3 列
    val isPhoneLandscape = rememberIsPhoneLandscape()
    fun searchGridColumns(user: Int, landscape: Boolean): Int =
        if (landscape) landscapeColumns(user, 3) else user
    val listState = rememberLazyListState()
    val tagListState = rememberLazyListState()
    val userListState = rememberLazyListState()
    val novelListState = rememberLazyListState()
    val gridState = key(
        SearchSession.searched,
        SearchSession.lastQuery,
        SearchSession.searchType,
        AppSettings.searchSort,
        AppSettings.gridColumns,
        isPhoneLandscape,
        AppSettings.minBookmarks,
        AppSettings.minViews,
        AppSettings.searchPeriod,
        AppSettings.searchTarget,
    ) { rememberLazyStaggeredGridState() }

    // 退出搜索页就清空，回主页面后不需要保留搜索词
    DisposableEffect(Unit) {
        onDispose {
            SearchSession.query = ""
            SearchSession.resetResults()
        }
    }

    val sortMode = AppSettings.searchSort

    val novelCategory = SearchSession.searchType == 2
    // 搜索类型胶囊 / 下拉：插画 / 小说 / 用户（顺序同分段控件）
    val typeLabels = listOf(t(R.string.illustration), t(R.string.novel), t(R.string.users))
    val typeSelectedIndex = when (SearchSession.searchType) {
        2 -> 1
        1 -> 2
        else -> 0
    }

    LaunchedEffect(AuthManager.isLoggedIn, novelCategory) {
        controller.ensureTagWall(novel = novelCategory)
    }
    LaunchedEffect(SearchSession.searched, history.items.isEmpty()) {
        if (SearchSession.searched || history.items.isEmpty()) historyDeleteMode = false
    }
    LaunchedEffect(SearchSession.searched, tagFavorites.items.isEmpty()) {
        if (SearchSession.searched || tagFavorites.items.isEmpty()) favoriteDeleteMode = false
    }

    // 推荐用户：切到「用户」分类且还没搜过时拉一次；登录后才有
    LaunchedEffect(SearchSession.searchType, SearchSession.searched, AuthManager.isLoggedIn) {
        controller.ensureRecommendedUsers()
    }
    fun doSearch(word: String, bypassCache: Boolean = false) = controller.doSearch(word, bypassCache)

    /** 把标签拼进当前搜索词：标签写成 #标签，多个标签空格分隔即同时满足。 */
    fun searchWithTag(tag: String) = controller.searchWithTag(tag)

    // 从其它页面带搜索词过来（排行页热门标签、详情/小说的标签、复用的搜索页）：到词就立刻搜。
    // 搜索页已在页面栈里复用时会再次收到新的待搜索词，所以监听值变化而不是只跑一次启动。
    LaunchedEffect(SearchSession.pendingQuery) {
        val pending = SearchSession.pendingQuery ?: return@LaunchedEffect
        SearchSession.pendingQuery = null
        SearchSession.query = pending
        doSearch(pending)
    }

    // 搜完就把光标收掉，文字保留；搜索栏收起，右侧取消键跟着缩回
    LaunchedEffect(SearchSession.searched, SearchSession.lastQuery) {
        if (SearchSession.searched) {
            expanded = false
            focus.clearFocus()
        }
    }

    /** 搜索栏右侧取消键：退出输入、清掉当前搜索词并回到标签墙。 */
    fun cancelSearchInput() {
        editing = false
        expanded = false
        showFilter = false
        kindMenuOpen = false
        focus.clearFocus()
        controller.cancelSearchInput()
    }

    /** 排序 / 时间 / 筛选变了就重跑同一次搜索；现读设置，避免拿到旧值。 */
    fun rerunSearch() = controller.rerunSearch()

    /** 顶栏刷新按钮：搜过就重搜，没搜过就重拉一遍标签墙。 */
    fun refreshResults() = controller.refreshResults(novelCategory)

    /** 落地页类型切换（插画·漫画 / 小说 / 用户）：标签墙与推荐用户列表共用。 */
    fun selectSearchType(index: Int) {
        val type = when (index) {
            0 -> 0
            1 -> 2
            else -> 1
        }
        showFilter = false
        kindMenuOpen = false
        editing = false
        if (type != SearchSession.searchType) {
            SearchSession.searchType = type
            if (SearchSession.searched && SearchSession.lastQuery.isNotBlank()) {
                doSearch(SearchSession.lastQuery)
            }
        }
    }

    /** 落地页搜索历史 / 标签点击：写进搜索框并立刻搜。 */
    fun pickLandingWord(word: String) {
        SearchSession.query = word
        doSearch(word)
    }

    fun loadMore() = controller.loadMore()

    val muteVersion = MuteStore.version
    // R-18 限制三档在渲染期重筛，切档不用重发请求
    val shown = rememberVisibleWorks(SearchSession.results)
    val users = remember(SearchSession.users, muteVersion) { SearchSession.users.filterNot { MuteStore.hiddenUser(it.userId) } }
    val novels = rememberVisibleNovels(SearchSession.novels)
    val wallSource = if (novelCategory) novelTags else tags
    val wallTags = remember(wallSource, muteVersion) { wallSource.filterNot { MuteStore.hiddenTag(it.tag) } }

    // 多选编辑态（与星标 / 排行同一套编辑底栏）：长按插画·漫画搜索结果进入，点按切换选中；页面内自绘编辑底栏。
    val selection = rememberIllustMultiSelectState()
    // 换搜索词 / 切类型 / 重搜（结果整份换掉）时退出编辑，避免选中集混到另一份结果里
    LaunchedEffect(SearchSession.lastQuery, SearchSession.searchType, SearchSession.searched) {
        if (selection.editing) selection.exit()
    }
    LaunchedEffect(selection.editing) {
        if (selection.editing) kindMenuOpen = false
    }
    val selectedWorks = remember(selection.selectedIds, shown) { selection.selectedFrom(shown) }
    val actionSet = rememberIllustEditActionSet(selectedWorks, favorites, onFavorited = selection::exit)

    // R-18 请求口径变了：已有结果按旧 filter 拉的要重搜一次
    OnR18FeedModeChange { if (SearchSession.searched && SearchSession.lastQuery.isNotBlank()) rerunSearch() }
    // 过滤（R-18 限制 / AI / 屏蔽）把整页滤空时自动再补几页，避免屏上一直空着
    AutoRefillWhenHidden(
        key = listOf(SearchSession.lastQuery, 0),
        rawCount = SearchSession.results.size,
        shownCount = shown.size,
        canLoadMore = SearchSession.searched && SearchSession.searchType == 0 && !controller.loading &&
            !controller.loadingMore && !SearchSession.endReached && SearchSession.error == null && !loadMoreFailed,
        onLoadMore = ::loadMore,
    )
    AutoRefillWhenHidden(
        key = listOf(SearchSession.lastQuery, 2),
        rawCount = SearchSession.novels.size,
        shownCount = novels.size,
        canLoadMore = SearchSession.searched && SearchSession.searchType == 2 && !controller.loading &&
            !controller.loadingMore && !SearchSession.endReached && SearchSession.error == null && !loadMoreFailed,
        onLoadMore = ::loadMore,
    )

    val statusBar = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    // 顶栏自带状态栏内边距，实测高度即整页顶部避让高度（未量到前按状态栏 + 折叠顶栏兜底）
    val headerHeight = if (headerHeightPx > 0) {
        with(density) { headerHeightPx.toDp() }
    } else {
        statusBar + CollapsibleTopAppBarDefaults.CollapsedHeight
    }
    val topInset = headerHeight
    val statePadding = PaddingValues(start = 16.dp, end = 16.dp, top = topInset + 8.dp, bottom = 60.dp)
    val suggestQuery = SearchSession.query
    val suggestWord = TagCompletion.lastWord(suggestQuery)
    val suggestionsActive = editing && expanded && !showFilter && !selection.editing &&
        SearchSession.searchType != 1 && suggestWord.isNotBlank()
    val contentAlpha by animateFloatAsState(
        targetValue = if (suggestionsActive) 0f else 1f,
        animationSpec = tween(durationMillis = if (suggestionsActive) 180 else 220),
        label = "searchContentFade",
    )
    val continueSearch: (@Composable () -> Unit)? = if (!SearchSession.endReached && loadMoreFailed) {
        { RetryNote { loadMore() } }
    } else {
        null
    }

    // 采样层结构指纹：搜索态 / 结果 / 标签 / 登录态 / 搜索类型变化时补录一帧
    val recordKey = remember(
        muteVersion,
        SearchSession.searched,
        SearchSession.lastQuery,
        SearchSession.results.size,
        SearchSession.users.size,
        SearchSession.novels.size,
        SearchSession.error,
        SearchSession.searchType,
        SearchSession.usedBorrow,
        SearchSession.borrowPaginationEnded,
        SearchSession.borrowFallbackNotice,
        tags.size,
        AuthManager.isLoggedIn,
        tagFavorites.items.size,
        selection.editing,
        selection.selectedIds.size,
    ) {
        listOf(
            muteVersion,
            SearchSession.searched,
            SearchSession.lastQuery,
            SearchSession.results.size,
            SearchSession.users.size,
            SearchSession.novels.size,
            SearchSession.error,
            SearchSession.searchType,
            SearchSession.usedBorrow,
            SearchSession.borrowPaginationEnded,
            SearchSession.borrowFallbackNotice,
            tags.size,
            AuthManager.isLoggedIn,
            selection.editing,
            selection.selectedIds.size,
        )
    }
    // 顶栏渐进模糊补录指纹：滚动开始/结束或结果变化时自增，糊层才会重建采样
    val resampleEpoch = remember { mutableIntStateOf(0) }
    com.nexio.pixiv.ui.components.ResampleOnChange(
        resampleEpoch,
        { muteVersion },
        { listState.isScrollInProgress },
        { tagListState.isScrollInProgress },
        { userListState.isScrollInProgress },
        { novelListState.isScrollInProgress },
        { gridState.isScrollInProgress },
        { SearchSession.novels.size },
        { SearchSession.searched },
        { SearchSession.results.size },
        { SearchSession.users.size },
        { SearchSession.searchType },
        { SearchSession.error },
        { tags.size },
    )

    // 弹层宿主提到页面最外层全屏 Scaffold：头部原先套在状态栏内边距里，
    // 宿主随之偏移/裁切，弹层才出现错位、残影与透底。
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { NexioPopupHost() },
    ) {
        DetailPageBackdrop(
            modifier = Modifier.fillMaxSize(),
            recordKey = recordKey to headerHeightPx,
            overlayTopBar = false,
            // 联想层在采样层外，位置独立于头部实测高度，不挤动筛选锚点和结果列表。
            overlay = { scrollBehavior, backdrop ->
                // 点击搜索框展开输入时自动折叠大标题；退出输入后不自动恢复。
                LaunchedEffect(expanded) {
                    if (expanded) scrollBehavior.collapse()
                }
                // 顶栏：标准 startAction / endAction 槽位；搜索框在顶栏内紧接左侧返回槽位；
                // 右端两个按钮：刷新 + 筛选（筛选触发器由浮层里的 MorphDropdownMenu 按占位槽绘制）。
                val threshold = with(density) { TopBarMaterialThreshold.toPx() }
                val material = rememberTopBarMaterialState {
                    val activeList = when {
                        loading || SearchSession.error != null -> return@rememberTopBarMaterialState false
                        !SearchSession.searched -> tagListState
                        SearchSession.searchType == 1 && AuthManager.isLoggedIn -> {
                            if (users.isEmpty()) return@rememberTopBarMaterialState false
                            userListState
                        }
                        SearchSession.searchType == 2 -> {
                            if (novels.isEmpty()) return@rememberTopBarMaterialState false
                            novelListState
                        }
                        shown.isEmpty() ->
                            return@rememberTopBarMaterialState false
                        searchGridColumns(AppSettings.gridColumns, isPhoneLandscape) <= 1 -> listState
                        else ->
                            return@rememberTopBarMaterialState gridState.firstVisibleItemIndex > 0 ||
                                gridState.firstVisibleItemScrollOffset > threshold
                    }
                    activeList.firstVisibleItemIndex > 0 || activeList.firstVisibleItemScrollOffset > threshold
                }
                val actionAlpha = material.alpha().coerceIn(0f, 1f)
                val scrollToTop = LocalScrollToTopController.current
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { headerHeightPx = it.height },
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        CollapsibleTopAppBar(
                            title = t(R.string.search),
                            showLargeTitle = true,
                            scrollBehavior = scrollBehavior,
                            materialState = material,
                            barClickEnabled = AppSettings.topBarScrollToTop,
                            onBarClick = { scrollToTop?.scrollToTop() },
                            onBarClickLabel = t(R.string.back_top),
                            startAction = { backdropAlpha, shadowAlpha ->
                                if (selection.editing) {
                                    TopBarEditIconButton(
                                        icon = PexiovIcons.Close,
                                        contentDescription = t(R.string.cancel),
                                        onClick = {
                                            showFilter = false
                                            selection.exit()
                                        },
                                        backdrop = backdrop,
                                        backdropAlpha = backdropAlpha,
                                        shadowAlpha = shadowAlpha,
                                    )
                                } else {
                                    IconButton(
                                        onClick = {
                                            showFilter = false
                                            onBack()
                                        },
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
                                            if (selection.allSelected(shown)) R.string.deselect_all else R.string.select_all,
                                        ),
                                        onClick = { selection.toggleAll(shown) },
                                        backdrop = backdrop,
                                        backdropAlpha = backdropAlpha,
                                        shadowAlpha = shadowAlpha,
                                    )
                                } else {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        // 刷新当前结果：从筛选菜单拆出来，右端第一颗按钮
                                        IconButton(
                                            onClick = {
                                                showFilter = false
                                                kindMenuOpen = false
                                                refreshResults()
                                            },
                                            backdrop = backdrop,
                                            icon = NexioIcons.Refresh,
                                            contentDescription = t(R.string.refresh_results),
                                            backdropAlpha = backdropAlpha,
                                            shadowAlpha = shadowAlpha,
                                        )
                                        // 筛选占位槽：只量位置，触发器由浮层里的 MorphDropdownMenu 画
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .onGloballyPositioned {
                                                    val pos = it.positionInRoot()
                                                    filterSlotTopPx.floatValue = pos.y
                                                    filterSlotRightPx.floatValue = pos.x + it.size.width
                                                },
                                        )
                                    }
                                }
                            },
                        )
                        // 搜索框单独一行，放在顶栏下一行（同 NexioSchedule 设置页：
                        // SearchBar 自带 10dp 内边距，左右补 16 - 10 = 6dp，胶囊与页面正文对齐）
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 6.dp, top = 8.dp, end = 6.dp, bottom = 6.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            SearchBar(
                                inputField = {
                                    InputField(
                                        query = SearchSession.query,
                                        onQueryChange = { text ->
                                            // SearchBar 收起时会主动清空输入，别让它把保存的词也抹掉
                                            if (!(text.isEmpty() && !expanded)) {
                                                editing = text.isNotBlank()
                                                kindMenuOpen = false
                                                SearchSession.query = text
                                                // 点输入框里的清除叉＝回到标签墙
                                                if (text.isBlank()) controller.clearInput()
                                            }
                                        },
                                        onSearch = { doSearch(it) },
                                        expanded = expanded,
                                        onExpandedChange = {
                                            expanded = it
                                            showFilter = false
                                            if (it) kindMenuOpen = false
                                        },
                                        label = t(R.string.keyword_tag_pid),
                                        // 右部类型胶囊：插画 / 小说 / 用户，菜单由浮层里的 SearchTypeMenu 画
                                        trailingIcon = {
                                            SearchTypeCapsule(
                                                label = typeLabels[typeSelectedIndex],
                                                enabled = !selection.editing,
                                                onMeasure = { bottom, right ->
                                                    kindSlotBottomPx.floatValue = bottom
                                                    kindSlotRightPx.floatValue = right
                                                },
                                                onClick = {
                                                    showFilter = false
                                                    editing = false
                                                    focus.clearFocus()
                                                    kindMenuOpen = !kindMenuOpen
                                                },
                                            )
                                        },
                                        backdrop = backdrop,
                                        backdropAlpha = actionAlpha,
                                        shadowAlpha = actionAlpha,
                                    )
                                },
                                onExpandedChange = {
                                    expanded = it
                                    showFilter = false
                                    if (it) kindMenuOpen = false
                                },
                                expanded = expanded,
                                actionIcon = PexiovIcons.Close,
                                onActionClick = { cancelSearchInput() },
                                backdrop = backdrop,
                                backdropAlpha = actionAlpha,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                // 筛选玻璃下拉：按右侧筛选占位槽定位
                if (!selection.editing) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned {
                                val pos = it.positionInRoot()
                                overlayLeftPx.floatValue = pos.x
                                overlayTopPx.floatValue = pos.y
                                overlayWidthPx.floatValue = it.size.width.toFloat()
                            }
                            .graphicsLayer {
                                clip = false
                                val measured = filterSlotTopPx.floatValue - overlayTopPx.floatValue - shadowPaddingPx
                                translationY = if (measured > 0f) measured else 0f
                            }
                            .offset {
                                IntOffset(
                                    x = (
                                        filterSlotRightPx.floatValue -
                                            (overlayLeftPx.floatValue + overlayWidthPx.floatValue)
                                        ).roundToInt() + MorphDropdownShadowPadding.roundToPx(),
                                    y = 0,
                                )
                            },
                        contentAlignment = Alignment.TopEnd,
                    ) {
                        if (showFilter) {
                            // 点空白收起
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { showFilter = false },
                            )
                        }
                        val offset = with(density) {
                            (filterSlotTopPx.floatValue - overlayTopPx.floatValue - shadowPaddingPx).coerceAtLeast(0f).toDp()
                        }
                        SearchFilterMenu(
                            show = showFilter,
                            availableHeight = maxHeight - offset - WindowInsets.systemBars.asPaddingValues().calculateBottomPadding(),
                            backdrop = backdrop,
                            fraction = filterFraction,
                            materialAlpha = actionAlpha,
                            sortMode = sortMode,
                            novelMode = novelCategory,
                            showTargetScope = SearchSession.searchType != 1,
                            showR18Mode = SearchSession.searchType != 1,
                            onShowChange = { showFilter = it },
                            onExpand = {
                                editing = false
                                kindMenuOpen = false
                                showFilter = true
                            },
                            onSort = { value ->
                                showFilter = false
                                AppSettings.updateSearchSort(value)
                                rerunSearch()
                            },
                            onMinBookmarks = { value ->
                                showFilter = false
                                AppSettings.updateMinBookmarks(value)
                                rerunSearch()
                            },
                            onMinViews = { value ->
                                showFilter = false
                                AppSettings.updateMinViews(value)
                                rerunSearch()
                            },
                            onPeriod = { value ->
                                showFilter = false
                                AppSettings.updateSearchPeriod(value)
                                rerunSearch()
                            },
                            onTargetScope = { value ->
                                showFilter = false
                                AppSettings.updateSearchTarget(value)
                                rerunSearch()
                            },
                            onR18Mode = { value ->
                                showFilter = false
                                // 全局 R-18 口径：纯渲染期筛选，改完原地重筛，不重发请求
                                AppSettings.updateR18Scope(value)
                            },
                        )
                    }
                }
                // 类型玻璃下拉：复用 MorphDropdownMenu 面板，触发器是搜索框内右部的胶囊；
                // 按胶囊占位槽定位，面板从胶囊下方展开
                if (!selection.editing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned {
                                val pos = it.positionInRoot()
                                kindOverlayLeftPx.floatValue = pos.x
                                kindOverlayTopPx.floatValue = pos.y
                                kindOverlayWidthPx.floatValue = it.size.width.toFloat()
                            }
                            .graphicsLayer {
                                clip = false
                                val measured = kindSlotBottomPx.floatValue - kindOverlayTopPx.floatValue -
                                    shadowPaddingPx + kindMenuGapPx
                                translationY = if (measured > 0f) measured else 0f
                            }
                            .offset {
                                IntOffset(
                                    x = (
                                        kindSlotRightPx.floatValue -
                                            (kindOverlayLeftPx.floatValue + kindOverlayWidthPx.floatValue)
                                        ).roundToInt() + MorphDropdownShadowPadding.roundToPx(),
                                    y = 0,
                                )
                            },
                        contentAlignment = Alignment.TopEnd,
                    ) {
                        if (kindMenuOpen) {
                            // 点空白收起
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { kindMenuOpen = false },
                            )
                        }
                        SearchTypeMenu(
                            show = kindMenuOpen,
                            backdrop = backdrop,
                            fraction = kindFraction,
                            selectedIndex = typeSelectedIndex,
                            onShowChange = { kindMenuOpen = it },
                            onSelect = { index ->
                                kindMenuOpen = false
                                selectSearchType(index)
                            },
                        )
                    }
                }
                AnimatedVisibility(
                    visible = suggestionsActive && headerHeightPx > 0,
                    enter = fadeIn(tween(220)),
                    exit = fadeOut(tween(160)),
                    modifier = Modifier.fillMaxSize().padding(top = topInset).imePadding(),
                ) {
                    TagSuggestions(
                        query = suggestQuery,
                        word = suggestWord,
                        localTags = tagFavorites.items + wallTags.map { it.tag } + FallbackTags,
                        modifier = Modifier.fillMaxSize(),
                        onDismiss = { editing = false },
                        onPick = { name, submit ->
                            if (suggestQuery == SearchSession.query && !MuteStore.hiddenTag(name)) {
                                editing = false
                                val next = TagCompletion.replaceLastTag(suggestQuery, name)
                                if (submit) doSearch(next) else SearchSession.query = "$next "
                            }
                        },
                    )
                }
                // 多选编辑底栏：画在内容采样层之外，采页面内容层；返回键由 IllustEditBottomBar 接管先退出编辑
                IllustEditBottomBar(
                    selection = selection,
                    actionSet = actionSet,
                    backdrop = backdrop,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            },
            headerBlur = { scrollBehavior, backdrop ->
                // 顶栏渐进模糊：采搜索页内容层，位于头部玻璃控件之下，只糊穿过的列表内容
                ProgressiveBlurTopBar(
                    backdrop = backdrop,
                    height = headerHeight + 4.dp,
                    tintIntensity = 0.8f,
                    resampleKey = resampleEpoch.intValue,
                    sampleTrack = {
                        scrollBehavior.edge.scrolledPx + scrollBehavior.edge.overScrollPx
                    },
                    edgeFadeStart = 0.86f,
                    modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                ) {}
            },
            content = { scrollBehavior, _ ->
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = contentAlpha }) {
                    when {
                        loading -> ScrollablePageState(behavior = scrollBehavior, padding = statePadding) { LoadingNote() }

                        SearchSession.error != null -> ScrollablePageState(behavior = scrollBehavior, padding = statePadding) {
                            LoadFailure(SearchSession.error, title = t(R.string.search_failed)) {
                                val retry = SearchSession.lastQuery.ifBlank { SearchSession.query }
                                if (retry.isNotBlank()) doSearch(retry)
                            }
                        }

                        !SearchSession.searched -> {
                            val isUserLanding = SearchSession.searchType == 1 && AuthManager.isLoggedIn
                            val shownRecUsers = remember(recUsers, muteVersion) {
                                recUsers.filterNot { MuteStore.hiddenUser(it.userId) }
                            }
                            TagWall(
                                pending = when {
                                    isUserLanding -> false
                                    novelCategory -> controller.novelTagsPending
                                    else -> controller.tagsPending
                                },
                                tags = if (isUserLanding) emptyList() else wallTags,
                                history = history,
                                favorites = tagFavorites,
                                onToggleFavorite = { tagFavorites.toggle(it) },
                                onPickFavorite = { searchWithTag(it) },
                                onTagLongPress = if (novelCategory) {
                                    null
                                } else {
                                    { tag ->
                                        val coverId = com.nexio.pixiv.data.coverIllustIdFromUrl(tag.thumbUrl)
                                        if (coverId != null) {
                                            onOpenDetail(
                                                Illust(
                                                    rank = 1,
                                                    id = coverId,
                                                    title = "",
                                                    userName = "",
                                                    userId = 0L,
                                                    tags = emptyList(),
                                                    width = 0,
                                                    height = 0,
                                                    viewCount = 0,
                                                    thumbUrl = tag.thumbUrl,
                                                ),
                                            )
                                        } else {
                                            tagFavorites.toggle(tag.tag)
                                        }
                                    }
                                },
                                onPickTag = { tag ->
                                    SearchSession.query = tag
                                    // 沿用上次选择的排序与时间范围，不因点标签回到默认热门。
                                    doSearch(tag)
                                },
                                state = tagListState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scrollEdge(tagListState, scrollBehavior)
                                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                                    .followLoadMore(
                                        enabled = SearchSession.searchType == 1 && !SearchSession.searched &&
                                            recUsers.isNotEmpty() && !recUsersEnd,
                                        loading = recUsersLoading,
                                        onLoadMore = controller::loadMoreRecommendedUsers,
                                        resetKey = "recommended-users",
                                    ),
                                contentPadding = PaddingValues(
                                    start = 12.dp,
                                    end = 12.dp,
                                    top = topInset + if (history.items.isEmpty() && tagFavorites.items.isEmpty()) 12.dp else 2.dp,
                                    bottom = 60.dp,
                                ),
                                historyDeleteMode = historyDeleteMode,
                                onHistoryDeleteModeChange = { historyDeleteMode = it },
                                favoriteDeleteMode = favoriteDeleteMode,
                                onFavoriteDeleteModeChange = { favoriteDeleteMode = it },
                                userSection = if (isUserLanding) {
                                    {
                                        item(key = "rec-users-head") {
                                            Column(
                                                modifier = Modifier.fillMaxWidth().padding(
                                                    top = if (history.items.isEmpty() && tagFavorites.items.isNotEmpty()) 4.dp else 0.dp,
                                                ),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                NexioText(
                                                    text = t(R.string.recommended_users),
                                                    style = NexioTheme.textStyles.body1,
                                                    color = NexioTheme.colorScheme.onSurface,
                                                    fontSize = 17.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier.padding(start = 12.dp),
                                                )
                                                NexioText(
                                                    text = t(R.string.picked_taste_tap_explore),
                                                    style = NexioTheme.textStyles.footnote1,
                                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(start = 12.dp),
                                                )
                                            }
                                        }
                                        when {
                                            shownRecUsers.isEmpty() -> stateItem(tagListState) {
                                                if (recUsersLoading || !controller.recUsersLoaded) {
                                                    LoadingNote()
                                                } else {
                                                    EmptyState(t(R.string.local_ui_0059))
                                                }
                                            }
                                            else -> {
                                                items(shownRecUsers, key = { "ru-${it.userId}" }) { user ->
                                                    UserPreviewCard(
                                                        name = user.name,
                                                        userId = user.userId,
                                                        avatarUrl = user.avatarUrl,
                                                        previews = user.previews,
                                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                                        isFollowed = user.isFollowed,
                                                        onClick = { onOpenUser(user.userId) },
                                                    )
                                                }
                                                item(key = "rec-users-tail") {
                                                    Box(
                                                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 14.dp),
                                                        contentAlignment = Alignment.Center,
                                                    ) {
                                                        if (recUsersEnd) {
                                                            NexioText(
                                                                text = t(R.string.local_ui_0031),
                                                                fontSize = 14.sp,
                                                                color = NexioTheme.colorScheme.onSurfaceVariant,
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else null,
                            )
                        }

                        SearchSession.searchType == 1 && AuthManager.isLoggedIn -> {
                            val topicArtists = remember(SearchSession.topicArtists, muteVersion) {
                                SearchSession.topicArtists.filterNot { MuteStore.hiddenUser(it.id) }
                            }
                            if (users.isEmpty() && topicArtists.isEmpty()) {
                                ScrollablePageState(behavior = scrollBehavior, padding = statePadding) {
                                    EmptyState(t(R.string.local_ui_0085))
                                }
                            } else {
                                LazyColumn(
                                    state = userListState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .scrollEdge(userListState, scrollBehavior)
                                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = topInset + 8.dp,
                                        bottom = 60.dp,
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    if (topicArtists.isNotEmpty()) {
                                        item(key = "topic-artists-head") {
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                NexioText(
                                                    text = t(R.string.theme_artists),
                                                    style = NexioTheme.textStyles.headline2,
                                                    color = NexioTheme.colorScheme.onSurface,
                                                )
                                                NexioText(
                                                    text = t(R.string.theme_artists_summary),
                                                    style = NexioTheme.textStyles.footnote1,
                                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        items(topicArtists, key = { "ta-${it.id}" }) { artist ->
                                            UserPreviewCard(
                                                name = artist.name,
                                                userId = artist.id,
                                                avatarUrl = artist.avatar,
                                                previews = artist.samples.mapNotNull { work ->
                                                    val url = work.url?.takeIf { it.isNotBlank() }
                                                        ?: work.originalUrl?.takeIf { it.isNotBlank() }
                                                    url?.let { UserPreviewThumb(url = it) }
                                                },
                                                isFollowed = null,
                                                onClick = { onOpenUser(artist.id) },
                                            )
                                        }
                                    }
                                    if (users.isNotEmpty() && topicArtists.isNotEmpty()) {
                                        item(key = "users-head") {
                                            NexioText(
                                                text = t(R.string.artist),
                                                style = NexioTheme.textStyles.headline2,
                                                color = NexioTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                    items(users, key = { "u-${it.userId}" }) { user ->
                                        // 照「关注的作者」页：头像 + 名字 + UID + 最多 3 张作品预览，整卡进画师主页
                                        UserPreviewCard(
                                            name = user.name,
                                            userId = user.userId,
                                            avatarUrl = user.avatarUrl,
                                            previews = user.previews,
                                            isFollowed = user.isFollowed,
                                            onClick = { onOpenUser(user.userId) },
                                        )
                                    }
                                }
                            }
                        }

                        SearchSession.searchType == 2 -> {
                            val novelEndText = when {
                                sortMode == 0 && AuthManager.isLoggedIn -> when {
                                    SearchSession.borrowPaginationEnded -> t(R.string.search_session_expired)
                                    AuthManager.isPremium || SearchSession.usedBorrow -> t(R.string.all_popularity_results_loaded)
                                    !AuthManager.premiumKnown -> t(R.string.membership_unknown_preview)
                                    else -> t(R.string.top_30_popular_novels_loaded)
                                }
                                sortMode == 1 -> t(R.string.reached_end_newest_first)
                                sortMode == 2 -> t(R.string.reached_end_oldest_first)
                                else -> t(R.string.local_ui_0031)
                            }
                            if (novels.isEmpty()) {
                                ScrollablePageState(behavior = scrollBehavior, padding = statePadding) {
                                    EmptyState(
                                        text = when {
                                            SearchSession.novels.isNotEmpty() -> t(R.string.local_ui_0133)
                                            else -> t(R.string.local_ui_0084)
                                        },
                                        action = continueSearch,
                                    )
                                }
                            } else {
                                LazyColumn(
                                    state = novelListState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .scrollEdge(novelListState, scrollBehavior)
                                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                                        .followLoadMore(
                                            enabled = SearchSession.searched && novels.isNotEmpty() &&
                                                !SearchSession.endReached && SearchSession.error == null,
                                            loading = loadingMore,
                                            onLoadMore = ::loadMore,
                                            resetKey = listOf(SearchSession.lastQuery, SearchSession.searchType),
                                        ),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = topInset + 8.dp,
                                        bottom = 60.dp,
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    SearchSession.borrowFallbackNotice?.let { notice ->
                                        item(key = "novel-borrow-notice") { BorrowFallbackNotice(notice) }
                                    }
                                    items(novels, key = { "n-${it.id}" }) { novel ->
                                        NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
                                    }
                                    item(key = "novel-tail") {
                                        SearchResultTail(
                                            loadingMore = loadingMore,
                                            endReached = SearchSession.endReached,
                                            endText = novelEndText,
                                            failed = loadMoreFailed,
                                            onLoadMore = { loadMore() },
                                        )
                                    }
                                }
                            }
                        }

                        shown.isEmpty() -> ScrollablePageState(behavior = scrollBehavior, padding = statePadding) {
                            val hidden = SearchSession.results.isNotEmpty()
                            val filtered = AppSettings.minBookmarks > 0 || AppSettings.minViews > 0
                            EmptyState(
                                text = when {
                                    hidden -> t(R.string.local_ui_0133)
                                    filtered -> t(R.string.local_ui_0086)
                                    else -> t(R.string.local_ui_0082)
                                },
                                detail = when {
                                    hidden || !filtered -> null
                                    AppSettings.searchSort != 0 -> t(R.string.local_ui_0104)
                                    else -> t(R.string.local_ui_0105)
                                },
                                action = continueSearch,
                            )
                        }

                        else -> {
                            val columns = searchGridColumns(AppSettings.gridColumns, isPhoneLandscape)
                            val endText = when {
                                !AuthManager.isLoggedIn -> t(R.string.local_ui_0031)
                                sortMode == 1 -> t(R.string.reached_end_newest_first)
                                sortMode == 2 -> t(R.string.reached_end_oldest_first)
                                SearchSession.borrowPaginationEnded -> t(R.string.search_session_expired)
                                AuthManager.isPremium || SearchSession.usedBorrow -> t(R.string.all_popularity_results_loaded)
                                !AuthManager.premiumKnown -> t(R.string.membership_unknown_top_results)
                                else -> t(R.string.top_30_popular_loaded_members)
                            }
                            if (columns <= 1) {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .scrollEdge(listState, scrollBehavior)
                                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                                        .followLoadMore(
                                            enabled = SearchSession.searched && shown.isNotEmpty() &&
                                                !SearchSession.endReached && SearchSession.error == null,
                                            loading = loadingMore,
                                            onLoadMore = ::loadMore,
                                            resetKey = listOf(SearchSession.lastQuery, SearchSession.searchType),
                                        ),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = topInset + 8.dp,
                                        bottom = 60.dp,
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    SearchSession.borrowFallbackNotice?.let { notice ->
                                        item(key = "borrow-notice") { BorrowFallbackNotice(notice) }
                                    }
                                    tagInfo?.takeIf { it.hasPixpedia && !MuteStore.hiddenTag(it.tag) }?.let { info ->
                                        item(key = "tag-info") {
                                            TagInfoCard(
                                                info = info,
                                                favorite = tagFavorites.contains(info.tag),
                                                onToggleFavorite = { tagFavorites.toggle(info.tag) },
                                                onPickTag = { tag ->
                                                    val token = SearchQuery.tagToken(tag)
                                                    SearchSession.query = token
                                                    doSearch(token)
                                                },
                                            )
                                        }
                                    }
                                    items(shown, key = { it.id }) { illust ->
                                        IllustCard(
                                            illust = illust,
                                            showRank = false,
                                            showBookmarks = true,
                                            favorites = favorites,
                                            onClick = {
                                                selection.onTap(illust) {
                                                    DetailBrowse.setList(shown)
                                                    onOpenDetail(illust)
                                                }
                                            },
                                            selectionMode = selection.editing,
                                            selected = illust.id in selection.selectedIds,
                                            onLongClick = { selection.onLongPress(illust) },
                                        )
                                    }
                                    item(key = "tail") {
                                        SearchResultTail(
                                            loadingMore = loadingMore,
                                            endReached = SearchSession.endReached,
                                            endText = endText,
                                            failed = loadMoreFailed,
                                            onLoadMore = { loadMore() },
                                        )
                                    }
                                }
                            } else {
                                // 多列：跟排行页同一套瀑布流，格子高度按作品原始比例
                                LazyVerticalStaggeredGrid(
                                    columns = StaggeredGridCells.Fixed(columns),
                                    state = gridState,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .scrollEdge(gridState, scrollBehavior)
                                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                                        .followLoadMore(
                                            enabled = SearchSession.searched && shown.isNotEmpty() &&
                                                !SearchSession.endReached && SearchSession.error == null,
                                            loading = loadingMore,
                                            onLoadMore = ::loadMore,
                                            resetKey = listOf(SearchSession.lastQuery, SearchSession.searchType),
                                        ),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = topInset + 8.dp,
                                        bottom = 60.dp,
                                    ),
                                    verticalItemSpacing = 10.dp,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    SearchSession.borrowFallbackNotice?.let { notice ->
                                        item(key = "borrow-notice", span = StaggeredGridItemSpan.FullLine) {
                                            BorrowFallbackNotice(notice)
                                        }
                                    }
                                    tagInfo?.takeIf { it.hasPixpedia && !MuteStore.hiddenTag(it.tag) }?.let { info ->
                                        item(key = "tag-info", span = StaggeredGridItemSpan.FullLine) {
                                            TagInfoCard(
                                                info = info,
                                                favorite = tagFavorites.contains(info.tag),
                                                onToggleFavorite = { tagFavorites.toggle(info.tag) },
                                                onPickTag = { tag ->
                                                    val token = SearchQuery.tagToken(tag)
                                                    SearchSession.query = token
                                                    doSearch(token)
                                                },
                                            )
                                        }
                                    }
                                    items(shown, key = { it.id }) { illust ->
                                        IllustTile(
                                            illust = illust,
                                            gridState = gridState,
                                            favorites = favorites,
                                            onClick = {
                                                selection.onTap(illust) {
                                                    DetailBrowse.setList(shown)
                                                    onOpenDetail(illust)
                                                }
                                            },
                                            selectionMode = selection.editing,
                                            selected = illust.id in selection.selectedIds,
                                            onLongClick = { selection.onLongPress(illust) },
                                        )
                                    }
                                    item(key = "tail", span = StaggeredGridItemSpan.FullLine) {
                                        SearchResultTail(
                                            loadingMore = loadingMore,
                                            endReached = SearchSession.endReached,
                                            endText = endText,
                                            failed = loadMoreFailed,
                                            onLoadMore = { loadMore() },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
        )
    }
}
