package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.PixivisionApi
import com.nexio.pixiv.data.PixivisionItem
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.followLoadMore
import com.nexio.pixiv.ui.components.scrollEdge
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** pixivision 往期特辑列表：按页拉取首页 `?p=N`，滚到底自动续页。 */
@Composable
internal fun PixivisionArchiveScreen(
    onBack: () -> Unit,
    onOpen: (PixivisionItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    var items by remember { mutableStateOf<List<PixivisionItem>>(emptyList()) }
    var nextPage by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(false) }
    var endReached by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    suspend fun loadMore() {
        if (loading || endReached) return
        loading = true
        failure = null
        try {
            val batch = PixivisionApi.list(limit = PAGE_SIZE, page = nextPage)
            val known = items.mapTo(HashSet()) { it.id }
            val fresh = batch.filter { it.id !in known }
            if (batch.isEmpty() || fresh.isEmpty()) {
                endReached = true
            } else {
                items = items + fresh
                nextPage += 1
                if (batch.size < PAGE_SIZE) endReached = true
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: Exception) {
            failure = ErrorText.of(e)
        } finally {
            loading = false
        }
    }

    LaunchedEffect(Unit) { loadMore() }

    val listState = rememberLazyListState()
    NexioSubPage(
        title = t(R.string.pixivision_archive),
        onBack = onBack,
        modifier = modifier,
        recordKey = listOf(items.size, loading, endReached, failure),
    ) { scrollBehavior, _, _ ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .scrollEdge(listState, scrollBehavior)
                .collapsibleTopInset(scrollBehavior)
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .followLoadMore(
                    enabled = items.isNotEmpty() && !endReached,
                    loading = loading,
                    onLoadMore = { scope.launch { loadMore() } },
                ),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = subPageTopPadding(hasSmallTitle = false),
                bottom = SubPageBottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (items.isEmpty()) {
                item(key = "state") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                        when {
                            loading -> LoadingNote()
                            failure != null -> LoadFailure(failure.orEmpty()) { scope.launch { loadMore() } }
                            else -> NexioText(
                                text = t(R.string.local_ui_0031),
                                style = NexioTheme.textStyles.footnote2,
                                fontSize = 14.sp,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            items(items, key = { it.id }) { item ->
                PixivisionArchiveRow(item = item, onClick = { onOpen(item) })
            }
            if (items.isNotEmpty()) {
                item(key = "footer") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                        when {
                            failure != null -> RetryNote(failure.orEmpty()) { scope.launch { loadMore() } }
                            loading -> LoadingNote()
                            endReached -> NexioText(
                                text = t(R.string.local_ui_0031),
                                style = NexioTheme.textStyles.footnote2,
                                fontSize = 14.sp,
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
private fun PixivisionArchiveRow(item: PixivisionItem, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = item.coverUrl,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(136.dp)
                    .aspectRatio(16f / 9f)
                    .continuousClip(14.dp),
            )
            Column(
                modifier = Modifier.weight(1f).padding(end = 12.dp, top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (item.category.isNotBlank()) {
                    NexioText(
                        text = item.category,
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                NexioText(
                    text = item.title,
                    style = NexioTheme.textStyles.body1,
                    color = NexioTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private const val PAGE_SIZE = 20
