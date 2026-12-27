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
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.NotifySettings
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.switches.SwitchPreference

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
    NexioSubPage(title = t(R.string.notifications), onBack = onBack, recordKey = recordKey) { behavior, _, _ ->
        PreferenceBody(behavior) {
            SettingsGroup(title = t(R.string.from_pixiv)) {
                SwitchPreference(
                    checked = NotifySettings.followArtists,
                    onCheckedChange = { on ->
                        if (on) askPermission()
                        NotifySettings.setFollowArtists(appContext, on)
                    },
                    title = t(R.string.new_works_from_followed_artists),
                    summary = if (loggedIn) {
                        t(R.string.get_notified_when_artist_follow)
                    } else {
                        t(R.string.log_first_ill_keep_eye)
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
                    title = t(R.string.series_updates),
                    summary = if (loggedIn) {
                        t(R.string.get_notified_when_series_follow)
                    } else {
                        t(R.string.log_first_ill_keep_eye)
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
                    title = t(R.string.new_pixivision_features),
                    summary = t(R.string.get_notified_when_app_finds),
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            SettingsGroup(title = t(R.string.from_this_app)) {
                SwitchPreference(
                    checked = NotifySettings.downloadNotify,
                    onCheckedChange = { on ->
                        if (on) askPermission()
                        NotifySettings.setDownloadNotify(appContext, on)
                    },
                    title = t(R.string.download_notifications),
                    summary = t(R.string.download_progress_summary),
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                SwitchPreference(
                    checked = NotifySettings.appUpdates,
                    onCheckedChange = { on ->
                        if (on) askPermission()
                        NotifySettings.setAppUpdates(appContext, on)
                    },
                    title = t(R.string.update_notifications),
                    summary = t(R.string.check_background_let_know_when),
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            SettingsGroup(title = t(R.string.background_battery_saving)) {
                SwitchPreference(
                    checked = NotifySettings.wifiOnly,
                    onCheckedChange = { NotifySettings.setWifiOnly(appContext, it) },
                    title = t(R.string.only_check_wi_fi),
                    summary = t(R.string.skip_mobile_checks),
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                SwitchPreference(
                    checked = NotifySettings.quietHours,
                    onCheckedChange = { NotifySettings.setQuietHours(appContext, it) },
                    title = t(R.string.quiet_hours_23_00_07),
                    summary = t(R.string.quiet_hours_summary),
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            val intervals = listOf(
                30 to R.string.every_30_minutes,
                60 to R.string.every_hour,
                120 to R.string.every_2_hours_recommended,
                240 to R.string.every_4_hours,
            )
            SettingsGroup(title = t(R.string.background_check_frequency)) {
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
            Hint(t(R.string.polling_interval_summary))
            if (!granted) {
                Hint(t(R.string.notification_permission_hint))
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
