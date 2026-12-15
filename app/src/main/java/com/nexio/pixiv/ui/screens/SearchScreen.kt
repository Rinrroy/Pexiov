package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OptionDropdownMenu
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Close
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.searchbar.InputField
import com.haooz.nexioui.searchbar.SearchBar
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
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

private val FallbackTags = listOf(
    "初音ミク", "オリジナル", "ブルーアーカイブ", "原神",
    "Fate/GrandOrder", "女の子", "背景", "立ち絵",
)

/** 搜索页：排序开关 + 收藏数筛选 + 四列标签墙 + 搜索历史 + 滚动加载。 */
@Composable
fun SearchScreen(
    backdrop: GlassBackdrop,
    onBack: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 下拉菜单要注册到 Scaffold 的弹层宿主；二级页在根 Scaffold 之外，得自带一个。
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) {
        SearchContent(backdrop = backdrop, onBack = onBack, onOpenDetail = onOpenDetail)
    }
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

    var query by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(true) }
    var results by remember { mutableStateOf<List<Illust>>(emptyList()) }
    var users by remember { mutableStateOf<List<PixivUser>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var searched by remember { mutableStateOf(false) }
    // 输入框会在搜索后清空，重跑筛选时要靠这个词
    var lastQuery by remember { mutableStateOf("") }
    // 0 作品 / 1 画师
    var searchType by remember { mutableIntStateOf(0) }
    var page by remember { mutableIntStateOf(1) }
    var endReached by remember { mutableStateOf(false) }
    var tags by remember { mutableStateOf<List<RecommendedTag>>(emptyList()) }
    val listState = rememberLazyListState()

    val minBookmarks = AppSettings.minBookmarks
    val sortMode = AppSettings.searchSort
    // 0 = 按收藏（服务端热度序），1 = 按最新
    val byBookmarks = sortMode == 0
    val byLatest = sortMode == 1

    // 收藏数在请求那侧就筛过了（searchFiltered），这里直接用
    val shown = results
    // 未登录没有收藏数；按最新排序时高收藏作品很稀疏，都不套筛选
    val effectiveMin = if (AuthManager.isLoggedIn && !byLatest) minBookmarks else 0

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
        error = null
        val wantUser = searchType == 1 && AuthManager.isLoggedIn
        // 纯数字且够长：当作作品 PID，直接开详情页（画师模式不拦）
        if (!wantUser && w.length >= 6 && w.all { it.isDigit() }) {
            loading = true
            scope.launch {
                val illust = repository.illustDetail(w.toLongOrNull() ?: 0L)
                loading = false
                if (illust != null) onOpenDetail(illust) else error = "没找到 PID $w 的作品"
            }
            return
        }
        history.add(w)
        lastQuery = w
        loading = true
        searched = true
        page = 1
        endReached = false
        users = emptyList()
        results = emptyList()
        scope.launch {
            if (wantUser) {
                val found = runCatching { repository.searchUsers(w) }
                    .onFailure { error = it.message ?: "画师搜索失败" }
                    .getOrDefault(emptyList())
                users = found
                if (found.isNotEmpty()) users = repository.fillUserAvatars(found)
            } else {
                runCatching {
                    repository.searchFiltered(
                        query = w,
                        startPage = 1,
                        popular = byBookmarks,
                        minBookmarks = effectiveMin,
                    )
                }.onSuccess { batch ->
                    results = batch.items
                    page = batch.nextPage
                    endReached = batch.endReached
                }.onFailure { error = it.message ?: "搜索失败" }
            }
            loading = false
        }
    }

    LaunchedEffect(listState, searched) {
        snapshotFlow {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val total = listState.layoutInfo.totalItemsCount
            total > 0 && last >= total - 3
        }.collect { nearEnd ->
            if (nearEnd && searched && !loading && !loadingMore && !endReached && error == null) {
                loadingMore = true
                runCatching {
                    repository.searchFiltered(
                        query = lastQuery,
                        startPage = page,
                        popular = byBookmarks,
                        minBookmarks = effectiveMin,
                    )
                }.onSuccess { batch ->
                    val seen = results.map { it.id }.toHashSet()
                    results = results + batch.items.filter { seen.add(it.id) }
                    page = batch.nextPage
                    if (batch.endReached) endReached = true
                }
                loadingMore = false
            }
        }
    }

    Column(modifier = modifier.fillMaxSize().statusBarsPadding()) {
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
                        query = query,
                        onQueryChange = { query = it },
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
                    expanded = false
                    query = ""
                    // 清空输入就回标签墙，别停在上一次结果里
                    searched = false
                    lastQuery = ""
                    results = emptyList()
                    users = emptyList()
                    error = null
                },
                backdrop = backdrop,
                modifier = Modifier.weight(1f),
            )
        }

        if (AuthManager.isLoggedIn) {
            // 搜索类型：作品 / 画师
            SegmentedControl(
                options = listOf("作品", "画师"),
                selectedIndex = searchType,
                onSelect = { index ->
                    if (index != searchType) {
                        searchType = index
                        if (searched && query.isNotBlank()) doSearch(query)
                    }
                },
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        if (AuthManager.isLoggedIn && searchType == 0) {
            // 排序开关：按收藏 / 按最新
            SegmentedControl(
                options = listOf("按收藏", "按最新"),
                selectedIndex = sortMode,
                onSelect = { index ->
                    AppSettings.updateSearchSort(index)
                    if (searched && lastQuery.isNotBlank()) doSearch(lastQuery)
                },
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )

            // 收藏数筛选：按收藏 / 按热度时都能用，按最新时太稀疏就不给
            if (byLatest) {
                NexioText(
                    text = "按最新排序不筛收藏数，切到按收藏可用",
                    style = NexioTheme.textStyles.footnote2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
            if (!byLatest) OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = BookmarkFilters.map { (value, label) ->
                            DropdownItem(
                                text = label,
                                selected = value == minBookmarks,
                                onClick = {
                                    AppSettings.updateMinBookmarks(value)
                                    if (searched && lastQuery.isNotBlank()) doSearch(lastQuery)
                                },
                            )
                        },
                    ),
                ),
                title = "最低收藏数",
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        } else if (!AuthManager.isLoggedIn) {
            NexioText(
                text = "未登录 · 网页接口只按最新排序，收藏数筛选要登录",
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

            error != null -> Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                StateCard(text = error ?: "搜索失败")
            }

            !searched -> TagWall(
                tags = tags,
                history = history,
                onPickTag = { tag ->
                    query = tag
                    doSearch(tag)
                },
            )

            searchType == 1 && AuthManager.isLoggedIn -> {
                if (users.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                        StateCard(text = "没有找到相关画师")
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(users, key = { "u-${it.userId}" }) { user -> UserRow(user = user) }
                    }
                }
            }

            shown.isEmpty() -> Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                StateCard(
                    text = if (effectiveMin > 0) {
                        "没有找到收藏数超过 $effectiveMin 的作品，试试放宽门槛"
                    } else {
                        "没有找到相关作品"
                    },
                )
            }

            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(shown, key = { it.id }) { illust ->
                    IllustCard(illust = illust, onClick = { onOpenDetail(illust) })
                }
                if (loadingMore) {
                    item(key = "loading-more") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            contentAlignment = Alignment.Center,
                        ) { CircularProgressIndicator() }
                    }
                } else if (endReached) {
                    item(key = "end") {
                        NexioText(
                            text = when {
                                !AuthManager.isLoggedIn -> "到底啦"
                                byLatest -> "已按最新排序加载到底"
                                AuthManager.isPremium -> "已加载全部收藏序结果"
                                else -> "收藏最高的前 30 条 · 会员可看全部"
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
