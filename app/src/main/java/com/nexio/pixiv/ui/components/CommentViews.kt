package com.nexio.pixiv.ui.components

import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.CommentFailure
import com.nexio.pixiv.data.CommentsApi
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.StampSeries
import com.nexio.pixiv.data.WorkComment
import com.nexio.pixiv.ui.PexiovIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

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
    /** 作者关闭了这篇作品的评论区。 */
    var closed by mutableStateOf(false)
        internal set

    /** 递增触发重新拉取（发完评论 / 删完评论后调用 [refresh]）。 */
    internal var version by mutableIntStateOf(0)

    /** 重新拉前几条（发评论 / 回复 / 删除之后用）。 */
    fun refresh() {
        loaded = false
        error = null
        version++
    }
}

/** 内嵌评论区拉前 [limit] 条顶层评论；[enabled] 等详情页转场落定后再放行，免得动画中发请求。 */
@Composable
internal fun rememberInlineComments(
    novel: Boolean,
    id: Long,
    enabled: Boolean,
    limit: Int = 3,
    existingState: InlineCommentsState? = null,
): InlineCommentsState {
    val state = existingState ?: remember(novel, id) { InlineCommentsState() }
    val version = state.version
    LaunchedEffect(state, enabled, version) {
        if (!enabled || state.loaded || state.loading) return@LaunchedEffect
        state.loading = true
        state.error = null
        state.closed = false
        try {
            val page = CommentsApi.roots(novel, id, 0, limit)
            state.items = page.items
            state.hasNext = page.hasNext
            state.closed = page.closed
            state.loaded = true
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            state.error = ErrorText.of(error)
        } finally {
            state.loading = false
        }
    }
    return state
}

/**
 * 详情页「评论」区块（参考官方布局：作者的其他作品下面、相关推荐上面）：
 * 标题 → 「添加评论…」入口行 → 前几条评论（带 回复 / 删除）→ 「查看更多」。
 *
 * 整块作为一个全宽 item 放进详情列表；写字、回复、贴纸、删除交给调用方（[onAddComment] /
 * [onReply] / [onDelete]），「查看更多」进完整评论页。
 *
 * [collapsible] 由设置「评论区默认折叠」打开：进来先把评论区收起来，标题行下面的
 * 「展开评论」可以随时摊开 / 收起（默认关闭，与原来的直接展开一致）。
 */
