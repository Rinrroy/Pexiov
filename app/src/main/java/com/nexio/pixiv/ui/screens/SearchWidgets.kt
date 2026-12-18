package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.nexio.pixiv.data.RecommendedTag
import com.nexio.pixiv.data.SearchHistory
import com.nexio.pixiv.ui.components.TagTile

/** 标签墙：四列两行，每列上下两格高度互补，整块上下边缘齐平但仍不对称。 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun TagWall(
    tags: List<RecommendedTag>,
    history: SearchHistory,
    onPickTag: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** 收藏的标签：点一下拼进搜索词，长按取消收藏。 */
    favorites: com.nexio.pixiv.data.TagFavorites? = null,
    onToggleFavorite: (String) -> Unit = {},
    onPickFavorite: (String) -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 32.dp),
    state: LazyListState = rememberLazyListState(),
) {
    // 长按某颗历史胶囊后进入「可删」状态；状态必须留在 Composable 里，不能写进 LazyListScope
    var editingWord by remember { mutableStateOf<String?>(null) }
    LazyColumn(
        state = state,
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 我的标签：收藏的标签排在最前，点一下拼成多标签搜索
        val favoriteItems = favorites?.items.orEmpty()
        if (favoriteItems.isNotEmpty()) {
            item(key = "favorite-head") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SmallTitle(text = "我的标签", modifier = Modifier.weight(1f))
                    NexioText(
                        text = "点选叠加 · 长按移除",
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item(key = "favorite-flow") {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    favoriteItems.forEach { tag ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(NexioTheme.colorScheme.primary.copy(alpha = 0.12f))
                                .combinedClickable(
                                    onClick = { onPickFavorite(tag) },
                                    onLongClick = { onToggleFavorite(tag) },
                                )
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        ) {
                            NexioText(
                                text = "#$tag",
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.primary,
                                maxLines = 1,
                            )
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
            item(key = "history-flow") {
                // 胶囊流：一行挤多个，比一人一行的列表省一大截高度。
                // 长按某一颗 → 它换成「词 + ×」，点 × 删这条；点词本身取消编辑状态。
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    history.items.forEach { word ->
                        val editing = editingWord == word
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(
                                    if (editing) {
                                        NexioTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    } else {
                                        NexioTheme.colorScheme.onSurface.copy(alpha = 0.07f)
                                    },
                                )
                                .pointerInput(word, editing) {
                                    detectTapGestures(
                                        onLongPress = { editingWord = word },
                                        onTap = {
                                            if (editing) {
                                                editingWord = null
                                            } else {
                                                onPickTag(word)
                                            }
                                        },
                                    )
                                }
                                .padding(start = 14.dp, end = if (editing) 6.dp else 14.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            NexioText(
                                text = word,
                                style = NexioTheme.textStyles.footnote1,
                                maxLines = 1,
                            )
                            if (editing) {
                                Icon(
                                    imageVector = NexioIcons.Basic.Close,
                                    contentDescription = "删除这条历史",
                                    tint = NexioTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(RoundedCornerShape(50))
                                        .clickable {
                                            history.remove(word)
                                            editingWord = null
                                        },
                                )
                            }
                        }
                    }
                }
            }
        }
        if (tags.isNotEmpty()) {
            // 整个热门标签区做成 sticky：滚动时贴在顶栏下方不动，历史列表在它下面滚，
            // 这样标签永远不会被顶到「热度 / 最新 / 筛选」下面去叠字。
            stickyHeader(key = "tag-block") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallTitle(
                        text = if (AuthManager.isLoggedIn) "热门标签" else "推荐标签",
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    tags.chunked(6).forEachIndexed { _, chunk ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(3) { col ->
                                val top = chunk.getOrNull(col)
                                val bottom = chunk.getOrNull(col + 3)
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    top?.let { tag ->
                                        TagTile(
                                            tag = tag.tag,
                                            thumbUrl = tag.thumbUrl,
                                            bookmarkCount = tag.bookmarkCount,
                                            favorite = favorites?.contains(tag.tag) == true,
                                            aspectRatio = 1f / tagTopFraction(col),
                                            onClick = { onPickTag(tag.tag) },
                                            onLongClick = { onToggleFavorite(tag.tag) },
                                        )
                                    }
                                    bottom?.let { tag ->
                                        TagTile(
                                            tag = tag.tag,
                                            thumbUrl = tag.thumbUrl,
                                            bookmarkCount = tag.bookmarkCount,
                                            favorite = favorites?.contains(tag.tag) == true,
                                            aspectRatio = 1f / (TagBlockFraction - tagTopFraction(col)),
                                            onClick = { onPickTag(tag.tag) },
                                            onLongClick = { onToggleFavorite(tag.tag) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 每列两格加起来的高度（单位：列宽），各列相同 → 整块上下边缘齐平。 */
private const val TagBlockFraction = 2.2f

/** 每列上格占的高度比例，互为错落。 */
private fun tagTopFraction(column: Int): Float = when (column % 3) {
    0 -> 0.98f
    1 -> 1.18f
    else -> 0.80f
}
