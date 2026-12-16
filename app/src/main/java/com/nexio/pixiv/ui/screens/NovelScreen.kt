package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.background.BgEffectBackground
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.dropdown.MorphDropdownMenu
import com.haooz.nexioui.dropdown.MorphDropdownMenuItem
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.Download
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.NovelSaver
import com.nexio.pixiv.data.PixivRepository
import kotlinx.coroutines.launch

/**
 * 小说阅读页（NexioUI 规范）：
 * 背景层录进采样层，顶栏是固定一行玻璃控件（返回 / 标题 / 保存菜单），
 * 正文在顶栏下方独立滚动 —— 不用折叠大标题，正文从第一行起就不与顶栏重叠。
 */
@Composable
fun NovelScreen(
    novel: Novel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { PixivRepository() }
    val clipboard = LocalClipboardManager.current
    val pageBackdrop = rememberLayerBackdrop()

    var detail by remember(novel.id) { mutableStateOf<Novel?>(null) }
    var error by remember(novel.id) { mutableStateOf<String?>(null) }
    var hint by remember(novel.id) { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }

    LaunchedEffect(novel.id) {
        val loaded = runCatching { repository.novelDetail(novel.id) }.getOrNull()
        if (loaded == null) error = ErrorText.of("加载失败") else detail = loaded
    }

    val shown = detail ?: novel
    val paragraphs = remember(detail?.content) {
        detail?.content?.split("\n")
            ?.map { it.trimEnd() }
            ?.filter { it.isNotBlank() }
            ?: emptyList()
    }

    fun saveTxt() {
        val content = detail?.content
        if (content.isNullOrBlank()) {
            hint = "正文还没加载好"
            return
        }
        hint = "保存中…"
        scope.launch {
            val text = buildString {
                appendLine(shown.title)
                appendLine(shown.userName)
                shown.seriesTitle?.let { appendLine("系列：$it") }
                appendLine("PID ${shown.id}")
                appendLine()
                append(content)
            }
            val result = NovelSaver.saveText(
                context = context,
                fileName = "pixiv_novel_${shown.id}.txt",
                text = text,
            )
            hint = if (result.isSuccess) {
                "已保存到 Download/NexioPixiv"
            } else {
                "保存失败：${result.exceptionOrNull()?.message}"
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 背景（动态流光）录进采样层；玻璃控件画在录层之外，才采得到它
        BgEffectBackground(
            dynamicBackground = true,
            modifier = Modifier.fillMaxSize().layerBackdrop(pageBackdrop),
            isDark = NexioTheme.isDark,
        ) {}

        Column(modifier = Modifier.fillMaxSize()) {
            // 固定顶栏：返回 / 标题 / 保存菜单
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    backdrop = pageBackdrop,
                    icon = NexioIcons.ChevronBackward,
                    contentDescription = "返回",
                    performHapticFeedback = false,
                )
                NexioText(
                    text = shown.title,
                    style = NexioTheme.textStyles.headline2,
                    maxLines = 1,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                )
                MorphDropdownMenu(
                    show = menuOpen,
                    backdrop = pageBackdrop,
                    // 只在展开态生效（收起态组件忽略这个 modifier）：面板整体下移到按钮下方，
                    // 向左下展开、不压标题；用 offset 而不是 padding，避免撑开顶栏把标题挤走
                    modifier = Modifier.offset(y = 52.dp),
                    triggerIcon = NexioIcons.Download,
                    triggerContentDescription = "保存",
                    onDismiss = { menuOpen = false },
                    onExpand = { menuOpen = true },
                ) {
                    MorphDropdownMenuItem(
                        text = "保存为 txt",
                        onClick = {
                            menuOpen = false
                            saveTxt()
                        },
                    )
                    MorphDropdownMenuItem(
                        text = "复制全文",
                        onClick = {
                            menuOpen = false
                            clipboard.setText(AnnotatedString(detail?.content.orEmpty()))
                            hint = "已复制到剪贴板"
                        },
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 8.dp,
                    bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            NexioText(text = shown.title, style = NexioTheme.textStyles.headline1)
                            NexioText(
                                text = buildString {
                                    append(shown.userName)
                                    if (shown.charLabel.isNotEmpty()) append(" · ${shown.charLabel}")
                                    if (shown.readMinutes > 0) append(" · 约 ${shown.readMinutes} 分钟")
                                    append(" · PID ${shown.id}")
                                },
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                            shown.seriesTitle?.let { series ->
                                NexioText(
                                    text = "系列：$series" + (shown.seriesOrder?.let { " · 第 $it 话" } ?: ""),
                                    style = NexioTheme.textStyles.footnote2,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (shown.tags.isNotEmpty()) {
                                NexioText(
                                    text = shown.tags.joinToString("  ") { "#$it" },
                                    style = NexioTheme.textStyles.footnote2,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                if (detail == null && error == null) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) { CircularProgressIndicator() }
                    }
                }

                error?.let { message ->
                    item {
                        NexioText(
                            text = message,
                            style = NexioTheme.textStyles.body2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                itemsIndexed(paragraphs) { index, paragraph ->
                    Text(
                        text = paragraph,
                        color = NexioTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        lineHeight = 28.sp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (index == paragraphs.lastIndex) {
                        Text(
                            text = "— 完 —",
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        )
                    }
                }

                hint?.let { text ->
                    item {
                        NexioText(
                            text = text,
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                item { Box(modifier = Modifier.navigationBarsPadding()) }
            }
        }

        // 菜单展开时，点空白收回
        if (menuOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { menuOpen = false },
            )
        }
    }
}
