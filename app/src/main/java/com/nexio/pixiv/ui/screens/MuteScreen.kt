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
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.MuteEntry
import com.nexio.pixiv.data.MuteKind
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.TagCandidate
import com.nexio.pixiv.data.TagGlossary
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.NexioSubPage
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
                        "从作品详情或画师主页点「屏蔽」，或直接在下面手动加标签；不想看的就藏好啦。本机所有账号共用这份清单喵",
                        "從作品詳情或繪師主頁點「封鎖」，或直接在下面手動加標籤；不想看的就藏好啦。本機所有帳號共用這份清單喵",
                        "Mutes affect lists on this device for all accounts. Add them from a work, artist profile, or manually below.",
                        "この端末の全アカウントの一覧に適用されます。作品詳細や作者ページのほか、下で手動でも追加できます。",
                    ),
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
                        muteText(
                            "这个分类下还没有屏蔽项喵",
                            "這個分類下還沒有封鎖項喵",
                            "Nothing muted in this category yet.",
                            "この分類にはまだミュートがありません。",
                        ),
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
                            muteText(
                                "这个分类下还没有屏蔽项喵",
                                "這個分類下還沒有封鎖項喵",
                                "Nothing muted in this category yet.",
                                "この分類にはまだミュートがありません。",
                            ),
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
                text = kind?.let(::muteKindLabel) ?: muteText("全部", "全部", "All", "すべて"),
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
    MuteKind.USER -> muteText("画师", "繪師", "Artists", "作者")
    MuteKind.TAG -> muteText("标签", "標籤", "Tags", "タグ")
    MuteKind.NOVEL -> muteText("小说", "小說", "Novels", "小説")
    MuteKind.WORK -> muteText("作品", "作品", "Works", "作品")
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
                            Hint(muteText("译文", "譯文", "Translation", "訳") + " · " + translation)
                        }
                    }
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
            NexioText(
                text = muteText("手动添加标签", "手動新增標籤", "Add a tag manually", "タグを手動で追加"),
                style = NexioTheme.textStyles.subtitle,
                color = NexioTheme.colorScheme.onSurface,
            )
            NexioText(
                text = muteText(
                    "输入原文或译文都行，不用写 #；输入译文会帮你找到它指向的原标签喵",
                    "輸入原文或譯文都行，不用寫 #；輸入譯文會幫你找到它指向的原標籤喵",
                    "Enter the original tag or its translation, no # needed. A translation is matched back to the original tag.",
                    "原文でも訳文でも OK、# は不要。訳文を入れると元のタグを探しますにゃ",
                ),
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
                label = muteText("标签原文或译文", "標籤原文或譯文", "Tag or translation", "タグ原文または訳文"),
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
                LoadingMoreNote(text = "查找中…")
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
