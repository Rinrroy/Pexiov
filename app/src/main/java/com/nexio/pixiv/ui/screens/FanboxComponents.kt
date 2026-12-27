package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.R
import com.nexio.pixiv.data.FanboxCreator
import com.nexio.pixiv.data.FanboxPlan
import com.nexio.pixiv.data.FanboxPost
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.rememberLoadingNote

/** FANBOX 图片必须带 fanbox.cc 的 Referer 才能加载。 */
@Composable
internal fun FanboxImage(
    url: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current
    val request = remember(url, context) {
        ImageRequest.Builder(context)
            .data(url)
            .addHeader("Referer", "https://www.fanbox.cc/")
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = contentScale,
        modifier = modifier,
    )
}

@Composable
internal fun FanboxChip(
    text: String,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val theme = NexioTheme.colorScheme
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (selected) theme.primary.copy(alpha = 0.16f) else theme.onSurface.copy(alpha = 0.07f),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        NexioText(
            text = text,
            style = NexioTheme.textStyles.footnote1,
            color = if (selected) theme.primary else theme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun FanboxListTail(
    loadingMore: Boolean,
    endReached: Boolean,
    endText: String,
    error: String?,
    onMore: () -> Unit,
    loadingNote: String = rememberLoadingNote(),
) {
    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
        when {
            loadingMore -> NexioText(
                text = loadingNote,
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                NexioText(
                    text = error,
                    style = NexioTheme.textStyles.footnote2,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                )
                FlatTextButton(text = t(R.string.retry), onClick = onMore)
            }
            endReached -> NexioText(
                text = endText,
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            else -> FlatTextButton(text = t(R.string.load_more), onClick = onMore)
        }
    }
}

/** 投稿卡片：封面 + 标题 + 摘要 + 日期 / 会员限定 / 赞与评论 + 标签。 */
@Composable
internal fun FanboxPostCard(post: FanboxPost, onClick: () -> Unit) {
    val theme = NexioTheme.colorScheme
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp), onClick = onClick) {
        Column {
            if (post.coverImageUrl.isNotBlank()) {
                Box {
                    FanboxImage(
                        url = post.coverImageUrl,
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).heightIn(max = 240.dp),
                    )
                    if (post.isPinned) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(50))
                                .background(theme.primary.copy(alpha = 0.9f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            NexioText(
                                text = t(R.string.pinned),
                                style = NexioTheme.textStyles.footnote2,
                                color = theme.onPrimary,
                            )
                        }
                    }
                }
            }
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                NexioText(
                    text = post.title,
                    style = NexioTheme.textStyles.body1,
                    fontWeight = FontWeight.Medium,
                    color = theme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (post.excerpt.isNotBlank()) {
                    NexioText(
                        text = post.excerpt.trim(),
                        style = NexioTheme.textStyles.footnote1,
                        color = theme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val meta = listOfNotNull(
                    fanboxDateLabel(post.publishedAt).takeIf { it.isNotBlank() },
                    fanboxFeeLabel(post),
                    "♥ ${post.likeCount}",
                    "💬 ${post.commentCount}",
                ).joinToString(" · ")
                NexioText(text = meta, style = NexioTheme.textStyles.footnote2, color = theme.onSurfaceVariant)
                if (post.tags.isNotEmpty()) {
                    NexioText(
                        text = post.tags.joinToString("  ") { "#$it" },
                        style = NexioTheme.textStyles.footnote2,
                        color = theme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 推荐 / 搜索里的创作者卡片：封面 + 头像 + 名字 + 分类 + 简介。 */
@Composable
internal fun FanboxCreatorTile(c: FanboxCreator, onClick: () -> Unit) {
    val theme = NexioTheme.colorScheme
    val category = fanboxCategoryLabel(c.category)
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp), onClick = onClick) {
        Column {
            if (c.coverImageUrl.isNotBlank()) {
                FanboxImage(
                    url = c.coverImageUrl,
                    modifier = Modifier.fillMaxWidth().aspectRatio(1620f / 580f).heightIn(max = 190.dp),
                )
            }
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (c.iconUrl.isNotBlank()) {
                    FanboxImage(c.iconUrl, Modifier.size(44.dp).clip(CircleShape))
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NexioText(
                            text = c.name,
                            style = NexioTheme.textStyles.body1,
                            fontWeight = FontWeight.Medium,
                            color = theme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (category.isNotBlank()) {
                            NexioText(text = category, style = NexioTheme.textStyles.footnote2, color = theme.primary, maxLines = 1)
                        }
                    }
                    NexioText(
                        text = "@${c.creatorId}",
                        style = NexioTheme.textStyles.footnote2,
                        color = theme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
            if (c.description.isNotBlank()) {
                NexioText(
                    text = c.description.trim(),
                    style = NexioTheme.textStyles.footnote1,
                    color = theme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                )
            }
        }
    }
}

/** 搜索里的创作者行：头像 + 名字 + @id + 简介。 */
@Composable
internal fun FanboxCreatorRow(c: FanboxCreator, onClick: () -> Unit) {
    val theme = NexioTheme.colorScheme
    val category = fanboxCategoryLabel(c.category)
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(12.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (c.iconUrl.isNotBlank()) {
                FanboxImage(c.iconUrl, Modifier.size(42.dp).clip(CircleShape))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NexioText(
                        text = c.name,
                        style = NexioTheme.textStyles.body2,
                        fontWeight = FontWeight.Medium,
                        color = theme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (category.isNotBlank()) {
                        NexioText(text = category, style = NexioTheme.textStyles.footnote2, color = theme.primary, maxLines = 1)
                    }
                }
                NexioText(
                    text = "@${c.creatorId}",
                    style = NexioTheme.textStyles.footnote2,
                    color = theme.onSurfaceVariant,
                    maxLines = 1,
                )
                if (c.description.isNotBlank()) {
                    NexioText(
                        text = c.description.trim(),
                        style = NexioTheme.textStyles.footnote1,
                        color = theme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun FanboxPlanCard(plan: FanboxPlan, onClick: () -> Unit) {
    val theme = NexioTheme.colorScheme
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(12.dp), onClick = onClick) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NexioText(
                    text = plan.title,
                    style = NexioTheme.textStyles.body2,
                    fontWeight = FontWeight.Medium,
                    color = theme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                NexioText(
                    text = "¥${plan.fee} / " + t(R.string.month),
                    style = NexioTheme.textStyles.footnote1,
                    color = theme.primary,
                    maxLines = 1,
                )
            }
            if (plan.description.isNotBlank()) {
                NexioText(
                    text = plan.description.trim(),
                    style = NexioTheme.textStyles.footnote1,
                    color = theme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            NexioText(
                text = t(R.string.join_subscribe) + " →",
                style = NexioTheme.textStyles.footnote2,
                color = theme.primary,
            )
        }
    }
}

/** 首页入口卡：搜索 / 我关注的作者。 */
@Composable
internal fun FanboxEntryCard(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val theme = NexioTheme.colorScheme
    Card(modifier = modifier, insideMargin = PaddingValues(horizontal = 12.dp, vertical = 12.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NexioText(
                text = text,
                style = NexioTheme.textStyles.footnote1,
                color = theme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
