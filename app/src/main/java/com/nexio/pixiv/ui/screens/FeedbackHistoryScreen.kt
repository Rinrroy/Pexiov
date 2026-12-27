package com.nexio.pixiv.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.FeedbackAttachments
import com.nexio.pixiv.data.FeedbackRecord
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.FeedbackHistoryViewModel
import com.nexio.pixiv.ui.components.FeedbackKindLabel
import com.nexio.pixiv.ui.components.FeedbackReplyBlock
import com.nexio.pixiv.ui.components.FeedbackStageBar
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.rememberLoadingNote
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.launch

/** 我的反馈：本机提交过的反馈、进度节点，待处理的可以自助删除。 */
@Composable
internal fun FeedbackHistoryScreen(
    onBack: () -> Unit,
    onWriteFeedback: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vm: FeedbackHistoryViewModel = viewModel(key = "feedback-history") { FeedbackHistoryViewModel() }
    var pendingDelete by remember { mutableStateOf<FeedbackRecord?>(null) }
    val listState = rememberLazyListState()

    // 确认弹窗挂到本页自己的 popupHost：直接画在采样层里会采到自己，RenderThread 递归崩溃。
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { NexioPopupHost() },
    ) {
        NexioSubPage(
            title = t(R.string.my_feedback),
            onBack = onBack,
            modifier = Modifier.fillMaxSize(),
            recordKey = listOf(vm.loading, vm.records, vm.error),
        ) { behavior, backdrop, _ ->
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
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    vm.loading && vm.records.isEmpty() -> item(key = "loading") {
                        FeedbackPlaceholder(text = rememberLoadingNote())
                    }

                    vm.error != null && vm.records.isEmpty() -> item(key = "error") {
                        FeedbackPlaceholder(
                            text = vm.error.orEmpty(),
                            actionText = t(R.string.retry),
                            onAction = vm::load,
                        )
                    }

                    vm.records.isEmpty() -> item(key = "empty") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            NexioText(
                                text = t(R.string.no_feedback_yet),
                                style = NexioTheme.textStyles.body1,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                            NexioText(
                                text = t(R.string.see_replies_progress_here),
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(6.dp))
                            FlatTextButton(
                                text = t(R.string.write_feedback),
                                onClick = onWriteFeedback,
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                            )
                        }
                    }

                    else -> items(vm.records, key = { it.id }) { record ->
                        FeedbackHistoryCard(
                            record = record,
                            onDelete = { pendingDelete = record },
                        )
                    }
                }
            }

            val target = pendingDelete
            OverlayDialog(
                show = target != null,
                title = t(R.string.delete_this_feedback),
                summary = t(R.string.this_cannot_be_undone_roadmap),
                liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
                renderInRootScaffold = false,
                onDismissRequest = { if (!vm.deleting) pendingDelete = null },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    FlatTextButton(
                        text = t(R.string.cancel),
                        onClick = { pendingDelete = null },
                        modifier = Modifier.weight(1f),
                    )
                    FlatTextButton(
                        text = t(R.string.delete),
                        textColor = Color(0xFFF44336),
                        onClick = {
                            val id = target?.id ?: return@FlatTextButton
                            scope.launch {
                                vm.delete(id) { result ->
                                    if (result.isSuccess) {
                                        pendingDelete = null
                                    } else {
                                        Toast.makeText(
                                            context,
                                            result.exceptionOrNull()?.message ?: t(R.string.delete_failed),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedbackHistoryCard(
    record: FeedbackRecord,
    onDelete: () -> Unit,
) {
    val theme = NexioTheme.colorScheme
    val created = remember(record.createdAt) { feedbackFormatMoment(record.createdAt) }

    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FeedbackKindLabel(kind = record.kind)
            Spacer(Modifier.weight(1f))
            NexioText(
                text = created,
                style = NexioTheme.textStyles.footnote2,
                color = theme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(6.dp))
        NexioText(
            text = record.title.ifBlank { t(R.string.untitled) },
            style = NexioTheme.textStyles.body1,
            fontWeight = FontWeight.Medium,
            color = theme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (record.content.isNotBlank() && record.content != record.title) {
            Spacer(Modifier.height(6.dp))
            NexioText(
                text = record.content,
                style = NexioTheme.textStyles.body2,
                color = theme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (record.attachments.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            val summary = record.attachments.joinToString("、") { info ->
                val kind = if (info.kind == FeedbackAttachments.KIND_IMAGE) t(R.string.image) else t(R.string.archive)
                "$kind ${info.name}"
            }
            NexioText(
                text = "${t(R.string.attachments)}：$summary",
                style = NexioTheme.textStyles.footnote2,
                color = theme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(14.dp))
        FeedbackStageBar(status = record.status, kind = record.kind)
        if (record.statusNote.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            FeedbackReplyBlock(reply = record.statusNote)
        }
        if (record.version.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            NexioText(
                text = "${t(R.string.version)} ${record.version}",
                style = NexioTheme.textStyles.footnote1,
                color = theme.onSurfaceVariant,
            )
        }
        // 只有「待处理」能删：一旦标为已收到就进入对外进度，删掉会让用户以为进度也丢了
        if (record.status == "pending") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                Box(
                    modifier = Modifier
                        .continuousClip(50.dp)
                        .background(if (NexioTheme.isDark) Color(0xFF363636) else Color(0xFFF0F0F0))
                        .clickable { onDelete() }
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    NexioText(
                        text = t(R.string.delete),
                        style = NexioTheme.textStyles.body2,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFFF44336),
                    )
                }
            }
        }
    }
}

/** 加载 / 错误提示；有 actionText 时提供重试按钮。 */
@Composable
internal fun FeedbackPlaceholder(
    text: String,
    actionText: String = "",
    onAction: () -> Unit = {},
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(top = 18.dp, bottom = 14.dp, start = 14.dp, end = 14.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NexioText(
                text = text,
                fontSize = 14.sp,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionText.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                FlatTextButton(
                    text = actionText,
                    onClick = onAction,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** ISO-8601（UTC）→ 本地「MM-dd」，只到天。 */
internal fun feedbackFormatDay(iso: String): String {
    if (iso.isBlank()) return ""
    val dt = runCatching { Instant.parse(iso).atZone(ZoneId.systemDefault()) }.getOrNull() ?: return iso.take(10)
    return "%02d-%02d".format(dt.monthValue, dt.dayOfMonth)
}

/** ISO-8601（UTC）→ 本地「MM-dd HH:mm」。 */
internal fun feedbackFormatMoment(iso: String): String {
    if (iso.isBlank()) return ""
    val dt = runCatching { Instant.parse(iso).atZone(ZoneId.systemDefault()) }.getOrNull() ?: return iso.take(10)
    return "%02d-%02d %02d:%02d".format(dt.monthValue, dt.dayOfMonth, dt.hour, dt.minute)
}
