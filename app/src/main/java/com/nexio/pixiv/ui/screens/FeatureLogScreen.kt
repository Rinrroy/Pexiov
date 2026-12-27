package com.nexio.pixiv.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.R
import com.nexio.pixiv.data.FeatureLog
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.SettingsGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 功能日志录制（独立页面，入口在「问题反馈」里）：
 * 复现问题前开始录制，结束后分享给开发者；日志只存在本机，用户主动分享才会离开设备。
 */
@Composable
internal fun FeatureLogScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var recording by remember { mutableStateOf(FeatureLog.isRecording) }
    var canShare by remember { mutableStateOf(FeatureLog.hasReadyRecording) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { FeatureLog.ensureRecovered(context) }
        recording = FeatureLog.isRecording
        canShare = FeatureLog.hasReadyRecording
        elapsedSec = (FeatureLog.recordingElapsedMs() / 1000L).toInt()
    }
    // 录制中每秒刷新倒计时；到 30 分钟自动结束并点亮分享
    LaunchedEffect(recording) {
        if (!recording) return@LaunchedEffect
        while (recording) {
            FeatureLog.ensureRecordingNotExpired()
            recording = FeatureLog.isRecording
            canShare = FeatureLog.hasReadyRecording
            elapsedSec = (FeatureLog.recordingElapsedMs() / 1000L).toInt()
            if (!FeatureLog.isRecording) break
            delay(1000)
        }
        canShare = FeatureLog.hasReadyRecording
    }

    NexioSubPage(
        title = t(R.string.feature_log_recording),
        onBack = onBack,
        modifier = modifier,
        recordKey = listOf(recording, canShare, elapsedSec / 10),
    ) { behavior, _, _ ->
        PreferenceBody(behavior) {
            SettingsGroup(title = t(R.string.log_recording)) {
                FeatureLogRecordingCard(
                    recording = recording,
                    canShare = canShare,
                    elapsedSec = elapsedSec,
                    busy = busy,
                    onToggle = {
                        if (busy) return@FeatureLogRecordingCard
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        busy = true
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                if (FeatureLog.isRecording) {
                                    FeatureLog.stopRecording(context, "manual")
                                } else {
                                    FeatureLog.startRecording(context)
                                }
                            }
                            busy = false
                            recording = FeatureLog.isRecording
                            canShare = FeatureLog.hasReadyRecording
                            elapsedSec = (FeatureLog.recordingElapsedMs() / 1000L).toInt()
                            val msg = when {
                                ok && recording -> t(R.string.recording_started_up_30_minutes)
                                ok && !recording -> t(R.string.recording_finished_ready_share)
                                !ok && recording -> t(R.string.recording_already_running)
                                else -> t(R.string.action_failed_please_try_again)
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    onShare = {
                        if (!canShare || busy) return@FeatureLogRecordingCard
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        busy = true
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) { FeatureLog.shareReadyRecording(context) }
                            busy = false
                            Toast.makeText(
                                context,
                                if (ok) t(R.string.share_sheet_opened_send_log) else t(R.string.no_log_share),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                )
            }
            SettingsGroup(title = t(R.string.description)) {
                ArrowPreference(
                    title = t(R.string.whats_log),
                    summary = t(R.string.log_recent_activity),
                    onClick = {},
                    modifier = Modifier.preferenceClip(RowPosition.Single),
                )
            }
        }
    }
}

/** 录制卡片：状态 / 倒计时 + 开始·结束录制 + 分享成品。 */
@Composable
private fun FeatureLogRecordingCard(
    recording: Boolean,
    canShare: Boolean,
    elapsedSec: Int,
    busy: Boolean,
    onToggle: () -> Unit,
    onShare: () -> Unit,
) {
    val remainSec = ((FeatureLog.MAX_RECORD_MS / 1000L) - elapsedSec).coerceAtLeast(0)
    val mm = remainSec / 60
    val ss = remainSec % 60
    val status = when {
        recording -> t(R.string.recording_left, mm, ss) + "\n" + t(R.string.log_recording_hint)
        canShare -> when (FeatureLog.readyReason) {
            "crash" -> t(R.string.crash_log_saved)
            "process_killed" -> t(R.string.app_was_killed_last_time)
            "timeout_30min" -> t(R.string.recording_hit_30_minute_limit)
            else -> t(R.string.log_share_ready)
        }
        else -> t(R.string.log_recording_instructions) + "\n" +
            t(R.string.logs_stay_this_device_only)
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            NexioText(
                text = t(R.string.feature_log_recording),
                style = NexioTheme.textStyles.headline2,
                color = NexioTheme.colorScheme.onSurface,
            )
            NexioText(
                text = status,
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FlatTextButton(
                    text = if (recording) t(R.string.stop_recording) else t(R.string.start_recording),
                    onClick = onToggle,
                    enabled = !busy,
                    colors = if (recording) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors(),
                    modifier = Modifier.weight(1f),
                )
                FlatTextButton(
                    text = t(R.string.share),
                    onClick = onShare,
                    enabled = canShare && !busy,
                    colors = if (canShare) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
