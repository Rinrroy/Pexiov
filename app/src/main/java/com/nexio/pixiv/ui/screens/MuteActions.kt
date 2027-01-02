package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Check
import com.haooz.nexioui.overlaydialog.LocalOverlayDialogBackdrop
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.ContinuousCapsule
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteEntry
import com.nexio.pixiv.data.MuteKind
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.components.switches.SwitchPreference

@Composable
internal fun MuteActions(illust: Illust) {
    MuteActions(MuteEntry.work(illust.id, illust.title), illust.userId, illust.userName, illust.tags)
}

/** 多选编辑底栏用：直接弹出当前作品的屏蔽面板（作品 / 画师 / 标签）。 */
@Composable
internal fun MuteDialog(illust: Illust, onClosed: () -> Unit) {
    val entries = remember(illust.id, illust.userId, illust.title, illust.userName, illust.tags) {
        muteEntries(MuteEntry.work(illust.id, illust.title), illust.userId, illust.userName, illust.tags)
    }
    if (entries.isNotEmpty()) {
        androidx.compose.runtime.key(illust.id) { MutePanel(entries, onClosed, renderInRootScaffold = true) }
    }
}

private fun muteEntries(work: MuteEntry?, userId: Long, userName: String, names: List<String>): List<MuteEntry> =
    (listOfNotNull(work, MuteEntry.user(userId, userName)) + names.mapNotNull(MuteEntry::tag)).distinctBy { it.key }

/** 采样层内只放图标和文字。对话框由当前页面的 NexioUI 弹层宿主绘制。 */
@Composable
internal fun MuteActions(work: MuteEntry?, userId: Long, userName: String, names: List<String>) {
    val entries = remember(work, userId, userName, names) {
        muteEntries(work, userId, userName, names)
    }
    if (entries.isEmpty()) return
    val active = entries.any(MuteStore::contains)
    val colors = NexioTheme.colorScheme
    val tint = if (active) colors.primary else colors.onSurfaceVariant
    var panel by remember(work?.key, userId.takeIf { work == null }) { mutableStateOf<List<MuteEntry>?>(null) }
    Row(
        modifier = Modifier.clip(ContinuousCapsule).clickable(role = Role.Button) { panel = entries }
            .heightIn(min = 40.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(PexiovIcons.Mutes, null, Modifier.size(18.dp), tint = tint)
        NexioText(
            when {
                active -> t(R.string.manage_mutes)
                work == null -> muteText("屏蔽画师", "封鎖繪師", "Mute artist", "作者をミュート")
                else -> muteText("屏蔽", "封鎖", "Mute", "ミュート")
            },
            color = tint,
            style = NexioTheme.textStyles.footnote1,
        )
    }
    panel?.let { MutePanel(it, onClosed = { panel = null }) }
}

@Composable
private fun MutePanel(entries: List<MuteEntry>, onClosed: () -> Unit, renderInRootScaffold: Boolean = false) {
    val initial = remember { entries.filter(MuteStore::contains).toSet() }
    var selected by remember { mutableStateOf(initial) }
    var showing by remember { mutableStateOf(true) }
    val tags = remember { entries.filter { it.kind == MuteKind.TAG } }
    val colors = NexioTheme.colorScheme
    fun select(entry: MuteEntry, enabled: Boolean) {
        selected = if (enabled) selected + entry else selected - entry
    }
    OverlayDialog(
        show = showing,
        title = muteText("本地屏蔽", "本機封鎖", "Local mutes", "端末のミュート"),
        renderInRootScaffold = renderInRootScaffold,
        // 二级页弹层：共用页面顶层采样源（DetailPageBackdrop 透出的那一份）；无页面采样层时保持实色。
        liquidGlassBackdrop = LocalOverlayDialogBackdrop.current,
        onDismissRequest = { showing = false },
        onDismissFinished = onClosed,
    ) {
        Column(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                entries.filterNot { it.kind == MuteKind.TAG }.forEach { entry ->
                    val artist = entry.kind == MuteKind.USER
                    SwitchPreference(
                        title = if (artist) {
                            muteText("屏蔽画师", "封鎖繪師", "Mute artist", "作者をミュート")
                        } else {
                            muteText("屏蔽这篇作品", "封鎖這篇作品", "Mute this work", "この作品をミュート")
                        },
                        summary = if (artist) entry.label else null,
                        checked = entry in selected,
                        onCheckedChange = { select(entry, it) },
                        insideMargin = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                    )
                }
                if (tags.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 10.dp))
                    NexioText(
                        muteText("屏蔽标签 · 可多选", "封鎖標籤 · 可複選", "Mute tags · Select any", "タグをミュート・複数選択可"),
                        style = NexioTheme.textStyles.footnote1,
                        color = colors.onSurfaceVariant,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        tags.forEach { entry ->
                            val checked = entry in selected
                            val tint = if (checked) colors.onPrimaryContainer else colors.onSurface
                            Row(
                                Modifier.clip(ContinuousCapsule)
                                    .background(if (checked) colors.primaryContainer else colors.secondaryContainer)
                                    .toggleable(checked, role = Role.Checkbox) { select(entry, it) }
                                    .heightIn(min = 40.dp).padding(horizontal = 13.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (checked) Icon(NexioIcons.Basic.Check, null, Modifier.size(16.dp), tint = tint)
                                NexioText(
                                    "#${entry.label}",
                                    color = tint,
                                    style = NexioTheme.textStyles.footnote1,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                NexioText(
                    muteText(
                        "只在这台设备生效，可到「我的 → 屏蔽管理」解除喵",
                        "只在這台裝置生效，可到「我的 → 封鎖管理」解除喵",
                        "Applies on this device. Undo in Profile → Manage mutes.",
                        "この端末のみ有効です。マイページ → ミュート管理で解除できます。",
                    ),
                    modifier = Modifier.padding(vertical = 12.dp),
                    style = NexioTheme.textStyles.footnote2,
                    color = colors.onSurfaceVariant,
                )
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FlatTextButton(text = t(R.string.cancel), onClick = { showing = false }, modifier = Modifier.weight(1f))
                FlatTextButton(
                    text = muteText("完成", "完成", "Done", "完了"),
                    enabled = selected != initial && showing,
                    onClick = {
                        val changed = entries.filter { (it in initial) != (it in selected) }
                        showing = false
                        MuteStore.applyChanges(changed.associateWith { it in selected })
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
