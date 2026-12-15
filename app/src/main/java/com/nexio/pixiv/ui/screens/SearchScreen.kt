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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.SearchHistory
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.StateCard
import kotlinx.coroutines.launch

/** 搜索页：热度排序 + 搜索历史（可单条删除）+ 滚动加载。 */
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
    val listState = rememberLazyListState()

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

    // 滚动到底自动加载下一页（热度全量需会员，非会员到底即停）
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

        NexioText(
            text = when {
                !AuthManager.isLoggedIn -> "登录后按热度排序"
                AuthManager.isPremium -> "按热度排序 · 下滑加载更多"
                else -> "按热度排序 · 前 30 条"
            },
            style = NexioTheme.textStyles.footnote2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
        )

        when {
            loading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            error != null -> Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                StateCard(text = error ?: "搜索失败")
            }

            !searched -> {
                // 搜索历史
                if (history.items.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        NexioText(
                            text = "输入关键词开始搜索",
                            style = NexioTheme.textStyles.body2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        item(key = "history-head") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SmallTitle(text = "搜索历史", modifier = Modifier.weight(1f))
                                FlatTextButton(
                                    text = "清空",
                                    onClick = { history.clear() },
                                )
                            }
                        }
                        items(history.items, key = { it }) { word ->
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
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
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

            results.isEmpty() -> Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                StateCard(text = "没有找到相关作品")
            }

            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(results, key = { it.id }) { illust ->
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
