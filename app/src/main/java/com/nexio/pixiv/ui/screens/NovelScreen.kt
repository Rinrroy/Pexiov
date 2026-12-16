package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.dropdown.MorphDropdownMenu
import com.haooz.nexioui.dropdown.MorphDropdownMenuItem
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.Download
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.NovelSaver
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import kotlinx.coroutines.launch

/**
 * 小说阅读页：结构与作品详情页（DetailScreen）一致。
 * 顶栏 = ProgressiveBlurTopBar 渐进模糊 + CollapsibleTopAppBar（标题居中）
 *        + 左右玻璃圆钮（返回 / 保存 MorphDropdownMenu）；
 * 内容 = LazyColumn 段落，滚动时从模糊顶栏下穿过；页底色走 DetailPageBackdrop 的 surface。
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

    val listState = rememberLazyListState()
    // 顶栏模糊的采样重录指纹：滚动开始/结束、正文到达、提示变化时自增
    val resampleEpoch = remember { mutableIntStateOf(0) }
    LaunchedEffect(listState.isScrollInProgress) { resampleEpoch.intValue++ }
    LaunchedEffect(paragraphs.size, hint) { resampleEpoch.intValue++ }

    DetailPageBackdrop(
        modifier = modifier,
        recordKey = remember(paragraphs.size, hint) { listOf(paragraphs.size, hint) },
        content = { scrollBehavior, _ ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdge(listState, scrollBehavior)
                    .collapsibleTopInset(scrollBehavior)
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .padding(horizontal = 20.dp),
                contentPadding = PaddingValues(
                    top = topBarContentTopPadding(scrollBehavior),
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
        },
        overlay = { scrollBehavior, backdrop ->
            // 菜单展开时点空白收回（画在顶栏之下，不挡顶栏按钮）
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
            val material = rememberTopBarMaterialState(scrollBehavior)
            val blurAlpha = material.alpha()
            ProgressiveBlurTopBar(
                backdrop = backdrop,
                height = documentTopBarBlurHeight(),
                tintIntensity = 0.12f,
                blurAlpha = blurAlpha,
                maskAlpha = { blurAlpha },
                resampleKey = resampleEpoch.intValue,
                sampleTrack = {
                    scrollBehavior.state.heightOffset + scrollBehavior.edge.scrolledPx +
                        scrollBehavior.edge.overScrollPx
                },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                CollapsibleTopAppBar(
                    title = shown.title,
                    largeTitle = shown.title,
                    // 小说页不需要展开态的大标题：只留居中的标准标题栏
                    showLargeTitle = false,
                    titleModifier = Modifier.padding(horizontal = 56.dp),
                    scrollBehavior = scrollBehavior,
                    materialState = material,
                    startAction = { backdropAlpha, shadowAlpha ->
                        IconButton(
                            onClick = onBack,
                            backdrop = backdrop,
                            icon = NexioIcons.ChevronBackward,
                            contentDescription = "返回",
                            performHapticFeedback = false,
                            iconSize = 25.dp,
                            iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    },
                    endAction = { backdropAlpha, shadowAlpha ->
                        // 与左侧返回键同尺寸同款：触发钮用 IconButton 保证左右对称，
                        // 菜单面板单独挂在同一位置，show 恒为 true（收起态不画圆钮，避免重复）
                        Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            IconButton(
                                onClick = { menuOpen = true },
                                backdrop = backdrop,
                                icon = NexioIcons.Download,
                                contentDescription = "保存",
                                backdropAlpha = backdropAlpha,
                                shadowAlpha = shadowAlpha,
                            )
                            if (menuOpen) {
                                MorphDropdownMenu(
                                    show = true,
                                    backdrop = backdrop,
                                    onDismiss = { menuOpen = false },
                                    materialAlpha = backdropAlpha,
                                    modifier = Modifier.offset(y = 12.dp),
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
                        }
                    },
                )
            }
        },
    )
}
