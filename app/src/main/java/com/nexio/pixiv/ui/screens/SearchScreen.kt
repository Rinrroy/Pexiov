package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheetTablet
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Close
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.searchbar.InputField
import com.haooz.nexioui.searchbar.SearchBar
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.window.isTabletWidth
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.PixivUser
import com.nexio.pixiv.data.RecommendedTag
import com.nexio.pixiv.data.SearchHistory
import com.nexio.pixiv.ui.components.AuthorRow
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.NovelCard
import com.nexio.pixiv.ui.components.StateCard
import com.nexio.pixiv.ui.components.TagInfoCard
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import kotlinx.coroutines.launch

private val FallbackTags = listOf(
    "初音ミク",
    "オリジナル",
    "ブルーアーカイブ",
    "原神",
    "Fate/GrandOrder",
    "女の子",
    "背景",
    "立ち絵",
)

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
    var results by mutableStateOf<List<Illust>>(emptyList())
    var users by mutableStateOf<List<PixivUser>>(emptyList())
    /** 小说搜索结果（searchType == 2）。 */
    var novels by mutableStateOf<List<Novel>>(emptyList())
    var page by mutableIntStateOf(1)
    var endReached by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    /** 0 作品 / 1 画师。 */
    var searchType by mutableIntStateOf(0)

    fun resetResults() {
        searched = false
        lastQuery = ""
        results = emptyList()
        users = emptyList()
        novels = emptyList()
        error = null
        page = 1
        endReached = false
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
    onOpenNovel: (Novel) -> Unit = {},
    /** 点画师行进应用内画师主页（不再甩到浏览器）。 */
    onOpenUser: (Long) -> Unit = {},
    /** 结果卡片左上角的收藏按钮；null 时不显示。 */
    favorites: com.nexio.pixiv.data.FavoritesStore? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { PixivRepository() }
    val history = remember { SearchHistory(context.applicationContext) }
    val focus = LocalFocusManager.current
    val density = LocalDensity.current

    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(true) }
    var showFilter by remember { mutableStateOf(false) }
    var tags by remember { mutableStateOf<List<RecommendedTag>>(emptyList()) }
    // 标签墙一屏放 8 个，「显示更多」再拉一批
    var tagLimit by remember { mutableIntStateOf(8) }
    /** 当前搜索词的标签信息（pixpedia 词条），没有词条为 null。 */
    var tagInfo by remember { mutableStateOf<com.nexio.pixiv.data.TagInfo?>(null) }
    var tagLoading by remember { mutableStateOf(false) }
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val tagListState = rememberLazyListState()
    val userListState = rememberLazyListState()
    val novelListState = rememberLazyListState()

    // 退出搜索页就清空，回主页面后不需要保留搜索词
    DisposableEffect(Unit) {
        onDispose {
            SearchSession.query = ""
            SearchSession.resetResults()
        }
    }

    val sortMode = AppSettings.searchSort
    val activeFilters = (if (AppSettings.minBookmarks > 0) 1 else 0) +
        (if (AppSettings.minViews > 0) 1 else 0)

    LaunchedEffect(AuthManager.isLoggedIn, tagLimit) {
        if (tags.isEmpty()) tagLoading = true
        tags = if (AuthManager.isLoggedIn) {
            runCatching { repository.recommendedTags(tagLimit) }.getOrDefault(emptyList())
        } else {
            // 未登录没有官方标签接口，用固定标签各取一张搜索结果首图当缩略图
            runCatching { repository.fallbackTags(tagLimit) }.getOrElse {
                FallbackTags.map { RecommendedTag(it, "", 0) }
            }
        }
        tagLoading = false
    }

    fun doSearch(word: String) {
        val w = word.trim()
        if (w.isEmpty() || loading) return
        focus.clearFocus()
        SearchSession.query = word
        SearchSession.error = null
        // 单词搜索时顺手拉一下标签词条；多词表达式没有对应标签
        tagInfo = null
        if (!w.contains(" ") && w.length <= 40) {
            scope.launch { tagInfo = runCatching { repository.tagInfo(w) }.getOrNull() }
        }
        val wantUser = SearchSession.searchType == 1 && AuthManager.isLoggedIn
        val wantNovel = SearchSession.searchType == 2
        // 纯数字且够长：当作作品 PID，直接开详情页（画师模式不拦）
        if (!wantUser && !wantNovel && w.length >= 6 && w.all { it.isDigit() }) {
            loading = true
            scope.launch {
                val illust = repository.illustDetail(w.toLongOrNull() ?: 0L)
                loading = false
                if (illust != null) onOpenDetail(illust) else SearchSession.error = "没找到 PID $w 的作品"
            }
            return
        }
        history.add(w)
        SearchSession.lastQuery = w
        loading = true
        SearchSession.searched = true
        SearchSession.page = 1
        SearchSession.endReached = false
        SearchSession.users = emptyList()
        SearchSession.results = emptyList()
        SearchSession.novels = emptyList()
        scope.launch {
            // 小说走独立接口，没有排序 / 收藏数筛选
            if (wantNovel) {
                runCatching { repository.searchNovels(w) }
                    .onSuccess { SearchSession.novels = it }
                    .onFailure { SearchSession.error = ErrorText.of(it) }
                loading = false
                return@launch
            }
            // 现读设置：刚点完排序时组合还没重组，读旧值会导致要点两下
            val popular = AppSettings.searchSort == 0
            val minBookmarks = if (AuthManager.isLoggedIn) AppSettings.minBookmarks else 0
            val minViews = if (AuthManager.isLoggedIn) AppSettings.minViews else 0
            if (wantUser) {
                val found = runCatching { repository.searchUsers(w) }
                    .onFailure { SearchSession.error = ErrorText.of(it) }
                    .getOrDefault(emptyList())
                SearchSession.users = found
                if (found.isNotEmpty()) SearchSession.users = repository.fillUserAvatars(found)
            } else {
                runCatching {
                    repository.searchFiltered(
                        query = w,
                        startPage = 1,
                        popular = popular,
                        minBookmarks = minBookmarks,
                        minViews = minViews,
                    )
                }.onSuccess { batch ->
                    SearchSession.results = batch.items
                    SearchSession.page = batch.nextPage
                    SearchSession.endReached = batch.endReached
                }.onFailure { SearchSession.error = ErrorText.of(it) }
            }
            loading = false
        }
    }

    // 从排行页点热门标签进来：自动按这个标签搜（热度已在跳转前切好）
    LaunchedEffect(Unit) {
        SearchSession.pendingQuery?.let { pending ->
            SearchSession.pendingQuery = null
            SearchSession.query = pending
            doSearch(pending)
        }
    }

    // 搜完就把光标收掉，文字保留
    LaunchedEffect(SearchSession.searched, SearchSession.lastQuery) {
        if (SearchSession.searched) {
            expanded = true
            focus.clearFocus()
        }
    }

    fun loadMore() {
        if (loading || loadingMore || !SearchSession.searched ||
            SearchSession.endReached || SearchSession.error != null
        ) return
        loadingMore = true
        scope.launch {
            runCatching {
                repository.searchFiltered(
                    query = SearchSession.lastQuery,
                    startPage = SearchSession.page,
                    popular = AppSettings.searchSort == 0,
                    minBookmarks = if (AuthManager.isLoggedIn) AppSettings.minBookmarks else 0,
                    minViews = if (AuthManager.isLoggedIn) AppSettings.minViews else 0,
                )
            }.onSuccess { batch ->
                val seen = SearchSession.results.map { it.id }.toHashSet()
                SearchSession.results =
                    SearchSession.results + batch.items.filter { seen.add(it.id) }
                SearchSession.page = batch.nextPage
                // 筛选后一页可能全被滤掉：没新增又没到底就再往后挪一段
                if (batch.endReached) SearchSession.endReached = true
            }
            loadingMore = false
        }
    }

    LaunchedEffect(listState, SearchSession.searched) {
        snapshotFlow {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && last >= total - 3
        }.collect { nearEnd ->
            if (nearEnd) loadMore()
        }
    }

    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val headerHeight = with(density) { headerHeightPx.toDp() }
    val topInset = statusBar + headerHeight

    // 采样层结构指纹：搜索态 / 结果 / 标签 / 登录态 / 搜索类型变化时补录一帧
    val recordKey = remember(
        SearchSession.searched,
        SearchSession.lastQuery,
        SearchSession.results.size,
        SearchSession.users.size,
        SearchSession.error,
        SearchSession.searchType,
        tags.size,
        AuthManager.isLoggedIn,
    ) {
        listOf(
            SearchSession.searched,
            SearchSession.lastQuery,
            SearchSession.results.size,
            SearchSession.users.size,
            SearchSession.error,
            SearchSession.searchType,
            tags.size,
            AuthManager.isLoggedIn,
        )
    }
    // 顶栏渐进模糊补录指纹：滚动开始/结束或结果变化时自增，糊层才会重建采样
    val resampleEpoch = remember { mutableIntStateOf(0) }
    LaunchedEffect(
        listState.isScrollInProgress,
        tagListState.isScrollInProgress,
        userListState.isScrollInProgress,
        SearchSession.searched,
        SearchSession.results.size,
        SearchSession.users.size,
        SearchSession.searchType,
        SearchSession.error,
        tags.size,
    ) {
        resampleEpoch.intValue++
    }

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
            recordKey = recordKey,
            overlayTopBar = false,
            headerBlur = { scrollBehavior, backdrop ->
                // 顶栏渐进模糊：采搜索页内容层，位于头部玻璃控件之下，只糊穿过的列表内容
                ProgressiveBlurTopBar(
                    backdrop = backdrop,
                    height = statusBar + headerHeight + 20.dp,
                    tintIntensity = 0.14f,
                    resampleKey = resampleEpoch.intValue,
                    sampleTrack = {
                        scrollBehavior.edge.scrolledPx + scrollBehavior.edge.overScrollPx
                    },
                    edgeFadeStart = 0.86f,
                    modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                ) {}
            },
            content = { scrollBehavior, _ ->
                when {
                    loading -> Box(
                        modifier = Modifier.fillMaxSize().padding(top = topInset),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }

                    SearchSession.error != null -> Box(
                        modifier = Modifier.fillMaxSize().padding(top = topInset).padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            StateCard(text = SearchSession.error ?: "搜索失败")
                            FlatTextButton(
                                text = "再试一次",
                                onClick = {
                                    val retry = SearchSession.lastQuery.ifBlank { SearchSession.query }
                                    if (retry.isNotBlank()) doSearch(retry)
                                },
                            )
                        }
                    }

                    !SearchSession.searched -> TagWall(
                        tags = tags,
                        history = history,
                        onShowMore = if (tags.size < 24) {
                            { tagLimit = 24 }
                        } else {
                            null
                        },
                        showMoreBusy = tagLoading,
                        onPickTag = { tag ->
                            SearchSession.query = tag
                            // 标签墙给的都是热门标签，点进来默认按热度看高人气作品
                            if (AppSettings.searchSort != 0) AppSettings.updateSearchSort(0)
                            doSearch(tag)
                        },
                        state = tagListState,
                        modifier = Modifier
                            .fillMaxSize()
                            .scrollEdge(tagListState, scrollBehavior)
                            .nestedScroll(scrollBehavior.nestedScrollConnection),
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = topInset + 8.dp,
                            bottom = 32.dp,
                        ),
                    )

                    SearchSession.searchType == 1 && AuthManager.isLoggedIn -> {
                        if (SearchSession.users.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize().padding(top = topInset).padding(16.dp)) {
                                StateCard(text = "没有找到相关画师")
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
                                    bottom = 32.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(SearchSession.users, key = { "u-${it.userId}" }) { user ->
                                    // 和插画详情 / 小说页同一套画师行：头像 + 名称 + UID + 关注，整行进画师主页
                                    Card(modifier = Modifier.fillMaxWidth()) {
                                        AuthorRow(
                                            userName = user.name,
                                            userId = user.userId,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            onOpenUser = onOpenUser,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    SearchSession.searchType == 2 -> {
                        if (SearchSession.novels.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize().padding(top = topInset).padding(16.dp),
                            ) {
                                StateCard(text = "没有找到相关小说")
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scrollEdge(novelListState, scrollBehavior)
                                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = topInset + 8.dp,
                                    bottom = 32.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(SearchSession.novels, key = { "n-${it.id}" }) { novel ->
                                    NovelCard(novel = novel, onClick = { onOpenNovel(novel) })
                                }
                            }
                        }
                    }

                    SearchSession.results.isEmpty() -> Column(
                        modifier = Modifier.fillMaxSize().padding(top = topInset).padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        StateCard(
                            text = when {
                                AppSettings.minBookmarks > 0 || AppSettings.minViews > 0 -> {
                                    if (AppSettings.searchSort == 1) {
                                        "按最新里很少有这么高门槛的作品，换热度或放宽筛选试试"
                                    } else {
                                        "没有满足筛选条件的作品，试试放宽门槛"
                                    }
                                }
                                else -> "没有找到相关作品"
                            },
                        )
                        if (!SearchSession.endReached) {
                            FlatTextButton(
                                text = if (loadingMore) "继续查找中…" else "继续往后找",
                                onClick = { loadMore() },
                            )
                        }
                    }

                    else -> {
                        val columns = AppSettings.gridColumns
                        val endText = when {
                            !AuthManager.isLoggedIn -> "到底啦"
                            sortMode == 1 -> "已按最新排序加载到底"
                            AuthManager.isPremium -> "已加载全部热度结果"
                            else -> "热度前 30 条已加载完 · 会员可看全部"
                        }
                        if (columns <= 1) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scrollEdge(listState, scrollBehavior)
                                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = topInset + 8.dp,
                                    bottom = 32.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                tagInfo?.takeIf { it.hasPixpedia }?.let { info ->
                                    item(key = "tag-info") { TagInfoCard(info) }
                                }
                                items(SearchSession.results, key = { it.id }) { illust ->
                                    IllustCard(
                                        illust = illust,
                                        showRank = false,
                                        showBookmarks = true,
                                        onClick = { onOpenDetail(illust) },
                                    )
                                }
                                item(key = "tail") {
                                    SearchResultTail(
                                        loadingMore = loadingMore,
                                        endReached = SearchSession.endReached,
                                        endText = endText,
                                        onLoadMore = { loadMore() },
                                    )
                                }
                            }
                        } else {
                            // 多列：跟排行页同一套瀑布流，格子高度按作品原始比例
                            val gridState = rememberLazyStaggeredGridState()
                            LazyVerticalStaggeredGrid(
                                columns = StaggeredGridCells.Fixed(columns),
                                state = gridState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scrollEdge(gridState, scrollBehavior)
                                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = topInset + 8.dp,
                                    bottom = 32.dp,
                                ),
                                verticalItemSpacing = 10.dp,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                tagInfo?.takeIf { it.hasPixpedia }?.let { info ->
                                    item(key = "tag-info", span = StaggeredGridItemSpan.FullLine) {
                                        TagInfoCard(info)
                                    }
                                }
                                items(SearchSession.results, key = { it.id }) { illust ->
                                    IllustTile(
                                        illust = illust,
                                        favorites = favorites,
                                        onClick = { onOpenDetail(illust) },
                                    )
                                }
                                item(key = "tail", span = StaggeredGridItemSpan.FullLine) {
                                    SearchResultTail(
                                        loadingMore = loadingMore,
                                        endReached = SearchSession.endReached,
                                        endText = endText,
                                        onLoadMore = { loadMore() },
                                    )
                                }
                            }
                        }
                    }
                }
            },
            overlay = { _, _ -> },
            headerOverlay = { _, backdrop ->
                // 顶栏不加实底：用一条渐进模糊垫在控件后面，穿过的内容被糊掉，就不会和
                // 「热度 / 最新 / 筛选」叠字；模糊高度跟着 header 实测高度走。
                val headerDp = with(density) { headerHeightPx.toDp() }
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (headerHeightPx > 0) {
                        ProgressiveBlurTopBar(
                            backdrop = backdrop,
                            height = headerDp,
                            tintIntensity = 0.06f,
                            blurAlpha = 1f,
                            maskAlpha = { 1f },
                            modifier = Modifier.matchParentSize(),
                        ) {}
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { headerHeightPx = it.height },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FlatIconButton(onClick = onBack) {
                                Icon(
                                    imageVector = NexioIcons.ChevronBackward,
                                    contentDescription = "返回",
                                    tint = NexioTheme.colorScheme.onSurface,
                                )
                            }
                            SearchBar(
                                inputField = {
                                    InputField(
                                        query = SearchSession.query,
                                        onQueryChange = { text ->
                                            // SearchBar 收起时会主动清空输入，别让它把保存的词也抹掉
                                            if (!(text.isEmpty() && !expanded)) {
                                                SearchSession.query = text
                                            }
                                        },
                                        onSearch = { doSearch(it) },
                                        expanded = expanded,
                                        onExpandedChange = { expanded = it },
                                        label = "标签 / PID / 画师名",
                                        backdrop = backdrop,
                                    )
                                },
                                onExpandedChange = { expanded = it },
                                expanded = expanded,
                                actionIcon = NexioIcons.Basic.Close,
                                onActionClick = {
                                    SearchSession.query = ""
                                    SearchSession.resetResults()
                                    focus.clearFocus()
                                },
                                backdrop = backdrop,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        run {
                            // 搜索类型：作品 / 画师 / 小说（小说搜索网页即可用，不需要登录）
                            SegmentedControl(
                                options = listOf("作品", "画师", "小说"),
                                selectedIndex = SearchSession.searchType,
                                selectOnPress = true,
                                onSelect = { index ->
                                    if (index != SearchSession.searchType) {
                                        SearchSession.searchType = index
                                        if (SearchSession.searched && SearchSession.lastQuery.isNotBlank()) {
                                            doSearch(SearchSession.lastQuery)
                                        }
                                    }
                                },
                                backdrop = backdrop,
                                surfaceAlpha = AppMaterialSettings.segmentedGlassAlpha(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                            )
                        }

                        if (AuthManager.isLoggedIn && SearchSession.searchType == 0) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                SegmentedControl(
                                    options = listOf("热度", "最新"),
                                    selectedIndex = sortMode,
                                    selectOnPress = true,
                                    onSelect = { index ->
                                        AppSettings.updateSearchSort(index)
                                        if (SearchSession.searched && SearchSession.lastQuery.isNotBlank()) {
                                            doSearch(SearchSession.lastQuery)
                                        }
                                    },
                                    backdrop = backdrop,
                                    surfaceAlpha = AppMaterialSettings.segmentedGlassAlpha(),
                                    modifier = Modifier.weight(1f),
                                )
                                FlatTextButton(
                                    text = if (activeFilters > 0) "筛选 $activeFilters" else "筛选",
                                    onClick = { showFilter = true },
                                )
                            }
                        } else if (!AuthManager.isLoggedIn) {
                            NexioText(
                                text = "未登录 · 网页接口只按最新排序，登录后可筛选",
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                            )
                        }
                    }
                }

                // 筛选弹层：玻璃采样层直接用搜索页自己的 contentBackdrop（不再经根部主页采样层），
                // 平板走居中弹窗版式，手机走底部弹层版式；随选项变化补录采样帧。
                var pendingBookmarks by remember { mutableIntStateOf(AppSettings.minBookmarks) }
                var pendingViews by remember { mutableIntStateOf(AppSettings.minViews) }
                LaunchedEffect(showFilter) {
                    if (showFilter) {
                        pendingBookmarks = AppSettings.minBookmarks
                        pendingViews = AppSettings.minViews
                    }
                }
                val filterScroll = rememberScrollState()
                val sheetRecordKey = remember(pendingBookmarks, pendingViews) {
                    listOf(pendingBookmarks, pendingViews)
                }
                val applyFilters: () -> Unit = {
                    AppSettings.updateMinBookmarks(pendingBookmarks)
                    AppSettings.updateMinViews(pendingViews)
                    showFilter = false
                    if (SearchSession.searched && SearchSession.lastQuery.isNotBlank()) {
                        doSearch(SearchSession.lastQuery)
                    }
                }
                if (isTabletWidth()) {
                    BlurBottomSheetTablet(
                        show = showFilter,
                        title = "筛选",
                        liquidGlassBackdrop = backdrop,
                        dimBackground = true,
                        isBottomAligned = true,
                        onDismissRequest = { showFilter = false },
                        contentRecordKey = sheetRecordKey,
                        contentMustRecord = { filterScroll.isScrollInProgress },
                    ) {
                        FilterSheetBody(
                            pendingBookmarks = pendingBookmarks,
                            pendingViews = pendingViews,
                            onBookmarks = { pendingBookmarks = it },
                            onViews = { pendingViews = it },
                            onReset = {
                                pendingBookmarks = 0
                                pendingViews = 0
                            },
                            onApply = applyFilters,
                            scrollState = filterScroll,
                        )
                    }
                } else {
                    BlurBottomSheet(
                        show = showFilter,
                        title = "筛选",
                        liquidGlassBackdrop = backdrop,
                        dimBackground = true,
                        onDismissRequest = { showFilter = false },
                        contentRecordKey = sheetRecordKey,
                        contentMustRecord = { filterScroll.isScrollInProgress },
                    ) {
                        FilterSheetBody(
                            pendingBookmarks = pendingBookmarks,
                            pendingViews = pendingViews,
                            onBookmarks = { pendingBookmarks = it },
                            onViews = { pendingViews = it },
                            onReset = {
                                pendingBookmarks = 0
                                pendingViews = 0
                            },
                            onApply = applyFilters,
                            scrollState = filterScroll,
                        )
                    }
                }
            },
        )
    }
}

/** 搜索结果列表尾部：加载中 / 加载更多 / 到底文案，单列与多列共用。 */
@Composable
private fun SearchResultTail(
    loadingMore: Boolean,
    endReached: Boolean,
    endText: String,
    onLoadMore: () -> Unit,
) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            loadingMore -> CircularProgressIndicator()
            !endReached -> FlatTextButton(text = "加载更多", onClick = onLoadMore)
            else -> NexioText(
                text = endText,
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
            )
        }
    }
}
