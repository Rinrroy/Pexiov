package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteEntry
import com.nexio.pixiv.data.MuteKind
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.ui.components.NexioSubPage

internal fun muteText(hans: String, hant: String, en: String, ja: String): String = when (I18n.locale.language) {
    "en" -> en
    "ja" -> ja
    "zh" -> if (I18n.locale.country in listOf("TW", "HK", "MO") || I18n.locale.script == "Hant") hant else hans
    else -> hans
}

@Composable
internal fun MuteScreen(onBack: () -> Unit) {
    val list = rememberLazyListState()
    val groups = remember(MuteStore.version) { MuteStore.entries.groupBy { it.kind } }
    NexioSubPage(
        title = muteText("本地屏蔽", "本機封鎖", "Local mutes", "端末のミュート"),
        onBack = onBack,
        recordKey = MuteStore.version,
    ) { behavior, _ ->
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().navigationBarsPadding()
                .scrollEdge(list, behavior)
                .collapsibleTopInset(behavior)
                .nestedScroll(behavior.nestedScrollConnection),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topBarContentTopPadding(behavior), bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "intro") {
                Hint(
                    muteText(
                        "在作品详情或画师主页点屏蔽，猫猫就帮你藏起来。只在这台设备生效，所有账号共用喵",
                        "在作品詳情或繪師主頁點封鎖，貓貓就幫你藏起來。只在這台裝置生效，所有帳號共用喵",
                        "Mutes affect lists on this device for all accounts. Add them from a work or artist profile.",
                        "この端末の全アカウントの一覧に適用されます。作品詳細や作者ページから追加できます。",
                    ),
                )
            }
            if (groups.isEmpty()) {
                item { Hint(muteText("屏蔽清单还是空的喵", "封鎖清單還是空的喵", "No mutes yet", "ミュートはありません")) }
            }
            MuteKind.entries.forEach { kind ->
                val entries = groups[kind] ?: return@forEach
                item(key = kind.code) {
                    val name = when (kind) {
                        MuteKind.USER -> muteText("画师", "繪師", "Artists", "作者")
                        MuteKind.TAG -> muteText("标签", "標籤", "Tags", "タグ")
                        MuteKind.NOVEL -> muteText("小说", "小說", "Novels", "小説")
                        MuteKind.WORK -> muteText("作品", "作品", "Works", "作品")
                    }
                    NexioText(text = "$name · ${entries.size}", style = NexioTheme.textStyles.headline2)
                }
                items(entries, key = { it.key }) { entry ->
                    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                NexioText(text = entry.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                when (kind) {
                                    MuteKind.USER -> Hint("UID ${entry.value}")
                                    MuteKind.NOVEL -> Hint("NID ${entry.value}")
                                    MuteKind.WORK -> Hint("PID ${entry.value}")
                                    MuteKind.TAG -> Unit
                                }
                            }
                            FlatTextButton(
                                text = muteText("解除屏蔽", "解除封鎖", "Unmute", "解除"),
                                onClick = { MuteStore.setMuted(entry, false) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MuteUserButton(userId: Long, name: String) {
    val entry = MuteEntry.user(userId, name) ?: return
    val muted = MuteStore.contains(entry)
    FlatTextButton(
        text = if (muted) {
            muteText("解除画师屏蔽", "解除繪師封鎖", "Unmute artist", "作者のミュートを解除")
        } else {
            muteText("屏蔽画师", "封鎖繪師", "Mute artist", "作者をミュート")
        },
        onClick = { MuteStore.setMuted(entry, !muted) },
    )
}

/** 详情页正文处于玻璃采样层，操作只使用普通卡片和按钮。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MuteActions(illust: Illust) {
    MuteActions(MuteEntry.work(illust.id, illust.title), illust.userId, illust.userName, illust.tags)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MuteActions(work: MuteEntry?, userId: Long, userName: String, names: List<String>) {
    val tags = remember(names) { names.mapNotNull { MuteEntry.tag(it) }.distinctBy { it.key } }
    var expanded by remember(work?.key) { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            work?.let { entry ->
                val muted = MuteStore.contains(entry)
                FlatTextButton(
                    text = if (muted) {
                        muteText("解除作品屏蔽", "解除作品封鎖", "Unmute work", "作品のミュートを解除")
                    } else {
                        muteText("屏蔽作品", "封鎖作品", "Mute work", "作品をミュート")
                    },
                    onClick = { MuteStore.setMuted(entry, !muted) },
                )
            }
            MuteUserButton(userId, userName)
            if (tags.isNotEmpty()) {
                FlatTextButton(
                    text = if (expanded) {
                        muteText("收起标签", "收起標籤", "Hide tags", "タグを閉じる")
                    } else {
                        muteText("屏蔽标签", "封鎖標籤", "Mute tags", "タグをミュート")
                    },
                    onClick = { expanded = !expanded },
                )
            }
        }
        if (expanded) {
            tags.forEach { entry ->
                val muted = MuteStore.contains(entry)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NexioText(text = "#${entry.label}", modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    FlatTextButton(
                        text = if (muted) {
                            muteText("解除屏蔽", "解除封鎖", "Unmute", "解除")
                        } else {
                            muteText("屏蔽", "封鎖", "Mute", "ミュート")
                        },
                        onClick = { MuteStore.setMuted(entry, !muted) },
                    )
                }
            }
        }
    }
}
