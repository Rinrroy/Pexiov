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
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.dropdown.OptionDropdownMenu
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
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.switches.SwitchPreference
import kotlinx.coroutines.CancellationException

private fun providerLabel(provider: DohProvider): String = when (provider) {
    DohProvider.DNSPOD -> t(R.string.direct_dnspod)
    DohProvider.ALIDNS -> t(R.string.direct_alidns)
    DohProvider.CLOUDFLARE -> t(R.string.direct_cloudflare)
    DohProvider.DNSSB -> t(R.string.direct_dnssb)
    DohProvider.CUSTOM -> t(R.string.direct_custom)
}

/** 直连方式行的摘要：只显示当前通道及其延迟。 */
private fun activeSummary(
    active: DirectChannel?,
    probing: Boolean,
    latencies: Map<DirectChannel, DirectLatency?>,
): String? = when {
    probing -> t(R.string.direct_probing)
    active == null -> null
    else -> {
        val ms = latencies[active]?.totalMs
        "当前 ${active.name}" + if (ms != null) " · ${formatSeconds(ms)}" else ""
    }
}

private fun formatSeconds(ms: Long): String = "%.1fs".format(ms / 1000.0)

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
    SettingsSubScaffold(
        title = t(R.string.network),
        onBack = onBack,
        recordKey = listOf(
            output.size, busy, enabled, bypassed, preference, active, probing, probed, echSupported, latencies,
            dohAvailable, dohProvider, dohCustomUrl, mirrorHost, hostCount,
        ),
    ) { backdrop ->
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
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            if (enabled) {
                OptionDropdownMenu(
                    entry = DropdownEntry(
                        items = buildList {
                            add(
                                DropdownItem(
                                    text = t(R.string.direct_auto),
                                    selected = preference == DirectPreference.AUTO,
                                    onClick = {
                                        AppHttp.setDirectPreference(DirectPreference.AUTO)
                                        AppHttp.scheduleProbe(force = false)
                                    },
                                ),
                            )
                            add(
                                DropdownItem(
                                    text = "ECH" + if (echSupported) "" else "（${t(R.string.direct_ech_unsupported)}）",
                                    selected = preference == DirectPreference.ECH,
                                    onClick = {
                                        if (echSupported) AppHttp.setDirectPreference(DirectPreference.ECH)
                                    },
                                ),
                            )
                            add(
                                DropdownItem(
                                    text = "QUIC",
                                    selected = preference == DirectPreference.QUIC,
                                    onClick = { AppHttp.setDirectPreference(DirectPreference.QUIC) },
                                ),
                            )
                            add(
                                DropdownItem(
                                    text = "DoH + SNI",
                                    selected = preference == DirectPreference.DOH,
                                    onClick = {
                                        if (dohAvailable) AppHttp.setDirectPreference(DirectPreference.DOH)
                                    },
                                ),
                            )
                        },
                    ),
                    title = t(R.string.direct_method),
                    summary = activeSummary(active, probing, latencies),
                    liquidGlassBackdrop = backdrop,
                    renderInRootScaffold = false,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
        }
        if (enabled && bypassed) {
            Hint(t(R.string.system_vpn_or_proxy_active))
        }
        if (enabled) {
            SettingsGroup(title = t(R.string.direct_doh_title)) {
                OptionDropdownMenu(
                    entry = DropdownEntry(
                        items = DohProvider.entries.map { provider ->
                            DropdownItem(
                                text = providerLabel(provider),
                                selected = dohProvider == provider,
                                onClick = {
                                    if (provider == DohProvider.CUSTOM) {
                                        if (dohCustomUrl.isBlank()) {
                                            draft = ""
                                            dialogError = null
                                            dialog = "doh"
                                        } else {
                                            AppHttp.setDohSettings(DohProvider.CUSTOM, dohCustomUrl, mirrorHost, customHosts)
                                        }
                                    } else {
                                        AppHttp.setDohSettings(provider, dohCustomUrl, mirrorHost, customHosts)
                                    }
                                },
                            )
                        },
                    ),
                    title = t(R.string.direct_doh_provider),
                    summary = if (dohProvider == DohProvider.CUSTOM) dohCustomUrl.ifBlank { null } else null,
                    liquidGlassBackdrop = backdrop,
                    renderInRootScaffold = false,
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                OptionDropdownMenu(
                    entry = DropdownEntry(
                        items = listOf(
                            DropdownItem(
                                text = t(R.string.direct_mirror_off),
                                selected = mirrorHost.isBlank(),
                                onClick = { AppHttp.setDohSettings(dohProvider, dohCustomUrl, "", customHosts) },
                            ),
                            DropdownItem(
                                text = "i.pixiv.re",
                                selected = mirrorHost == "i.pixiv.re",
                                onClick = { AppHttp.setDohSettings(dohProvider, dohCustomUrl, "i.pixiv.re", customHosts) },
                            ),
                            DropdownItem(
                                text = "i.pixiv.cat",
                                selected = mirrorHost == "i.pixiv.cat",
                                onClick = { AppHttp.setDohSettings(dohProvider, dohCustomUrl, "i.pixiv.cat", customHosts) },
                            ),
                            DropdownItem(
                                text = t(R.string.direct_mirror_custom),
                                selected = mirrorHost.isNotBlank() && mirrorHost != "i.pixiv.re" && mirrorHost != "i.pixiv.cat",
                                onClick = {
                                    draft = mirrorHost.takeIf {
                                        it.isNotBlank() && it != "i.pixiv.re" && it != "i.pixiv.cat"
                                    }.orEmpty()
                                    dialogError = null
                                    dialog = "mirror"
                                },
                            ),
                        ),
                    ),
                    title = t(R.string.direct_mirror_title),
                    summary = mirrorHost.takeIf {
                        it.isNotBlank() && it != "i.pixiv.re" && it != "i.pixiv.cat"
                    },
                    liquidGlassBackdrop = backdrop,
                    renderInRootScaffold = false,
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                )
                ArrowPreference(
                    title = t(R.string.direct_hosts),
                    summary = if (hostCount > 0) t(R.string.direct_hosts_count, hostCount) else t(R.string.direct_hosts_empty),
                    onClick = {
                        draft = customHosts
                        dialogError = null
                        dialog = "hosts"
                    },
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
        }
        SettingsGroup(title = t(R.string.diagnostics)) {
            ArrowPreference(
                title = if (probing) t(R.string.direct_probing) else t(R.string.direct_probe),
                summary = t(R.string.direct_probe_summary),
                enabled = !busy && !probing && !bypassed && supported,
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
                                        val hasLines = trimmed.lineSequence().any { line ->
                                            line.substringBefore('#').trim().isNotEmpty()
                                        }
                                        if (!hasLines || DohRules.parseCustomHosts(trimmed).isNotEmpty()) {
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
