package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Check
import com.haooz.nexioui.icon.basic.Close
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.searchbar.InputField
import com.haooz.nexioui.searchbar.SearchBar
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.haooz.softglass.shape.ContinuousCapsule
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.PixivUser
import com.nexio.pixiv.data.RecommendedTag
import com.nexio.pixiv.data.SearchHistory
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.StateCard
import com.nexio.pixiv.ui.components.TagTile
import kotlinx.coroutines.launch

private val BookmarkFilters = listOf(
    0 to "不限",
    500 to "500+",
    1000 to "1000+",
    5000 to "5000+",
    10000 to "1万+",
    50000 to "5万+",
)

private val ViewFilters = listOf(
    0 to "不限",
    1000 to "1000+",
    5000 to "5000+",
    10000 to "1万+",
    100000 to "10万+",
)

private val FallbackTags = listOf(
    "初音ミク", "オリジナル", "ブルーアーカイブ", "原神",
    "Fate/GrandOrder", "女の子", "背景", "立ち絵",
)

/**
 * 搜索页状态放在外面：详情页会把二级页盖住，回来时页面会重建，
 * 用 remember 存的话搜索词和结果都会丢。
 */
private object SearchSession {
    var query by mutableStateOf("")
    var lastQuery by mutableStateOf("")
    var searched by mutableStateOf(false)
    var results by mutableStateOf<List<Illust>>(emptyList())
    var users by mutableStateOf<List<PixivUser>>(emptyList())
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
        error = null
        page = 1
        endReached = false
    }
}

/** 搜索页：类型 + 排序 + 筛选面板 + 标签墙 + 滚动加载。 */
@Composable
fun SearchScreen(
    onBack: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 搜索页没有折叠顶栏，页内搜索框 / 分段控件 / 结果列表是一个整体；
    // 整页放 headerOverlay（采样层外）采 content 层的页底色，控件不会采到自己所在的层
    // （层内控件采这层 = 录制层画进自己 → RenderNode 无限递归闪退）。
    DetailPageBackdrop(
        modifier = modifier,
        overlayTopBar = false,
        content = { _, _ -> },
        overlay = { _, _ -> },
        headerOverlay = { _, backdrop ->
            // 下拉 / 底部弹层要挂在 Scaffold 的弹层宿主里；二级页在根 Scaffold 之外，得自带一个。
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                popupHost = { NexioPopupHost() },
            ) {
                SearchContent(backdrop = backdrop, onBack = onBack, onOpenDetail = onOpenDetail)
            }
        },
    )
}

