package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.R
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.NotifySettings
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.switches.SwitchPreference

@Composable
internal fun UpdateSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val (granted, askPermission) = rememberNotificationPermission()
    val autoCheck = AppSettings.autoUpdateCheck
    NexioSubPage(
        title = t(R.string.update_settings),
        onBack = onBack,
        recordKey = listOf(autoCheck, AppSettings.updateReminder, NotifySettings.appUpdates, granted),
    ) { behavior, _, _ ->
        PreferenceBody(behavior) {
            SettingsGroup(title = t(R.string.local_ui_0042)) {
                SwitchPreference(
                    checked = autoCheck,
                    onCheckedChange = AppSettings::updateAutoCheck,
                    title = t(R.string.check_updates_automatically),
                    summary = t(R.string.local_ui_0026),
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                SwitchPreference(
                    checked = autoCheck && AppSettings.updateReminder,
                    onCheckedChange = AppSettings::updateUpdateReminder,
                    enabled = autoCheck,
                    title = t(R.string.local_ui_0035),
                    summary = if (autoCheck) null else t(R.string.auto_update_check_off),
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            SettingsGroup(title = t(R.string.local_ui_0025)) {
                SwitchPreference(
                    checked = NotifySettings.appUpdates,
                    onCheckedChange = { on ->
                        if (on) askPermission()
                        NotifySettings.setAppUpdates(context, on)
                    },
                    title = t(R.string.update_notifications),
                    summary = t(R.string.check_background_let_know_when),
                    modifier = Modifier.preferenceClip(RowPosition.Single),
                )
            }
            if (NotifySettings.appUpdates && !granted) {
                NotificationPermissionLink()
            }
            if (NotifySettings.appUpdates) Hint(t(R.string.local_ui_0024))
        }
    }
}
