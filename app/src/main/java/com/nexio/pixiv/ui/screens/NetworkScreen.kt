package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppHttp
import com.nexio.pixiv.data.DirectChannel
import com.nexio.pixiv.data.DirectLatency
import com.nexio.pixiv.data.DirectPreference
import com.nexio.pixiv.data.DohProvider
import com.nexio.pixiv.data.DohRules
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
    val dohProvider = AppHttp.directDohProvider
    val dohCustomUrl = AppHttp.directDohCustomUrl
    val mirrorHost = AppHttp.directMirrorHost
    val customHosts = AppHttp.directCustomHosts
    val dohAvailable = supported && DohRules.hasEndpoint(dohProvider, dohCustomUrl)
    val hostCount = remember(customHosts) { DohRules.parseCustomHosts(customHosts).size }
    var dialog by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf("") }
    var dialogError by remember { mutableStateOf<String?>(null) }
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
            dohAvailable, dohProvider, dohCustomUrl, mirrorHost, hostCount,
        ),
    ) { behavior, backdrop, _ ->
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
                val dohLatency = if (dohAvailable) {
                    latencyLabel(DirectChannel.DOH, latencies, probing, probed)
                } else {
                    t(R.string.direct_doh_unavailable)
                }
                SettingsGroup(title = t(R.string.direct_method)) {
                    ArrowPreference(
                        title = t(R.string.direct_auto),
                        summary = listOfNotNull(
                            active?.let { t(R.string.direct_active, it.name) },
                            if (echSupported) "ECH $echLatency" else null,
                            "QUIC $quicLatency",
                            if (dohAvailable) "DoH $dohLatency" else null,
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
                        modifier = Modifier.preferenceClip(RowPosition.Middle),
                    )
                    ArrowPreference(
                        title = "DoH + SNI",
                        summary = when {
                            !dohAvailable -> t(R.string.direct_doh_unavailable)
                            preference == DirectPreference.DOH -> "$dohLatency · ${t(R.string.direct_selected)}"
                            else -> "${t(R.string.direct_doh_summary)} · $dohLatency"
                        },
                        enabled = dohAvailable,
                        onClick = { AppHttp.setDirectPreference(DirectPreference.DOH) },
                        modifier = Modifier.preferenceClip(RowPosition.Last),
                    )
                }
                SettingsGroup(title = t(R.string.direct_doh_group)) {
                    ArrowPreference(
                        title = t(R.string.direct_dnspod),
                        summary = if (dohProvider == DohProvider.DNSPOD) t(R.string.direct_selected) else null,
                        onClick = {
                            AppHttp.setDohSettings(DohProvider.DNSPOD, dohCustomUrl, mirrorHost, customHosts)
                        },
                        modifier = Modifier.preferenceClip(RowPosition.First),
                    )
                    ArrowPreference(
                        title = t(R.string.direct_alidns),
                        summary = if (dohProvider == DohProvider.ALIDNS) t(R.string.direct_selected) else null,
                        onClick = {
                            AppHttp.setDohSettings(DohProvider.ALIDNS, dohCustomUrl, mirrorHost, customHosts)
                        },
                        modifier = Modifier.preferenceClip(RowPosition.Middle),
                    )
                    ArrowPreference(
                        title = t(R.string.direct_cloudflare),
                        summary = if (dohProvider == DohProvider.CLOUDFLARE) t(R.string.direct_selected) else null,
                        onClick = {
                            AppHttp.setDohSettings(DohProvider.CLOUDFLARE, dohCustomUrl, mirrorHost, customHosts)
                        },
                        modifier = Modifier.preferenceClip(RowPosition.Middle),
                    )
                    ArrowPreference(
                        title = t(R.string.direct_dnssb),
                        summary = if (dohProvider == DohProvider.DNSSB) t(R.string.direct_selected) else null,
                        onClick = {
                            AppHttp.setDohSettings(DohProvider.DNSSB, dohCustomUrl, mirrorHost, customHosts)
                        },
                        modifier = Modifier.preferenceClip(RowPosition.Middle),
                    )
                    ArrowPreference(
                        title = t(R.string.direct_custom),
                        summary = when {
                            dohCustomUrl.isBlank() -> t(R.string.direct_custom_empty)
                            dohProvider == DohProvider.CUSTOM -> "$dohCustomUrl · ${t(R.string.direct_selected)}"
                            else -> dohCustomUrl
                        },
                        onClick = {
                            draft = dohCustomUrl
                            dialogError = null
                            dialog = "doh"
                        },
                        modifier = Modifier.preferenceClip(RowPosition.Last),
                    )
                }
                SettingsGroup(title = t(R.string.direct_mirror_group)) {
                    val builtinMirror = mirrorHost == "i.pixiv.re" || mirrorHost == "i.pixiv.cat"
                    ArrowPreference(
                        title = t(R.string.direct_mirror_off),
                        summary = if (mirrorHost.isBlank()) t(R.string.direct_selected) else null,
                        onClick = { AppHttp.setDohSettings(dohProvider, dohCustomUrl, "", customHosts) },
                        modifier = Modifier.preferenceClip(RowPosition.First),
                    )
                    ArrowPreference(
                        title = "i.pixiv.re",
                        summary = if (mirrorHost == "i.pixiv.re") t(R.string.direct_selected) else null,
                        onClick = { AppHttp.setDohSettings(dohProvider, dohCustomUrl, "i.pixiv.re", customHosts) },
                        modifier = Modifier.preferenceClip(RowPosition.Middle),
                    )
                    ArrowPreference(
                        title = "i.pixiv.cat",
                        summary = if (mirrorHost == "i.pixiv.cat") t(R.string.direct_selected) else null,
                        onClick = { AppHttp.setDohSettings(dohProvider, dohCustomUrl, "i.pixiv.cat", customHosts) },
                        modifier = Modifier.preferenceClip(RowPosition.Middle),
                    )
                    ArrowPreference(
                        title = t(R.string.direct_mirror_custom),
                        summary = when {
                            mirrorHost.isNotBlank() && !builtinMirror -> "$mirrorHost · ${t(R.string.direct_selected)}"
                            else -> null
                        },
                        onClick = {
                            draft = if (mirrorHost.isNotBlank() && !builtinMirror) mirrorHost else ""
                            dialogError = null
                            dialog = "mirror"
                        },
                        modifier = Modifier.preferenceClip(RowPosition.Last),
                    )
                }
                SettingsGroup(title = t(R.string.direct_hosts)) {
                    ArrowPreference(
                        title = t(R.string.direct_hosts),
                        summary = if (hostCount > 0) {
                            t(R.string.direct_hosts_count, hostCount)
                        } else {
                            t(R.string.direct_hosts_empty)
                        },
                        onClick = {
                            draft = customHosts
                            dialogError = null
                            dialog = "hosts"
                        },
                        modifier = Modifier.preferenceClip(RowPosition.Single),
                    )
                    Hint(t(R.string.direct_mirror_note))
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
                            NexioText(
                                text = line,
                                style = NexioTheme.textStyles.footnote1,
                                modifier = Modifier.padding(vertical = 10.dp),
                            )
                        }
                        if (busy) Hint(t(R.string.checking))
                    }
                }
            }
        }
        val currentDialog = dialog
        if (currentDialog != null) {
            val title = when (currentDialog) {
                "doh" -> t(R.string.direct_dialog_title)
                "mirror" -> t(R.string.direct_mirror_dialog_title)
                else -> t(R.string.direct_hosts_dialog_title)
            }
            val hint = when (currentDialog) {
                "doh" -> t(R.string.direct_dialog_hint)
                "mirror" -> t(R.string.direct_mirror_dialog_hint)
                else -> t(R.string.direct_hosts_dialog_hint)
            }
            OverlayDialog(
                show = true,
                title = title,
                summary = hint,
                liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
                renderInRootScaffold = false,
                onDismissRequest = { dialog = null },
            ) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextField(
                        value = draft,
                        onValueChange = {
                            draft = it
                            dialogError = null
                        },
                        label = hint,
                        useLabelAsPlaceholder = true,
                        singleLine = currentDialog == "mirror",
                        minLines = if (currentDialog == "hosts") 4 else 1,
                        maxLines = if (currentDialog == "hosts") 8 else 3,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    dialogError?.let { message ->
                        NexioText(
                            text = message,
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.error,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FlatTextButton(
                            text = t(R.string.cancel),
                            onClick = { dialog = null },
                            modifier = Modifier.weight(1f),
                        )
                        FlatTextButton(
                            text = t(R.string.direct_save),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = {
                                when (currentDialog) {
                                    "doh" -> {
                                        val url = draft.trim()
                                        if (DohRules.isValidCustomDohUrl(url)) {
                                            AppHttp.setDohSettings(DohProvider.CUSTOM, url, mirrorHost, customHosts)
                                            dialog = null
                                        } else {
                                            dialogError = t(R.string.direct_invalid)
                                        }
                                    }
                                    "mirror" -> {
                                        val host = DohRules.normalizeMirrorHost(draft)
                                        if (host.isNotEmpty()) {
                                            AppHttp.setDohSettings(dohProvider, dohCustomUrl, host, customHosts)
                                            dialog = null
                                        } else {
                                            dialogError = t(R.string.direct_mirror_invalid)
                                        }
                                    }
                                    else -> {
                                        val trimmed = draft.trim()
                                        val parsed = DohRules.parseCustomHosts(trimmed)
                                        val hasLines = trimmed.lineSequence().any { line ->
                                            val body = line.substringBefore('#').trim()
                                            body.isNotEmpty()
                                        }
                                        if (!hasLines || parsed.isNotEmpty()) {
                                            AppHttp.setDohSettings(dohProvider, dohCustomUrl, mirrorHost, trimmed)
                                            dialog = null
                                        } else {
                                            dialogError = t(R.string.direct_hosts_invalid)
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}
