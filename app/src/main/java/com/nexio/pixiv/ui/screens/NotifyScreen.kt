package com.nexio.pixiv.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.nexio.pixiv.ui.components.switches.SwitchPreference
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.NotifySettings
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.SettingsGroup

/**
 * 通知管理（二级页）：来自 pixiv / 来自本应用 / 后台省电策略 / 后台检查频率。
 */
@Composable
internal fun NotifyScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val activity = LocalActivity.current
    var granted by remember { mutableStateOf(hasNotifyPermission(context)) }
    val permission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted = hasNotifyPermission(context) }
    LaunchedEffect(Unit) { NotifySettings.load(appContext) }
    // 从系统设置里回来时重新看一眼权限
    DisposableEffect(activity) {
        val lifecycle = (activity as? LifecycleOwner)?.lifecycle
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) granted = hasNotifyPermission(context)
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }
    val loggedIn = AuthManager.isLoggedIn
    fun askPermission() {
        if (!granted) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
    val recordKey = listOf(
        NotifySettings.followArtists,
        NotifySettings.seriesUpdates,
        NotifySettings.pixivisionUpdates,
        NotifySettings.downloadNotify,
        NotifySettings.appUpdates,
        NotifySettings.wifiOnly,
        NotifySettings.quietHours,
        NotifySettings.intervalMinutes,
        granted,
        loggedIn,
    )
    NexioSubPage(title = t("通知管理"), onBack = onBack, recordKey = recordKey) { behavior, _, _ ->
        PreferenceBody(behavior) {
            SettingsGroup(title = t("来自 pixiv")) {
                SwitchPreference(
                    checked = NotifySettings.followArtists,
                    onCheckedChange = { on ->
                        if (on) askPermission()
                        NotifySettings.setFollowArtists(appContext, on)
                    },
                    title = t("追踪列表中的作品已更新"),
                    summary = if (loggedIn) {
                        t("关注作者发布新插画、漫画或小说时发送通知喵")
                    } else {
                        t("登录之后才能替你盯着喵")
                    },
                    enabled = loggedIn,
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                SwitchPreference(
                    checked = NotifySettings.seriesUpdates,
                    onCheckedChange = { on ->
                        if (on) askPermission()
                        NotifySettings.setSeriesUpdates(appContext, on)
                    },
                    title = t("追更小说/漫画连载更新"),
                    summary = if (loggedIn) {
                        t("追更的小说或漫画连载发布新章节时发送提醒喵")
                    } else {
                        t("登录之后才能替你盯着喵")
                    },
                    enabled = loggedIn,
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                )
                SwitchPreference(
                    checked = NotifySettings.pixivisionUpdates,
                    onCheckedChange = { on ->
                        if (on) askPermission()
                        NotifySettings.setPixivisionUpdates(appContext, on)
                    },
                    title = t("Pixivision 特辑更新"),
                    summary = t("应用内检测到官方专题特辑更新时发送提醒喵"),
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            SettingsGroup(title = t("来自本应用")) {
                SwitchPreference(
                    checked = NotifySettings.downloadNotify,
                    onCheckedChange = { on ->
                        if (on) askPermission()
                        NotifySettings.setDownloadNotify(appContext, on)
                    },
                    title = t("下载通知"),
                    summary = t("显示后台下载进度条，下完或失败都会说一声喵"),
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                SwitchPreference(
                    checked = NotifySettings.appUpdates,
                    onCheckedChange = { on ->
                        if (on) askPermission()
                        NotifySettings.setAppUpdates(appContext, on)
                    },
                    title = t("更新通知"),
                    summary = t("后台定期检查，发现新版本时提醒你喵"),
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            SettingsGroup(title = t("后台省电策略")) {
                SwitchPreference(
                    checked = NotifySettings.wifiOnly,
                    onCheckedChange = { NotifySettings.setWifiOnly(appContext, it) },
                    title = t("仅在 Wi-Fi 下检查更新"),
                    summary = t("只在连 Wi-Fi 时唤醒后台轮询，省点电量和流量喵"),
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                SwitchPreference(
                    checked = NotifySettings.quietHours,
                    onCheckedChange = { NotifySettings.setQuietHours(appContext, it) },
                    title = t("夜间静默时段（23:00–07:00）"),
                    summary = t("夜里 11 点到早上 7 点不拉取也不响，白天再继续喵"),
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            val intervals = listOf(
                30 to "每 30 分钟",
                60 to "每 1 小时",
                120 to "每 2 小时（推荐）",
                240 to "每 4 小时",
            )
            SettingsGroup(title = t("后台检查频率")) {
                intervals.forEachIndexed { index, (minutes, label) ->
                    val position = when (index) {
                        0 -> RowPosition.First
                        intervals.lastIndex -> RowPosition.Last
                        else -> RowPosition.Middle
                    }
                    RadioRow(
                        title = t(label),
                        selected = NotifySettings.intervalMinutes == minutes,
                        onClick = { NotifySettings.setIntervalMinutes(appContext, minutes) },
                        modifier = Modifier.preferenceClip(position),
                    )
                }
            }
            Hint(t("频率越低越省电；应用会借用系统的弹性维护窗口合并唤醒，特辑与追更按更长的冷却期分开检查喵"))
            if (!granted) {
                Hint(t("系统通知权限还没开，去系统设置里打开才能收到提醒喵"))
            }
        }
    }
}

@Composable
private fun RadioRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BasicComponent(
        title = title,
        onClick = onClick,
        role = Role.RadioButton,
        modifier = modifier.semantics { this.selected = selected },
        endActions = {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .border(
                        width = 2.dp,
                        color = if (selected) {
                            NexioTheme.colorScheme.primary
                        } else {
                            NexioTheme.colorScheme.outline
                        },
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(NexioTheme.colorScheme.primary, CircleShape),
                    )
                }
            }
        },
    )
}

private fun hasNotifyPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
