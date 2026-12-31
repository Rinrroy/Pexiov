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
import com.nexio.pixiv.data.DirectChannel
import com.nexio.pixiv.data.DirectLatency
import com.nexio.pixiv.data.DirectPreference
import com.nexio.pixiv.data.EchCheck
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.switches.SwitchPreference
import kotlinx.coroutines.CancellationException

private fun latencyLabel(
    channel: DirectChannel,
    latencies: Map<DirectChannel, DirectLatency?>,
    probing: Boolean,
    probed: Boolean,
): String = when {
    probing && latencies[channel] == null -> t(R.string.direct_probing)
    !probed -> t(R.string.direct_latency_none)
    else -> latencies[channel]?.let { value ->
        t(R.string.direct_latency_format, value.totalMs.toInt(), value.apiMs.toInt(), value.imageMs.toInt())
    } ?: t(R.string.direct_latency_failed)
}

@Composable
internal fun NetworkScreen(onBack: () -> Unit) {
    val output = remember { mutableStateListOf<String>() }
    var test by remember { mutableStateOf<Boolean?>(null) }
    val enabled = AppHttp.directEnabled
    val supported = AppHttp.supported
    val echSupported = AppHttp.echSupported
    val bypassed = AppHttp.directBypassed
    val preference = AppHttp.directPreference
    val active = AppHttp.activeChannel
    val probing = AppHttp.directProbing
    val probed = AppHttp.directProbed
    val latencies = AppHttp.directLatencies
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
    NexioSubPage(
        title = t(R.string.network),
        onBack = onBack,
        recordKey = listOf(
            output.size, busy, enabled, bypassed, preference, active, probing, probed, echSupported, latencies,
        ),
    ) { behavior, _, _ ->
        PreferenceBody(behavior) {
            SettingsGroup(title = t(R.string.connection)) {
                SwitchPreference(
                    title = t(R.string.direct_connection),
                    summary = t(R.string.direct_summary),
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
            if (enabled) {
                val echLatency = if (echSupported) latencyLabel(DirectChannel.ECH, latencies, probing, probed) else null
                val quicLatency = latencyLabel(DirectChannel.QUIC, latencies, probing, probed)
                SettingsGroup(title = t(R.string.direct_method)) {
                    ArrowPreference(
                        title = t(R.string.direct_auto),
                        summary = listOfNotNull(
                            active?.let { t(R.string.direct_active, it.name) },
                            if (echSupported) "ECH $echLatency" else null,
                            "QUIC $quicLatency",
                            if (preference == DirectPreference.AUTO) t(R.string.direct_selected) else null,
                        ).joinToString(" · "),
                        onClick = {
                            AppHttp.setDirectPreference(DirectPreference.AUTO)
                            AppHttp.scheduleProbe(force = false)
                        },
                        modifier = Modifier.preferenceClip(RowPosition.First),
                    )
                    ArrowPreference(
                        title = "ECH",
                        summary = when {
                            !echSupported -> t(R.string.only_android_17_or_later)
                            preference == DirectPreference.ECH -> "$echLatency · ${t(R.string.direct_selected)}"
                            else -> "${t(R.string.direct_ech_summary)} · $echLatency"
                        },
                        enabled = echSupported,
                        onClick = { AppHttp.setDirectPreference(DirectPreference.ECH) },
                        modifier = Modifier.preferenceClip(RowPosition.Middle),
                    )
                    ArrowPreference(
                        title = "QUIC",
                        summary = if (preference == DirectPreference.QUIC) {
                            "$quicLatency · ${t(R.string.direct_selected)}"
                        } else {
                            "${t(R.string.direct_quic_summary)} · $quicLatency"
                        },
                        onClick = { AppHttp.setDirectPreference(DirectPreference.QUIC) },
                        modifier = Modifier.preferenceClip(RowPosition.Last),
                    )
                }
            }
            SettingsGroup(title = t(R.string.diagnostics)) {
                ArrowPreference(
                    title = if (probing) t(R.string.direct_probing) else t(R.string.direct_probe),
                    summary = t(R.string.direct_probe_summary),
                    enabled = !busy && !probing && enabled && !bypassed,
                    onClick = { AppHttp.scheduleProbe() },
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = t(if (test == false) R.string.checking else R.string.test_current_network),
                    summary = t(R.string.network_check_summary),
                    enabled = !busy,
                    onClick = { test = false },
                    modifier = Modifier.preferenceClip(if (echSupported) RowPosition.Middle else RowPosition.Last),
                )
                if (echSupported) {
                    ArrowPreference(
                        title = t(if (test == true) R.string.checking else R.string.test_over_wi_fi_only),
                        summary = t(R.string.skip_system_vpn_one_wi),
                        enabled = !busy,
                        onClick = { test = true },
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
