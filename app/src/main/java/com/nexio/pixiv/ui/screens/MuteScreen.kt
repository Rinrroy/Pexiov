package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Show
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.softglass.shape.ContinuousCapsule
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.MuteEntry
import com.nexio.pixiv.data.MuteKind
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.MuteTagPreset
import com.nexio.pixiv.data.MuteTagPresets
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.TagCandidate
import com.nexio.pixiv.data.TagGlossary
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.ui.components.stateItem
import kotlinx.coroutines.launch

internal fun muteText(hans: String, hant: String, en: String, ja: String): String = when (I18n.locale.language) {
    "en" -> en
    "ja" -> ja
    "zh" -> if (I18n.locale.country in listOf("TW", "HK", "MO") || I18n.locale.script == "Hant") hant else hans
    else -> hans
}

@Composable
internal fun MuteScreen(onBack: () -> Unit) {
    val list = rememberLazyListState()
    // 读一下对照表版本：新译文进来后标签行下面的译文提示会跟着刷新
    val glossaryVersion = TagGlossary.version
    val groups = remember(MuteStore.version, glossaryVersion) {
        MuteStore.entries.groupBy { it.kind }
    }
    // 分类顺序：标签 → 作品 → 画师 → 小说（与「本地屏蔽」的主要对象一致）
    val kindOrder = remember { listOf(MuteKind.TAG, MuteKind.WORK, MuteKind.USER, MuteKind.NOVEL) }
    // 有小说屏蔽时才出现「小说」分段
    val tabKinds = remember(groups) {
        buildList {
            add(MuteKind.TAG)
            add(MuteKind.WORK)
            add(MuteKind.USER)
            if (groups[MuteKind.NOVEL].orEmpty().isNotEmpty()) add(MuteKind.NOVEL)
        }
    }
    var filter by remember { mutableStateOf<MuteKind?>(null) }
    val tabs = remember(tabKinds) { listOf<MuteKind?>(null) + tabKinds }
    LaunchedEffect(filter) { list.scrollToItem(0) }
    NexioSubPage(
        title = I18n.t(R.string.manage_mutes),
        onBack = onBack,
        recordKey = MuteStore.version,
    ) { behavior, _, _ ->
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize()
                .scrollEdge(list, behavior)
                .collapsibleTopInset(behavior)
                .nestedScroll(behavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = subPageTopPadding(hasSmallTitle = false),
                bottom = SubPageBottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "tabs") {
                MuteFilterRow(tabs = tabs, selected = filter, onSelect = { filter = it })
            }
            // 手动加标签只在「全部 / 标签」下出现
            if (filter == null || filter == MuteKind.TAG) {
                item(key = "presets") {
                    MuteTagPresetSection()
                }
                item(key = "manual-tag") {
                    ManualTagAdder()
                }
            }
            item(key = "intro") { Hint(I18n.t(R.string.mute_list_summary)) }
            val shownKinds: List<MuteKind> = kindOrder.filter { (filter == null || it == filter) && groups[it].orEmpty().isNotEmpty() }
            if (shownKinds.isEmpty()) {
                stateItem(list) {
                    EmptyState(I18n.t(R.string.local_ui_0077))
                }
            }
            shownKinds.forEach { kind ->
                val entries = groups[kind].orEmpty()
                item(key = "header-${kind.code}") {
                    SmallTitle(text = "${muteKindLabel(kind)} · ${entries.size}")
                }
                items(entries, key = { it.key }) { entry ->
                    MuteEntryCard(kind, entry)
                }
            }
        }
    }
}

/** 分类筛选：NexioUI FlatTextButton 胶囊，选中主色、未选默认浅底；标签 / 作品 / 画师一眼区分。 */
@Composable
private fun MuteFilterRow(
    tabs: List<MuteKind?>,
    selected: MuteKind?,
    onSelect: (MuteKind?) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { kind ->
            val active = kind == selected
            FlatTextButton(
                text = kind?.let(::muteKindLabel) ?: muteText("全部", "全部", "All", "すべて"),
                onClick = { onSelect(kind) },
                colors = if (active) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors(),
                minHeight = 40.dp,
                insideMargin = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                minWidth = 64.dp,
            )
        }
    }
}

/** 一键屏蔽标签：内置预设（我的屏蔽 / 扶她·伪娘 / GL·百合），点一下整组加入或移除。 */
@Composable
private fun MuteTagPresetSection() {
    // 三张卡收成一块：标题 + 简短说明一行，每张卡只有一行状态 + 右侧开关按钮
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallTitle(text = muteText("一键屏蔽标签", "一鍵封鎖標籤", "One-tap tag mutes", "ワンタップミュート"))
        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
            Column {
                MuteTagPresets.all.forEachIndexed { index, preset ->
                    if (index > 0) HorizontalDivider()
                    MuteTagPresetRow(preset)
                }
            }
        }
    }
}

