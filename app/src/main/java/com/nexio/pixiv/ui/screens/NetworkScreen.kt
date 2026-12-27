package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppHttp
import com.nexio.pixiv.data.EchCheck
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.switches.SwitchPreference
import kotlinx.coroutines.CancellationException

@Composable
internal fun NetworkScreen(onBack: () -> Unit) {
    val output = remember { mutableStateListOf<String>() }
    var test by remember { mutableStateOf<Boolean?>(null) }
    val enabled = AppHttp.directEnabled
    val supported = AppHttp.supported
    val bypassed = AppHttp.directBypassed
    val busy = test != null
    LaunchedEffect(test) {
        val wifi = test ?: return@LaunchedEffect
        output.clear()
        try {
            EchCheck.run(wifi) { output.add(it) }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            output.add(t(R.string.check_interrupted_try_again))
        } finally {
            test = null
        }
    }
    NexioSubPage(title = t(R.string.network), onBack = onBack, recordKey = listOf(output.size, busy, enabled, bypassed)) { behavior, _, _ ->
        PreferenceBody(behavior) {
            SettingsGroup(title = t(R.string.connection)) {
                SwitchPreference(
                    title = t(R.string.direct_connection_ech),
                    summary = t(
                        if (supported) {
                            R.string.ech_summary
                        } else {
                            R.string.only_android_17_or_later
                        },
                    ),
                    checked = enabled,
                    enabled = supported && !busy,
                    onCheckedChange = {
                        AppHttp.setDirect(it)
                        output.clear()
                    },
                    modifier = Modifier.preferenceClip(RowPosition.Single),
                )
            }
            if (enabled && bypassed) {
                Hint(t(R.string.system_vpn_or_proxy_active))
            }
            Hint(t(R.string.web_sign_goes_through_system))
            SettingsGroup(title = t(R.string.diagnostics)) {
                ArrowPreference(
                    title = t(if (test == false) R.string.checking else R.string.test_current_network),
                    summary = t(R.string.network_check_summary),
                    onClick = { if (!busy) test = false },
                    modifier = Modifier.preferenceClip(if (supported) RowPosition.First else RowPosition.Single),
                )
                if (supported) {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = t(if (test == true) R.string.checking else R.string.test_over_wi_fi_only),
                        summary = t(R.string.skip_system_vpn_one_wi),
                        onClick = { if (!busy) test = true },
                        modifier = Modifier.preferenceClip(RowPosition.Last),
                    )
                }
            }
            if (busy || output.isNotEmpty()) {
                SettingsGroup(title = t(R.string.results)) {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                        output.forEachIndexed { index, line ->
                            if (index > 0) HorizontalDivider()
                            NexioText(text = line, style = NexioTheme.textStyles.footnote1, modifier = Modifier.padding(vertical = 10.dp))
                        }
                        if (busy) Hint(t(R.string.checking))
                    }
                }
            }
        }
    }
}
