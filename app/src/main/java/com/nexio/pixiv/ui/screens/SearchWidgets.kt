package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.R
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Delete
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.RecommendedTag
import com.nexio.pixiv.data.SearchHistory
import com.nexio.pixiv.data.SearchQuery
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.TagTile
import com.nexio.pixiv.ui.components.stateItem

/**
 * 搜索落地页（未搜索时）的头部条目：我的标签 / 搜索历史 / 类型分段控件。
 * 标签墙与「用户·推荐用户」列表共用，切类型时搜索历史和分段控件都还在。
 */
@OptIn(ExperimentalFoundationApi::class)
internal fun LazyListScope.searchLandingItems(
    history: SearchHistory,
    favorites: com.nexio.pixiv.data.TagFavorites?,
    onPickTag: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onPickFavorite: (String) -> Unit,
    historyDeleteMode: Boolean,
    onHistoryDeleteModeChange: (Boolean) -> Unit,
    favoriteDeleteMode: Boolean = false,
    onFavoriteDeleteModeChange: (Boolean) -> Unit = {},
) {
        // 我的标签：收藏的标签排在最前，点一下拼成多标签搜索
        val favoriteItems = favorites?.items.orEmpty()
        if (favoriteItems.isNotEmpty()) {
            item(key = "favorite-block") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SmallTitle(text = "我的标签", modifier = Modifier.weight(1f))
                        if (favoriteDeleteMode) {
                            // 管理态：纯文字「全部删除 | 完成」，与搜索历史一致
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                NexioText(
                                    text = "全部删除",
                                    style = NexioTheme.textStyles.footnote1,
                                    color = NexioTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .continuousClip(6.dp)
                                        .clickable {
                                            favorites?.clear()
                                            onFavoriteDeleteModeChange(false)
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                                NexioText(
                                    text = "|",
                                    style = NexioTheme.textStyles.footnote2,
                                    color = NexioTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                )
                                NexioText(
                                    text = "完成",
                                    style = NexioTheme.textStyles.footnote1,
                                    color = NexioTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .continuousClip(6.dp)
                                        .clickable { onFavoriteDeleteModeChange(false) }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(ContinuousCapsule)
                                    .clickable { onFavoriteDeleteModeChange(true) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = NexioIcons.Delete,
                                    contentDescription = "管理我的标签",
                                    tint = NexioTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        favoriteItems.forEach { tag ->
                            Row(
                                modifier = Modifier
                                    .clip(ContinuousCapsule())
                                    .background(if (NexioTheme.isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.06f))
                                    .then(
                                        if (favoriteDeleteMode) {
                                            Modifier
                                        } else {
                                            Modifier.clickable { onPickFavorite(tag) }
                                        }
                                    )
                                    .padding(
                                        start = 14.dp,
                                        end = if (favoriteDeleteMode) 8.dp else 14.dp,
                                        top = 7.dp,
                                        bottom = 7.dp,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                NexioText(
                                    text = "#$tag",
                                    style = NexioTheme.textStyles.footnote1,
                                    color = NexioTheme.colorScheme.primary,
                                    maxLines = 1,
                                )
                                if (favoriteDeleteMode) {
                                    Icon(
                                        imageVector = PexiovIcons.Close,
                                        contentDescription = "删除标签",
                                        tint = NexioTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .padding(start = 6.dp)
                                            .size(16.dp)
                                            .clickable { favorites?.remove(tag) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (history.items.isNotEmpty()) {
            item(key = "history-block") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SmallTitle(text = "搜索历史", modifier = Modifier.weight(1f))
                        if (historyDeleteMode) {
                            // 管理态：纯文字「全部删除 | 完成」，不用大按钮
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                NexioText(
                                    text = "全部删除",
                                    style = NexioTheme.textStyles.footnote1,
                                    color = NexioTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .continuousClip(6.dp)
                                        .clickable {
                                            history.clear()
                                            onHistoryDeleteModeChange(false)
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                                NexioText(
                                    text = "|",
                                    style = NexioTheme.textStyles.footnote2,
                                    color = NexioTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                                )
                                NexioText(
                                    text = "完成",
                                    style = NexioTheme.textStyles.footnote1,
                                    color = NexioTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .continuousClip(6.dp)
                                        .clickable { onHistoryDeleteModeChange(false) }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                )
                            }
                        } else {
                            // 平时：一颗小删除图标，点了进入管理态
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(ContinuousCapsule)
                                    .clickable { onHistoryDeleteModeChange(true) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = NexioIcons.Delete,
                                    contentDescription = "管理搜索历史",
                                    tint = NexioTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                    // 胶囊流：一行挤多个；点搜索。管理态下每颗右侧多一个叉号，点叉号删除该条。
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        history.items.forEach { word ->
                            Row(
                                modifier = Modifier
                                    .clip(ContinuousCapsule())
                                    .background(if (NexioTheme.isDark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.06f))
                                    .then(
                                        if (historyDeleteMode) {
                                            Modifier
                                        } else {
                                            Modifier.clickable { onPickTag(word) }
                                        }
                                    )
                                    .padding(
                                        start = 14.dp,
                                        end = if (historyDeleteMode) 8.dp else 14.dp,
                                        top = 7.dp,
                                        bottom = 7.dp,
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                NexioText(
                                    text = word,
                                    style = NexioTheme.textStyles.footnote1,
                                    maxLines = 1,
                                )
                                if (historyDeleteMode) {
                                    Icon(
                                        imageVector = PexiovIcons.Close,
                                        contentDescription = "删除历史",
                                        tint = NexioTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .padding(start = 6.dp)
                                            .size(16.dp)
                                            .clickable { history.remove(word) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        // 搜索类型改由搜索框右部胶囊下拉选择，这里只用 NexioUI 标准分割线隔开个人区与热门标签/推荐用户；
        // LazyColumn item 间距 8dp + 这里上下各 12dp = 与上下内容各 20dp，左右各内缩 8dp
        if (history.items.isNotEmpty()) {
            item(key = "landing-divider") {
                HorizontalDivider(modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp))
            }
        }
}

/** 标签墙：四列两行，每列上下两格高度互补，整块上下边缘齐平但仍不对称。 */
@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun TagWall(
    pending: Boolean,
    tags: List<RecommendedTag>,
    history: SearchHistory,
    onPickTag: (String) -> Unit,
    modifier: Modifier = Modifier,
    /** 收藏的标签：点一下拼进搜索词，长按取消收藏。 */
    favorites: com.nexio.pixiv.data.TagFavorites? = null,
    onToggleFavorite: (String) -> Unit = {},
    onPickFavorite: (String) -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 60.dp),
    state: LazyListState = rememberLazyListState(),
    historyDeleteMode: Boolean = false,
    onHistoryDeleteModeChange: (Boolean) -> Unit = {},
    favoriteDeleteMode: Boolean = false,
    onFavoriteDeleteModeChange: (Boolean) -> Unit = {},
    /** 用户页落地内容（推荐用户）；非空时代替热门标签区，保证三个类型共用同一个分段控件实例。 */
    userSection: (LazyListScope.() -> Unit)? = null,
) {
    LazyColumn(
        state = state,
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        searchLandingItems(
            history = history,
            favorites = favorites,
            onPickTag = onPickTag,
            onToggleFavorite = onToggleFavorite,
            onPickFavorite = onPickFavorite,
            historyDeleteMode = historyDeleteMode,
            onHistoryDeleteModeChange = onHistoryDeleteModeChange,
            favoriteDeleteMode = favoriteDeleteMode,
            onFavoriteDeleteModeChange = onFavoriteDeleteModeChange,
        )
        if (userSection != null) {
            userSection()
        } else {
        if (tags.isEmpty() && pending) {
            stateItem(state) { LoadingNote() }
        } else if (tags.isEmpty() && history.items.isEmpty() && favorites?.items.isNullOrEmpty()) {
            stateItem(state) { EmptyState(t(R.string.local_ui_0116)) }
        }
        if (tags.isNotEmpty()) {
            // 整个热门标签区做成 sticky：滚动时贴在顶栏下方不动，历史列表在它下面滚，
            // 这样标签永远不会被顶到「热度 / 最新 / 筛选」下面去叠字。
            item(key = "tag-block") {
                Column(
                    modifier = Modifier.padding(
                        top = if (history.items.isEmpty() && favorites?.items.orEmpty().isNotEmpty()) 4.dp else 0.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        NexioText(
                            text = if (AuthManager.isLoggedIn) "热门标签" else "推荐标签",
                            style = NexioTheme.textStyles.body1,
                            color = NexioTheme.colorScheme.onSurface,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                        NexioText(
                            text = "长按即可收藏标签喵～",
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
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
                                            onClick = { onPickTag(SearchQuery.tagToken(tag.tag)) },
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
                                            onClick = { onPickTag(SearchQuery.tagToken(tag.tag)) },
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
}

/** 每列两格加起来的高度（单位：列宽），各列相同 → 整块上下边缘齐平。 */
private const val TagBlockFraction = 2.2f

/** 每列上格占的高度比例，互为错落。 */
private fun tagTopFraction(column: Int): Float = when (column % 3) {
    0 -> 0.98f
    1 -> 1.18f
    else -> 0.80f
}