@Composable
private fun MuteTagPresetRow(preset: MuteTagPreset) {
    val entries = remember(preset) { preset.tags.mapNotNull(MuteEntry::tag) }
    val mutedCount = remember(preset, MuteStore.version) { entries.count { MuteStore.contains(it) } }
    val allMuted = entries.isNotEmpty() && mutedCount == entries.size
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            NexioText(
                text = mutePresetTitle(preset.id),
                style = NexioTheme.textStyles.body2,
                fontWeight = FontWeight.SemiBold,
            )
            NexioText(
                text = mutePresetSummary(preset.id) + " · " + muteText(
                    "$mutedCount/${entries.size}",
                    "$mutedCount/${entries.size}",
                    "$mutedCount/${entries.size}",
                    "$mutedCount/${entries.size}",
                ),
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        FlatTextButton(
            text = if (allMuted) {
                muteText("取消", "取消", "Unmute", "解除")
            } else {
                muteText("屏蔽", "封鎖", "Mute", "ミュート")
            },
            enabled = entries.isNotEmpty(),
            onClick = { MuteStore.applyChanges(entries.associateWith { !allMuted }) },
            colors = if (allMuted) ButtonDefaults.textButtonColors() else ButtonDefaults.textButtonColorsPrimary(),
            minHeight = 36.dp,
            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            minWidth = 64.dp,
        )
    }
}

private fun mutePresetTitle(id: String): String = when (id) {
    "bl" -> muteText("耽美 / BL", "耽美 / BL", "Tanbi / BL", "耽美 / BL")
    "futanari" -> muteText("扶她 / 伪娘", "扶她 / 偽娘", "Futanari / Otokonoko", "ふたなり / 男の娘")
    else -> muteText("GL / 百合", "GL / 百合", "GL / Yuri", "GL / 百合")
}

private fun mutePresetSummary(id: String): String = when (id) {
    "bl" -> muteText(
        "腐向、BL 与耽美一类",
        "腐向、BL 與耽美一類",
        "Yaoi / BL / tanbi tags",
        "腐向け・BL・耽美系",
    )
    "futanari" -> muteText(
        "扶她、伪娘一类",
        "扶她、偽娘一類",
        "Futanari / otokonoko tags",
        "ふたなり・男の娘系",
    )
    else -> muteText(
        "女女、百合类",
        "女女、百合類",
        "Girls' love / yuri tags",
        "百合・ガールズラブ系",
    )
}

/** 分类名（画师 / 标签 / 作品 / 小说），四语。 */
private fun muteKindLabel(kind: MuteKind): String = when (kind) {
    MuteKind.USER -> muteText("画师", "繪師", "Artists", "作者")
    MuteKind.TAG -> muteText("标签", "標籤", "Tags", "タグ")
    MuteKind.NOVEL -> muteText("小说", "小說", "Novels", "小説")
    MuteKind.WORK -> muteText("作品", "作品", "Works", "作品")
}

/** 一条屏蔽记录：标签显示译文，作品 / 小说显示 PID / NID，画师显示 UID。 */
@Composable
private fun MuteEntryCard(kind: MuteKind, entry: MuteEntry) {
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                NexioText(text = entry.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
                when (kind) {
                    MuteKind.USER -> Hint("UID ${entry.value}")
                    MuteKind.NOVEL -> Hint("NID ${entry.value}")
                    MuteKind.WORK -> Hint("PID ${entry.value}")
                    MuteKind.TAG -> {
                        val translation = TagGlossary.translationOf(entry.label).orEmpty()
                        if (translation.isNotEmpty() && !translation.equals(entry.label, ignoreCase = true)) {
                            Hint(muteText("译文", "譯文", "Translation", "訳") + " · " + translation)
                        }
                    }
                }
            }
            Icon(
                imageVector = NexioIcons.Show,
                contentDescription = muteText("解除屏蔽", "解除封鎖", "Unmute", "解除") + " · " + entry.label,
                tint = NexioTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp).clip(ContinuousCapsule)
                    .clickable(role = Role.Button) { MuteStore.setMuted(entry, false) }.padding(11.dp),
            )
        }
    }
}

