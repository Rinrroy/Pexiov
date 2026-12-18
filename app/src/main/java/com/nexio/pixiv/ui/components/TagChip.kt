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
