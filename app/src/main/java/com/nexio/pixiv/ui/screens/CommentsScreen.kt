package com.nexio.pixiv.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.nexio.pixiv.data.CommentsApi
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.WorkComment
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NexioSubPage
import kotlinx.coroutines.launch

/**
 * 作品评论区（只读）：插画 / 漫画 / 小说共用。
 *
 * 顶层评论按 `offset` 分页（每页 30 条，`hasNext` 为真时可以再加载）；
 * 带回复的评论点一下展开回复（`/comments/replies` 按 page 翻页）。
 */
@Composable
internal fun CommentsScreen(
    workId: Long,
    novel: Boolean,
    title: String,
    onBack: () -> Unit,
    onOpenUser: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var items by remember(workId) { mutableStateOf<List<WorkComment>>(emptyList()) }
    var hasNext by remember(workId) { mutableStateOf(false) }
    var loading by remember(workId) { mutableStateOf(true) }
    var loadingMore by remember(workId) { mutableStateOf(false) }
    var error by remember(workId) { mutableStateOf<String?>(null) }
    val replies = remember(workId) { mutableStateMapOf<Long, List<WorkComment>>() }
    val replyBusy = remember(workId) { mutableStateMapOf<Long, Boolean>() }
    val replyHasNext = remember(workId) { mutableStateMapOf<Long, Boolean>() }
    val replyPages = remember(workId) { mutableStateMapOf<Long, Int>() }
    val replyExpanded = remember(workId) { mutableStateMapOf<Long, Boolean>() }
    val replyFailed = remember(workId) { mutableStateMapOf<Long, Boolean>() }

    fun loadRoots(reset: Boolean) {
        if (reset) {
            if (!loading && items.isNotEmpty()) loading = true
            error = null
        } else {
            if (loadingMore || !hasNext) return
            loadingMore = true
        }
        val offset = if (reset) 0 else items.size
        scope.launch {
            runCatching { CommentsApi.roots(novel, workId, offset) }
                .onSuccess { page ->
                    items = if (reset) page.items else (items + page.items).distinctBy { it.id }
                    hasNext = page.hasNext
                    error = null
                }
                .onFailure { if (reset && items.isEmpty()) error = ErrorText.of(it) }
            loading = false
            loadingMore = false
        }
    }

    fun loadReplies(commentId: Long, more: Boolean) {
        if (replyBusy[commentId] == true) return
        val page = if (more) (replyPages[commentId] ?: 1) + 1 else 1
        replyBusy[commentId] = true
        replyFailed[commentId] = false
        scope.launch {
            runCatching { CommentsApi.replies(novel, commentId, page) }
                .onSuccess { res ->
                    val old = if (more) replies[commentId].orEmpty() else emptyList()
                    replies[commentId] = (old + res.items).distinctBy { it.id }
                    replyHasNext[commentId] = res.hasNext
                    replyPages[commentId] = page
                    replyExpanded[commentId] = true
                }
                .onFailure { replyFailed[commentId] = true }
            replyBusy[commentId] = false
        }
    }

    LaunchedEffect(workId) { loadRoots(true) }

    val listState = rememberLazyListState()
    NexioSubPage(
        title = "评论",
        onBack = onBack,
        modifier = modifier.fillMaxSize(),
        recordKey = listOf(workId, items.size, loading, error, replies.size, replyExpanded.size),
    ) { behavior, _, _ ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .scrollEdge(listState, behavior)
                .collapsibleTopInset(behavior)
                .nestedScroll(behavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = subPageTopPadding(hasSmallTitle = false),
                bottom = 40.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "head") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    NexioText(
                        text = title.ifBlank { if (novel) "小说" else "作品" },
                        style = NexioTheme.textStyles.body2,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    NexioText(
                        text = if (hasNext) "已加载 ${items.size} 条评论，还能往下翻喵" else "共 ${items.size} 条评论 · 只看评论，发评论要去网页喵",
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            when {
                loading && items.isEmpty() -> item(key = "loading") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                        LoadingNote()
                    }
                }
                error != null && items.isEmpty() -> item(key = "error") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        NexioText(
                            text = error.orEmpty(),
                            style = NexioTheme.textStyles.body2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                        FlatTextButton(text = "重试", onClick = { loadRoots(true) })
                    }
                }
                items.isEmpty() -> item(key = "empty") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                        NexioText(
                            text = "还没有评论喵",
                            style = NexioTheme.textStyles.body2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    items(items, key = { it.id }) { comment ->
                        CommentCard(
                            comment = comment,
                            replies = replies[comment.id].orEmpty(),
                            replyExpanded = replyExpanded[comment.id] == true,
                            replyBusy = replyBusy[comment.id] == true,
                            replyHasNext = replyHasNext[comment.id] == true,
                            replyFailed = replyFailed[comment.id] == true,
                            onOpenUser = onOpenUser,
                            onLoadReplies = { loadReplies(comment.id, more = false) },
                            onLoadMoreReplies = { loadReplies(comment.id, more = true) },
                        )
                    }
                    if (loadingMore) {
                        item(key = "more-loading") {
                            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                LoadingMoreNote()
                            }
                        }
                    } else if (hasNext) {
                        item(key = "more") {
                            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                FlatTextButton(text = "加载更多评论", onClick = { loadRoots(false) })
                            }
                        }
                    } else {
                        item(key = "end") {
                            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                NexioText(
                                    text = "评论都看完啦喵",
                                    style = NexioTheme.textStyles.footnote2,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentCard(
    comment: WorkComment,
    replies: List<WorkComment>,
    replyExpanded: Boolean,
    replyBusy: Boolean,
    replyHasNext: Boolean,
    replyFailed: Boolean,
    onOpenUser: (Long) -> Unit,
    onLoadReplies: () -> Unit,
    onLoadMoreReplies: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CommentRow(comment, onOpenUser)
            if (comment.hasReplies && !replyExpanded) {
                if (replyBusy) {
                    LoadingMoreNote()
                } else {
                    FlatTextButton(
                        text = if (replyFailed) "回复没读到，点我重试" else "查看回复",
                        onClick = onLoadReplies,
                    )
                }
            }
            if (replyExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NexioTheme.colorScheme.surfaceContainer, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    replies.forEach { reply -> CommentRow(reply, onOpenUser, small = true) }
                    if (replyBusy) {
                        LoadingMoreNote()
                    } else if (replyHasNext) {
                        FlatTextButton(text = "更多回复", onClick = onLoadMoreReplies)
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentRow(comment: WorkComment, onOpenUser: (Long) -> Unit, small: Boolean = false) {
    val scheme = NexioTheme.colorScheme
    val avatar = if (small) 26.dp else 34.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = comment.userId > 0L) { onOpenUser(comment.userId) },
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier.size(avatar).clip(CircleShape).background(scheme.primaryContainer),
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
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NexioText(
                    text = comment.userName,
                    style = NexioTheme.textStyles.footnote1,
                    color = scheme.onSurfaceVariant,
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
            val prefix = comment.replyToName?.let { "回复 @$it：" } ?: ""
            NexioText(
                text = prefix + comment.text,
                style = if (small) NexioTheme.textStyles.footnote1 else NexioTheme.textStyles.body2,
                color = scheme.onSurface,
            )
        }
    }
}
