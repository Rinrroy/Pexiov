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
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.CollectionApi
import com.nexio.pixiv.data.CollectionItem
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 珍藏册：pixiv 网页端的 collections，一册里可以混放插画、漫画、小说。
 *
 * 官方没给 App 接口，这里走网页 ajax（匿名可用）：列表能翻，详情只能开浏览器。
 * 同一分类关键词再点一次会取消筛选。
 */
@Composable
fun CollectionsScreen(
    onBack: () -> Unit,
    onOpenCollection: (CollectionItem) -> Unit = {},
    onOpenHistory: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var items by remember { mutableStateOf<List<CollectionItem>>(emptyList()) }
    var page by remember { mutableIntStateOf(1) }
    var word by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var endReached by remember { mutableStateOf(false) }
    var tags by remember { mutableStateOf<List<String>>(emptyList()) }
    var tagsResolved by remember { mutableStateOf(false) }

    // 先拿推荐标签，默认就按第一个推荐标签铺内容，等于「推荐」开屏
    LaunchedEffect(Unit) {
        tags = CollectionApi.recommendedTags()
        if (word.isBlank()) word = tags.firstOrNull().orEmpty()
        tagsResolved = true
    }

    LaunchedEffect(word, tagsResolved) {
        if (!tagsResolved) return@LaunchedEffect
        loading = true
        endReached = false
        page = 1
        val batch = CollectionApi.search(word, 1)
        items = batch
        endReached = batch.isEmpty()
        loading = false
    }

    val gridState = rememberLazyStaggeredGridState()
    LaunchedEffect(gridState, word, endReached) {
        snapshotFlow {
            val info = gridState.layoutInfo
            (info.visibleItemsInfo.maxOfOrNull { it.index } ?: -1) to info.totalItemsCount
        }.distinctUntilChanged().collect { (last, total) ->
            if (!endReached && !loading && total > 0 && last >= total - 4) {
                loading = true
                val next = page + 1
                val batch = CollectionApi.search(word, next)
                if (batch.isEmpty()) {
                    endReached = true
                } else {
                    items = items + batch.filterNot { item -> items.any { it.id == item.id } }
                    page = next
                }
                loading = false
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NexioTheme.colorScheme.surface),
    ) {
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(2),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 96.dp, bottom = 32.dp),
            verticalItemSpacing = 12.dp,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (tags.isNotEmpty()) {
                item(key = "chips", span = StaggeredGridItemSpan.FullLine) {
                    androidx.compose.foundation.lazy.LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                    ) {
                        tags.forEach { tag ->
                            item(key = tag) {
                                val selected = tag == word
                                NexioText(
                                    text = tag,
                                    style = NexioTheme.textStyles.footnote2,
                                    color = if (selected) {
                                        NexioTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        NexioTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    modifier = Modifier
                                        .continuousClip(12.dp)
                                        .background(
                                            if (selected) {
                                                NexioTheme.colorScheme.primaryContainer
                                            } else {
                                                NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                            },
                                        )
                                        .clickable { word = if (selected) "" else tag }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
            if (items.isEmpty() && !loading) {
                item(key = "empty", span = StaggeredGridItemSpan.FullLine) {
                    NexioText(
                        text = if (word.isBlank()) "暂时没有拿到珍藏册，待会儿再试" else "没有找到「$word」相关的珍藏册",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 24.dp),
                    )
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
                            text = if (endReached) "到底了" else "加载中…",
                            style = NexioTheme.textStyles.footnote2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (word.isNotBlank()) {
                item(key = "clear", span = StaggeredGridItemSpan.FullLine) {
                    FlatTextButton(
                        text = "清除筛选：$word",
                        onClick = { word = "" },
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            NexioText(
                text = "返回",
                style = NexioTheme.textStyles.body1,
                color = NexioTheme.colorScheme.onSurface,
                modifier = Modifier
                    .continuousClip(10.dp)
                    .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .clickable(onClick = onBack)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                NexioText(text = "珍藏册", style = NexioTheme.textStyles.headline2, maxLines = 1)
                NexioText(
                    text = "网页端收藏集 · 点开看这一册的作品",
                    style = NexioTheme.textStyles.footnote2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            SimplePill(text = "历史", onClick = onOpenHistory)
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
