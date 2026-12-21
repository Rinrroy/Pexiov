package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousClip

/**
 * 标签：椭圆形胶囊，整颗可点，比纯文字更好按。
 *
 * [translation] 有值时作为第二行小字显示译文；[count] 有值时后面跟作品数。
 */
@Composable
fun TagChip(
    tag: String,
    modifier: Modifier = Modifier,
    count: Int = 0,
    translation: String = "",
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = if (selected) {
        NexioTheme.colorScheme.primary.copy(alpha = 0.14f)
    } else {
        NexioTheme.colorScheme.onSurface.copy(alpha = 0.06f)
    }
    val shown = translation.trim().takeIf { it.isNotEmpty() && it != tag } ?: ""
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            NexioText(
                text = "#$tag",
                style = NexioTheme.textStyles.footnote1,
                color = if (selected) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
        if (shown.isNotEmpty()) {
            NexioText(
                text = shown,
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 标签行：按可用宽度自动换行。每颗胶囊按自身文字取宽，长标签不会被压扁截断。
 *
 * @param translations 标签原名 -> 译文，有就显示在胶囊第二行。
 * @param maxRows 最多几行；0 表示不限制。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagFlow(
    tags: List<String>,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    translations: Map<String, String> = emptyMap(),
    maxRows: Int = 0,
) {
    if (tags.isEmpty()) return
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxLines = if (maxRows > 0) maxRows else Int.MAX_VALUE,
    ) {
        tags.forEach { tag ->
            TagChip(
                tag = tag,
                translation = translations[tag].orEmpty(),
                onClick = { onPick(tag) },
            )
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
 * 标签信息卡：搜某个标签时压在结果上方，展示 pixiv 官方词条（pixpedia）。
 *
 * 折叠时只露译名、读音与摘要；展开后给出完整 pixpedia 详述与同级 / 下级标签，标签可直接点去搜。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagInfoCard(
    info: com.nexio.pixiv.data.TagInfo,
    modifier: Modifier = Modifier,
    /** 是否已收藏该标签。 */
    favorite: Boolean = false,
    /** 传了才显示收藏星标。 */
    onToggleFavorite: (() -> Unit)? = null,
    /** 点相关标签时回调。 */
    onPickTag: ((String) -> Unit)? = null,
) {
    if (!info.hasPixpedia) return
    val t: (String) -> String = { com.nexio.pixiv.data.I18n.t(it) }
    var expanded by remember(info.tag) { mutableStateOf(false) }
    val related = (info.children + info.siblings).distinct().filter { it != info.tag }
    val hasMore = info.description.isNotBlank() || related.isNotEmpty() || info.abstract.length > 64
    val reading = listOf(info.yomigana, info.romaji)
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .joinToString(" · ")
    Card(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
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
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (info.translation.isNotBlank() && info.translation != info.tag) {
                            NexioText(
                                text = "  ${info.translation}",
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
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
                                    .size(26.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .clickable { toggle() }
                                    .padding(2.dp),
                            )
                        }
                    }
                    if (reading.isNotEmpty()) {
                        NexioText(
                            text = reading,
                            style = NexioTheme.textStyles.footnote2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (info.abstract.isNotBlank()) {
                NexioText(
                    text = info.abstract,
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (expanded && info.description.isNotBlank()) {
                HorizontalDivider()
                NexioText(
                    text = info.description,
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurface,
                )
            }
            if (expanded && related.isNotEmpty()) {
                HorizontalDivider()
                NexioText(
                    text = t("相关标签"),
                    style = NexioTheme.textStyles.footnote2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    related.forEach { tag ->
                        TagChip(
                            tag = tag,
                            onClick = { onPickTag?.invoke(tag) },
                        )
                    }
                }
            }
            if (hasMore) {
                FlatTextButton(
                    text = t(if (expanded) "收起" else "展开更多"),
                    onClick = { expanded = !expanded },
                )
            }
        }
    }
}
