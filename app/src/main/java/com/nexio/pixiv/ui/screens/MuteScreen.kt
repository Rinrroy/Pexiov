package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Show
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.MuteEntry
import com.nexio.pixiv.data.MuteKind
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.TagCandidate
import com.nexio.pixiv.data.TagGlossary
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.NexioSubPage
import kotlinx.coroutines.launch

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
        title = t(R.string.mute_local_mutes),
        onBack = onBack,
        recordKey = MuteStore.version,
    ) { behavior, _, _ ->
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().navigationBarsPadding()
                .scrollEdge(list, behavior)
                .collapsibleTopInset(behavior)
                .nestedScroll(behavior.nestedScrollConnection),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = subPageTopPadding(hasSmallTitle = false), bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "intro") {
                Hint(
                    t(R.string.mute_list_summary),
                )
            }
            item(key = "tabs") {
                MuteFilterRow(tabs = tabs, selected = filter, onSelect = { filter = it })
            }
            // 手动加标签只在「全部 / 标签」下出现
            if (filter == null || filter == MuteKind.TAG) {
                item(key = "manual-tag") {
                    ManualTagAdder()
                }
            }
            val shownKinds: List<MuteKind> = filter?.let(::listOf) ?: kindOrder.filter { groups[it].orEmpty().isNotEmpty() }
            if (shownKinds.isEmpty()) {
                item(key = "empty-tab") {
                    Hint(
                        t(R.string.mute_category_empty),
                    )
                }
            }
            shownKinds.forEach { kind ->
                val entries = groups[kind].orEmpty()
                item(key = "header-${kind.code}") {
                    MuteSectionHeader(kind, entries.size)
                }
                if (entries.isEmpty()) {
                    item(key = "empty-${kind.code}") {
                        Hint(
                            t(R.string.mute_category_empty),
                        )
                    }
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
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tabs.forEach { kind ->
            val active = kind == selected
            FlatTextButton(
                text = kind?.let(::muteKindLabel) ?: t(R.string.all),
                onClick = { onSelect(kind) },
                colors = if (active) ButtonDefaults.textButtonColorsPrimary() else ButtonDefaults.textButtonColors(),
                minHeight = 40.dp,
                insideMargin = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 分类名（画师 / 标签 / 作品 / 小说），四语。 */
private fun muteKindLabel(kind: MuteKind): String = when (kind) {
    MuteKind.USER -> t(R.string.mute_artists)
    MuteKind.TAG -> t(R.string.tags)
    MuteKind.NOVEL -> t(R.string.novels_category)
    MuteKind.WORK -> t(R.string.mute_works)
}

/** 分类小标题：左侧主题色短竖条 + 分类名 + 条数，让标签 / 作品 / 画师一眼分开。 */
@Composable
private fun MuteSectionHeader(kind: MuteKind, count: Int) {
    val accent = when (kind) {
        MuteKind.TAG -> NexioTheme.colorScheme.primary
        MuteKind.WORK -> NexioTheme.colorScheme.onTertiaryContainer
        MuteKind.USER -> NexioTheme.colorScheme.onSurface
        MuteKind.NOVEL -> NexioTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = 4.dp, height = 18.dp)
                .clip(CircleShape)
                .background(accent),
        )
        NexioText(text = muteKindLabel(kind), style = NexioTheme.textStyles.headline2)
        NexioText(
            text = "· $count",
            style = NexioTheme.textStyles.footnote1,
            color = NexioTheme.colorScheme.onSurfaceVariant,
        )
    }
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
                            Hint(t(R.string.mute_translation) + " · " + translation)
                        }
                    }
                }
            }
            Icon(
                imageVector = NexioIcons.Show,
                contentDescription = t(R.string.mute_unmute) + " · " + entry.label,
                tint = NexioTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp).clip(CircleShape)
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
            already -> t(R.string.mute_already_muted, name)
            viaTranslation != null -> t(R.string.translated_tag_muted, viaTranslation, name)
            else -> t(R.string.tag_muted, name)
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
                note = t(R.string.mute_tag_matches, cleaned)
                return
            }
        }
        if (originalHit != null) {
            addTag(originalHit.original)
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
                        note = t(R.string.mute_tag_matches, cleaned)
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
            NexioText(
                text = t(R.string.mute_add_tag_manually),
                style = NexioTheme.textStyles.subtitle,
                color = NexioTheme.colorScheme.onSurface,
            )
            NexioText(
                text = t(R.string.mute_input_hint),
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            TextField(
                value = input,
                onValueChange = {
                    input = it
                    note = null
                    candidates = emptyList()
                    pendingLiteral = ""
                },
                label = t(R.string.mute_tag_or_translation),
                useLabelAsPlaceholder = true,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FlatTextButton(
                    text = t(R.string.add_tag),
                    enabled = input.isNotBlank() && !busy,
                    onClick = { submit() },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
            if (busy) {
                LoadingMoreNote(text = R.string.searching)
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
                        text = t(R.string.mute_literal_tag, pendingLiteral),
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
