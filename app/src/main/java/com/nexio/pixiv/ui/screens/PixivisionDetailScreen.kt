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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.HistoryKind
import com.nexio.pixiv.data.HistoryStore
import com.nexio.pixiv.data.PixivisionApi
import com.nexio.pixiv.data.PixivisionArticle
import com.nexio.pixiv.data.PixivisionItem

/**
 * 特辑正文页：封面 + 引言 + 作品卡片。
 *
 * 正文是抓 pixivision 的文章 HTML 来的，作品卡片点进去落回应用内的作品详情。
 */
@Composable
fun PixivisionDetailScreen(
    item: PixivisionItem,
    onBack: () -> Unit,
    onOpenIllust: (Long) -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var article by remember(item.id) { mutableStateOf<PixivisionArticle?>(null) }
    var failed by remember(item.id) { mutableStateOf(false) }

    LaunchedEffect(item.id) {
        HistoryStore.record(
            kind = HistoryKind.Pixivision,
            id = item.id.toString(),
            title = item.title,
            cover = item.coverUrl,
        )
        val detail = PixivisionApi.detail(item.id)
        article = detail
        failed = detail == null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(NexioTheme.colorScheme.surface),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 96.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                AsyncImage(
                    model = item.coverUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .continuousClip(18.dp),
                )
            }
            item {
                NexioText(
                    text = article?.title?.ifBlank { item.title } ?: item.title,
                    style = NexioTheme.textStyles.headline2,
                )
            }
            val paragraphs = article?.paragraphs.orEmpty()
            items(paragraphs) { text ->
                NexioText(
                    text = text,
                    style = NexioTheme.textStyles.body2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (failed) {
                item {
                    NexioText(
                        text = "正文没拿到，稍后重试",
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            val works = article?.works.orEmpty()
            items(works, key = { it.id }) { work ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .continuousClip(14.dp)
                        .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .clickable { onOpenIllust(work.id) }
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AsyncImage(
                        model = work.imageUrl,
                        contentDescription = work.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth(0.42f)
                            .aspectRatio(1f)
                            .continuousClip(10.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        NexioText(
                            text = work.title,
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

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SimplePill(text = "返回", onClick = onBack)
            NexioText(
                text = "特辑",
                style = NexioTheme.textStyles.headline2,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            SimplePill(text = "历史", onClick = onOpenHistory)
        }
    }
}

/** 轻量胶囊按钮：不用玻璃控件，避免和采样层打架。 */
@Composable
fun SimplePill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    NexioText(
        text = text,
        style = NexioTheme.textStyles.body1,
        color = NexioTheme.colorScheme.onSurface,
        modifier = modifier
            .continuousClip(10.dp)
            .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    )
}
