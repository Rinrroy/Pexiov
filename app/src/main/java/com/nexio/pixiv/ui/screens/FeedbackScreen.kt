package com.nexio.pixiv.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topbarmaterial.LocalTopBarMaterial
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.FeedbackAttachments
import com.nexio.pixiv.data.FeedbackClient
import com.nexio.pixiv.data.FeedbackDraftAttachment
import com.nexio.pixiv.data.FeedbackKind
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.FeedbackFormViewModel
import com.nexio.pixiv.ui.components.NexioSubPage
import kotlinx.coroutines.launch

/**
 * 应用内反馈（表单页）：Bug 反馈 / 功能建议分段切换，标题、详情、邮箱三项，
 * 底部提交按钮；提交成功后同一页换成回执卡片。
 */
@Composable
internal fun FeedbackScreen(
    onBack: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenRoadmap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val vm: FeedbackFormViewModel = viewModel(key = "feedback-form") { FeedbackFormViewModel() }
    val density = LocalDensity.current
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val submitted = vm.submittedId != null
    // 附件选择：图片走系统相册多选，其他文件（压缩包 / 日志等任意文件）走文件选择器
    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(FeedbackClient.MAX_ATTACHMENTS),
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                uris.forEach { uri ->
                    vm.addAttachment(context, uri)?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
                }
            }
        }
    }
    val archivePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                vm.addAttachment(context, uri)?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
            }
        }
    }

    NexioSubPage(
        title = t(R.string.app_feedback),
        onBack = onBack,
        modifier = modifier,
        recordKey = listOf(vm.kind, submitted, vm.emailError),
        headerOverlay = { _, backdrop ->
            if (!submitted) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onSizeChanged { headerHeightPx = it.height },
                ) {
                    SegmentedControl(
                        options = listOf(t(R.string.bug_report), t(R.string.feature_request)),
                        selectedIndex = vm.kind.ordinal,
                        selectOnPress = true,
                        onSelect = { index -> vm.kind = if (index == 0) FeedbackKind.Bug else FeedbackKind.Feature },
                        backdrop = backdrop,
                        surfaceAlpha = LocalTopBarMaterial.current?.alpha?.invoke() ?: 1f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        },
        bottomOverlay = { _, _ ->
            if (!submitted) {
                Button(
                    onClick = {
                        if (vm.validateEmail()) {
                            scope.launch {
                                vm.submit().onFailure { error ->
                                    Toast.makeText(context, error.message ?: t(R.string.submit_failed), Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    },
                    enabled = vm.canSubmit,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .imePadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    cornerRadius = 28.dp,
                    minHeight = 54.dp,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    NexioText(
                        text = if (vm.submitting) t(R.string.submitting) else t(R.string.submit),
                        style = NexioTheme.textStyles.button,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        },
    ) { behavior, _, _ ->
        val scroll = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .scrollEdge(scroll, behavior)
                .collapsibleTopInset(behavior)
                .nestedScroll(behavior.nestedScrollConnection)
                .verticalScroll(scroll)
                .padding(horizontal = 16.dp)
                .padding(
                    top = subPageTopPadding(hasSmallTitle = false, extra = with(density) { headerHeightPx.toDp() }),
                    bottom = 120.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (submitted) {
                SubmittedCard(
                    requestId = vm.submittedId.orEmpty(),
                    onWriteAnother = vm::resetForNext,
                    onOpenHistory = onOpenHistory,
                    onOpenRoadmap = onOpenRoadmap,
                )
            } else {
                FeedbackForm(
                    vm = vm,
                    onOpenHistory = onOpenHistory,
                    onPickImages = {
                        imagePicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    onPickArchive = { archivePicker.launch(arrayOf("*/*")) },
                )
            }
        }
    }
}

@Composable
private fun FeedbackForm(
    vm: FeedbackFormViewModel,
    onOpenHistory: () -> Unit,
    onPickImages: () -> Unit,
    onPickArchive: () -> Unit,
) {
    val theme = NexioTheme.colorScheme
    val placeholder = remember {
        t(R.string.please_describe_issue) + "\n" +
            "1. " + t(R.string.which_page_or_function_opened) + "\n" +
            "2. " + t(R.string.what_did_what_went_wrong) + "\n" +
            "3. " + t(R.string.anything_else_worth_mentioning)
    }
    val deviceSummary = remember { FeedbackClient.deviceSummary() }

    TextField(
        value = vm.title,
        onValueChange = { vm.title = it },
        label = t(R.string.title_optional),
        useLabelAsPlaceholder = true,
        singleLine = true,
        maxLength = FeedbackClient.MAX_TITLE_LENGTH,
        modifier = Modifier.fillMaxWidth(),
    )
    TextField(
        value = vm.content,
        onValueChange = { vm.content = it },
        label = placeholder,
        useLabelAsPlaceholder = true,
        minLines = 6,
        maxLines = 10,
        maxLength = FeedbackClient.MAX_CONTENT_LENGTH,
        modifier = Modifier.fillMaxWidth(),
    )
    NexioText(
        text = "${vm.content.length} / ${FeedbackClient.MAX_CONTENT_LENGTH}",
        style = NexioTheme.textStyles.footnote2,
        color = theme.onSurfaceVariant,
        textAlign = TextAlign.End,
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 8.dp),
    )
    Spacer(Modifier.height(2.dp))
    FeedbackAttachmentSection(vm = vm, onPickImages = onPickImages, onPickArchive = onPickArchive)
    Spacer(Modifier.height(2.dp))
    TextField(
        value = vm.email,
        onValueChange = {
            vm.email = it
            if (vm.emailError) vm.validateEmail()
        },
        label = if (vm.emailError) t(R.string.that_email_doesnt_look_right) else t(R.string.email_optional),
        useLabelAsPlaceholder = true,
        singleLine = true,
        maxLength = FeedbackClient.MAX_EMAIL_LENGTH,
        modifier = Modifier.fillMaxWidth(),
    )
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
    ) {
        NexioText(
            text = t(R.string.view_my_feedback) + " ›",
            style = NexioTheme.textStyles.footnote1,
            color = theme.primary,
            modifier = Modifier
                .clip(ContinuousCapsule)
                .clickable { onOpenHistory() }
                .padding(horizontal = 6.dp, vertical = 4.dp),
        )
    }
    NexioText(
        text = deviceSummary,
        style = NexioTheme.textStyles.footnote2,
        color = theme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp),
    )
}

/** 反馈附件区：添加图片 / 添加文件按钮 + 已选附件列表（可逐个移除）。 */
@Composable
private fun FeedbackAttachmentSection(
    vm: FeedbackFormViewModel,
    onPickImages: () -> Unit,
    onPickArchive: () -> Unit,
) {
    val theme = NexioTheme.colorScheme
    val full = vm.attachments.size >= FeedbackClient.MAX_ATTACHMENTS
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NexioText(
                text = t(R.string.attachments) + " ${vm.attachments.size}/${FeedbackClient.MAX_ATTACHMENTS}",
                style = NexioTheme.textStyles.footnote1,
                color = theme.onSurfaceVariant,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
            FlatTextButton(
                text = t(R.string.add_image),
                onClick = onPickImages,
                enabled = !full && !vm.submitting,
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
            FlatTextButton(
                text = t(R.string.add_file),
                onClick = onPickArchive,
                enabled = !full && !vm.submitting,
                colors = ButtonDefaults.textButtonColorsPrimary(),
            )
        }
        vm.attachments.forEachIndexed { index, item ->
            AttachmentRow(item = item, onRemove = { vm.removeAttachment(index) })
        }
        NexioText(
            text = t(R.string.images_up_6_mb_other),
            style = NexioTheme.textStyles.footnote2,
            color = theme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun AttachmentRow(item: FeedbackDraftAttachment, onRemove: () -> Unit) {
    val theme = NexioTheme.colorScheme
    val kindLabel = when (item.kind) {
        FeedbackAttachments.KIND_IMAGE -> t(R.string.image)
        FeedbackAttachments.KIND_ARCHIVE -> t(R.string.archive)
        else -> t(R.string.file)
    }
    val sizeLabel = if (item.bytes.size >= 1024 * 1024) {
        "%.1f MB".format(java.util.Locale.ROOT, item.bytes.size / (1024f * 1024f))
    } else {
        "${(item.bytes.size + 1023) / 1024} KB"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .continuousClip(12.dp)
            .background(theme.secondaryContainer)
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        NexioText(
            text = "$kindLabel · ${item.name} · $sizeLabel",
            style = NexioTheme.textStyles.footnote1,
            color = theme.onSecondaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        FlatTextButton(
            text = t(R.string.remove),
            onClick = onRemove,
            colors = ButtonDefaults.textButtonColors(textColor = theme.error),
        )
    }
}

@Composable
private fun SubmittedCard(
    requestId: String,
    onWriteAnother: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenRoadmap: () -> Unit,
) {
    val theme = NexioTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(top = 24.dp, start = 12.dp, end = 12.dp, bottom = 12.dp),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(theme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                NexioText(
                    text = "✓",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Medium,
                    color = theme.primary,
                )
            }
            Spacer(Modifier.height(16.dp))
            NexioText(
                text = t(R.string.feedback_received),
                style = NexioTheme.textStyles.title2,
                fontWeight = FontWeight.Medium,
                color = theme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            NexioText(
                text = t(R.string.progress_shows_up_roadmap_page),
                style = NexioTheme.textStyles.body2,
                color = theme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            NexioText(
                text = "${t(R.string.ticket_id)} $requestId",
                style = NexioTheme.textStyles.body2,
                color = theme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(22.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FlatTextButton(
                    text = t(R.string.view_my_feedback),
                    onClick = onOpenHistory,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
                FlatTextButton(
                    text = t(R.string.view_development_progress),
                    onClick = onOpenRoadmap,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(12.dp))
            FlatTextButton(
                text = t(R.string.write_another),
                onClick = onWriteAnother,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
