package com.nexio.pixiv.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousClip

/**
 * 标签：纯文字，不做胶囊底板（pixiv 详情页的标签就是一串可点的文字）。
 *
 * [count] 有值时后面跟作品数，搜索页的标签墙用得上。
 */
@Composable
fun TagChip(
    tag: String,
    modifier: Modifier = Modifier,
    count: Int = 0,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        NexioText(
            text = "#$tag",
            style = NexioTheme.textStyles.footnote1,
            color = if (selected) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        if (count > 0) {
            NexioText(
                text = formatCount(count),
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/**
 * 标签行：按可用宽度自动换行。
 *
 * 用手动分行而不是 weight：weight 会把每个标签压成等分的 1/4 宽，
 * 长标签（`#VOCALOID`）直接被截断；这里让每个胶囊按自身文字取宽。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagFlow(
    tags: List<String>,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    maxRows: Int = 3,
) {
    if (tags.isEmpty()) return
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxLines = maxRows,
    ) {
        tags.forEach { tag ->
            TagChip(tag = tag, onClick = { onPick(tag) })
        }
    }
}

/** 数据胶囊：一个数字 + 一行说明，用于详情页的浏览 / 收藏 / 点赞。 */
@Composable
fun StatPill(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        NexioText(
            text = value,
            style = NexioTheme.textStyles.body1,
            color = NexioTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        NexioText(
            text = label,
            style = NexioTheme.textStyles.footnote2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/**
 * 标签信息卡：搜某个标签时压在结果上方，展示 pixiv 官方词条（pixpedia 简介 + 官方封面）。
 * 没有词条的标签不展示，避免占位空卡。
 */
@Composable
fun TagInfoCard(
    info: com.nexio.pixiv.data.TagInfo,
    modifier: Modifier = Modifier,
    /** 是否已收藏该标签。 */
    favorite: Boolean = false,
    /** 传了才显示收藏星标。 */
    onToggleFavorite: (() -> Unit)? = null,
) {
    if (!info.hasPixpedia) return
    Card(modifier = modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (info.coverUrl.isNotEmpty()) {
                coil.compose.AsyncImage(
                    model = info.coverUrl,
                    contentDescription = info.tag,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .continuousClip(14.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NexioText(
                        text = "#${info.tag}",
                        style = NexioTheme.textStyles.body1,
                        color = NexioTheme.colorScheme.primary,
                        maxLines = 1,
                        modifier = Modifier.weight(1f),
                    )
                    // 收藏这个标签：加进搜索页的「我的标签」，方便下次叠加搜索
                    onToggleFavorite?.let { toggle ->
                        androidx.compose.material3.Icon(
                            imageVector = if (favorite) NexioIcons.FavoritesFill else NexioIcons.Favorites,
                            contentDescription = if (favorite) "取消收藏标签" else "收藏标签",
                            tint = if (favorite) {
                                NexioTheme.colorScheme.primary
                            } else {
                                NexioTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .size(22.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .clickable { toggle() }
                                .padding(2.dp),
                        )
                    }
                }
                NexioText(
                    text = info.abstract,
                    style = NexioTheme.textStyles.footnote2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
    }
}
