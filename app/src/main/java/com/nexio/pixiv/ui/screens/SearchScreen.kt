package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Close
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.searchbar.InputField
import com.haooz.nexioui.searchbar.SearchBar
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.RecommendedTag
import com.nexio.pixiv.data.SearchHistory
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.StateCard
import com.nexio.pixiv.ui.components.TagTile
import kotlinx.coroutines.launch

private val BookmarkFilters = listOf(
    0 to "不限",
    500 to "500+",
    5000 to "5000+",
    50000 to "5万+",
)

/** 未登录时展示的兜底标签（接口要 token）。 */
private val FallbackTags = listOf(
    "初音ミク", "オリジナル", "ブルーアーカイブ", "原神", "Fate/GrandOrder", "女の子",
)

/** 搜索页：热度排序 + 收藏数筛选 + 推荐标签 + 搜索历史（可单条删除）+ 滚动加载。 */
@Composable
fun SearchScreen(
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
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var searched by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(1) }
    var endReached by remember { mutableStateOf(false) }
    var tags by remember { mutableStateOf<List<RecommendedTag>>(emptyList()) }
    val listState = rememberLazyListState()

    val minBookmarks = AppSettings.minBookmarks
    val shown = remember(results, minBookmarks) {
        if (minBookmarks <= 0) results else results.filter { it.bookmarkCount >= minBookmarks }
    }

    // 推荐标签：登录后用接口（带缩略图），未登录用兜底纯文字标签
    LaunchedEffect(AuthManager.isLoggedIn) {
        tags = if (AuthManager.isLoggedIn) {
            runCatching { repository.recommendedTags(8) }.getOrDefault(emptyList())
        } else {
            FallbackTags.map { RecommendedTag(it, "", 0) }
        }
    }

    fun doSearch(word: String) {
        if (word.isBlank() || loading) return
        history.add(word)
        loading = true
        error = null
        searched = true
        page = 1
        endReached = false
        scope.launch {
            runCatching { repository.search(word.trim(), 1) }
                .onSuccess { results = it; endReached = it.size < 30 }
                .onFailure { error = it.message ?: "搜索失败" }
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
                val more = runCatching { repository.search(query.trim(), next) }.getOrDefault(emptyList())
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
                        label = "搜索作品 / 标签",
                        backdrop = backdrop,
                    )
                },
                onExpandedChange = { expanded = it },
                expanded = expanded,
                actionIcon = NexioIcons.Basic.Close,
                onActionClick = {
                    expanded = false
                    query = ""
                },
                backdrop = backdrop,
                modifier = Modifier.weight(1f),
            )
        }

        // 收藏数筛选
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NexioText(
                text = "收藏",
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            BookmarkFilters.forEach { (value, label) ->
                val active = minBookmarks == value
                Box(
                    modifier = Modifier
                        .continuousClip(14.dp)
                        .clickable { AppSettings.updateMinBookmarks(value) }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                ) {
                    NexioText(
                        text = label,
                        style = NexioTheme.textStyles.footnote2,
                        color = if (active) NexioTheme.colorScheme.primary
                        else NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        when {
            loading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            error != null -> Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                StateCard(text = error ?: "搜索失败")
            }

            !searched -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (tags.isNotEmpty()) {
                    item(key = "tag-head") {
                        SmallTitle(text = if (AuthManager.isLoggedIn) "热门标签" else "推荐标签",
                            modifier = Modifier.padding(horizontal = 16.dp))
                    }
                    item(key = "tag-row") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(tags, key = { it.tag }) { tag ->
                                TagTile(
                                    tag = tag.tag,
                                    thumbUrl = tag.thumbUrl,
                                    bookmarkCount = tag.bookmarkCount,
                                    modifier = Modifier.width(132.dp),
                                    onClick = {
                                        query = tag.tag
                                        expanded = false
                                        doSearch(tag.tag)
                                    },
                                )
                            }
                        }
                    }
                }
                if (history.items.isNotEmpty()) {
                    item(key = "history-head") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SmallTitle(text = "搜索历史", modifier = Modifier.weight(1f))
                            FlatTextButton(text = "清空", onClick = { history.clear() })
                        }
                    }
                    items(history.items, key = { "h-${it}" }) { word ->
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            Card(
                                onClick = {
                                    query = word
                                    expanded = false
                                    doSearch(word)
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    NexioText(
                                        text = word,
                                        style = NexioTheme.textStyles.body2,
                                        modifier = Modifier.weight(1f),
                                    )
                                    FlatIconButton(
                                        onClick = { history.remove(word) },
                                        modifier = Modifier.size(32.dp),
                                    ) {
                                        Icon(
                                            imageVector = NexioIcons.Basic.Close,
                                            contentDescription = "删除这条历史",
                                            tint = NexioTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            shown.isEmpty() -> Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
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
