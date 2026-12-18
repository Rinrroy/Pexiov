package com.nexio.pixiv.ui.screens

import android.content.ClipData
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.Download
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.progressbar.ProgressBar
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.AiTranslationCache
import com.nexio.pixiv.data.AiTranslator
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.NovelSaver
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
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
    onOpenUser: (Long) -> Unit = {},
    onOpenAi: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { PixivRepository() }
    val clipboard = LocalClipboard.current
    var detail by remember(novel.id) { mutableStateOf<Novel?>(null) }
    var error by remember(novel.id) { mutableStateOf<String?>(null) }
    var hint by remember(novel.id) { mutableStateOf<String?>(null) }
    // AI 翻译：整篇译文（段落用 \u0000 对齐原文），以及当前显示原文还是译文
    var translating by remember(novel.id) { mutableStateOf(false) }
    /** 正在跑的翻译协程，用来「取消」。 */
    var translateJob by remember(novel.id) { mutableStateOf<Job?>(null) }
    var translateProgress by remember(novel.id) { mutableStateOf("") }
    /** 翻译进度（0–1），给进度条用；批次完成几路就往前挪几格。 */
    var translateRatio by remember(novel.id) { mutableStateOf(0f) }
    val language = AiSettings.targetLang
    val rules = AiSettings.activeRules
    var translated by remember(novel.id, language, rules) { mutableStateOf<List<String>?>(null) }
    var showingTranslation by remember(novel.id, language, rules) { mutableStateOf(false) }

    // 有缓存就直接用，省掉一整轮等待
    LaunchedEffect(novel.id, language, rules) {
        val cached = AiTranslationCache.load(context, novel.id, language, rules)
        if (cached != null) {
            translated = cached
            showingTranslation = true
        }
    }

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
    val translatedParagraphs: List<String> = translated ?: emptyList()
    val shownParagraphs = if (showingTranslation && translatedParagraphs.isNotEmpty()) {
        translatedParagraphs
    } else {
        paragraphs
    }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun saveTxt() {
        val content = detail?.content
        android.util.Log.d("PexiovNovel", "saveTxt: id=${shown.id} content=${content?.length ?: 0}")
        if (content.isNullOrBlank()) {
            hint = "正文还没加载好"
            toast("正文还没加载好")
            return
        }
        hint = "保存中…"
        toast("开始保存…")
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
                subDir = if (AppSettings.saveByType) "小说" else "",
            )
            hint = if (result.isSuccess) {
                "已保存到 Download/NexioPixiv" + if (AppSettings.saveByType) "/小说" else ""
            } else {
                "保存失败：${result.exceptionOrNull()?.message}"
            }
            android.util.Log.d("PexiovNovel", "saveTxt result=${result.isSuccess} err=${result.exceptionOrNull()?.message}")
            toast(hint ?: "")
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
        content = { scrollBehavior, backdrop ->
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
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp).padding(end = 44.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                NexioText(text = shown.title, style = NexioTheme.textStyles.headline1)
                                com.nexio.pixiv.ui.components.AuthorRow(
                                    userName = shown.userName,
                                    userId = shown.userId,
                                    meta = buildString {
                                        if (shown.charLabel.isNotEmpty()) append("${shown.charLabel} · ")
                                        if (shown.readMinutes > 0) append("约 ${shown.readMinutes} 分钟 · ")
                                        append("PID ${shown.id}")
                                    },
                                    onOpenUser = onOpenUser,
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
                            // 卡片右上角：复制全文。
                            // 注意：这里在 DetailPageBackdrop 的采样子树内，**不能用玻璃 IconButton**，
                            // 否则玻璃采到自己所在层会 RenderThread 递归栈溢出（SIGSEGV），所以用普通圆钮。
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        scope.launch {
                                            clipboard.setClipEntry(
                                                ClipEntry(
                                                    ClipData.newPlainText(
                                                        "novel",
                                                        detail?.content.orEmpty(),
                                                    ),
                                                ),
                                            )
                                        }
                                        hint = "已复制到剪贴板"
                                        toast("已复制全文")
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = "复制全文",
                                    tint = NexioTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                if (detail != null) {
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FlatTextButton(
                                    text = when {
                                        translating -> "取消翻译"
                                        translated == null -> "AI 翻译"
                                        showingTranslation -> "看原文"
                                        else -> "看译文"
                                    },
                                    onClick = {
                                        when {
                                            translating -> {
                                                // 取消：已发出的批次等它回来就不再继续下一批
                                                translateJob?.cancel()
                                                translateJob = null
                                                translating = false
                                                translateProgress = ""
                                                hint = "已取消翻译"
                                            }
                                            translated != null -> showingTranslation = !showingTranslation
                                            !AiSettings.isReady() -> {
                                                hint = "先到 AI 翻译页里启用并填 Key"
                                                toast("先配置 AI 翻译")
                                                onOpenAi()
                                            }
                                            else -> {
                                                translating = true
                                                translateProgress = "翻译中…"
                                                translateRatio = 0f
                                                translateJob = scope.launch {
                                                    try {
                                                        val result = AiTranslator.translateNovel(
                                                            detail?.content.orEmpty(),
                                                            rules = rules,
                                                            targetLang = language,
                                                        ) { done, total ->
                                                            translateProgress = "已完成 $done/$total 段"
                                                            translateRatio = if (total > 0) {
                                                                done.toFloat() / total
                                                            } else {
                                                                0f
                                                            }
                                                        }
                                                        val paragraphs = result.getOrNull()
                                                        if (paragraphs != null && paragraphs.isNotEmpty()) {
                                                            translated = paragraphs
                                                            showingTranslation = true
                                                            AiTranslationCache.save(
                                                                context,
                                                                novel.id,
                                                                language,
                                                                paragraphs,
                                                                rules,
                                                            )
                                                            hint = "已翻译并缓存"
                                                        } else {
                                                            hint = "翻译失败：${result.exceptionOrNull()?.message}"
                                                        }
                                                    } catch (cancel: CancellationException) {
                                                        hint = "已取消翻译"
                                                        throw cancel
                                                    } finally {
                                                        translating = false
                                                        translateJob = null
                                                    }
                                                }
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                )
                                androidx.compose.foundation.layout.Spacer(modifier = Modifier.weight(1f))
                                val status = when {
                                    translating -> translateProgress.ifBlank { "翻译中…" }
                                    translated != null -> if (showingTranslation) "译文 · 已缓存" else "原文"
                                    !AiSettings.isReady() -> "未配置"
                                    else -> null
                                }
                                status?.let {
                                    NexioText(
                                        text = it,
                                        style = NexioTheme.textStyles.footnote2,
                                        color = NexioTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }

                // 长篇要翻十几批，光一行「翻译中 3/12」看不出还剩多久，配一条 NexioUI 进度条
                if (translating) {
                    item {
                        ProgressBar(
                            progress = translateRatio,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                        )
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

                itemsIndexed(shownParagraphs) { index, paragraph ->
                    Text(
                        text = paragraph,
                        color = NexioTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        lineHeight = 28.sp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (index == shownParagraphs.lastIndex) {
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
                        IconButton(
                            onClick = {
                                android.util.Log.d("PexiovNovel", "save button clicked")
                                saveTxt()
                            },
                            backdrop = backdrop,
                            icon = NexioIcons.Download,
                            contentDescription = "保存为 txt",
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    },
                )
            }
        },
    )
}
