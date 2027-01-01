package com.nexio.pixiv.ui.screens

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.nexio.pixiv.R
import com.nexio.pixiv.data.CommentFailure
import com.nexio.pixiv.data.CommentsApi
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.WorkComment
import com.nexio.pixiv.ui.components.CommentActions
import com.nexio.pixiv.ui.components.CommentComposerPanel
import com.nexio.pixiv.ui.components.CommentDialogs
import com.nexio.pixiv.ui.components.CommentItem
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.commentRowFullBleed
import com.nexio.pixiv.ui.components.commentTextWithinLimit
import com.nexio.pixiv.ui.components.followLoadMore
import com.nexio.pixiv.ui.components.rememberCommentComposerState
import com.nexio.pixiv.ui.components.rememberCommentTranslation
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.ui.components.stateItem
import kotlinx.coroutines.launch

/**
 * 作品评论区：插画 / 漫画 / 小说共用。
 *
 * - 评论条目和详情页内嵌评论区保持同一套扁平整行样式（全宽点击反馈 + 44dp 缩进分隔线）；
 * - 顶层评论按 `offset` 分页（每页 30 条，`hasNext` 为真时可以再加载）；
 * - 带回复的评论点「查看回复」展开（`/comments/replies` 按 page 翻页）；
 * - 写评论 / 回复用底部悬浮输入面板，和详情页发表弹层同套布局，贴纸走弹层；
 * - 自己的评论可以删除（确认后调 `/rpc_delete_comment.php`）。
 */
