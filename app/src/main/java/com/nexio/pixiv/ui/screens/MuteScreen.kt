package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Show
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.nexio.pixiv.data.I18n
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
                        "从作品详情或画师主页点「屏蔽」，不想看的就藏好啦。本机所有账号共用这份清单喵",
                        "從作品詳情或繪師主頁點「封鎖」，不想看的就藏好啦。本機所有帳號共用這份清單喵",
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
                            Icon(
                                imageVector = NexioIcons.Show,
                                contentDescription = muteText("解除屏蔽", "解除封鎖", "Unmute", "解除") + " · " + entry.label,
                                tint = NexioTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp).clip(CircleShape)
                                    .clickable(role = Role.Button) { MuteStore.setMuted(entry, false) }.padding(11.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
