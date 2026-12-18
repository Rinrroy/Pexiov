package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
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
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.PixivisionApi
import com.nexio.pixiv.data.PixivisionArticle
import com.nexio.pixiv.data.PixivisionItem
import com.nexio.pixiv.data.PixivisionWork
import com.nexio.pixiv.ui.components.NexioSubPage
import kotlinx.coroutines.launch

/**
 * 特辑正文页：封面 + 引言 + 作品瀑布流。
 *
 * 作品沿用主页的非对称瀑布流与列数设置（[AppSettings.gridColumns]）。
 * 特辑里拿不到作品原始长宽，卡片高度按 id 稳定取一档，保证错落而不每帧抖动。
 */
@Composable
fun PixivisionDetailScreen(
    item: PixivisionItem,
    onBack: () -> Unit,
    onOpenIllust: (Long) -> Unit,
    favorites: FavoritesStore? = null,
    modifier: Modifier = Modifier,
) {
    var article by remember(item.id) { mutableStateOf<PixivisionArticle?>(null) }
    var failed by remember(item.id) { mutableStateOf(false) }
    val gridState = rememberLazyStaggeredGridState()
    val scope = rememberCoroutineScope()
    val repository = remember { PixivRepository() }
    val columns = AppSettings.gridColumns.coerceIn(1, 5)

    LaunchedEffect(item.id) {
        val detail = PixivisionApi.detail(item.id)
        article = detail
        failed = detail == null || (detail.works.isEmpty() && detail.paragraphs.isEmpty())
    }

    NexioSubPage(
        title = article?.title?.ifBlank { item.title } ?: item.title,
        onBack = onBack,
        modifier = modifier,
        recordKey = article?.works?.size,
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
            val paragraphs = article?.paragraphs.orEmpty()
            items(paragraphs.size, key = { "p-$it" }, span = { StaggeredGridItemSpan.FullLine }) { index ->
                NexioText(
                    text = paragraphs[index],
                    style = NexioTheme.textStyles.body2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (failed) {
                item(key = "failed", span = StaggeredGridItemSpan.FullLine) {
                    NexioText(
                        text = com.nexio.pixiv.data.I18n.t("正文没拿到，稍后重试"),
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val works = article?.works.orEmpty()
            items(works, key = { it.id }) { work ->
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
                        // 左上角星标：就地收藏，和列表页同款交互
                        favorites?.let { store ->
                            val illust = remember(work) { workIllust(work) }
                            val starred = store.contains(work.id)
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(8.dp)
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = if (starred) 0.55f else 0.34f))
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        // 占位作品缺收藏数 / 比例，星标时补一次详情再存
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
                                    imageVector = if (starred) NexioIcons.FavoritesFill else NexioIcons.Favorites,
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
            if (works.isEmpty() && !failed) {
                item(key = "empty", span = StaggeredGridItemSpan.FullLine) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        NexioText(
                            text = com.nexio.pixiv.data.I18n.t("这篇没有附作品图"),
                            style = NexioTheme.textStyles.footnote2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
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
