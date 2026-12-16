package com.nexio.pixiv.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.Novel

/** 小说列表项：封面 + 标题 + 作者 / 字数 / 收藏 + 标签。 */
@Composable
fun NovelCard(
    novel: Novel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (novel.coverUrl.isNotEmpty()) {
                AsyncImage(
                    model = novel.coverUrl,
                    contentDescription = novel.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(64.dp)
                        .height(88.dp)
                        .continuousClip(10.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .height(88.dp)
                        .continuousClip(10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "小说", color = Color.Gray, fontSize = 11.sp)
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                NexioText(
                    text = novel.title,
                    style = NexioTheme.textStyles.body1,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildString {
                    append(novel.userName)
                    if (novel.charLabel.isNotEmpty()) append(" · ${novel.charLabel}")
                    if (novel.bookmarkCount > 0) append(" · ${formatCount(novel.bookmarkCount)} 收藏")
                }
                NexioText(
                    text = meta,
                    style = NexioTheme.textStyles.footnote2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (novel.tags.isNotEmpty()) {
                    NexioText(
                        text = novel.tags.take(4).joinToString("  ") { "#$it" },
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (novel.description.isNotEmpty()) {
                    NexioText(
                        text = novel.description,
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
