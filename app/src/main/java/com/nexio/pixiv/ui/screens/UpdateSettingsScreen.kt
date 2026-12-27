package com.nexio.pixiv.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.switches.SwitchPreference

/**
 * 更新设置（二级页）：自动检查更新 / 更新提醒。
 *
 * 照 NexioSchedule 的更新设置页；Pexiov 只从 GitHub 正式版 Release 取更新，
 * 没有 Gitee 镜像与 Beta 通道，所以只保留对 Pexiov 有意义的两个开关。
 */
@Composable
internal fun UpdateSettingsScreen(onBack: () -> Unit) {
    var autoCheck by remember { mutableStateOf(AppSettings.autoUpdateCheck) }
    var reminder by remember { mutableStateOf(AppSettings.updateReminder) }
    NexioSubPage(
        title = t(R.string.update_settings),
        onBack = onBack,
        recordKey = listOf(autoCheck, reminder),
    ) { behavior, _, _ ->
        PreferenceBody(behavior) {
            SettingsGroup(title = t(R.string.update)) {
                SwitchPreference(
                    checked = autoCheck,
                    onCheckedChange = {
                        autoCheck = it
                        AppSettings.updateAutoCheck(it)
                    },
                    title = t(R.string.check_updates_automatically),
                    summary = t(R.string.checks_new_version_when_app),
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                SwitchPreference(
                    checked = reminder,
                    onCheckedChange = {
                        reminder = it
                        AppSettings.updateUpdateReminder(it)
                    },
                    title = t(R.string.update_reminder),
                    summary = t(R.string.shows_reminder_when_new_version),
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
            Hint(t(R.string.updates_come_only_from_git))
        }
    }
}
