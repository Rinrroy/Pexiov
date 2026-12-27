package com.nexio.pixiv.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.nexio.pixiv.R
import com.nexio.pixiv.data.CommentFailure
import com.nexio.pixiv.data.CommentsApi
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.WorkComment
import com.nexio.pixiv.ui.components.CommentActions
import com.nexio.pixiv.ui.components.CommentCard
import com.nexio.pixiv.ui.components.CommentDialogs
import com.nexio.pixiv.ui.components.CommentInputBar
import com.nexio.pixiv.ui.components.CommentItem
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.rememberCommentComposerState
import kotlinx.coroutines.launch

/**
 * 作品评论区：插画 / 漫画 / 小说共用。
 *
 * - 顶层评论按 `offset` 分页（每页 30 条，`hasNext` 为真时可以再加载）；
 * - 带回复的评论点「查看回复」展开（`/comments/replies` 按 page 翻页）；
 * - 底部常驻输入条：写评论、回复某条顶层评论（回复挂在那条下面）、贴纸弹层（点贴纸直接发）；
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
    val replies = remember(workId) { mutableStateMapOf<Long, List<WorkComment>>() }
    val replyBusy = remember(workId) { mutableStateMapOf<Long, Boolean>() }
    val replyHasNext = remember(workId) { mutableStateMapOf<Long, Boolean>() }
    val replyPages = remember(workId) { mutableStateMapOf<Long, Int>() }
    val replyExpanded = remember(workId) { mutableStateMapOf<Long, Boolean>() }
    val replyFailed = remember(workId) { mutableStateMapOf<Long, Boolean>() }

    // 底部输入条 / 贴纸弹层 / 删除确认（弹层走 CommentDialogs）
    val composer = rememberCommentComposerState()
    var text by remember(workId) { mutableStateOf("") }
    var replyTarget by remember(workId) { mutableStateOf<WorkComment?>(null) }
    var sending by remember(workId) { mutableStateOf(false) }
    var sendError by remember(workId) { mutableStateOf<String?>(null) }
    var sendNeedLogin by remember(workId) { mutableStateOf(false) }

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
        if (sending || body.isEmpty()) return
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
                CommentInputBar(
                    text = text,
                    onTextChange = { text = it.take(CommentsApi.MAX_LENGTH) },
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
                    .nestedScroll(behavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = subPageTopPadding(hasSmallTitle = false),
                    bottom = 136.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "head") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        NexioText(
                            text = title.ifBlank { if (novel) t(R.string.novel) else t(R.string.artwork) },
                            style = NexioTheme.textStyles.body2,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        NexioText(
                            text = if (hasNext) {
                                t(R.string.loaded_comments_count, items.size)
                            } else {
                                t(R.string.comments_write_comment_or_reply, items.size)
                            },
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
                            FlatTextButton(text = t(R.string.retry), onClick = { loadRoots(true) })
                        }
                    }
                    items.isEmpty() -> item(key = "empty") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                            NexioText(
                                text = t(R.string.no_comments_yet_write_first),
                                style = NexioTheme.textStyles.body2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    else -> {
                        items(items, key = { it.id }) { comment ->
                            FullCommentCard(
                                comment = comment,
                                replies = replies[comment.id].orEmpty(),
                                replyExpanded = replyExpanded[comment.id] == true,
                                replyBusy = replyBusy[comment.id] == true,
                                replyHasNext = replyHasNext[comment.id] == true,
                                replyFailed = replyFailed[comment.id] == true,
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
                        if (loadingMore) {
                            item(key = "more-loading") {
                                Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                    LoadingMoreNote()
                                }
                            }
                        } else if (hasNext) {
                            item(key = "more") {
                                Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                    FlatTextButton(text = t(R.string.load_more_comments), onClick = { loadRoots(false) })
                                }
                            }
                        } else {
                            item(key = "end") {
                                Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                    NexioText(
                                        text = t(R.string.youve_seen_all_comments),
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
}

@Composable
private fun FullCommentCard(
    comment: WorkComment,
    replies: List<WorkComment>,
    replyExpanded: Boolean,
    replyBusy: Boolean,
    replyHasNext: Boolean,
    replyFailed: Boolean,
    onOpenUser: (Long) -> Unit,
    onReply: (WorkComment) -> Unit,
    onDelete: (WorkComment) -> Unit,
    onLoadReplies: () -> Unit,
    onLoadMoreReplies: () -> Unit,
) {
    CommentCard {
        CommentItem(comment = comment, onOpenUser = onOpenUser)
        CommentActions(comment = comment, onReply = onReply, onDelete = onDelete)
        if (comment.hasReplies && !replyExpanded) {
            if (replyBusy) {
                LoadingMoreNote()
            } else {
                FlatTextButton(
                    text = if (replyFailed) t(R.string.couldnt_load_replies_tap_retry) else t(R.string.view_replies),
                    onClick = onLoadReplies,
                )
            }
        }
        if (replyExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NexioTheme.colorScheme.surfaceContainer, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                replies.forEach { reply ->
                    CommentItem(comment = reply, onOpenUser = onOpenUser, avatarSize = 26.dp, small = true)
                    // 回复线程只支持删自己的（回复某条回复时 parent 要传根评论，这里先不给入口）
                    CommentActions(comment = reply, onReply = null, onDelete = onDelete, indent = 36.dp)
                }
                if (replyBusy) {
                    LoadingMoreNote()
                } else if (replyHasNext) {
                    FlatTextButton(text = t(R.string.more_replies), onClick = onLoadMoreReplies)
                }
            }
        }
    }
}
