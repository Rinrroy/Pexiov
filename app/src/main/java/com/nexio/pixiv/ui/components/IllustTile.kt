package com.nexio.pixiv.ui.components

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
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.Illust

/**
 * 瀑布流卡片：图片按原始宽高比占位，行高再乘一个用户选的系数，
 * 相邻卡片高度天然不同，形成非对称排列。
 */
@Composable
fun IllustTile(
    illust: Illust,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    val ratio = remember(illust.id) {
        if (illust.width > 0 && illust.height > 0) {
            (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.5f, 1.6f)
        } else {
            0.72f
        }
    }
    // 行高系数：紧凑 0.85 / 标准 1.0 / 宽松 1.2
    val scale = when (AppSettings.gridRowScale) {
        0 -> 0.85f
        2 -> 1.2f
        else -> 1f
    }

    // 四列起格子收窄：压紧文字与角标留白，标题单行
    val dense = AppSettings.gridColumns >= 4
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio / scale),
            ) {
                AsyncImage(
                    model = if (AppSettings.masterImage) illust.masterUrl else illust.thumbUrl,
                    contentDescription = illust.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(ratio / scale),
                )
                // 底部渐变 + 收藏数
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)),
                            ),
                        )
                        .padding(if (dense) 6.dp else 8.dp),
                ) {
                    if (illust.bookmarkCount > 0) Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(if (dense) 2.dp else 4.dp),
                    ) {
                        Icon(
                            imageVector = NexioIcons.Favorites,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(if (dense) 10.dp else 12.dp),
                        )
                        NexioText(
                            text = formatCount(illust.bookmarkCount),
                            style = NexioTheme.textStyles.footnote2,
                            color = Color.White.copy(alpha = 0.92f),
                            maxLines = 1,
                        )
                    }
                }
                NexioText(
                    text = "#${illust.rank}",
                    style = NexioTheme.textStyles.footnote2,
                    color = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(if (dense) 6.dp else 8.dp)
                        .background(Color.Black.copy(alpha = 0.35f))
                        .padding(horizontal = if (dense) 4.dp else 6.dp, vertical = 2.dp),
                )
            }
            Column(
                modifier = Modifier.padding(
                    horizontal = if (dense) 6.dp else 10.dp,
                    vertical = if (dense) 6.dp else 8.dp,
                ),
            ) {
                NexioText(
                    text = illust.title,
                    style = if (dense) NexioTheme.textStyles.footnote2 else NexioTheme.textStyles.footnote1,
                    maxLines = if (dense) 1 else 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!dense) {
                    NexioText(
                        text = illust.userName,
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 推荐标签卡片：缩略图当底，标签名压在上面。 */
@Composable
fun TagTile(
    tag: String,
    thumbUrl: String,
    bookmarkCount: Int,
    modifier: Modifier = Modifier,
    /** 传 null 时用父容器给的高度，便于做纵向不对称排布。 */
    aspectRatio: Float? = 1.1f,
    onClick: () -> Unit = {},
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        insideMargin = PaddingValues(0.dp),
    ) {
        Box(
            modifier = if (aspectRatio != null) {
                Modifier.fillMaxWidth().aspectRatio(aspectRatio)
            } else {
                Modifier.fillMaxSize()
            },
        ) {
            if (thumbUrl.isEmpty()) {
                // 未登录没有缩略图：用主题色渐变兜底，不做灰块
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            androidx.compose.ui.graphics.Brush.linearGradient(
                                listOf(
                                    NexioTheme.colorScheme.primary.copy(alpha = 0.85f),
                                    NexioTheme.colorScheme.primary.copy(alpha = 0.45f),
                                ),
                            ),
                        ),
                )
            }
            if (thumbUrl.isNotEmpty()) {
                AsyncImage(
                    model = thumbUrl,
                    contentDescription = tag,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                NexioText(
                    text = tag,
                    fontSize = 10.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (bookmarkCount > 0) {
                    NexioText(
                        text = "${formatCount(bookmarkCount)} 收藏",
                        fontSize = 9.sp,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 1.2万 这类紧凑数字。 */
fun formatCount(value: Int): String = when {
    value >= 10000 -> "%.1f万".format(value / 10000f)
    value >= 1000 -> "%.1fk".format(value / 1000f)
    else -> value.toString()
}
