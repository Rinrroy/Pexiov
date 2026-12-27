package com.nexio.pixiv.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.anim.folmeSpring
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.BookmarkApi
import com.nexio.pixiv.data.BookmarkDetail
import com.nexio.pixiv.data.BookmarkEdit
import com.nexio.pixiv.data.BookmarkIntent
import com.nexio.pixiv.data.BookmarkSelection
import com.nexio.pixiv.data.BookmarkVisibility
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.bookmarkTags
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

internal fun bookmarkText(hans: String, hant: String, en: String, ja: String): String = when (I18n.locale.language) {
    "en" -> en
    "ja" -> ja
    "zh" -> if (I18n.locale.country in listOf("TW", "HK", "MO") || I18n.locale.script == "Hant") hant else hans
    else -> hans
}

internal val BookmarkVisibility.label: String
    get() = when (this) {
        BookmarkVisibility.PUBLIC -> bookmarkText("公开", "公開", "Public", "公開")
        BookmarkVisibility.PRIVATE -> bookmarkText("私密", "私人", "Private", "非公開")
    }

/** 收藏页 / 收藏编辑里的分段切换：不用胶囊，改成纯文字标签 + 选中主色下划线（NexioUI 文字按钮 + folmeSpring）。 */
@Composable
internal fun BookmarkOptions(options: List<String>, index: Int, onSelect: (Int) -> Unit) {
    val colors = NexioTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val selected = i == index
            Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                FlatTextButton(
                    text = label,
                    onClick = { onSelect(i) },
                    colors = ButtonDefaults.textButtonColors(
                        alpha = 0f,
                        textColor = if (selected) colors.primary else colors.onSurfaceVariant,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                val indicatorWidth by animateDpAsState(
                    targetValue = if (selected) 24.dp else 0.dp,
                    animationSpec = folmeSpring(damping = 0.8f, response = 0.3f),
                    label = "bookmarkTabIndicator",
                )
                Box(
                    modifier = Modifier
                        .width(indicatorWidth)
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(if (selected) colors.primary else Color.Transparent),
                )
            }
        }
    }
}

@Composable
internal fun BookmarkNote(text: String, error: Boolean = false) {
    NexioText(
        text = text,
        style = NexioTheme.textStyles.footnote1,
        color = if (error) NexioTheme.colorScheme.error else NexioTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun BookmarkEditorHost(favorites: FavoritesStore) {
    val owner = BookmarkApi.owner
    LaunchedEffect(favorites, owner) { favorites.resetAccount(owner) }
    val edit = favorites.editor ?: return
    if (edit.owner != owner || owner <= 0L) return
    key(edit) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            popupHost = { NexioPopupHost() },
        ) { BookmarkEditor(favorites, edit) }
    }
}

