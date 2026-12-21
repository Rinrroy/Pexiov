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
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.nexio.pixiv.data.FeedbackClient
import com.nexio.pixiv.data.FeedbackKind
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.FeedbackFormViewModel
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.glass.AppMaterialSettings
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

    NexioSubPage(
        title = t("应用内反馈"),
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
                        options = listOf(t("Bug 反馈"), t("功能建议")),
                        selectedIndex = vm.kind.ordinal,
                        selectOnPress = true,
                        onSelect = { index -> vm.kind = if (index == 0) FeedbackKind.Bug else FeedbackKind.Feature },
                        backdrop = backdrop,
                        surfaceAlpha = AppMaterialSettings.segmentedGlassAlpha(),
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
                                    Toast.makeText(context, error.message ?: t("提交失败喵"), Toast.LENGTH_SHORT).show()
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
                        text = if (vm.submitting) t("提交中…") else t("提交"),
                        style = NexioTheme.textStyles.button,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        },
    ) { behavior, _ ->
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
                    top = topBarContentTopPadding(behavior) + with(density) { headerHeightPx.toDp() },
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
                )
            }
        }
    }
}

@Composable
private fun FeedbackForm(vm: FeedbackFormViewModel, onOpenHistory: () -> Unit) {
    val theme = NexioTheme.colorScheme
    val placeholder = remember {
        t("请详细描述您遇到的问题：") + "\n" +
            "1. " + t("打开了某个页面或功能") + "\n" +
            "2. " + t("执行某个操作遇到了什么问题") + "\n" +
            "3. " + t("其他附加描述")
    }
    val deviceSummary = remember { FeedbackClient.deviceSummary() }

    TextField(
        value = vm.title,
        onValueChange = { vm.title = it },
        label = t("标题（可选）"),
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
    TextField(
        value = vm.email,
        onValueChange = {
            vm.email = it
            if (vm.emailError) vm.validateEmail()
        },
        label = if (vm.emailError) t("邮箱格式看起来不对喵") else t("邮箱（可选）"),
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
            text = t("查看我的反馈") + " ›",
            style = NexioTheme.textStyles.footnote1,
            color = theme.primary,
            modifier = Modifier
                .clip(CircleShape)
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
                text = t("已收到你的反馈喵"),
                style = NexioTheme.textStyles.title2,
                fontWeight = FontWeight.Medium,
                color = theme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            NexioText(
                text = t("处理进展会同步到开发进度页喵"),
                style = NexioTheme.textStyles.body2,
                color = theme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(10.dp))
            NexioText(
                text = "${t("单号")} $requestId",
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
                    text = t("查看我的反馈"),
                    onClick = onOpenHistory,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
                FlatTextButton(
                    text = t("查看开发进度"),
                    onClick = onOpenRoadmap,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(12.dp))
            FlatTextButton(
                text = t("再写一条"),
                onClick = onWriteAnother,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
