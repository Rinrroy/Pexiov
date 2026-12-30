package com.nexio.pixiv.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.selected
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OptionDropdownMenu
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.NotifySettings
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.switches.SwitchPreference

/** 在通知管理和后台更新通知中共用系统权限状态。 */
@Composable
internal fun rememberNotificationPermission(): Pair<Boolean, () -> Unit> {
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
    return granted to { if (!granted) permission.launch(Manifest.permission.POST_NOTIFICATIONS) }
}

@Composable
internal fun NotifyScreen(onBack: () -> Unit) {
    val appContext = LocalContext.current.applicationContext
    val (granted, askPermission) = rememberNotificationPermission()
    val loggedIn = AuthManager.isLoggedIn
    val recordKey = listOf(
        NotifySettings.followArtists,
        NotifySettings.seriesUpdates,
        NotifySettings.pixivisionUpdates,
        NotifySettings.downloadNotify,
        NotifySettings.wifiOnly,
        NotifySettings.quietHours,
        NotifySettings.intervalMinutes,
        granted,
        loggedIn,
    )
    SettingsSubScaffold(title = t(R.string.notifications), onBack = onBack, recordKey = recordKey, hasSmallTitle = false) { backdrop ->
        if (!granted) NotificationPermissionLink()
        SettingsGroup(title = t(R.string.notification_types)) {
            SwitchPreference(
                checked = NotifySettings.followArtists,
                onCheckedChange = { on ->
                    if (on) askPermission()
                    NotifySettings.setFollowArtists(appContext, on)
                },
                title = t(R.string.new_works_from_followed_artists),
                summary = if (loggedIn) null else t(R.string.log_first_ill_keep_eye),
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
                summary = if (loggedIn) null else t(R.string.log_first_ill_keep_eye),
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
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            SwitchPreference(
                checked = NotifySettings.downloadNotify,
                onCheckedChange = { on ->
                    if (on) askPermission()
                    NotifySettings.setDownloadNotify(appContext, on)
                },
                title = t(R.string.download_notifications),
                summary = t(R.string.download_progress_summary),
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = t(R.string.background_battery_saving)) {
            val intervals = listOf(
                30 to R.string.every_30_minutes,
                60 to R.string.every_hour,
                120 to R.string.every_2_hours_recommended,
                240 to R.string.every_4_hours,
            )
            OptionDropdownMenu(
                title = t(R.string.background_check_frequency),
                entries = listOf(
                    DropdownEntry(
                        items = intervals.map { (minutes, label) ->
                            DropdownItem(
                                text = t(label),
                                selected = NotifySettings.intervalMinutes == minutes,
                                onClick = { NotifySettings.setIntervalMinutes(appContext, minutes) },
                            )
                        },
                    ),
                ),
                liquidGlassBackdrop = backdrop,
                renderInRootScaffold = false,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            SwitchPreference(
                checked = NotifySettings.wifiOnly,
                onCheckedChange = { NotifySettings.setWifiOnly(appContext, it) },
                title = t(R.string.only_check_wi_fi),
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            SwitchPreference(
                checked = NotifySettings.quietHours,
                onCheckedChange = { NotifySettings.setQuietHours(appContext, it) },
                title = t(R.string.quiet_hours_23_00_07),
                summary = t(R.string.quiet_hours_summary),
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        Hint(t(R.string.polling_interval_summary))
    }
}

@Composable
internal fun NotificationPermissionLink() {
    val context = LocalContext.current
    Card(modifier = Modifier.fillMaxWidth()) {
        ArrowPreference(
            title = t(R.string.notification_access),
            summary = t(R.string.notification_permission_hint),
            modifier = Modifier.preferenceClip(RowPosition.Single),
            onClick = {
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                if (intent.resolveActivity(context.packageManager) != null) {
                    context.startActivity(intent)
                } else {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${context.packageName}".toUri()))
                }
            },
        )
    }
}

private fun hasNotifyPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