@Composable
private fun BookmarkEditor(favorites: FavoritesStore, edit: BookmarkEdit) {
    var attempt by remember { mutableIntStateOf(0) }
    var detail by remember { mutableStateOf<BookmarkDetail?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var showing by remember { mutableStateOf(true) }
    var retrySync by remember { mutableStateOf(false) }
    val dismiss = { if (!saving) showing = false }
    LaunchedEffect(attempt) {
        failure = null
        try {
            detail = favorites.inspect(edit)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failure = bookmarkText(
                "无法读取收藏详情，未提交更改。",
                "無法讀取收藏詳情，未提交變更。",
                "Couldn’t load the bookmark. Nothing was sent.",
                "ブックマークを取得できません。変更は送信されていません。",
            )
        }
    }
    OverlayDialog(
        show = showing,
        onDismissFinished = {
            favorites.dismiss(edit)
            if (retrySync) favorites.retry(edit)
        },
        renderInRootScaffold = false,
        liquidGlassBackdrop = null,
        onDismissRequest = dismiss,
        enablePredictiveBackGesture = false,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            NexioText(
                text = edit.work.title.ifBlank { "PID ${edit.work.id}" },
                style = NexioTheme.textStyles.body1,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            BookmarkNote("${AuthManager.userName} · UID ${edit.owner}")
            val loaded = detail
            val error = failure
            val intent = favorites.retryIntent(edit)
            val retryLabel = when (intent) {
                BookmarkIntent.Ensure -> t("重试同步")
                BookmarkIntent.Public -> bookmarkText("重试公开收藏", "重試公開收藏", "Retry public bookmark", "公開ブックマークを再試行")
                BookmarkIntent.Private -> bookmarkText("重试私密收藏", "重試私人收藏", "Retry private bookmark", "非公開ブックマークを再試行")
                BookmarkIntent.Remove, BookmarkIntent.Legacy, null -> null
            }
            if (!saving && (loaded != null || error != null) && retryLabel != null && favorites.needsRetry(edit.work.id)) {
                FlatTextButton(
                    text = retryLabel,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        retrySync = true
                        showing = false
                    },
                )
            }
            when {
                error != null -> {
                    BookmarkNote(error, error = true)
                    FlatTextButton(
                        text = bookmarkText("重新读取", "重新讀取", "Reload bookmark", "再読み込み"),
                        onClick = { attempt++ },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                loaded != null -> BookmarkForm(edit, loaded, saving, intent) { target ->
                    if (!saving && showing) {
                        saving = true
                        scope.launch {
                            try {
                                favorites.submit(edit, loaded.saved, target)
                                showing = false
                            } catch (cancel: CancellationException) {
                                throw cancel
                            } catch (_: Exception) {
                                detail = null
                                failure = bookmarkText(
                                    "无法确认更改，请重新读取收藏后再操作。",
                                    "無法確認變更，請重新讀取收藏後再操作。",
                                    "Change not confirmed. Reload before editing again.",
                                    "変更を確認できません。再読み込みしてください。",
                                )
                            } finally {
                                if (showing) saving = false
                            }
                        }
                    }
                }
                else -> CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            }
            FlatTextButton(text = t("取消"), onClick = dismiss, enabled = !saving, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun BookmarkForm(
    edit: BookmarkEdit,
    detail: BookmarkDetail,
    saving: Boolean,
    intent: BookmarkIntent?,
    submit: (BookmarkSelection?) -> Unit,
) {
    val original = detail.saved
    var mode by remember { mutableStateOf(intent?.visibility ?: original?.visibility ?: BookmarkVisibility.PUBLIC) }
    var selected by remember { mutableStateOf(original?.tags.orEmpty()) }
    var draft by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf(false) }
    var chooseTag by remember { mutableStateOf(false) }
    if (saving) {
        BookmarkNote(bookmarkText("正在核对收藏和标签，稍等一下喵…", "正在核對收藏和標籤，稍等一下喵…", "Verifying bookmark…", "ブックマークを確認中…"))
        return
    }
    if (deleting) {
        BookmarkNote(
            bookmarkText(
                "确定从 pixiv 删除这条收藏及其标签？",
                "確定從 pixiv 刪除這筆收藏及其標籤？",
                "Delete this bookmark and its tags from pixiv?",
                "pixiv のブックマークとタグを削除しますか？",
            ),
            error = true,
        )
        FlatTextButton(
            text = bookmarkText("确认删除", "確認刪除", "Delete bookmark", "削除する"),
            onClick = { submit(null) },
            textColor = NexioTheme.colorScheme.error,
            modifier = Modifier.fillMaxWidth(),
        )
        FlatTextButton(text = t("返回"), onClick = { deleting = false }, modifier = Modifier.fillMaxWidth())
        return
    }
    val modes = BookmarkVisibility.entries
    BookmarkOptions(modes.map { it.label }, modes.indexOf(mode)) { mode = modes[it] }
    if (mode == BookmarkVisibility.PUBLIC) {
        BookmarkNote(bookmarkText("其他人可看到这条收藏。", "其他人可看到這筆收藏。", "Others can see this bookmark.", "他の人にも表示されます。"))
    }
    val typed = bookmarkTags(draft)
    val target = BookmarkSelection(mode, selected + typed)
    val suggestions = remember(detail.suggestions, edit.work.tags, mode) {
        (detail.suggestions + edit.work.tags).distinct().filter { BookmarkSelection(mode, setOf(it)).valid }
    }
    TextField(
        value = draft,
        onValueChange = { draft = it },
        label = bookmarkText("收藏标签之间留个空格喵", "收藏標籤之間留個空格喵", "Tags separated by spaces", "タグをスペースで区切る"),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    if (!target.valid) {
        BookmarkNote(
            bookmarkText(
                "请移除含空格或控制字符的标签。",
                "請移除含空格或控制字元的標籤。",
                "Remove tags containing spaces or control characters.",
                "空白や制御文字を含むタグを取り除いてください。",
            ),
            error = true,
        )
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FlatTextButton(
            text = bookmarkText("添加", "新增", "Add", "追加"),
            enabled = typed.isNotEmpty() && target.valid,
            onClick = {
                selected = target.tags
                draft = ""
            },
            modifier = Modifier.weight(1f),
        )
        FlatTextButton(
            text = bookmarkText("已有标签", "現有標籤", "My tags", "保存済みタグ"),
            onClick = { chooseTag = true },
            modifier = Modifier.weight(1f),
        )
    }
    if (chooseTag) {
        BookmarkTagPicker(edit.owner, mode, filtering = false, onDismiss = { chooseTag = false }) { tag ->
            if (tag != null) selected = selected + tag
            chooseTag = false
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        (selected + suggestions).forEach { tag ->
            val active = tag in selected
            val colors = NexioTheme.colorScheme
            NexioText(
                text = if (active) "$tag  ×" else "+ $tag",
                style = NexioTheme.textStyles.footnote1,
                color = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
                modifier = Modifier.clip(CircleShape).background(if (active) colors.primaryContainer else colors.secondaryContainer)
                    .clickable { selected = if (active) selected - tag else selected + tag }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
    }
    FlatTextButton(
        text = when (mode) {
            BookmarkVisibility.PUBLIC -> bookmarkText("保存为公开收藏", "儲存為公開收藏", "Save publicly", "公開で保存")
            BookmarkVisibility.PRIVATE -> bookmarkText("保存为私密收藏", "儲存為私人收藏", "Save privately", "非公開で保存")
        },
        enabled = target.valid && target != original,
        onClick = { submit(target) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp),
        textColor = NexioTheme.colorScheme.primary,
    )
    if (original != null) {
        FlatTextButton(
            text = if (intent == BookmarkIntent.Remove) {
                bookmarkText("重试删除账号收藏", "重試刪除帳號收藏", "Retry removal from pixiv", "ブックマークの削除を再試行")
            } else {
                bookmarkText("删除账号收藏", "刪除帳號收藏", "Remove from pixiv", "ブックマークを削除")
            },
            onClick = { deleting = true },
            modifier = Modifier.fillMaxWidth(),
            textColor = NexioTheme.colorScheme.error,
        )
    }
}
