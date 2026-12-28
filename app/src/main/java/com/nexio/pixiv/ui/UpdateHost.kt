package com.nexio.pixiv.ui

import com.nexio.pixiv.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.I18n.t

/**
 * 启动时的更新提示（1:1 照 NexioSchedule 的 UpdateDialog）：
 * 每天检查一次，有新版本就弹一次窗。
 *
 * 弹窗只负责「要不要去更新」：左侧「忽略本次」记住该版本不再打扰，右侧「前往更新」跳到更新页，
 * 下载、进度与安装全部交给更新页底部的悬浮按钮，这里不再带货。
 */
@Composable
internal fun UpdateHost(
    updates: UpdateViewModel,
    allowPrompt: Boolean,
    /** 「前往更新」：路由到更新页。 */
    onGoToUpdate: () -> Unit = {},
) {
    // 冷启动与每次回到前台都跑一次每日检查（同 NexioSchedule 的 resumeCount）
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, updates) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) updates.checkIfDue()
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    var closing by remember { mutableStateOf(false) }
    if (!allowPrompt || (!updates.visible && !closing)) return
    val info = updates.info ?: return
    fun dismiss() {
        closing = true
        updates.dismiss()
    }
    val updateBody = remember(info) { releaseNotes(info.notes).joinToString("\n") }

    // 放在导航栈与采样层外，避免页面背景重复录制。
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { NexioPopupHost() },
    ) {
        OverlayDialog(
            show = updates.visible,
            title = t(R.string.update_available),
            summary = t(R.string.local_ui_0067).format(info.tag),
            onDismissRequest = ::dismiss,
            onDismissFinished = { closing = false },
            liquidGlassBackdrop = null,
            renderInRootScaffold = false,
            enablePredictiveBackGesture = false,
        ) {
            UpdatePromptContent(
                updateBody = updateBody,
                onIgnore = {
                    closing = true
                    updates.ignoreThisVersion()
                },
                onGoToUpdate = {
                    closing = true
                    updates.dismiss()
                    onGoToUpdate()
                },
            )
        }
    }
}

/** 弹窗正文：说明 + 「忽略本次 / 前往更新」两个按钮。 */
@Composable
private fun UpdatePromptContent(
    updateBody: String,
    onIgnore: () -> Unit,
    onGoToUpdate: () -> Unit,
) {
    val hapticFeedback = LocalHapticFeedback.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (updateBody.isNotBlank()) {
            NexioText(
                text = updateBody,
                fontSize = 14.sp,
                lineHeight = 22.sp,
                color = NexioTheme.colorScheme.onSurfaceVariantActions,
                modifier = Modifier
                    .heightIn(max = 200.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 16.dp),
            )
        } else {
            Spacer(modifier = Modifier.height(4.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlatTextButton(
                text = t(R.string.local_ui_0038),
                onClick = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
                    onIgnore()
                },
                modifier = Modifier.weight(1f),
            )
            Button(
                modifier = Modifier.weight(1f),
                onClick = {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
                    onGoToUpdate()
                },
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                NexioText(
                    text = t(R.string.local_ui_0020),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    color = Color.White,
                )
            }
        }
    }
}

/**
 * Release 正文拆行（照 NexioSchedule 的 releaseNotes）：
 * 先按任意换行拆，再逐行去掉列表符号 / 粗体 / 行内代码，丢掉空行与「更新日志」这类小标题。
 */
internal fun releaseNotes(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    val bullet = Regex("^([-*•·]|\\d+[.、)])\\s*")
    return raw
        .replace("\r\n", "\n")
        .replace("\r", "\n")
        .replace("<br>", "\n", ignoreCase = true)
        .lineSequence()
        .map { line ->
            line.trim()
                .trimStart('#')
                .trim()
                .replace(bullet, "")
                .replace("**", "")
                .replace("`", "")
                .trim()
        }
        .filter { it.isNotEmpty() }
        .filterNot { line ->
            // 小标题不是条目：更新日志 / 更新说明 / Changelog / Release Notes
            val bare = line.lowercase()
            bare == "更新日志" || bare == "更新说明" || bare == "更新内容" ||
                bare == "changelog" || bare == "release notes"
        }
        .toList()
}