@Composable
internal fun InlineCommentsSection(
    state: InlineCommentsState,
    onAddComment: () -> Unit,
    onOpenAll: () -> Unit,
    modifier: Modifier = Modifier,
    onReply: ((WorkComment) -> Unit)? = null,
    onDelete: ((WorkComment) -> Unit)? = null,
    onOpenUser: ((Long) -> Unit)? = null,
    collapsible: Boolean = false,
) {
    val scheme = NexioTheme.colorScheme
    // 每篇作品各记各的展开状态：默认折叠时先收起；设置没开就一直展开（与原行为一致）
    var expanded by remember(state, collapsible) { mutableStateOf(!collapsible) }
    val open = expanded || !collapsible
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SmallTitle(text = t(R.string.comments))
        if (open) {
            if (state.closed) {
                NexioText(
                    text = t(R.string.comments_closed),
                    modifier = Modifier.padding(vertical = 8.dp),
                    style = NexioTheme.textStyles.footnote1,
                    color = scheme.onSurfaceVariant,
                )
            } else {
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
                            modifier = Modifier.size(32.dp).clip(ContinuousCapsule).background(scheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            NexioText(
                                text = "✎",
                                style = NexioTheme.textStyles.footnote2,
                                color = scheme.onPrimaryContainer,
                            )
                        }
                        NexioText(
                            text = t(R.string.add_comment),
                            style = NexioTheme.textStyles.body2,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                when {
                    state.loading && state.items.isEmpty() -> LoadingNote(text = t(R.string.loading_comments))
                    state.error != null && state.items.isEmpty() -> RetryNote(state.error.orEmpty(), state::refresh)
                    state.items.isEmpty() && state.loaded -> EmptyState(t(R.string.no_comments_yet))
                    else -> {
                        state.items.forEach { comment ->
                            val translation = rememberCommentTranslation(comment)
                            CommentCard(
                                onClick = onReply?.let { reply -> { reply(comment) } },
                            ) {
                                CommentItem(comment = comment, onOpenUser = onOpenUser, translation = translation)
                                CommentActions(
                                    comment = comment,
                                    onReply = onReply,
                                    onDelete = onDelete,
                                    translation = translation,
                                )
                            }
                        }
                    }
                }
                if (state.items.isNotEmpty() || state.hasNext) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        FlatTextButton(text = t(R.string.view_more), onClick = onOpenAll)
                    }
                }
            }
        } else {
            // 折叠时只露一行摘要，省掉「添加评论」入口和评论卡片占的高度
            val summary = when {
                state.loading && state.items.isEmpty() -> t(R.string.loading_comments)
                state.error != null && state.items.isEmpty() -> state.error.orEmpty()
                state.closed -> t(R.string.comments_closed)
                state.loaded && state.items.isEmpty() -> t(R.string.no_comments_yet)
                else -> "${state.items.size}${if (state.hasNext) "+" else ""} ${t(R.string.comment_unit)}"
            }
            NexioText(
                text = summary,
                style = NexioTheme.textStyles.footnote2,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        if (collapsible) {
            ExpandToggle(
                expanded = open,
                onToggle = { expanded = !open },
                expandLabel = t(R.string.show_comments),
                collapseLabel = t(R.string.hide_comments),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/**
 * 评论整行脱离页面左右 16dp 内边距：点击反馈按整行矩形铺满到屏幕边缘，不被圆角卡片裁切。
 * 纵向高度仍只占列表原有的槽位，不影响上下排版。
 */
internal fun Modifier.commentRowFullBleed(): Modifier = layout { measurable, constraints ->
    val gutter = 16.dp.roundToPx()
    val placeable = measurable.measure(constraints.offset(horizontal = gutter * 2))
    layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(-gutter, 0) }
}

/** 一条评论的卡片外壳（评论页里也用它包回复与展开）。 */
@Composable
internal fun CommentCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val clickModifier = if (onClick != null) {
        Modifier.clickable(
            role = Role.Button,
            onClickLabel = t(R.string.reply),
            onClick = onClick,
        )
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .commentRowFullBleed()
            .fillMaxWidth()
            .then(clickModifier),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            insideMargin = PaddingValues(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                content()
            }
        }
    }
}

/** 评论下面的小动作行：回复 / 删除（删除只给自己的评论）。 */
@Composable
internal fun CommentActions(
    comment: WorkComment,
    onReply: ((WorkComment) -> Unit)?,
    onDelete: ((WorkComment) -> Unit)?,
    modifier: Modifier = Modifier,
    indent: Dp = 44.dp,
    /** 评论译文按钮（翻译 / 看译文 / 看原文）；null 时不显示。 */
    translation: TranslatedText? = null,
) {
    val mine = comment.userId > 0L && comment.userId == AuthManager.userId
    val showDelete = onDelete != null && mine
    val showDate = comment.date.isNotBlank()
    if (!showDate && onReply == null && !showDelete && translation == null) return
    val scheme = NexioTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val language = AiSettings.resolvedTargetLang
    Row(
        modifier = modifier.fillMaxWidth().padding(start = indent, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (showDate) {
            NexioText(
                text = comment.date,
                style = NexioTheme.textStyles.footnote2,
                color = scheme.onSurfaceVariant.copy(alpha = 0.72f),
                maxLines = 1,
            )
        }
        if (translation != null) {
            val label = when {
                translation.loading -> t(R.string.translating) + "…"
                translation.hasTranslation ->
                    if (translation.showingTranslation) t(R.string.view_original_text) else t(R.string.translation)
                else -> t(R.string.translate)
            }
            val tint = if (translation.showingTranslation) scheme.primary else scheme.onSurfaceVariant
            CommentActionText(text = label, color = tint) {
                when {
                    translation.loading -> Unit
                    translation.hasTranslation -> translation.toggle()
                    else -> scope.launch {
                        if (!translation.translateNow(context, language)) {
                            Toast.makeText(context, t(R.string.translation_failed), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
        if (onReply != null) {
            // 回复只是文案，不再单独作为按钮；点击整条评论的任意空白/正文区域都会触发回复。
            NexioText(
                text = t(R.string.reply),
                style = NexioTheme.textStyles.footnote2,
                color = scheme.primary,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
        if (showDelete) {
            CommentActionText(
                text = t(R.string.delete),
                color = scheme.onSurfaceVariant,
                onClick = { onDelete?.invoke(comment) },
            )
        }
    }
}

@Composable
private fun CommentActionText(text: String, color: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    NexioText(
        text = text,
        style = NexioTheme.textStyles.footnote2,
        color = color,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(ContinuousCapsule)
            .clickable(onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
    )
}

/**
 * 评论翻译状态：贴纸评论与空正文没有可翻的文字，返回 null（不显示翻译入口）。
 */
@Composable
internal fun rememberCommentTranslation(comment: WorkComment): TranslatedText? {
    val text = if (comment.stampId.isNullOrBlank()) comment.text else ""
    val state = rememberTranslatedText(text)
    return state.takeIf { text.isNotBlank() }
}

/**
 * 一条评论的行：头像 + 名字 + 正文（或表情贴纸图）。
 * 时间已移到下方 [CommentActions] 的「回复」左侧。
 *
 * 点击头像或名字进入作者主页（无反馈）；整行点击回复由外层 [CommentCard] / 评论行容器处理。
 *
 * @param onOpenUser 传了后只有头像和名字可点（进作者主页）；正文区域不触发主页。
 */
@Composable
internal fun CommentItem(
    comment: WorkComment,
    onOpenUser: ((Long) -> Unit)?,
    modifier: Modifier = Modifier,
    avatarSize: Dp = 34.dp,
    small: Boolean = false,
    /** 评论译文状态；看译文时正文换成译文（回复前缀仍保留原文作者名）。 */
    translation: TranslatedText? = null,
) {
    val scheme = NexioTheme.colorScheme
    val openUser = onOpenUser?.takeIf { comment.userId > 0L }
    val openProfile = openUser?.let { { it(comment.userId) } }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = if (openProfile != null) {
                Modifier.quietClick { openProfile() }
            } else {
                Modifier
            },
        ) {
            AuthorAvatar(comment.userName, comment.avatarUrl, avatarSize)
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            NexioText(
                text = comment.userName,
                style = NexioTheme.textStyles.footnote1,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (openProfile != null) {
                    Modifier.quietClick { openProfile() }
                } else {
                    Modifier
                },
            )
            if (!comment.stampId.isNullOrBlank()) {
                // 表情贴纸评论：官方 App 画贴纸图（方块大图），没有文字
                AsyncImage(
                    model = CommentsApi.stampUrl(comment.stampId.orEmpty()),
                    contentDescription = t(R.string.stickers),
                    modifier = Modifier
                        .size(96.dp)
                        .continuousClip(10.dp),
                    contentScale = ContentScale.Fit,
                )
            } else {
                val prefix = comment.replyToName?.let { t(R.string.reply_prefix).format(it) } ?: ""
                val body = if (translation != null && translation.showingTranslation) {
                    translation.translated?.takeIf { it.isNotBlank() } ?: comment.text
                } else {
                    comment.text
                }
                if (prefix.isNotEmpty() || body.isNotBlank()) {
                    NexioText(
                        text = prefix + body,
                        style = if (small) NexioTheme.textStyles.footnote1 else NexioTheme.textStyles.body2,
                        color = scheme.onSurface,
                    )
                }
            }
        }
    }
}

/** 评论弹层状态：文字评论框 / 贴纸选择 / 删除确认 共用一个状态（详情页、小说页、评论页都套它）。 */
@Stable
class CommentComposerState {
    /** 文字评论框是否显示。 */
    var show by mutableStateOf(false)
    /** 回复哪条评论（null = 发顶层评论）。 */
    var replyTo by mutableStateOf<WorkComment?>(null)
    var text by mutableStateOf("")
    var sending by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var needLogin by mutableStateOf(false)

    /** 贴纸选择弹层是否显示。 */
    var showStickers by mutableStateOf(false)
    var stickerSending by mutableStateOf(false)
    var stickerError by mutableStateOf<String?>(null)
    var stickerNeedLogin by mutableStateOf(false)

    /** 待确认删除的评论（非 null 时弹确认框）。 */
    var pendingDelete by mutableStateOf<WorkComment?>(null)
    var deleting by mutableStateOf(false)

    /** 打开文字评论框；[replyTo] 非空就是回复那条评论。 */
    fun open(replyTo: WorkComment? = null) {
        this.replyTo = replyTo
        error = null
        needLogin = false
        show = true
    }

    /** 打开贴纸选择弹层（回复目标沿用当前 [replyTo]）。 */
    fun openStickers() {
        stickerError = null
        stickerNeedLogin = false
        showStickers = true
    }

    fun askDelete(comment: WorkComment) {
        pendingDelete = comment
    }
}

@Composable
internal fun rememberCommentComposerState(): CommentComposerState = remember { CommentComposerState() }

/**
 * 详情页 / 评论页共用的评论弹层组：文字评论框 + 贴纸选择 + 删除确认。
 *
 * 网络请求都在这里发；发完 / 删完回调给调用方刷新列表。
 *
 * @param onPosted 发送成功：参数是回复目标评论 id（null = 顶层评论）。
 * @param onDeleted 删除成功：参数是被删的那条评论。
 * @param onOpenLogin 网页登录态缺失时点「去网页登录」的动作（压登录页）。
 */
@Composable
internal fun CommentDialogs(
    state: CommentComposerState,
    novel: Boolean,
    workId: Long,
    backdrop: GlassBackdrop,
    onPosted: (Long?) -> Unit,
    onDeleted: (WorkComment) -> Unit,
    onOpenLogin: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    /** 发完评论 / 贴纸后的收尾：提示 + 关框 + 清草稿 + 回调。 */
    fun succeed(parentId: Long?, stamp: Boolean) {
        val reply = parentId != null
        val text = when {
            stamp && reply -> t(R.string.sticker_reply_sent)
            stamp -> t(R.string.sticker_sent)
            reply -> t(R.string.reply_sent)
            else -> t(R.string.comment_sent)
        }
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        state.text = ""
        state.replyTo = null
        state.error = null
        state.needLogin = false
        state.show = false
        state.showStickers = false
        state.stickerError = null
        state.stickerNeedLogin = false
        onPosted(parentId)
    }

    CommentComposerDialog(
        show = state.show,
        replyToName = state.replyTo?.userName,
        text = state.text,
        onTextChange = { state.text = it },
        sending = state.sending,
        error = state.error,
        needLogin = state.needLogin,
        onDismiss = {
            state.show = false
            state.error = null
            state.needLogin = false
        },
        onOpenSticker = {
            state.show = false
            state.error = null
            state.needLogin = false
            state.openStickers()
        },
        onOpenLogin = onOpenLogin,
        onSend = { raw ->
            if (!state.sending) {
                val body = raw.trim()
                val parentId = state.replyTo?.id
                state.sending = true
                state.error = null
                state.needLogin = false
                scope.launch {
                    runCatching { CommentsApi.post(novel, workId, body, parentId) }
                        .onSuccess {
                            state.sending = false
                            succeed(parentId, stamp = false)
                        }
                        .onFailure { err ->
                            state.sending = false
                            state.error = (err as? CommentFailure)?.message ?: t(R.string.couldnt_post_comment_try_again)
                            state.needLogin = (err as? CommentFailure)?.needLogin == true
                        }
                }
            }
        },
        backdrop = backdrop,
    )

    CommentStickerDialog(
        show = state.showStickers,
        sending = state.stickerSending,
        error = state.stickerError,
        needLogin = state.stickerNeedLogin,
        replyToName = state.replyTo?.userName,
        onDismiss = {
            state.showStickers = false
            state.stickerError = null
            state.stickerNeedLogin = false
        },
        onOpenLogin = onOpenLogin,
        onPick = { stampId ->
            if (!state.stickerSending) {
                val parentId = state.replyTo?.id
                state.stickerSending = true
                state.stickerError = null
                state.stickerNeedLogin = false
                scope.launch {
                    runCatching { CommentsApi.postStamp(novel, workId, stampId, parentId) }
                        .onSuccess {
                            state.stickerSending = false
                            succeed(parentId, stamp = true)
                        }
                        .onFailure { err ->
                            state.stickerSending = false
                            state.stickerError = (err as? CommentFailure)?.message ?: t(R.string.couldnt_send_sticker_try_again)
                            state.stickerNeedLogin = (err as? CommentFailure)?.needLogin == true
                        }
                }
            }
        },
        backdrop = backdrop,
    )

    CommentDeleteDialog(
        show = state.pendingDelete != null,
        deleting = state.deleting,
        backdrop = backdrop,
        onDismiss = { state.pendingDelete = null },
        onConfirm = {
            val target = state.pendingDelete ?: return@CommentDeleteDialog
            if (!state.deleting) {
                state.deleting = true
                scope.launch {
                    runCatching { CommentsApi.delete(novel, workId, target.id) }
                        .onSuccess {
                            state.deleting = false
                            state.pendingDelete = null
                            Toast.makeText(context, "评论已删除喵", Toast.LENGTH_SHORT).show()
                            onDeleted(target)
                        }
                        .onFailure { err ->
                            state.deleting = false
                            state.pendingDelete = null
                            Toast.makeText(
                                context,
                                (err as? CommentFailure)?.message ?: t(R.string.delete_failed_try_again_later),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                }
            }
        },
    )
}

/** 发评论 / 回复的输入弹框（标题随回复目标变化；「贴纸」切去贴纸选择）。 */
@Composable
internal fun CommentComposerDialog(
    show: Boolean,
    replyToName: String?,
    text: String,
    onTextChange: (String) -> Unit,
    sending: Boolean,
    error: String?,
    needLogin: Boolean,
    onDismiss: () -> Unit,
    onSend: (String) -> Unit,
    onOpenSticker: () -> Unit,
    onOpenLogin: () -> Unit,
    backdrop: GlassBackdrop,
) {
    val scheme = NexioTheme.colorScheme
    val reply = replyToName != null
    OverlayDialog(
        show = show,
        title = if (reply) t(R.string.reply_to).format(replyToName) else t(R.string.post_comment),
        liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
        renderInRootScaffold = false,
        onDismissRequest = { if (!sending) onDismiss() },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CommentTextField(
                value = text,
                onValueChange = onTextChange,
                label = if (reply) t(R.string.write_reply) else t(R.string.write_comment),
                enabled = !sending,
                minLines = 3,
                maxLines = 3,
                requestFocus = show,
                insideMargin = DpSize(16.dp, 20.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FlatIconButton(
                    onClick = onOpenSticker,
                    enabled = !sending,
                    minWidth = 42.dp,
                    minHeight = 42.dp,
                ) {
                    Icon(
                        imageVector = PexiovIcons.Sticker,
                        contentDescription = t(R.string.sticker),
                        modifier = Modifier.size(24.dp),
                        tint = scheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = { onSend(text) },
                    enabled = !sending && text.isNotBlank() && commentTextWithinLimit(text),
                    cornerRadius = 21.dp,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                    minWidth = 64.dp,
                    minHeight = 42.dp,
                    insideMargin = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                ) {
                    NexioText(
                        text = if (sending) t(R.string.sending_progress) else t(R.string.send),
                        style = NexioTheme.textStyles.body2,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            CommentErrorNote(error, needLogin, sending, onOpenLogin)
        }
    }
}

/** 选表情贴纸的弹层：账号可用的几套贴纸（横向切套）+ 贴纸网格，点一个直接发。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CommentStickerDialog(
    show: Boolean,
    sending: Boolean,
    error: String?,
    needLogin: Boolean,
    replyToName: String?,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
    onOpenLogin: () -> Unit,
    backdrop: GlassBackdrop,
) {
    val scheme = NexioTheme.colorScheme
    var series by remember { mutableStateOf<List<StampSeries>?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableIntStateOf(0) }
    var reloadToken by remember { mutableIntStateOf(0) }
    LaunchedEffect(show, reloadToken) {
        if (!show || series != null) return@LaunchedEffect
        loadError = null
        runCatching { CommentsApi.stampSeries() }
            .onSuccess { series = it }
            .onFailure { err -> loadError = (err as? CommentFailure)?.message ?: t(R.string.local_ui_0113) }
    }
    OverlayDialog(
        show = show,
        title = if (replyToName != null) t(R.string.reply_sticker).format(replyToName) else t(R.string.send_sticker),
        summary = t(R.string.tap_sticker_send_right_away),
        liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
        renderInRootScaffold = false,
        onDismissRequest = { if (!sending) onDismiss() },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val list = series
            when {
                list == null && loadError == null -> Box(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingNote()
                }
                list == null -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NexioText(
                        text = loadError.orEmpty(),
                        style = NexioTheme.textStyles.footnote1,
                        color = scheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        RetryButton(onClick = { reloadToken++ })
                        FlatTextButton(text = t(R.string.sign_web), onClick = onOpenLogin)
                    }
                }
                else -> {
                    val index = selected.coerceIn(0, list.lastIndex)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        list.forEachIndexed { i, s ->
                            val on = i == index
                            Box(
                                modifier = Modifier
                                    .clip(ContinuousCapsule)
                                    .background(if (on) scheme.primary else scheme.primary.copy(alpha = 0.10f))
                                    .clickable(enabled = !sending) { selected = i }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                NexioText(
                                    text = s.name,
                                    style = NexioTheme.textStyles.footnote1,
                                    color = if (on) scheme.onPrimary else scheme.primary,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        maxItemsInEachRow = 5,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        list[index].stamps.forEach { stamp ->
                            AsyncImage(
                                model = CommentsApi.stampUrl(stamp),
                                contentDescription = t(R.string.stickers),
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .continuousClip(12.dp)
                                    .clickable(enabled = !sending) { onPick(stamp) },
                                contentScale = ContentScale.Fit,
                            )
                        }
                    }
                    if (sending) LoadingNote(text = t(R.string.sending_progress))
                }
            }
            CommentErrorNote(error, needLogin, sending, onOpenLogin)
            FlatTextButton(
                text = t(R.string.cancel),
                enabled = !sending,
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** 删除自己评论的确认弹框。 */
@Composable
internal fun CommentDeleteDialog(
    show: Boolean,
    deleting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    backdrop: GlassBackdrop,
) {
    OverlayDialog(
        show = show,
        title = t(R.string.delete_this_comment),
        summary = t(R.string.this_cant_be_undone),
        liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
        renderInRootScaffold = false,
        onDismissRequest = { if (!deleting) onDismiss() },
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlatTextButton(
                text = t(R.string.cancel),
                enabled = !deleting,
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            FlatTextButton(
                text = if (deleting) t(R.string.deleting) else t(R.string.delete),
                enabled = !deleting,
                textColor = androidx.compose.ui.graphics.Color(0xFFF44336),
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
            )
        }
        if (deleting) {
            Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                LoadingNote(text = t(R.string.deleting))
            }
        }
    }
}

/** 评论弹层里的错误提示：需要网页登录时多给一个「去网页登录」按钮。 */
@Composable
private fun CommentErrorNote(
    error: String?,
    needLogin: Boolean,
    sending: Boolean,
    onOpenLogin: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    if (error.isNullOrBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        NexioText(
            text = error,
            style = NexioTheme.textStyles.footnote1,
            color = scheme.error,
        )
        if (needLogin && !sending) {
            FlatTextButton(text = t(R.string.sign_web), onClick = onOpenLogin)
        }
    }
}

/** 评论字数统计是否未超过上限（按码点数，和 CommentsApi 一致）。 */
internal fun commentTextWithinLimit(text: String): Boolean =
    text.codePointCount(0, text.length) <= CommentsApi.MAX_LENGTH

/**
 * 评论输入框：字数上限显示在输入框内右下角，超出变红；输入本身不被截断。
 *
 * [animateExpanded] 打开时按 [expanded] 在一行高和三行高之间做连续高度过渡（评论页底部悬浮面板用）。
 */
@Composable
private fun CommentTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    enabled: Boolean,
    minLines: Int,
    maxLines: Int,
    insideMargin: DpSize,
    modifier: Modifier = Modifier,
    requestFocus: Boolean = false,
    animateExpanded: Boolean = false,
    expanded: Boolean = true,
) {
    val scheme = NexioTheme.colorScheme
    val count = value.codePointCount(0, value.length)
    val over = count > CommentsApi.MAX_LENGTH
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val textStyle = NexioTheme.textStyles.main
    val collapsedTextHeight = remember(measurer, density, textStyle) {
        with(density) { measurer.measure("国Ag", style = textStyle).size.height.toDp() }
    }
    val expandedTextHeight = remember(measurer, density, textStyle) {
        with(density) { measurer.measure("国Ag\n国Ag\n国Ag", style = textStyle).size.height.toDp() }
    }
    val fieldHeight by animateDpAsState(
        targetValue = if (expanded) expandedTextHeight else collapsedTextHeight,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "commentFieldHeight",
    )
    val fieldModifier = if (animateExpanded) {
        Modifier.fillMaxWidth().height(fieldHeight + insideMargin.height * 2 + 2.dp)
    } else {
        Modifier.fillMaxWidth()
    }
    Box(modifier = modifier) {
        TextField(
            value = value,
            onValueChange = onValueChange,
            label = label,
            useLabelAsPlaceholder = true,
            enabled = enabled,
            singleLine = false,
            minLines = minLines,
            maxLines = maxLines,
            requestFocus = requestFocus,
            insideMargin = insideMargin,
            modifier = fieldModifier,
        )
        NexioText(
            text = "$count/${CommentsApi.MAX_LENGTH}",
            style = NexioTheme.textStyles.footnote2,
            color = if (over) scheme.error else scheme.onSurfaceVariant.copy(alpha = 0.72f),
            maxLines = 1,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = insideMargin.width - 2.dp, bottom = 4.dp),
        )
    }
}

/**
 * 评论页底部悬浮输入面板：和 [CommentComposerDialog] 同一套三行输入框、字数统计、贴纸图标与蓝色发送按钮，
 * 只是常驻悬浮在页面底部。键盘弹出时跟着顶上去（`safeDrawing` 底部 inset 把 IME 也算进去）。
 */
@Composable
internal fun CommentComposerPanel(
    text: String,
    onTextChange: (String) -> Unit,
    replyToName: String?,
    onCancelReply: () -> Unit,
    sending: Boolean,
    error: String?,
    needLogin: Boolean,
    onSend: () -> Unit,
    onOpenSticker: () -> Unit,
    onOpenLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = NexioTheme.colorScheme
    val reply = replyToName != null
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val fieldExpanded = imeVisible || text.isNotEmpty()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 28.dp,
            insideMargin = PaddingValues(14.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (replyToName != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        NexioText(
                            text = t(R.string.reply_to).format(replyToName),
                            style = NexioTheme.textStyles.footnote1,
                            color = scheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        CommentActionText(
                            text = t(R.string.cancel_reply),
                            color = scheme.onSurfaceVariant,
                            onClick = onCancelReply,
                        )
                    }
                }
                CommentTextField(
                    value = text,
                    onValueChange = onTextChange,
                    label = if (reply) t(R.string.write_reply) else t(R.string.write_comment),
                    enabled = !sending,
                    minLines = 1,
                    maxLines = 3,
                    insideMargin = DpSize(16.dp, 20.dp),
                    animateExpanded = true,
                    expanded = fieldExpanded,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FlatIconButton(
                        onClick = onOpenSticker,
                        enabled = !sending,
                        minWidth = 42.dp,
                        minHeight = 42.dp,
                    ) {
                        Icon(
                            imageVector = PexiovIcons.Sticker,
                            contentDescription = t(R.string.sticker),
                            modifier = Modifier.size(24.dp),
                            tint = scheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = onSend,
                        enabled = !sending && text.isNotBlank() && commentTextWithinLimit(text),
                        cornerRadius = 21.dp,
                        colors = ButtonDefaults.buttonColorsPrimary(),
                        minWidth = 64.dp,
                        minHeight = 42.dp,
                        insideMargin = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                    ) {
                        NexioText(
                            text = if (sending) t(R.string.sending_progress) else t(R.string.send),
                            style = NexioTheme.textStyles.body2,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
                CommentErrorNote(error, needLogin, sending, onOpenLogin)
            }
        }
    }
}