/** 手动输入屏蔽标签：输入原文直接加；输入译文会找出它指向的原标签（可能多个）让你点选。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ManualTagAdder() {
    val scope = rememberCoroutineScope()
    val repository = remember { PixivRepository() }
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var candidates by remember { mutableStateOf<List<TagCandidate>>(emptyList()) }
    var pendingLiteral by remember { mutableStateOf("") }

    fun addTag(name: String, viaTranslation: String? = null) {
        val entry = MuteEntry.tag(name) ?: return
        val already = MuteStore.contains(entry)
        MuteStore.setMuted(entry, true)
        note = when {
            already -> muteText("「#$name」已经在屏蔽清单里啦", "「#$name」已經在封鎖清單裡啦", "#$name is already muted.", "「#$name」はすでにミュート済みです")
            viaTranslation != null -> muteText(
                "已屏蔽译文「$viaTranslation」→ 原标签 #$name",
                "已封鎖譯文「$viaTranslation」→ 原標籤 #$name",
                "Muted \"$viaTranslation\" → original tag #$name",
                "訳文「$viaTranslation」→ 元タグ #$name をミュートしました",
            )
            else -> muteText("已屏蔽 #$name", "已封鎖 #$name", "Muted #$name", "#$name をミュートしました")
        }
        input = ""
        candidates = emptyList()
        pendingLiteral = ""
    }

    fun submit() {
        if (busy) return
        val cleaned = TagGlossary.normalize(input) ?: return
        note = null
        candidates = emptyList()
        // 1) 本地对照表：原文命中直接加；译文命中给出指向的原标签
        val originalHit = TagGlossary.findByOriginal(cleaned)
        val translationHits = TagGlossary.findByTranslation(cleaned)
        if (translationHits.isNotEmpty()) {
            val list = translationHits.map { TagCandidate(it.original, it.translation, "tag_translation") }
            if (originalHit == null && list.size == 1) {
                addTag(list[0].tagName, list[0].translation)
                return
            }
            candidates = list
            pendingLiteral = cleaned
            if (originalHit == null) {
                note = muteText(
                    "「$cleaned」对应这些原标签，点一个添加喵",
                    "「$cleaned」對應這些原標籤，點一個新增喵",
                    "\"$cleaned\" matches these original tags. Tap one to mute it.",
                    "「$cleaned」は次の元タグに対応しています。1 つ選んで追加してくださいにゃ",
                )
                return
            }
        }
        if (originalHit != null) {
            addTag(originalHit.original)
            return
        }
        // 通配符标签（`腐向け*`、`*BL`）不走译文对照与联网联想，直接按输入加入。
        if (cleaned.contains('*')) {
            addTag(cleaned)
            return
        }
        // 2) 本地没有：联网查联想（输入译文时 pixiv 会返回指向它的原标签）
        busy = true
        scope.launch {
            val found = runCatching { repository.tagCandidates(cleaned) }.getOrDefault(emptyList())
            busy = false
            val byTranslation = found.filter { it.translation.equals(cleaned, ignoreCase = true) }
            when {
                byTranslation.isNotEmpty() -> {
                    if (byTranslation.size == 1) {
                        addTag(byTranslation[0].tagName, byTranslation[0].translation)
                    } else {
                        candidates = byTranslation
                        pendingLiteral = cleaned
                        note = muteText(
                            "「$cleaned」对应这些原标签，点一个添加喵",
                            "「$cleaned」對應這些原標籤，點一個新增喵",
                            "\"$cleaned\" matches these original tags. Tap one to mute it.",
                            "「$cleaned」は次の元タグに対応しています。1 つ選んで追加してくださいにゃ",
                        )
                    }
                }
                else -> {
                    // 原文（日文 / 英文 / 中文标签名都可能是原文）直接按输入添加
                    val exact = found.firstOrNull { it.tagName.equals(cleaned, ignoreCase = true) }
                    addTag(exact?.tagName ?: cleaned)
                }
            }
        }
    }

    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            NexioText(text = I18n.t(R.string.mute_add_tag_manually), style = NexioTheme.textStyles.headline2)
            Hint(I18n.t(R.string.mute_input_hint))
            TextField(
                value = input,
                onValueChange = {
                    input = it
                    note = null
                    candidates = emptyList()
                    pendingLiteral = ""
                },
                label = I18n.t(R.string.mute_tag_or_translation),
                useLabelAsPlaceholder = true,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FlatTextButton(
                    text = muteText("添加", "新增", "Add", "追加"),
                    enabled = input.isNotBlank() && !busy,
                    onClick = { submit() },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
            if (busy) {
                LoadingMoreNote(text = I18n.t(R.string.legacy_searching))
            }
            note?.let { text ->
                NexioText(
                    text = text,
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.primary,
                )
            }
            if (candidates.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    candidates.forEach { candidate ->
                        FlatTextButton(
                            text = "#${candidate.tagName}",
                            onClick = {
                                addTag(candidate.tagName, candidate.translation.ifBlank { pendingLiteral })
                            },
                            minHeight = 36.dp,
                            insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                if (pendingLiteral.isNotEmpty() && candidates.none { it.tagName.equals(pendingLiteral, ignoreCase = true) }) {
                    FlatTextButton(
                        text = muteText(
                            "按原文「$pendingLiteral」添加",
                            "按原文「$pendingLiteral」新增",
                            "Add as written: \"$pendingLiteral\"",
                            "原文「$pendingLiteral」のまま追加",
                        ),
                        onClick = { addTag(pendingLiteral) },
                        minHeight = 36.dp,
                        insideMargin = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        textColor = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
