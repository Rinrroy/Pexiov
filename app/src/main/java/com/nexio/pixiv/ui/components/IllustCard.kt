package com.nexio.pixiv.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.softglass.shape.continuousClip
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.PressFeedbackType
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.Illust


/** 排行卡片：玻璃可用时走 GlassCardBox（柔光玻璃卡面），否则 NexioUI Card + Sink 按压反馈。 */
@Composable
fun IllustCard(
    illust: Illust,
    modifier: Modifier = Modifier,
    showRank: Boolean = true,
    /** 搜索结果里显示收藏数，方便核对筛选门槛。 */
    showBookmarks: Boolean = false,
    onClick: () -> Unit = {},
) {
    val glass = isCardGlassActive()
    if (glass) {
        GlassCardBox(
            modifier = modifier.fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            onClick = onClick,
        ) {
            IllustCardBody(illust = illust, showRank = showRank, showBookmarks = showBookmarks)
        }
    } else {
        Card(
            onClick = onClick,
            modifier = modifier.fillMaxWidth(),
            pressFeedbackType = PressFeedbackType.Sink,
            showIndication = true,
            insideMargin = androidx.compose.foundation.layout.PaddingValues(12.dp),
        ) {
            IllustCardBody(illust = illust, showRank = showRank, showBookmarks = showBookmarks)
        }
    }
}

@Composable
private fun IllustCardBody(
    illust: Illust,
    showRank: Boolean,
    showBookmarks: Boolean,
) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = if (AppSettings.masterImage) illust.masterUrl else illust.thumbUrl,
                contentDescription = illust.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(76.dp)
                    .height(102.dp)
                    .continuousClip(14.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showRank) {
                        NexioText(
                            text = "#${illust.rank}",
                            fontSize = 16.sp,
                            maxLines = 1,
                            color = if (illust.rank <= 3) {
                                NexioTheme.colorScheme.primary
                            } else {
                                NexioTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    NexioText(
                        text = illust.title,
                        fontSize = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                NexioText(
                    text = illust.userName,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    illust.tags.take(2).forEach { tag ->
                        NexioText(
                            text = "#$tag",
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                NexioText(
                    // 网页搜索接口没有浏览量/收藏数，为 0 时就不硬凑
                    text = buildString {
                        if (showBookmarks && illust.bookmarkCount > 0) {
                            append("${formatCount(illust.bookmarkCount)} 收藏 · ")
                        }
                        if (illust.viewCount > 0) append("${illust.viewCount} 浏览 · ")
                        append("${illust.width}×${illust.height}")
                    },
                    fontSize = 10.sp,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
}

/** 空态 / 错误态。 */
@Composable
fun StateCard(
    text: String,
    modifier: Modifier = Modifier,
) {
    val body: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp),
            contentAlignment = Alignment.Center,
        ) {
            NexioText(
                text = text,
                fontSize = 12.sp,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    if (isCardGlassActive()) {
        GlassCardBox(modifier = modifier.fillMaxWidth()) { body() }
    } else {
        Card(modifier = modifier.fillMaxWidth()) { body() }
    }
}

/** 设置分组：小标题 + 卡片。 */
@Composable
fun SettingsGroup(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        SmallTitle(text = title)
        val body: @Composable () -> Unit = {
            Column(
                modifier = Modifier.padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) { content() }
        }
        if (isCardGlassActive()) {
            GlassCardBox { body() }
        } else {
            Card { body() }
        }
    }
}
