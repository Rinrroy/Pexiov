package com.nexio.pixiv.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.progressbar.ProgressBar
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.BuildConfig
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.ExternalOpen
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.UpdateInfo
import com.nexio.pixiv.data.UpdateInstaller

private val bulletRegex = Regex("^- ")

/** 首次引导后才挂载。ON_START 覆盖冷启动及从后台重新打开，切换标签页不会重新检查。 */
@Composable
internal fun UpdateHost(updates: UpdateViewModel, allowPrompt: Boolean) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val enabled = AppSettings.autoUpdateCheck
    DisposableEffect(lifecycle, updates, enabled) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) updates.check(manual = false)
        }
        if (enabled) lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    fun canInstall() = runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        updates.permissionResult(canInstall())
    }
    val info = updates.info ?: return
    val state by lifecycle.currentStateFlow.collectAsState()
    val foreground = state == Lifecycle.State.RESUMED
    LaunchedEffect(updates.installRequested, foreground, allowPrompt) {
        if (!foreground || !allowPrompt || !updates.installRequested || !updates.visible) return@LaunchedEffect
        try {
            val file = checkNotNull(updates.apk)
            if (canInstall()) {
                updates.handOff(permission = false)
                context.startActivity(UpdateInstaller.intent(context, file))
            } else {
                updates.handOff(permission = true)
                permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
            }
        } catch (_: Exception) {
            updates.installerFailed()
        }
    }
    var closing by remember { mutableStateOf(false) }
    if (!allowPrompt || !foreground || (!updates.visible && !closing)) return
    fun dismiss() {
        closing = true
        updates.dismiss()
    }
    // 放在导航栈与采样层外，下载进度更新不会触发页面背景重复录制。
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { NexioPopupHost() },
    ) {
        OverlayDialog(
            show = updates.visible,
            title = "${t(R.string.update_available)} ${info.tag}",
            onDismissRequest = { if (!updates.downloading) dismiss() },
            onDismissFinished = { closing = false },
            liquidGlassBackdrop = null,
            renderInRootScaffold = false,
            enablePredictiveBackGesture = false,
        ) {
            UpdateContent(info, updates, ::dismiss)
        }
    }
}

@Composable
private fun UpdateContent(info: UpdateInfo, updates: UpdateViewModel, dismiss: () -> Unit) {
    val context = LocalContext.current
    val asset = info.asset
    val notes = remember(info) {
        info.notes.lineSequence().take(100).map { line ->
            line.trim().trimStart('#').trim().replace("**", "").replace("`", "").replace(bulletRegex, "• ")
        }.joinToString("\n").trim().take(6000)
    }
    val ready = updates.apk != null
    val busy = updates.downloading
    val error = updates.error
    fun openPage() {
        ExternalOpen.open(context, info.pageUrl)
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 300.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val size = asset?.let { " · ${Formatter.formatFileSize(context, it.size)}" }.orEmpty()
            NexioText(
                text = "v${BuildConfig.VERSION_NAME} → v${info.version}$size",
                color = NexioTheme.colorScheme.primary,
                style = NexioTheme.textStyles.body2,
            )
            if (notes.isNotEmpty()) NexioText(notes, style = NexioTheme.textStyles.footnote1)
        }
        if (busy) {
            val percent by updates.progress.collectAsState()
            ProgressBar(progress = percent / 100f, modifier = Modifier.fillMaxWidth())
            NexioText(if (percent == 100) t(R.string.verifying_apk) else t(R.string.download_percent, percent))
        } else {
            NexioText(
                text = when {
                    error != null -> t(error)
                    asset == null -> t(R.string.no_matching_apk_see_release)
                    ready -> t(R.string.apk_verified_ready_install)
                    else -> t(R.string.signature_will_be_checked_before)
                },
                style = NexioTheme.textStyles.footnote2,
                color = if (error != null) NexioTheme.colorScheme.error else NexioTheme.colorScheme.onSurfaceVariant,
            )
            if (error != null && asset != null) {
                FlatTextButton(text = t(R.string.view_release), onClick = ::openPage, modifier = Modifier.fillMaxWidth())
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FlatTextButton(
                text = t(if (busy) R.string.cancel_download else R.string.later),
                onClick = dismiss,
                modifier = Modifier.weight(1f),
            )
            if (!busy) {
                FlatTextButton(
                    text = t(
                        when {
                            asset == null -> R.string.view_release
                            ready -> R.string.install
                            error != null -> R.string.retry_download
                            else -> R.string.download_install
                        },
                    ),
                    enabled = !updates.installRequested && !updates.waitingForPermission,
                    onClick = { if (asset == null) openPage() else updates.downloadOrInstall(context) },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
