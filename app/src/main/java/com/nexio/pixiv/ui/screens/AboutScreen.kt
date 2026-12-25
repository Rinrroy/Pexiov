package com.nexio.pixiv.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.cardexpand.CardExpand
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.Sort
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.UpdateViewModel
import com.nexio.pixiv.ui.components.SettingsGroup
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 关于页：渐变底 + 应用图标 + 名称版本 + 信息卡 + 可展开致谢。 */
@Composable
internal fun AboutScreen(
    updates: UpdateViewModel,
    onBack: () -> Unit,
    onOpenSecret: () -> Unit = {},
    onOpenUpdate: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val pageBackdrop = com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop()
    val uriHandler = LocalUriHandler.current
    var thanksOpen by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    androidx.compose.foundation.layout.Box(modifier = modifier.fillMaxSize()) {
        // 动态流光背景（NexioUI BgEffectBackground，与 NexioSchedule 同源）；录进采样层
        com.haooz.nexioui.background.BgEffectBackground(
            dynamicBackground = true,
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(pageBackdrop),
            isDark = NexioTheme.isDark,
        ) {}

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .statusBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Spacer(Modifier.height(72.dp))

            // 应用图标（与启动器同稿）
            com.nexio.pixiv.ui.components.AppIcon(
                size = 112.dp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .continuousClip(28.dp)
                    // 长按入口：按住计时，松手即取消
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                val job = scope.launch {
                                    delay(5_000)
                                    onOpenSecret()
                                }
                                tryAwaitRelease()
                                job.cancel()
                            },
                        )
                    },
            )

            Spacer(Modifier.height(24.dp))
            NexioText(
                text = "Pexiov",
                style = NexioTheme.textStyles.title2,
                color = Color(0xFF7A3E8F),
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(8.dp))
            NexioText(
                text = "v${com.nexio.pixiv.BuildConfig.VERSION_NAME}",
                style = NexioTheme.textStyles.body2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )

            Spacer(Modifier.height(56.dp))

            val repoBody: @Composable () -> Unit = {
                Column {
                    ArrowPreference(
                        title = t("检查更新"),
                        summary = updates.summary,
                        onClick = onOpenUpdate,
                    )
                    ArrowPreference(
                        title = "开发者",
                        summary = "Rinrroy",
                        onClick = { uriHandler.openUri("https://github.com/Rinrroy") },
                    )
                    ArrowPreference(
                        title = "项目仓库",
                        onClick = { uriHandler.openUri("https://github.com/Rinrroy/Pexiov") },
                    )
                    ArrowPreference(
                        title = "开源协议",
                        summary = "AGPL-3.0",
                        onClick = { uriHandler.openUri("https://www.gnu.org/licenses/agpl-3.0.html") },
                    )
                    ArrowPreference(
                        title = "数据来源",
                        summary = "pixiv.net",
                        onClick = { uriHandler.openUri("https://www.pixiv.net") },
                    )
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) { repoBody() }

            Spacer(Modifier.height(12.dp))

            FeatureLogRecordingCard()

            Spacer(Modifier.height(12.dp))

            val thanksBody: @Composable () -> Unit = {
                Column {
                    val arrowRotation by animateFloatAsState(
                        targetValue = if (thanksOpen) -90f else 90f,
                        animationSpec = tween(durationMillis = 200),
                        label = "thanksArrow",
                    )
                    com.haooz.nexioui.basiccomponent.BasicComponent(
                        title = "特别致谢",
                        onClick = { thanksOpen = !thanksOpen },
                        endActions = {
                            Icon(
                                imageVector = NexioIcons.ChevronForward,
                                contentDescription = if (thanksOpen) "收起" else "展开",
                                tint = NexioTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(18.dp)
                                    .rotate(arrowRotation),
                            )
                        },
                    )
                    CardExpand(visible = thanksOpen) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                            ThanksRow("图标设计", "Alittlejelly") {
                                uriHandler.openUri("https://github.com/Alittlejelly")
                            }
                            ThanksRow("功能与数据层参考", "Hikari-Pixiv") {
                                uriHandler.openUri("https://github.com/silorny/Hikari-Pixiv")
                            }
                            ThanksRow("UI 修改与横屏适配", "Sennagi") {
                                uriHandler.openUri("https://github.com/Sennagi")
                            }
                            ThanksRow("首次引导设计参考", "NexioSchedule") {
                                uriHandler.openUri("https://github.com/HaoZai000/NexioSchedule")
                            }
                            ThanksRow("NexioUI", "HaoZai000") {
                                uriHandler.openUri("https://github.com/HaoZai000/NexioUI")
                            }
                            ThanksRow("SoftGlass", "HaoZai000") {
                                uriHandler.openUri("https://github.com/HaoZai000/SoftGlass")
                            }
                            ThanksRow("Miuix", "Yukonga") {
                                uriHandler.openUri("https://github.com/compose-miuix-ui/miuix")
                            }
                            ThanksRow("OkHttp", "Square") {
                                uriHandler.openUri("https://github.com/square/okhttp")
                            }
                            ThanksRow("Coil", "Coil-kt") {
                                uriHandler.openUri("https://github.com/coil-kt/coil")
                            }
                            ThanksRow("技术支持", "SoxiaLiSA") {
                                uriHandler.openUri("https://github.com/SoxiaLiSA")
                            }
                            ThanksRow("Gson", "Google") {
                                uriHandler.openUri("https://github.com/google/gson")
                            }
                            ThanksRow("kotlinx-datetime", "JetBrains") {
                                uriHandler.openUri("https://github.com/Kotlin/kotlinx-datetime")
                            }
                            ThanksRow("AndroidX / Jetpack Compose", "Google") {
                                uriHandler.openUri("https://developer.android.com/jetpack/androidx")
                            }
                        }
                    }
                }
            }
            Card(modifier = Modifier.fillMaxWidth()) { thanksBody() }

            Spacer(Modifier.height(32.dp))
        }

        // 返回：统一走标准玻璃 IconButton（与二级页顶栏同款），采页面动效背景。
        IconButton(
            onClick = onBack,
            backdrop = pageBackdrop,
            icon = NexioIcons.ChevronBackward,
            contentDescription = "返回",
            performHapticFeedback = false,
            iconSize = 25.dp,
            iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 12.dp, top = 4.dp),
        )
    }
}

