package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.CommentsApi
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.WorkComment

/** 详情页内嵌评论区的状态：只拉前几条，更多进评论页看。 */
@Stable
class InlineCommentsState {
    var items by mutableStateOf<List<WorkComment>>(emptyList())
        internal set
    var hasNext by mutableStateOf(false)
        internal set
    var loading by mutableStateOf(false)
        internal set
    var loaded by mutableStateOf(false)
        internal set
    var error by mutableStateOf<String?>(null)
        internal set
}

/** 内嵌评论区拉前 [limit] 条顶层评论；[enabled] 等详情页转场落定后再放行，免得动画中发请求。 */
@Composable
internal fun rememberInlineComments(
    novel: Boolean,
    id: Long,
    enabled: Boolean,
    limit: Int = 3,
): InlineCommentsState {
    val state = remember(novel, id) { InlineCommentsState() }
    LaunchedEffect(state, enabled) {
        if (!enabled || state.loaded || state.loading) return@LaunchedEffect
        state.loading = true
        state.error = null
        runCatching { CommentsApi.roots(novel, id, 0, limit) }
            .onSuccess { page ->
                state.items = page.items
                state.hasNext = page.hasNext
                state.loaded = true
            }
            .onFailure { state.error = ErrorText.of(it) }
        state.loading = false
    }
    return state
}

/**
 * 详情页「评论」区块（参考官方布局：作者的其他作品下面、相关推荐上面）：
 * 标题 → 「添加评论…」入口行 → 前几条评论 → 「查看更多」。
 *
 * 整块作为一个全宽 item 放进详情列表；点「添加评论…」/「查看更多」交给调用方处理。
 */
@Composable
internal fun InlineCommentsSection(
    state: InlineCommentsState,
    onAddComment: () -> Unit,
    onOpenAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = NexioTheme.colorScheme
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SmallTitle(text = "评论")
        Card(
            onClick = onAddComment,
            modifier = Modifier.fillMaxWidth(),
            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier.size(32.dp).clip(CircleShape).background(scheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    NexioText(
                        text = "✎",
                        style = NexioTheme.textStyles.footnote2,
                        color = scheme.onPrimaryContainer,
                    )
                }
                NexioText(
                    text = "添加评论…",
                    style = NexioTheme.textStyles.body2,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                NexioText(
                    text = "去网页",
                    style = NexioTheme.textStyles.footnote2,
                    color = scheme.primary,
                )
            }
        }
        when {
            state.loading && state.items.isEmpty() -> LoadingNote()
            state.error != null && state.items.isEmpty() -> NexioText(
                text = state.error.orEmpty(),
                style = NexioTheme.textStyles.footnote2,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            state.items.isEmpty() && state.loaded -> NexioText(
                text = "还没有评论喵",
                style = NexioTheme.textStyles.footnote2,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            else -> {
                state.items.forEach { comment ->
                    CommentCard {
                        CommentItem(comment = comment, onOpenUser = null)
                    }
                }
            }
        }
        if (state.items.isNotEmpty() || state.hasNext) {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                FlatTextButton(text = "查看更多", onClick = onOpenAll)
            }
        }
    }
}

/** 一条评论的卡片外壳（评论页里也用它包回复与展开）。 */
@Composable
internal fun CommentCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Card(modifier = modifier.fillMaxWidth(), insideMargin = PaddingValues(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            content()
        }
    }
}

/**
 * 一条评论的行：头像 + 名字 + 日期 + 正文（或表情贴纸图）。
 *
 * @param onOpenUser 传了就整行可点（进作者主页）；内嵌区块不看主页可传 null。
 */
@Composable
internal fun CommentItem(
    comment: WorkComment,
    onOpenUser: ((Long) -> Unit)?,
    modifier: Modifier = Modifier,
    avatarSize: Dp = 34.dp,
    small: Boolean = false,
) {
    val scheme = NexioTheme.colorScheme
    val clickable = onOpenUser != null && comment.userId > 0L
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (clickable) Modifier.clickable { onOpenUser?.invoke(comment.userId) } else Modifier),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier.size(avatarSize).clip(CircleShape).background(scheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            NexioText(
                text = comment.userName.take(1),
                style = NexioTheme.textStyles.footnote2,
                color = scheme.onPrimaryContainer,
            )
            if (comment.avatarUrl.isNotEmpty()) {
                AsyncImage(
                    model = comment.avatarUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NexioText(
                    text = comment.userName,
                    style = NexioTheme.textStyles.footnote1,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (comment.date.isNotBlank()) {
                    NexioText(
                        text = comment.date,
                        style = NexioTheme.textStyles.footnote2,
                        color = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                        maxLines = 1,
                    )
                }
            }
            if (!comment.stampId.isNullOrBlank()) {
                // 表情贴纸评论：官方 App 画贴纸图（方块大图），没有文字
                AsyncImage(
                    model = CommentsApi.stampUrl(comment.stampId.orEmpty()),
                    contentDescription = "表情贴纸",
                    modifier = Modifier
                        .size(112.dp)
                        .clip(RoundedCornerShape(10.dp)),
                    contentScale = ContentScale.Fit,
                )
            } else {
                val prefix = comment.replyToName?.let { "回复 @$it：" } ?: ""
                if (prefix.isNotEmpty() || comment.text.isNotBlank()) {
                    NexioText(
                        text = prefix + comment.text,
                        style = if (small) NexioTheme.textStyles.footnote1 else NexioTheme.textStyles.body2,
                        color = scheme.onSurface,
                    )
                }
            }
        }
    }
}
