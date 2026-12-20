package com.nexio.pixiv.ui.screens

import android.content.ClipData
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.MuteEntry
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.NovelSaver
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.data.TranslationProgress
import com.nexio.pixiv.data.TranslationStore
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    onOpenSeries: (SeriesRef) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { PixivRepository() }
    val clipboard = LocalClipboard.current
    var detail by remember(novel.id) { mutableStateOf<Novel?>(null) }
    var error by remember(novel.id) { mutableStateOf<String?>(null) }
    var hint by remember(novel.id) { mutableStateOf<String?>(null) }
    var attempt by remember(novel.id) { mutableIntStateOf(0) }
    LaunchedEffect(novel.id, attempt) {
        error = null
        val loaded = repository.novelDetail(novel.id)
        when {
            loaded == null || loaded.id != novel.id -> error = t("正文加载失败，请检查网络或访问权限")
            loaded.content.isBlank() -> error = t("暂时没有可阅读的正文")
            else -> detail = loaded.withPreview(novel)
        }
    }

    val shown = detail ?: novel
    if (MuteStore.hidden(shown.id, shown.userId, shown.tags, novel = true)) {
        Column(
            modifier = modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Hint(t("此小说已被屏蔽"))
            MuteActions(MuteEntry.novel(shown.id, shown.title), shown.userId, shown.userName, shown.tags)
            FlatTextButton(text = t("返回"), onClick = onBack)
        }
        return
    }
    val paragraphs = remember(detail?.content) {
        detail?.content?.split("\n")
            ?.map { it.trimEnd() }
            ?.filter { it.isNotBlank() }
            ?: emptyList()
    }
    val language = AiSettings.targetLang
    val rules = AiSettings.activeRules
    var store by remember(novel.id, language, rules, paragraphs) { mutableStateOf<TranslationStore?>(null) }
    var progress by remember(novel.id, language, rules, paragraphs) {
        mutableStateOf(TranslationProgress(List(paragraphs.size) { null }))
    }
    var showingTranslation by remember(novel.id, language, rules, paragraphs) { mutableStateOf(false) }
    var translateJob by remember(novel.id, language, rules, paragraphs) { mutableStateOf<Job?>(null) }
    var saved by remember(novel.id, language, rules, paragraphs) { mutableStateOf(true) }
    val translating = translateJob != null
    var cacheReady by remember(novel.id, language, rules, paragraphs) { mutableStateOf(false) }
    LaunchedEffect(novel.id, language, rules, paragraphs) {
        if (paragraphs.isEmpty()) return@LaunchedEffect
        try {
            val (cache, snapshot) = withContext(Dispatchers.IO) {
                val cache = AiTranslationCache.open(context, novel.id, language, rules, paragraphs)
                cache to cache.load()
            }
            if (snapshot != null) {
                progress = snapshot
                showingTranslation = true
            }
            store = cache
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            // 译文缓存不可用时继续恢复原文断点。
            store = null
        }
        cacheReady = true
    }
    DisposableEffect(novel.id, language, rules, paragraphs) {
        onDispose { translateJob?.cancel() }
    }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun translate(only: Int? = null) {
        val cache = store ?: return
        if (translateJob != null || progress.complete) return
        if (!AiSettings.isReady()) {
            toast("先启用翻译并配置当前引擎喵")
            onOpenAi()
            return
        }
        val engine = AiSettings.snapshot()
        val before = progress
        showingTranslation = true
        translateJob = scope.launch {
            try {
                AiTranslator.translateNovel(paragraphs, before, engine, rules, language, only) { snapshot ->
                    withContext(NonCancellable) {
                        val persisted = cache.save(snapshot)
                        withContext(Dispatchers.Main.immediate) {
                            progress = snapshot
                            saved = persisted
                        }
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                toast("翻译中断，请检查当前服务配置")
            } finally {
                translateJob = null
            }
        }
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

    val reading = rememberNovelReadingPosition(shown, paragraphs, cacheReady)
    val listState = reading.list
    val scrolled by remember(listState) { derivedStateOf { listState.canScrollBackward } }
    // 顶栏模糊的采样重录指纹：滚动开始/结束、正文到达、提示变化时自增
    val resampleEpoch = remember { mutableIntStateOf(0) }
    LaunchedEffect(listState.isScrollInProgress) { resampleEpoch.intValue++ }
    LaunchedEffect(paragraphs.size, hint) { resampleEpoch.intValue++ }

    DetailPageBackdrop(
        modifier = modifier,
        recordKey = listOf(
            paragraphs.size,
            error,
            hint,
            progress.done,
            translating,
            showingTranslation,
            progress.issues.size,
            reading.ready,
        ),
        content = { scrollBehavior, _ ->
            LazyColumn(
                state = listState,
                userScrollEnabled = paragraphs.isEmpty() || reading.ready,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdge(listState, scrollBehavior)
                    .collapsibleTopInset(scrollBehavior)
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .padding(horizontal = 20.dp),
                contentPadding = PaddingValues(
                    top = topBarContentTopPadding(scrollBehavior),
                    bottom = 84.dp,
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
                                shown.seriesRef?.let { ref ->
                                    FlatTextButton(
                                        text = t("系列目录与追更"),
                                        onClick = { onOpenSeries(ref) },
                                        colors = ButtonDefaults.textButtonColorsPrimary(),
                                    )
                                }
                                if (shown.tags.isNotEmpty()) {
                                    NexioText(
                                        text = shown.tags.joinToString("  ") { "#$it" },
                                        style = NexioTheme.textStyles.footnote2,
                                        color = NexioTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                MuteActions(MuteEntry.novel(shown.id, shown.title), shown.userId, shown.userName, shown.tags)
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

                if (paragraphs.isNotEmpty()) {
                    item {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val count = "${progress.done}/${paragraphs.size} 段"
                                val status = when {
                                    !cacheReady -> "读取进度中…"
                                    store == null -> t("译文缓存没读出来，还能接着看原文喵")
                                    translating -> "翻译中 · $count"
                                    progress.complete -> "已完成 · $count"
                                    progress.done > 0 || progress.issues.isNotEmpty() -> "已译 $count · 待译 ${progress.remaining} 段"
                                    !AiSettings.isReady() -> "未配置"
                                    else -> "待译 ${paragraphs.size} 段"
                                }
                                Hint(status)
                                if (!progress.complete) {
                                    val model = AiSettings.model.ifBlank { "未选模型" }
                                    Hint("${AiSettings.engineLabel} · $model · $language")
                                }
                                if (!saved) Hint("本次进度写入失败，离开后可能需要重译")
                                if (progress.issues.isNotEmpty()) {
                                    Hint(
                                        progress.issues.values.groupingBy { it }.eachCount().entries.joinToString(" · ") {
                                            "${it.key.label} ${it.value} 段"
                                        },
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (!progress.complete) {
                                        FlatTextButton(
                                            text = when {
                                                translating -> "取消翻译"
                                                progress.done > 0 || progress.issues.isNotEmpty() -> "继续翻译"
                                                else -> "AI 翻译"
                                            },
                                            enabled = store != null,
                                            onClick = {
                                                if (translating) translateJob?.cancel() else translate()
                                            },
                                            colors = ButtonDefaults.textButtonColorsPrimary(),
                                        )
                                    }
                                    if (progress.done > 0 || progress.issues.isNotEmpty()) {
                                        FlatTextButton(
                                            text = if (showingTranslation) "看原文" else "看译文",
                                            onClick = { showingTranslation = !showingTranslation },
                                        )
                                    }
                                }
                                if (!translating && !progress.complete) {
                                    FlatTextButton(text = "切换引擎", onClick = onOpenAi)
                                }
                                if (translating) {
                                    ProgressBar(
                                        progress = progress.done.toFloat() / paragraphs.size,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    )
                                }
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
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Hint(message)
                            FlatTextButton(text = t("重试"), onClick = { attempt++ })
                        }
                    }
                }

                itemsIndexed(paragraphs, key = { index, _ -> index }) { index, paragraph ->
                    val line = if (showingTranslation) progress.lines[index] else null
                    if (showingTranslation && line == null && (!translating || index in progress.issues)) {
                        val reason = progress.issues[index]?.label ?: "待翻译"
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Hint("第 ${index + 1} 段 · $reason · 原文")
                            if (!translating) FlatTextButton(text = "重试此段", onClick = { translate(index) })
                        }
                    }
                    Text(
                        text = line ?: paragraph,
                        color = NexioTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        lineHeight = 28.sp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (paragraphs.isNotEmpty()) {
                    item(key = "end") {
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
            if (reading.ready && scrolled) {
                Box(
                    modifier = Modifier.align(Alignment.BottomEnd)
                        .navigationBarsPadding().padding(16.dp),
                ) {
                    IconButton(
                        onClick = { scope.launch { reading.restart() } },
                        backdrop = backdrop,
                        contentDescription = t("回到开头"),
                        performHapticFeedback = false,
                    ) {
                        Icon(
                            imageVector = NexioIcons.ChevronBackward,
                            contentDescription = null,
                            tint = if (NexioTheme.isDark) Color.White.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.85f),
                            modifier = Modifier.size(25.dp).graphicsLayer { rotationZ = 90f },
                        )
                    }
                }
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