@Composable
private fun SearchContent(
    backdrop: GlassBackdrop,
    onBack: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { PixivRepository() }
    val history = remember { SearchHistory(context.applicationContext) }
    val focus = LocalFocusManager.current

    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(true) }
    var showFilter by remember { mutableStateOf(false) }
    var tags by remember { mutableStateOf<List<RecommendedTag>>(emptyList()) }
    val listState = rememberLazyListState()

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

    LaunchedEffect(AuthManager.isLoggedIn) {
        tags = if (AuthManager.isLoggedIn) {
            runCatching { repository.recommendedTags(8) }.getOrDefault(emptyList())
        } else {
            // 未登录没有官方标签接口，用固定标签各取一张搜索结果首图当缩略图
            runCatching { repository.fallbackTags(8) }.getOrElse {
                FallbackTags.map { RecommendedTag(it, "", 0) }
            }
        }
    }

    fun doSearch(word: String) {
        val w = word.trim()
        if (w.isEmpty() || loading) return
        focus.clearFocus()
        SearchSession.query = word
        SearchSession.error = null
        val wantUser = SearchSession.searchType == 1 && AuthManager.isLoggedIn
        // 纯数字且够长：当作作品 PID，直接开详情页（画师模式不拦）
        if (!wantUser && w.length >= 6 && w.all { it.isDigit() }) {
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
        scope.launch {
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

    Column(modifier = modifier.fillMaxSize()) {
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

        if (AuthManager.isLoggedIn) {
            // 搜索类型：作品 / 画师
            SegmentedControl(
                options = listOf("作品", "画师"),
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

        when {
            loading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            SearchSession.error != null -> Box(
                modifier = Modifier.fillMaxSize().padding(24.dp),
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
                onPickTag = { tag ->
                    SearchSession.query = tag
                    doSearch(tag)
                },
            )

            SearchSession.searchType == 1 && AuthManager.isLoggedIn -> {
                if (SearchSession.users.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        StateCard(text = "没有找到相关画师")
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(SearchSession.users, key = { "u-${it.userId}" }) { user ->
                            UserRow(user = user)
                        }
                    }
                }
            }

            SearchSession.results.isEmpty() -> Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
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

            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(SearchSession.results, key = { it.id }) { illust ->
                    IllustCard(
                        illust = illust,
                        showRank = false,
                        showBookmarks = true,
                        onClick = { onOpenDetail(illust) },
                    )
                }
                if (loadingMore) {
                    item(key = "loading-more") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) { CircularProgressIndicator() }
                    }
                } else if (!SearchSession.endReached) {
                    item(key = "load-more") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            FlatTextButton(text = "加载更多", onClick = { loadMore() })
                        }
                    }
                } else if (SearchSession.endReached) {
                    item(key = "end") {
                        NexioText(
                            text = when {
                                !AuthManager.isLoggedIn -> "到底啦"
                                sortMode == 1 -> "已按最新排序加载到底"
                                AuthManager.isPremium -> "已加载全部热度结果"
                                else -> "热度前 30 条已加载完 · 会员可看全部"
                            },
                            style = NexioTheme.textStyles.footnote2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                        )
                    }
                }
            }
        }
    }

    if (showFilter) {
        var pendingBookmarks by remember { mutableIntStateOf(AppSettings.minBookmarks) }
        var pendingViews by remember { mutableIntStateOf(AppSettings.minViews) }
        BlurBottomSheet(
            show = showFilter,
            title = "筛选",
            onDismissRequest = { showFilter = false },
            liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 40.dp, bottom = 40.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 选项区最多占 240dp，多了内部滚动；按钮永远在它下面
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SmallTitle(text = "最低收藏数")
                    FilterChipRows(
                        options = BookmarkFilters,
                        selected = pendingBookmarks,
                        onSelect = { pendingBookmarks = it },
                    )
                    Spacer(Modifier.size(4.dp))
                    SmallTitle(text = "最低浏览量")
                    FilterChipRows(
                        options = ViewFilters,
                        selected = pendingViews,
                        onSelect = { pendingViews = it },
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FlatTextButton(
                        text = "重置",
                        onClick = {
                            pendingBookmarks = 0
                            pendingViews = 0
                        },
                        modifier = Modifier.weight(1f),
                    )
                    FlatTextButton(
                        text = "应用",
                        onClick = {
                            AppSettings.updateMinBookmarks(pendingBookmarks)
                            AppSettings.updateMinViews(pendingViews)
                            showFilter = false
                            if (SearchSession.searched && SearchSession.lastQuery.isNotBlank()) {
                                doSearch(SearchSession.lastQuery)
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** 筛选选项：竖排单选行（miuix 设置行风格），行高压紧，靠滚动区限高。 */
@Composable
private fun FilterChipRows(
    options: List<Pair<Int, String>>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
        Column(modifier = Modifier.padding(vertical = 2.dp)) {
            options.forEach { (value, label) ->
                com.haooz.nexioui.basiccomponent.BasicComponent(
                    title = label,
                    onClick = { onSelect(value) },
                    role = androidx.compose.ui.semantics.Role.RadioButton,
                    // 默认 insideMargin 太高，压到 6dp 才能一屏放下两组
                    insideMargin = PaddingValues(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                    endActions = {
                        if (value == selected) {
                            Icon(
                                imageVector = NexioIcons.Basic.Check,
                                contentDescription = "已选",
                                tint = NexioTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                )
            }
        }
    }
}

/** 标签墙：四列两行，每列上下两格高度互补，整块上下边缘齐平但仍不对称。 */
@Composable
private fun TagWall(
    tags: List<RecommendedTag>,
    history: SearchHistory,
    onPickTag: (String) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (tags.isNotEmpty()) {
            item(key = "tag-head") {
                SmallTitle(
                    text = if (AuthManager.isLoggedIn) "热门标签" else "推荐标签",
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            tags.chunked(8).forEachIndexed { band, chunk ->
                item(key = "tag-band-$band") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        repeat(4) { col ->
                            val top = chunk.getOrNull(col)
                            val bottom = chunk.getOrNull(col + 4)
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                top?.let { tag ->
                                    TagTile(
                                        tag = tag.tag,
                                        thumbUrl = tag.thumbUrl,
                                        bookmarkCount = tag.bookmarkCount,
                                        aspectRatio = 1f / tagTopFraction(col),
                                        onClick = { onPickTag(tag.tag) },
                                    )
                                }
                                bottom?.let { tag ->
                                    TagTile(
                                        tag = tag.tag,
                                        thumbUrl = tag.thumbUrl,
                                        bookmarkCount = tag.bookmarkCount,
                                        aspectRatio = 1f / (TagBlockFraction - tagTopFraction(col)),
                                        onClick = { onPickTag(tag.tag) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (history.items.isNotEmpty()) {
            item(key = "history-head") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SmallTitle(text = "搜索历史", modifier = Modifier.weight(1f))
                    FlatTextButton(text = "清空", onClick = { history.clear() })
                }
            }
            items(history.items, key = { "h-$it" }) { word ->
                Card(onClick = { onPickTag(word) }, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NexioText(
                            text = word,
                            style = NexioTheme.textStyles.footnote1,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                        FlatIconButton(
                            onClick = { history.remove(word) },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = NexioIcons.Basic.Close,
                                contentDescription = "删除这条历史",
                                tint = NexioTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 每列两格加起来的高度（单位：列宽），各列相同 → 整块上下边缘齐平。 */
private const val TagBlockFraction = 1.8f

/** 每列上格占的高度比例，互为错落。 */
private fun tagTopFraction(column: Int): Float = when (column % 4) {
    0 -> 0.86f
    1 -> 0.94f
    2 -> 0.82f
    else -> 0.90f
}

/** 画师行：头像 + 名字 + UID，点击去 pixiv 主页。 */
@Composable
private fun UserRow(user: PixivUser, modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    Card(
        onClick = { runCatching { uriHandler.openUri(user.profileUrl) } },
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(NexioTheme.colorScheme.primary.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                NexioText(
                    text = user.name.take(1),
                    fontSize = 16.sp,
                    color = NexioTheme.colorScheme.primary,
                )
                if (user.avatarUrl.isNotEmpty()) {
                    AsyncImage(
                        model = user.avatarUrl,
                        contentDescription = user.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                NexioText(
                    text = user.name,
                    style = NexioTheme.textStyles.footnote1,
                    maxLines = 1,
                )
                NexioText(
                    text = "UID ${user.userId}",
                    style = NexioTheme.textStyles.footnote2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
