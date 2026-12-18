package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.CollectionApi
import com.nexio.pixiv.data.CollectionWork
import com.nexio.pixiv.data.HistoryKind
import com.nexio.pixiv.data.HistoryStore
import com.nexio.pixiv.ui.components.NexioSubPage

/**
 * 珍藏册详情：一册里的作品瓦片。
 *
 * 插画点进去是应用内详情页；小说官方没给 App 接口，只能开浏览器。
 */
@Composable
fun CollectionDetailScreen(
    id: String,
    title: String,
    cover: String,
    onBack: () -> Unit,
    onOpenIllust: (Long) -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    var works by remember(id) { mutableStateOf<List<CollectionWork>>(emptyList()) }
    var loading by remember(id) { mutableStateOf(true) }

    LaunchedEffect(id) {
        HistoryStore.record(HistoryKind.Collection, id, title, cover)
        works = CollectionApi.detail(id)
        loading = false
    }

    val gridState = rememberLazyStaggeredGridState()
    NexioSubPage(
        title = title.ifBlank { "珍藏册" },
        onBack = onBack,
        modifier = modifier,
        recordKey = works.size,
        endAction = { backdrop, backdropAlpha, shadowAlpha ->
            IconButton(
                onClick = onOpenHistory,
                backdrop = backdrop,
                icon = NexioIcons.ChevronForward,
                contentDescription = "浏览历史",
                backdropAlpha = backdropAlpha,
                shadowAlpha = shadowAlpha,
            )
        },
    ) { scrollBehavior, _ ->
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(2),
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .scrollEdge(gridState, scrollBehavior)
                .collapsibleTopInset(scrollBehavior)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topBarContentTopPadding(scrollBehavior),
                bottom = 32.dp,
            ),
            verticalItemSpacing = 12.dp,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (works.isEmpty() && !loading) {
                item {
                    NexioText(
                        text = "这一册没拿到内容，去浏览器里看吧",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(works, key = { it.id }) { work ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .continuousClip(14.dp)
                        .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .clickable {
                            if (work.kind == "illust") {
                                onOpenIllust(work.id)
                            } else {
                                uriHandler.openUri("https://www.pixiv.net/novel/show.php?id=${work.id}")
                            }
                        },
                ) {
                    AsyncImage(
                        model = work.imageUrl,
                        contentDescription = work.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.72f),
                    )
                    Column(modifier = Modifier.padding(10.dp)) {
                        NexioText(
                            text = work.title.ifBlank { "作品 ${work.id}" },
                            style = NexioTheme.textStyles.footnote1,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        NexioText(
                            text = work.userName,
                            style = NexioTheme.textStyles.footnote2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