@Composable
internal fun CommentsScreen(
    workId: Long,
    novel: Boolean,
    title: String,
    onBack: () -> Unit,
    onOpenUser: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onOpenLogin: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember(workId) { mutableStateOf<List<WorkComment>>(emptyList()) }
    var hasNext by remember(workId) { mutableStateOf(false) }
    var loading by remember(workId) { mutableStateOf(true) }
    var loadingMore by remember(workId) { mutableStateOf(false) }
    var error by remember(workId) { mutableStateOf<String?>(null) }
    var closed by remember(workId) { mutableStateOf(false) }
    val replies = remember(workId) { mutableStateMapOf<Long, List<WorkComment>>() }
    val replyBusy = remember(workId) { mutableStateMapOf<Long, Boolean>() }
    val replyHasNext = remember(workId) { mutableStateMapOf<Long, Boolean>() }
    val replyPages = remember(workId) { mutableStateMapOf<Long, Int>() }
    val replyExpanded = remember(workId) { mutableStateMapOf<Long, Boolean>() }
    val replyFailed = remember(workId) { mutableStateMapOf<Long, Boolean>() }

    // 底部悬浮输入面板 / 贴纸弹层 / 删除确认（弹层走 CommentDialogs）
    val composer = rememberCommentComposerState()
    var text by remember(workId) { mutableStateOf("") }
    var replyTarget by remember(workId) { mutableStateOf<WorkComment?>(null) }
    var sending by remember(workId) { mutableStateOf(false) }
    var sendError by remember(workId) { mutableStateOf<String?>(null) }
    var sendNeedLogin by remember(workId) { mutableStateOf(false) }

    fun loadRoots(reset: Boolean) {
        if (reset) {
            loading = true
            error = null
            closed = false
        } else {
            if (loadingMore || !hasNext) return
            loadingMore = true
            error = null
        }
        val offset = if (reset) 0 else items.size
        scope.launch {
            runCatching { CommentsApi.roots(novel, workId, offset) }
                .onSuccess { page ->
                    items = if (reset) page.items else (items + page.items).distinctBy { it.id }
                    hasNext = page.hasNext
                    closed = page.closed
                    error = null
                }
                .onFailure { error = ErrorText.of(it) }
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

    /** 发完评论 / 回复 / 贴纸后刷新：顶层就重拉第一页；回复就把它那条的回复重新拉。 */
    fun refreshAfterPost(parentId: Long?) {
        if (parentId == null) {
            loadRoots(true)
        } else {
            items = items.map { if (it.id == parentId) it.copy(hasReplies = true) else it }
            replies[parentId] = emptyList()
            replyPages.remove(parentId)
            replyHasNext.remove(parentId)
            replyExpanded[parentId] = true
            loadReplies(parentId, more = false)
        }
    }

    fun submit() {
        val body = text.trim()
        if (sending || body.isEmpty() || !commentTextWithinLimit(body)) return
        val parent = replyTarget
        sending = true
        sendError = null
        sendNeedLogin = false
        scope.launch {
            runCatching { CommentsApi.post(novel, workId, body, parent?.id) }
                .onSuccess {
                    sending = false
                    text = ""
                    replyTarget = null
                    Toast.makeText(
                        context,
                        if (parent != null) t(R.string.reply_sent) else t(R.string.comment_sent),
                        Toast.LENGTH_SHORT,
                    ).show()
                    refreshAfterPost(parent?.id)
                }
                .onFailure { err ->
                    sending = false
                    sendError = (err as? CommentFailure)?.message ?: t(R.string.couldnt_post_comment_try_again)
                    sendNeedLogin = (err as? CommentFailure)?.needLogin == true
                }
        }
    }

    LaunchedEffect(workId) { loadRoots(true) }

    val listState = rememberLazyListState()
    // 删除确认 / 贴纸这些弹层要挂到页面自己的 popupHost（二级页不在主屏 Scaffold 里）
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { NexioPopupHost() },
    ) {
        NexioSubPage(
            title = t(R.string.comments),
            onBack = onBack,
            modifier = Modifier.fillMaxSize(),
            recordKey = listOf(workId, items.size, loading, error, replies.size, replyExpanded.size),
            bottomOverlay = { _, backdrop ->
                if (!closed) {
                    CommentComposerPanel(
                        text = text,
                        onTextChange = { text = it },
                        replyToName = replyTarget?.userName,
                        onCancelReply = { replyTarget = null },
                        sending = sending,
                        error = sendError,
                        needLogin = sendNeedLogin,
                        onSend = { submit() },
                        onOpenSticker = {
                            composer.replyTo = replyTarget
                            composer.openStickers()
                        },
                        onOpenLogin = onOpenLogin,
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
                CommentDialogs(
                    state = composer,
                    novel = novel,
                    workId = workId,
                    backdrop = backdrop,
                    onPosted = { parentId -> refreshAfterPost(parentId) },
                    onDeleted = { target ->
                        items = items.filterNot { it.id == target.id }
                        replies.keys.toList().forEach { key ->
                            replies[key] = replies[key].orEmpty().filterNot { it.id == target.id }
                        }
                    },
                    onOpenLogin = onOpenLogin,
                )
            },
        ) { behavior, _, _ ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdge(listState, behavior)
                    .collapsibleTopInset(behavior)
                    .nestedScroll(behavior.nestedScrollConnection)
                    .followLoadMore(
                        enabled = items.isNotEmpty() && hasNext,
                        loading = loadingMore,
                        onLoadMore = { loadRoots(false) },
                        resetKey = listOf(novel, workId),
                    ),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = subPageTopPadding(hasSmallTitle = false),
                    bottom = if (closed) SubPageBottomPadding else 280.dp,
                ),
            ) {
                item(key = "head") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, bottom = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        NexioText(
                            text = title.ifBlank { if (novel) t(R.string.novel) else t(R.string.artwork) },
                            style = NexioTheme.textStyles.body1,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        NexioText(
                            text = when {
                                closed -> t(R.string.comments_closed)
                                hasNext -> I18n.quantity(R.plurals.loaded_comments_count, items.size)
                                else -> I18n.quantity(R.plurals.comments_write_comment_or_reply, items.size)
                            },
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                when {
                    items.isEmpty() -> stateItem(listState) {
                        when {
                            loading -> LoadingNote(text = t(R.string.loading_comments))
                            closed -> EmptyState(t(R.string.comments_closed))
                            error != null -> LoadFailure(error.orEmpty()) { loadRoots(true) }
                            else -> EmptyState(t(R.string.no_comments_yet), detail = t(R.string.local_ui_0073))
                        }
                    }
                    else -> {
                        itemsIndexed(items, key = { _, comment -> comment.id }) { index, comment ->
                            CommentThread(
                                comment = comment,
                                replies = replies[comment.id].orEmpty(),
                                replyExpanded = replyExpanded[comment.id] == true,
                                replyBusy = replyBusy[comment.id] == true,
                                replyHasNext = replyHasNext[comment.id] == true,
                                replyFailed = replyFailed[comment.id] == true,
                                showDivider = index < items.lastIndex,
                                onOpenUser = onOpenUser,
                                onReply = { target ->
                                    replyTarget = target
                                    sendError = null
                                    sendNeedLogin = false
                                },
                                onDelete = { target -> composer.askDelete(target) },
                                onLoadReplies = { loadReplies(comment.id, more = false) },
                                onLoadMoreReplies = { loadReplies(comment.id, more = true) },
                            )
                        }
                        if (error != null) {
                            item(key = "more-retry") { RetryNote(error.orEmpty()) { loadRoots(false) } }
                        } else if (!hasNext) {
                            item(key = "end") {
                                Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                    NexioText(
                                        text = t(R.string.local_ui_0031),
                                        style = NexioTheme.textStyles.footnote2,
                                        fontSize = 14.sp,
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
}

/** 一条顶层评论的完整线程：评论行 + 回复展开区，样式对齐详情页内嵌评论。 */
@Composable
private fun CommentThread(
    comment: WorkComment,
    replies: List<WorkComment>,
    replyExpanded: Boolean,
    replyBusy: Boolean,
    replyHasNext: Boolean,
    replyFailed: Boolean,
    showDivider: Boolean,
    onOpenUser: (Long) -> Unit,
    onReply: (WorkComment) -> Unit,
    onDelete: (WorkComment) -> Unit,
    onLoadReplies: () -> Unit,
    onLoadMoreReplies: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .commentRowFullBleed()
                .fillMaxWidth()
                .clickable(
                    role = Role.Button,
                    onClickLabel = t(R.string.reply),
                    onClick = { onReply(comment) },
                ),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            ) {
                val translation = rememberCommentTranslation(comment)
                CommentItem(comment = comment, onOpenUser = onOpenUser, translation = translation)
                CommentActions(
                    comment = comment,
                    onReply = onReply,
                    onDelete = onDelete,
                    translation = translation,
                )
            }
        }
        if (comment.hasReplies && !replyExpanded) {
            when {
                replyBusy -> LoadingMoreNote(text = I18n.t(R.string.legacy_loading_replies))
                replyFailed -> RetryNote(t(R.string.failed_load), onLoadReplies)
                else -> Box(Modifier.fillMaxWidth().padding(start = 38.dp, bottom = 2.dp)) {
                    CommentThreadLink(text = t(R.string.view_replies), onClick = onLoadReplies)
                }
            }
        }
        if (replyExpanded) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 44.dp, top = 2.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                replies.forEachIndexed { index, reply ->
                    if (index > 0) HorizontalDivider(modifier = Modifier.padding(start = 36.dp))
                    Column(Modifier.fillMaxWidth()) {
                        val replyTranslation = rememberCommentTranslation(reply)
                        CommentItem(
                            comment = reply,
                            onOpenUser = onOpenUser,
                            avatarSize = 26.dp,
                            small = true,
                            translation = replyTranslation,
                        )
                        // 回复线程只支持删自己的（回复某条回复时 parent 要传根评论，这里先不给入口）
                        CommentActions(
                            comment = reply,
                            onReply = null,
                            onDelete = onDelete,
                            indent = 36.dp,
                            translation = replyTranslation,
                        )
                    }
                }
                if (replyBusy) {
                    LoadingMoreNote(text = I18n.t(R.string.legacy_loading_replies))
                } else if (replyFailed) {
                    RetryNote(onRetry = if (replies.isEmpty()) onLoadReplies else onLoadMoreReplies)
                } else if (replyHasNext) {
                    Box(Modifier.padding(start = 30.dp)) {
                        CommentThreadLink(text = t(R.string.more_replies), onClick = onLoadMoreReplies)
                    }
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(modifier = Modifier.padding(start = 44.dp))
        }
    }
}

/** 评论线程里的文字链接（查看回复 / 更多回复），对齐评论正文缩进。 */
@Composable
private fun CommentThreadLink(text: String, onClick: () -> Unit) {
    FlatTextButton(
        text = text,
        onClick = onClick,
        minWidth = 112.dp,
        minHeight = 0.dp,
        insideMargin = PaddingValues(horizontal = 20.dp, vertical = 3.dp),
        textStyle = NexioTheme.textStyles.footnote1,
        textColor = NexioTheme.colorScheme.primary,
    )
}
