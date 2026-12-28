package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.PrivacyConsent
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.switches.SwitchPreference

@Composable
internal fun PrivacySettingsScreen(onBack: () -> Unit, onOpenPolicy: () -> Unit) {
    var showRevoke by remember { mutableStateOf(false) }
    SettingsSubScaffold(
        title = t(R.string.privacy_analytics),
        onBack = onBack,
        recordKey = AppSettings.analyticsEnabled,
    ) { backdrop ->
        SettingsGroup(title = t(R.string.anonymous_usage_analytics)) {
            SwitchPreference(
                checked = AppSettings.analyticsEnabled,
                onCheckedChange = AppSettings::updateAnalyticsEnabled,
                title = t(R.string.local_ui_0015),
                bottomAction = { Hint(t(R.string.analytics_summary)) },
                modifier = Modifier.preferenceClip(RowPosition.Single),
            )
        }
        SettingsGroup(title = t(R.string.privacy_policy)) {
            ArrowPreference(
                title = t(R.string.read_full_privacy_policy),
                onClick = onOpenPolicy,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            ArrowPreference(
                title = t(R.string.revoke_consent),
                onClick = { showRevoke = true },
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        OverlayDialog(
            show = showRevoke,
            title = t(R.string.revoke_privacy_consent),
            summary = t(R.string.privacy_revoke_summary),
            liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
            renderInRootScaffold = false,
            onDismissRequest = { showRevoke = false },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FlatTextButton(
                    text = t(R.string.cancel),
                    onClick = { showRevoke = false },
                    modifier = Modifier.weight(1f),
                )
                FlatTextButton(
                    text = t(R.string.revoke_consent),
                    onClick = {
                        showRevoke = false
                        PrivacyConsent.revoke()
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
