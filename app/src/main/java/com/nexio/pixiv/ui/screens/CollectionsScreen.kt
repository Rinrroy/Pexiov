package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.CollectionApi
import com.nexio.pixiv.data.CollectionItem
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.appendCollectionPage
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import com.nexio.pixiv.ui.components.rememberLoadingNote
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState

/**
 * 珍藏册：pixiv 网页端的 collections。
 *
 * 官方只给了网页 ajax：列表按推荐标签筛（`tags[0]=`），详情页是服务端渲染的瓦片。
 * 筛选标签就是网页「发现珍藏册」那一排，默认落在第一个推荐标签上。
 */
@Composable
fun CollectionsScreen(
    onBack: () -> Unit,
    onOpenCollection: (CollectionItem) -> Unit = {},
    onOpenWeb: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var items by remember { mutableStateOf<List<CollectionItem>>(emptyList()) }
    var tags by remember { mutableStateOf<List<String>>(emptyList()) }
    var selected by remember { mutableStateOf("") }
    var offset by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var endReached by remember { mutableStateOf(false) }
    var generation by remember { mutableIntStateOf(0) }
    var tagsResolved by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun load(reset: Boolean) {
        if (!reset && (!tagsResolved || loading || endReached)) return
        if (reset) generation++
        val request = generation
        loading = true
        try {
            val nextOffset = if (reset) 0 else offset
            val batch = CollectionApi.search(
                tags = selected.takeIf { it.isNotBlank() }?.let { listOf(it) } ?: emptyList(),
                offset = nextOffset,
            )
            if (generation != request) return
            if (reset) {
                items = batch
                offset = batch.size
            } else {
                items = appendCollectionPage(items, batch)
                offset += batch.size
            }
            endReached = batch.isEmpty()
        } finally {
            if (generation == request) {
                loading = false
                refreshing = false
            }
        }
    }

    // 初始：拿推荐标签 → 落在第一个 → 拉一页
    LaunchedEffect(Unit) {
        tags = CollectionApi.recommendedTags()
        selected = tags.firstOrNull().orEmpty()
        tagsResolved = true
        load(reset = true)
    }

    val gridState = rememberLazyStaggeredGridState()
    LaunchedEffect(gridState, selected) {
        snapshotFlow {
            val info = gridState.layoutInfo
            (info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1) to info.totalItemsCount
        }.distinctUntilChanged().collect { (last, total) ->
            if (!endReached && !loading && total > 0 && last >= total - 4) load(reset = false)
        }
    }

    NexioSubPage(
        title = t(R.string.collections),
        onBack = onBack,
        modifier = modifier,
        recordKey = items.size,
    ) { scrollBehavior, _, _ ->
        val pullState = rememberPullToRefreshState()
        val refreshColor = NexioTheme.colorScheme.onSurfaceVariant
        PullToRefresh(
            isRefreshing = refreshing,
            onRefresh = {
                if (!refreshing) {
                    refreshing = true
                    scope.launch {
                        load(reset = true)
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
            pullToRefreshState = pullState,
            contentPadding = PaddingValues(top = subPageTopPadding(hasSmallTitle = false)),
            color = refreshColor,
            refreshTexts = listOf(t(R.string.pull_refresh), t(R.string.release_refresh), t(R.string.refreshing), t(R.string.refreshed)),
            refreshTextStyle = TextStyle(
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = refreshColor,
            ),
        ) {
            LazyVerticalStaggeredGrid(
                // 手机横屏（参考 MGAide）：二级网格从 2 列提到 4 列
                columns = StaggeredGridCells.Fixed(if (rememberIsPhoneLandscape()) 4 else 2),
                state = gridState,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdge(gridState, scrollBehavior)
                    .collapsibleTopInset(scrollBehavior)
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = subPageTopPadding(hasSmallTitle = false),
                    bottom = 32.dp,
                ),
                verticalItemSpacing = 12.dp,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (tags.isNotEmpty()) {
                    item(key = "chips", span = StaggeredGridItemSpan.FullLine) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            tags.forEach { tag ->
                                item(key = tag) {
                                    val active = tag == selected
                                    NexioText(
                                        text = tag,
                                        style = NexioTheme.textStyles.footnote2,
                                        color = if (active) {
                                            NexioTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            NexioTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        modifier = Modifier
                                            .continuousClip(12.dp)
                                            .background(
                                                if (active) {
                                                    NexioTheme.colorScheme.primaryContainer
                                                } else {
                                                    NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                                },
                                            )
                                            .clickable {
                                                selected = if (active) "" else tag
                                                scope.launch { load(reset = true) }
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (items.isEmpty()) {
                    item(key = "empty", span = StaggeredGridItemSpan.FullLine) {
                        Column(
                            modifier = Modifier.padding(top = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            NexioText(
                                text = t(R.string.no_collections_yet_pull_refresh),
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                            NexioText(
                                text = t(R.string.open_web),
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.primary,
                                modifier = Modifier
                                    .continuousClip(10.dp)
                                    .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .clickable(onClick = onOpenWeb)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
                items(items, key = { it.id }) { item ->
                    CollectionCard(item = item, onClick = { onOpenCollection(item) })
                }
                if (items.isNotEmpty()) {
                    item(key = "footer", span = StaggeredGridItemSpan.FullLine) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            NexioText(
                                text = if (endReached) t(R.string.end_list) else rememberLoadingNote(),
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionCard(item: CollectionItem, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .continuousClip(14.dp)
            .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        ) {
            AsyncImage(
                model = item.coverUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NexioText(
                text = item.title,
                style = NexioTheme.textStyles.footnote1,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AsyncImage(
                    model = item.userAvatar,
                    contentDescription = item.userName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(16.dp)
                        .background(NexioTheme.colorScheme.surfaceVariant, CircleShape),
                )
                NexioText(
                    text = item.userName,
                    style = NexioTheme.textStyles.footnote2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
