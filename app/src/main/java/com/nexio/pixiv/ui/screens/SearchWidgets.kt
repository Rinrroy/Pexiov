package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Check
import com.haooz.nexioui.icon.basic.Close
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.PixivUser
import com.nexio.pixiv.data.RecommendedTag
import com.nexio.pixiv.data.SearchHistory
import com.nexio.pixiv.ui.components.TagTile

/** 筛选选项：竖排单选行（miuix 设置行风格），行高压紧，靠滚动区限高。 */
@Composable
internal fun FilterChipRows(
    options: List<Pair<Int, String>>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
        Column(modifier = Modifier.padding(vertical = 2.dp)) {
            options.forEach { (value, label) ->
                com.haooz.nexioui.basiccomponent.BasicComponent(
                    title = label,
                    onClick = { onSelect(value) },
                    role = androidx.compose.ui.semantics.Role.RadioButton,
                    // 默认 insideMargin 太高，压到 6dp 才能一屏放下两组
                    insideMargin = PaddingValues(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                    endActions = {
                        if (value == selected) {
                            Icon(
                                imageVector = NexioIcons.Basic.Check,
                                contentDescription = "已选",
                                tint = NexioTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                )
            }
        }
    }
}

/** 标签墙：四列两行，每列上下两格高度互补，整块上下边缘齐平但仍不对称。 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun TagWall(
    tags: List<RecommendedTag>,
    history: SearchHistory,
    onPickTag: (String) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 32.dp),
    state: LazyListState = rememberLazyListState(),
) {
    LazyColumn(
        state = state,
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (tags.isNotEmpty()) {
            // 整个热门标签区做成 sticky：滚动时贴在顶栏下方不动，历史列表在它下面滚，
            // 这样标签永远不会被顶到「热度 / 最新 / 筛选」下面去叠字。
            stickyHeader(key = "tag-block") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallTitle(
                        text = if (AuthManager.isLoggedIn) "热门标签" else "推荐标签",
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    tags.chunked(8).forEachIndexed { band, chunk ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(4) { col ->
                                val top = chunk.getOrNull(col)
                                val bottom = chunk.getOrNull(col + 4)
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    top?.let { tag ->
                                        TagTile(
                                            tag = tag.tag,
                                            thumbUrl = tag.thumbUrl,
                                            bookmarkCount = tag.bookmarkCount,
                                            aspectRatio = 1f / tagTopFraction(col),
                                            onClick = { onPickTag(tag.tag) },
                                        )
                                    }
                                    bottom?.let { tag ->
                                        TagTile(
                                            tag = tag.tag,
                                            thumbUrl = tag.thumbUrl,
                                            bookmarkCount = tag.bookmarkCount,
                                            aspectRatio = 1f / (TagBlockFraction - tagTopFraction(col)),
                                            onClick = { onPickTag(tag.tag) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (history.items.isNotEmpty()) {
            item(key = "history-head") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SmallTitle(text = "搜索历史", modifier = Modifier.weight(1f))
                    FlatTextButton(text = "清空", onClick = { history.clear() })
                }
            }
            items(history.items, key = { "h-$it" }) { word ->
                Card(onClick = { onPickTag(word) }, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NexioText(
                            text = word,
                            style = NexioTheme.textStyles.footnote1,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                        FlatIconButton(
                            onClick = { history.remove(word) },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = NexioIcons.Basic.Close,
                                contentDescription = "删除这条历史",
                                tint = NexioTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 每列两格加起来的高度（单位：列宽），各列相同 → 整块上下边缘齐平。 */
private const val TagBlockFraction = 1.8f

/** 每列上格占的高度比例，互为错落。 */
private fun tagTopFraction(column: Int): Float = when (column % 4) {
    0 -> 0.86f
    1 -> 0.94f
    2 -> 0.82f
    else -> 0.90f
}

/** 画师行：头像 + 名字 + UID，点击去 pixiv 主页。 */
@Composable
internal fun UserRow(user: PixivUser, modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    Card(
        onClick = { runCatching { uriHandler.openUri(user.profileUrl) } },
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(NexioTheme.colorScheme.primary.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                NexioText(
                    text = user.name.take(1),
                    fontSize = 16.sp,
                    color = NexioTheme.colorScheme.primary,
                )
                if (user.avatarUrl.isNotEmpty()) {
                    AsyncImage(
                        model = user.avatarUrl,
                        contentDescription = user.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                NexioText(
                    text = user.name,
                    style = NexioTheme.textStyles.footnote1,
                    maxLines = 1,
                )
                NexioText(
                    text = "UID ${user.userId}",
                    style = NexioTheme.textStyles.footnote2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}
