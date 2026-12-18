package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.PixivisionApi
import com.nexio.pixiv.data.PixivisionArticle
import com.nexio.pixiv.data.PixivisionBlock
import com.nexio.pixiv.data.PixivisionItem
import com.nexio.pixiv.data.PixivisionWork
import com.nexio.pixiv.ui.components.NexioSubPage
import kotlinx.coroutines.launch

/**
 * 特辑正文页：封面 + 按原文顺序排的小标题 / 段落 / 引用 / 插图 / 作品卡 / 站内文章卡。
 *
 * 作品沿用主页的非对称瀑布流与列数设置；文字块占满整行。
 */
@Composable
fun PixivisionDetailScreen(
    item: PixivisionItem,
    onBack: () -> Unit,
    onOpenIllust: (Long) -> Unit,
    favorites: FavoritesStore? = null,
    onOpenLink: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var article by remember(item.id) { mutableStateOf<PixivisionArticle?>(null) }
    var failed by remember(item.id) { mutableStateOf(false) }
    val gridState = rememberLazyStaggeredGridState()
    val columns = AppSettings.gridColumns.coerceIn(1, 5)
    val scope = rememberCoroutineScope()
    val repository = remember { PixivRepository() }

    LaunchedEffect(item.id) {
        val detail = PixivisionApi.detail(item.id)
        article = detail
        failed = detail == null || detail.blocks.isEmpty()
    }

    NexioSubPage(
        title = article?.title?.ifBlank { item.title } ?: item.title,
        onBack = onBack,
        modifier = modifier,
        recordKey = article?.blocks?.size,
    ) { scrollBehavior, _ ->
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(columns),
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
            verticalItemSpacing = 10.dp,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "cover", span = StaggeredGridItemSpan.FullLine) {
                AsyncImage(
                    model = item.coverUrl.ifBlank { article?.coverUrl.orEmpty() },
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .continuousClip(18.dp),
                )
            }
            item(key = "title", span = StaggeredGridItemSpan.FullLine) {
                NexioText(
                    text = article?.title?.ifBlank { item.title } ?: item.title,
                    style = NexioTheme.textStyles.headline2,
                )
            }
            if (failed) {
                item(key = "failed", span = StaggeredGridItemSpan.FullLine) {
                    NexioText(
                        text = I18n.t("正文没拿到，稍后重试"),
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val blocks = article?.blocks.orEmpty()
            val headerCount = if (failed) 3 else 2
            itemsIndexed(
                items = blocks,
                key = { index, block -> "$index-${blockKey(block)}" },
                span = { _, block ->
                    if (block is PixivisionBlock.Work) {
                        StaggeredGridItemSpan.SingleLane
                    } else {
                        StaggeredGridItemSpan.FullLine
                    }
                },
            ) { _, block ->
                when (block) {
                    is PixivisionBlock.Toc -> Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .continuousClip(14.dp)
                            .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        NexioText(
                            text = "目录",
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                        block.items.forEach { tocItem ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val target = blocks.indexOfFirst {
                                            it is PixivisionBlock.Heading && it.anchor == tocItem.anchor
                                        }
                                        if (target >= 0) {
                                            scope.launch {
                                                gridState.animateScrollToItem(headerCount + target)
                                            }
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                NexioText(
                                    text = "▸",
                                    style = NexioTheme.textStyles.footnote2,
                                    color = NexioTheme.colorScheme.primary,
                                )
                                NexioText(
                                    text = tocItem.label,
                                    style = NexioTheme.textStyles.footnote1,
                                    color = NexioTheme.colorScheme.primary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    is PixivisionBlock.Heading -> NexioText(
                        text = block.text,
                        style = NexioTheme.textStyles.headline2,
                        modifier = Modifier.padding(top = 8.dp),
                    )

                    is PixivisionBlock.Paragraph -> NexioText(
                        text = block.text,
                        style = NexioTheme.textStyles.body2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )

                    is PixivisionBlock.Quote -> Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .continuousClip(10.dp)
                            .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .padding(12.dp),
                    ) {
                        NexioText(
                            text = block.text,
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    is PixivisionBlock.Picture -> AsyncImage(
                        model = block.url,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.3f)
                            .continuousClip(14.dp),
                    )

                    is PixivisionBlock.Article -> Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .continuousClip(12.dp)
                            .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .clickable { onOpenLink(block.url) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NexioText(
                            text = block.title,
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Icon(
                            imageVector = NexioIcons.ChevronForward,
                            contentDescription = null,
                            tint = NexioTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                    }

                    is PixivisionBlock.Work -> {
                        val work = block.work
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .continuousClip(14.dp)
                                .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                .clickable { onOpenIllust(work.id) },
                        ) {
                            Box {
                                AsyncImage(
                                    model = work.imageUrl,
                                    contentDescription = work.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(if (columns == 1) 0.8f else cardRatio(work.id)),
                                )
                                favorites?.let { store ->
                                    val illust = remember(work) { workIllust(work) }
                                    val starred = store.contains(work.id)
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(8.dp)
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Color.Black.copy(
                                                    alpha = if (starred) 0.55f else 0.34f,
                                                ),
                                            )
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) {
                                                scope.launch {
                                                    val full = runCatching {
                                                        repository.illustDetail(work.id)
                                                    }.getOrNull()
                                                    store.toggle(full ?: illust)
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (starred) {
                                                NexioIcons.FavoritesFill
                                            } else {
                                                NexioIcons.Favorites
                                            },
                                            contentDescription = if (starred) "取消星标" else "加星标",
                                            tint = if (starred) Color.White else Color.White.copy(alpha = 0.9f),
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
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
    }
}

private fun blockKey(block: PixivisionBlock): String = when (block) {
    is PixivisionBlock.Work -> "w-${block.work.id}"
    is PixivisionBlock.Article -> "a-${block.url}"
    is PixivisionBlock.Picture -> "i-${block.url}"
    is PixivisionBlock.Heading -> "h-${block.anchor.ifEmpty { block.text.take(8) }}"
    is PixivisionBlock.Toc -> "toc"
    is PixivisionBlock.Paragraph -> "p-${block.text.take(8)}"
    is PixivisionBlock.Quote -> "q-${block.text.take(8)}"
}

/** 收藏用的占位作品：星标只认 id 与展示字段，其余留空。 */
private fun workIllust(work: PixivisionWork): Illust = Illust(
    rank = 0,
    id = work.id,
    title = work.title,
    userName = work.userName,
    userId = work.userId,
    tags = emptyList(),
    width = 0,
    height = 0,
    viewCount = 0,
    thumbUrl = work.imageUrl,
)

/** 卡片宽高比：按 id 稳定取 0.62 ~ 0.86 之间的几档，做出错落感。 */
private fun cardRatio(id: Long): Float = 0.62f + (id % 5) * 0.06f
