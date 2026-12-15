package com.nexio.pixiv.ui.screens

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
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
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
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

private val BookmarkFilters = listOf(
    0 to "不限",
    500 to "500+",
    5000 to "5000+",
    50000 to "5万+",
)

private val FallbackTags = listOf(
    "初音ミク", "オリジナル", "ブルーアーカイブ", "原神",
    "Fate/GrandOrder", "女の子", "背景", "立ち絵",
)

/** 四列纵向不对称：每格高度按序轮换，做出错落感。 */
private fun tagRatio(index: Int): Float = when (index % 3) {
    0 -> 0.72f
    1 -> 1.0f
    else -> 1.3f
}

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
    var page by remember { mutableIntStateOf(1) }
    var endReached by remember { mutableStateOf(false) }
    var tags by remember { mutableStateOf<List<RecommendedTag>>(emptyList()) }
    val listState = rememberLazyListState()

    val minBookmarks = AppSettings.minBookmarks
    val byPopular = AppSettings.searchByPopular

    val shown = remember(results, minBookmarks) {
        // 网页接口拿不到收藏数，未登录时不套筛选，免得把结果全滤掉
        if (!AuthManager.isLoggedIn || minBookmarks <= 0) results
        else results.filter { it.bookmarkCount >= minBookmarks }
    }

    LaunchedEffect(AuthManager.isLoggedIn) {
        tags = if (AuthManager.isLoggedIn) {
            runCatching { repository.recommendedTags(12) }.getOrDefault(emptyList())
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
        // 纯数字且够长：当作作品 PID，直接开详情页
        if (w.length >= 6 && w.all { it.isDigit() }) {
            loading = true
            scope.launch {
                val illust = repository.illustDetail(w.toLongOrNull() ?: 0L)
                loading = false
                if (illust != null) onOpenDetail(illust) else error = "没找到 PID $w 的作品"
            }
            return
        }
        history.add(w)
        loading = true
        searched = true
        page = 1
        endReached = false
        users = emptyList()
        scope.launch {
            val userPage = if (AuthManager.isLoggedIn) {
                async { runCatching { repository.searchUsers(w) }.getOrDefault(emptyList()) }
            } else {
                null
            }
            runCatching { repository.search(w, 1, AppSettings.searchByPopular) }
                .onSuccess { results = it; endReached = it.size < 30 }
                .onFailure { error = it.message ?: "搜索失败" }
            users = userPage?.await() ?: emptyList()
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
                val next = page + 1
                val more = runCatching {
                    repository.search(query.trim(), next, AppSettings.searchByPopular)
                }.getOrDefault(emptyList())
                if (more.isEmpty()) {
                    endReached = true
                } else {
                    val seen = results.map { it.id }.toHashSet()
                    results = results + more.filter { seen.add(it.id) }
                    page = next
                    if (more.size < 30) endReached = true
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
                        onSearch = {
                            expanded = false
                            doSearch(it)
                        },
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
                    results = emptyList()
                    users = emptyList()
                    error = null
                },
                backdrop = backdrop,
                modifier = Modifier.weight(1f),
            )
        }

        if (AuthManager.isLoggedIn) {
            // 排序开关：热度 / 最新
            SegmentedControl(
                options = listOf("按热度", "按最新"),
                selectedIndex = if (byPopular) 0 else 1,
                onSelect = {
                    AppSettings.updateSearchByPopular(it == 0)
                    if (searched && query.isNotBlank()) doSearch(query)
                },
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )

            // 收藏数筛选：下拉选择
            OptionDropdownMenu(
                entries = listOf(
                    DropdownEntry(
                        items = BookmarkFilters.map { (value, label) ->
                            DropdownItem(
                                text = label,
                                selected = value == minBookmarks,
                                onClick = { AppSettings.updateMinBookmarks(value) },
                            )
                        },
                    ),
                ),
                title = "最低收藏数",
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        } else {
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
                    expanded = false
                    doSearch(tag)
                },
            )

            shown.isEmpty() && users.isEmpty() -> Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                StateCard(
                    text = if (results.isEmpty()) "没有找到相关作品"
                    else "当前筛选下没有作品，试试放宽收藏数",
                )
            }

            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (users.isNotEmpty()) {
                    item(key = "users-head") {
                        SmallTitle(text = "画师", modifier = Modifier.padding(top = 4.dp))
                    }
                    items(users, key = { "u-${it.userId}" }) { user ->
                        UserRow(user = user)
                    }
                }
                if (users.isNotEmpty() && shown.isNotEmpty()) {
                    item(key = "works-head") {
                        SmallTitle(text = "作品", modifier = Modifier.padding(top = 4.dp))
                    }
                }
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
                                !byPopular -> "已按最新排序加载到底"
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
}

/** 标签墙：四列纵向不对称 + 搜索历史。 */
@Composable
private fun TagWall(
    tags: List<RecommendedTag>,
    history: SearchHistory,
    onPickTag: (String) -> Unit,
) {
    val gridState = rememberLazyStaggeredGridState()
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(4),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 32.dp),
        verticalItemSpacing = 8.dp,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (tags.isNotEmpty()) {
            item(key = "tag-head", span = StaggeredGridItemSpan.FullLine) {
                SmallTitle(
                    text = if (AuthManager.isLoggedIn) "热门标签" else "推荐标签",
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            itemsIndexed(tags, key = { _, t -> t.tag }) { index, tag ->
                TagTile(
                    tag = tag.tag,
                    thumbUrl = tag.thumbUrl,
                    bookmarkCount = tag.bookmarkCount,
                    aspectRatio = tagRatio(index),
                    onClick = { onPickTag(tag.tag) },
                )
            }
        }
        if (history.items.isNotEmpty()) {
            item(key = "history-head", span = StaggeredGridItemSpan.FullLine) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SmallTitle(text = "搜索历史", modifier = Modifier.weight(1f))
                    FlatTextButton(text = "清空", onClick = { history.clear() })
                }
            }
            itemsIndexed(
                history.items,
                key = { _, w -> "h-$w" },
                span = { _, _ -> StaggeredGridItemSpan.FullLine },
            ) { _, word ->
                Box(modifier = Modifier.fillMaxWidth()) {
                    Card(
                        onClick = { onPickTag(word) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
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
            AsyncImage(
                model = user.avatarUrl,
                contentDescription = user.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(40.dp).clip(CircleShape),
            )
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