/** 功能日志录制卡片（移植自 NexioSchedule）：开始/结束录制 + 分享成品，日志只存本机。 */
@Composable
private fun FeatureLogRecordingCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var recording by remember { mutableStateOf(com.nexio.pixiv.data.FeatureLog.isRecording) }
    var canShare by remember { mutableStateOf(com.nexio.pixiv.data.FeatureLog.hasReadyRecording) }
    var elapsedSec by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.nexio.pixiv.data.FeatureLog.ensureRecovered(context)
        }
        recording = com.nexio.pixiv.data.FeatureLog.isRecording
        canShare = com.nexio.pixiv.data.FeatureLog.hasReadyRecording
        elapsedSec = (com.nexio.pixiv.data.FeatureLog.recordingElapsedMs() / 1000L).toInt()
    }
    // 录制中每秒刷新倒计时；到 30 分钟自动结束并点亮分享
    LaunchedEffect(recording) {
        if (!recording) return@LaunchedEffect
        while (recording) {
            com.nexio.pixiv.data.FeatureLog.ensureRecordingNotExpired()
            recording = com.nexio.pixiv.data.FeatureLog.isRecording
            canShare = com.nexio.pixiv.data.FeatureLog.hasReadyRecording
            elapsedSec = (com.nexio.pixiv.data.FeatureLog.recordingElapsedMs() / 1000L).toInt()
            if (!com.nexio.pixiv.data.FeatureLog.isRecording) break
            delay(1000)
        }
        canShare = com.nexio.pixiv.data.FeatureLog.hasReadyRecording
    }
    val remainSec = ((com.nexio.pixiv.data.FeatureLog.MAX_RECORD_MS / 1000L) - elapsedSec).coerceAtLeast(0)
    val mm = remainSec / 60
    val ss = remainSec % 60
    val status = when {
        recording -> t("录制中… 剩余") + " ${mm}:${ss.toString().padStart(2, '0')}\n" +
            t("正在记入日志，崩溃/被杀自动结束")
        canShare -> when (com.nexio.pixiv.data.FeatureLog.readyReason) {
            "crash" -> t("检测到崩溃，日志已自动保存，可直接分享")
            "process_killed" -> t("上次进程被杀，已自动结束录制，可分享")
            "timeout_30min" -> t("录制已达 30 分钟上限，可分享")
            else -> t("录制已结束，可分享给开发者")
        }
        else -> t("点击开始录制后请复现问题，结束后点分享。") + "\n" +
            t("日志仅存本机，需你主动分享才会离开设备")
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            NexioText(
                text = t("功能日志录制"),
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
                    text = if (recording) t("结束录制") else t("开始录制"),
                    onClick = {
                        if (busy) return@FlatTextButton
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        busy = true
                        scope.launch {
                            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                if (com.nexio.pixiv.data.FeatureLog.isRecording) {
                                    com.nexio.pixiv.data.FeatureLog.stopRecording(context, "manual")
                                } else {
                                    com.nexio.pixiv.data.FeatureLog.startRecording(context)
                                }
                            }
                            busy = false
                            recording = com.nexio.pixiv.data.FeatureLog.isRecording
                            canShare = com.nexio.pixiv.data.FeatureLog.hasReadyRecording
                            elapsedSec = (com.nexio.pixiv.data.FeatureLog.recordingElapsedMs() / 1000L).toInt()
                            val msg = when {
                                ok && recording -> t("已开始录制，最长 30 分钟")
                                ok && !recording -> t("录制已结束，可分享")
                                !ok && recording -> t("录制已在进行")
                                else -> t("操作失败，请重试")
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = !busy,
                    colors = if (recording) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors(),
                    modifier = Modifier.weight(1f),
                )
                FlatTextButton(
                    text = t("分享"),
                    onClick = {
                        if (!canShare || busy) return@FlatTextButton
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        busy = true
                        scope.launch {
                            val ok = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                com.nexio.pixiv.data.FeatureLog.shareReadyRecording(context)
                            }
                            busy = false
                            Toast.makeText(
                                context,
                                if (ok) t("已打开分享，请把日志发给开发者") else t("没有可分享的日志"),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    enabled = canShare && !busy,
                    colors = if (canShare) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun ThanksRow(name: String, author: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NexioText(
            text = name,
            style = NexioTheme.textStyles.body2,
            color = NexioTheme.colorScheme.primary,
            modifier = Modifier
                .weight(1f),
        )
        NexioText(
            text = author,
            style = NexioTheme.textStyles.footnote1,
            color = NexioTheme.colorScheme.onSurfaceVariant,
        )
    }
}
