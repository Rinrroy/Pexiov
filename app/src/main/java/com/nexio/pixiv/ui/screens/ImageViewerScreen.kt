package com.nexio.pixiv.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.AiTranslationCache
import com.nexio.pixiv.data.AiTranslator
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.DownloadQueue
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.MangaLettering
import com.nexio.pixiv.data.MangaPlan
import com.nexio.pixiv.data.TranslationProgress
import com.nexio.pixiv.data.TranslationStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 全屏看图 / 漫画阅读。
 *
 * 两种阅读方向（[AppSettings.readMode]，顶栏按钮可切换，选择会记住）：
 * - 0 侧翻：HorizontalPager 左右翻页；单指横滑且未放大时**不消费事件**，交给 pager。
 * - 1 竖读：纵向连续滚动，一屏接一屏往下看。
 *
 * 顶栏：关闭 / 保存（当前页、全部）/ 方向切换 / 缩略图条；底部一行页码 + 方向提示。
 * 单击切换顶栏与底部条显隐，双击在侧翻模式里 1x ↔ 2.5x。
 */
@Composable
fun ImageViewerScreen(
    urls: List<String>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    startIndex: Int = 0,
    aspectRatio: Float = 0f,
    /** 每页缩略图（与 [urls] 等长）；缺省时退回原图。 */
    thumbs: List<String> = emptyList(),
    /** 保存文件名前缀，一般传作品 id。 */
    illustId: Long = 0L,
    /** 保存命名用：作品标题 / 画师名。 */
    title: String = "",
    userName: String = "",
    /** 保存分目录用：0 插画、1 漫画、2 动图。 */
    illustType: Int = 0,
    mangaTag: Boolean = false,
    /** 漫画翻译面板里「切换引擎」跳到 AI 设置。 */
    onOpenAi: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val pages = urls.ifEmpty { listOf("") }
    val thumbsResolved = if (thumbs.size == pages.size) thumbs else pages
    // 单页不竖读：横向 pager 里 Fit 才是居中的；多页才按用户设置（竖读 / 侧翻）
    val vertical = pages.size > 1 && AppSettings.readMode == 1
    // 竖读时按作品比例先占位，避免图片逐张加载把滚动位置顶得乱跳
    val pageRatio = if (aspectRatio > 0.05f) aspectRatio else 0.7f
    var chromeVisible by remember { mutableStateOf(true) }
    var showThumbs by remember { mutableStateOf(false) }
    var saveMenuOpen by remember { mutableStateOf(false) }
    var choosePages by remember(illustId, urls) { mutableStateOf(false) }
    var saveState by remember(illustId, urls) { mutableStateOf<String?>(null) }
    var saveNotice by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val dismiss by rememberUpdatedState(onDismiss)

    val pagerState = rememberPagerState(
        initialPage = startIndex.coerceIn(0, pages.lastIndex),
        pageCount = { pages.size },
    )
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = startIndex.coerceIn(0, pages.lastIndex),
    )
    val current by remember(vertical, listState, pagerState) {
        derivedStateOf {
            if (vertical) {
                val info = listState.layoutInfo
                info.visibleItemsInfo.maxByOrNull {
                    minOf(it.offset + it.size, info.viewportEndOffset) - maxOf(it.offset, info.viewportStartOffset)
                }?.index ?: listState.firstVisibleItemIndex
            } else {
                pagerState.currentPage
            }
        }
    }

    fun goTo(index: Int) {
        val target = index.coerceIn(0, pages.lastIndex)
        scope.launch {
            if (vertical) listState.animateScrollToItem(target) else pagerState.animateScrollToPage(target)
        }
    }

    // ── 漫画逐页 AI 翻译：视觉模型识图译文，与小说共用引擎 / 规则 / 缓存断点 ──
    val manga = (illustType == 1 || mangaTag) && urls.isNotEmpty()
    val missed = remember(illustId, urls, AiSettings.targetLang, AiSettings.activeRules) { mutableStateMapOf<Int, MangaPlan?>() }
    var paused by remember(illustId, urls) { mutableStateOf(false) }
    var showTranslation by remember(illustId, urls) { mutableStateOf(false) }
    val language = AiSettings.targetLang
    val rules = AiSettings.activeRules
    var store by remember(illustId, urls, language, rules) { mutableStateOf<TranslationStore?>(null) }
    var progress by remember(illustId, urls, language, rules) {
        mutableStateOf(TranslationProgress(List(pages.size) { null }))
    }
    var translateJob by remember(illustId, urls, language, rules) { mutableStateOf<Job?>(null) }
    var saved by remember(illustId, urls, language, rules) { mutableStateOf(true) }
    var cacheReady by remember(illustId, urls, language, rules) { mutableStateOf(false) }
    val translating = translateJob != null

    LaunchedEffect(illustId, urls, language, rules) {
        if (!manga || pages.isEmpty()) return@LaunchedEffect
        try {
            val (cache, snapshot) = withContext(Dispatchers.IO) {
                // 旧版缓存没有气泡坐标，不能直接用来嵌字。
                val cache = AiTranslationCache.open(context, -illustId, language, rules, pages.map { "${MangaLettering.VERSION}:$it" })
                cache to cache.load()
            }
            if (snapshot != null) progress = snapshot
            store = cache
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            store = null
        }
        cacheReady = true
    }
    DisposableEffect(illustId, urls, language, rules) {
        onDispose { translateJob?.cancel() }
    }

    fun translate(only: Int?, repair: MangaPlan? = null) {
        val cache = store ?: return
        if (translateJob != null || (only == null && progress.complete)) return
        if (!AiSettings.isReady()) {
            android.widget.Toast.makeText(context, t("先启用翻译并配置当前引擎喵"), android.widget.Toast.LENGTH_SHORT).show()
            onOpenAi()
            return
        }
        val engine = AiSettings.snapshot()
        paused = false
        val previous = progress
        val before = if (only != null) {
            progress.copy(lines = progress.lines.toMutableList().apply { this[only] = null })
        } else {
            progress
        }
        translateJob = scope.launch {
            try {
                AiTranslator.translateMangaPages(
                    pages,
                    before,
                    engine,
                    rules,
                    language,
                    only,
                    AiTranslator::fetchMangaPage,
                    repair = repair,
                ) { snapshot ->
                    withContext(NonCancellable) {
                        val keepOld = only != null && snapshot.lines[only] == null && previous.lines[only] != null
                        val persisted = keepOld || cache.save(snapshot, replacePage = only)
                        withContext(Dispatchers.Main.immediate) {
                            if (keepOld) {
                                android.widget.Toast.makeText(context, t("重译失败，已保留原译文"), android.widget.Toast.LENGTH_SHORT).show()
                            } else {
                                if (only != null && previous.lines[only] != snapshot.lines[only]) missed.remove(only)
                                progress = snapshot
                            }
                            saved = persisted
                        }
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                paused = true
                android.widget.Toast.makeText(context, t("翻译中断，请检查当前服务配置"), android.widget.Toast.LENGTH_SHORT).show()
            } finally {
                translateJob = null
            }
        }
    }

    // 仅在翻页停稳后请求。若上一页仍在翻译，完成后继续处理当前页。
    val moving = if (vertical) listState.isScrollInProgress else pagerState.isScrollInProgress
    LaunchedEffect(showTranslation, current, cacheReady, manga, translating, moving, paused, AiSettings.profile) {
        if (showTranslation && manga && cacheReady && store != null && !moving && !paused && !translating &&
            progress.lines.getOrNull(current) == null && current !in progress.issues && AiSettings.isReady()
        ) {
            delay(180)
            translate(current)
        }
    }
    val letters = if (showTranslation && manga) progress.lines else emptyList()

    fun savePages(indices: List<Int>) {
        val added = DownloadQueue.enqueue(illustId, title, userName, illustType, pages, indices)
        saveNotice?.cancel()
        saveState = when {
            indices.none { !pages.getOrNull(it).isNullOrBlank() } -> t("没有可用的原图地址")
            DownloadQueue.errorMessage.value != null -> t("下载记录异常，请在下载队列中重试")
            added == 0 -> t("所选页已在下载记录中")
            DownloadQueue.state.value.paused -> "${t("已加入下载队列")} · $added ${t("页")} · ${t("已暂停")}"
            else -> "${t("已加入下载队列")} · $added ${t("页")}"
        }
        saveNotice = scope.launch {
            delay(2600)
            saveState = null
        }
    }

    if (choosePages) {
        DownloadPagePicker(
            thumbs = thumbsResolved,
            current = current,
            onDismiss = { choosePages = false },
            onConfirm = { indices ->
                choosePages = false
                savePages(indices)
            },
        )
    }

    // 弹窗的玻璃采样层：只录这一页的纯黑底与图片，弹窗画在采样层外采它。
    val dialogBackdrop = rememberLayerBackdrop()
    // 自己的 Scaffold 当弹层宿主：根 Scaffold 的宿主在主层里，二级页推开后会被缩放裁切。
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { NexioPopupHost() },
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .layerBackdrop(dialogBackdrop)
            .background(Color.Black),
    ) {
        if (vertical) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { chromeVisible = !chromeVisible })
                    },
            ) {
                itemsIndexed(pages) { index, url ->
                    // 竖读：宽度铺满，高度按每页真实比例自适应
                    MangaPageImage(
                        url = url,
                        description = "${index + 1} / ${pages.size}",
                        lettering = letters.getOrNull(index),
                        onMissed = { missed[index] = it },
                        scale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(pageRatio),
                    )
                }
            }
        } else {
            PagerReader(
                pages = pages,
                pagerState = pagerState,
                letters = letters,
                onMissed = { page, count -> missed[page] = count },
                onToggleChrome = { chromeVisible = !chromeVisible },
            )
        }

        // 顶栏
        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                RoundIconButton(onClick = { dismiss() }) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "关闭",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box(modifier = Modifier.weight(1f))
                if (manga) {
                    RoundIconButton(
                        onClick = {
                            showThumbs = false
                            showTranslation = !showTranslation
                            if (showTranslation) paused = false
                        },
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Translate,
                            contentDescription = t("漫画翻译"),
                            tint = if (showTranslation) Color(0xFF8AB4FF) else Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                RoundIconButton(onClick = { saveMenuOpen = true }) {
                    Icon(
                        imageVector = Icons.Filled.Download,
                        contentDescription = "保存",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (pages.size > 1) {
                    RoundIconButton(
                        onClick = { AppSettings.updateReadMode(if (vertical) 0 else 1) },
                    ) {
                        Icon(
                            imageVector = if (vertical) Icons.Filled.SwapHoriz else Icons.Filled.SwapVert,
                            contentDescription = if (vertical) "切换为侧翻" else "切换为竖读",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (pages.size > 1) {
                    RoundIconButton(onClick = { showThumbs = !showThumbs }) {
                        Icon(
                            imageVector = Icons.Filled.GridView,
                            contentDescription = if (showThumbs) "收起缩略图" else "展开缩略图",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }

        // 缩略图条：点哪页跳哪页
        AnimatedVisibility(
            visible = showThumbs && pages.size > 1,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column2 {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.72f))
                        .navigationBarsPadding()
                        .padding(vertical = 8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(thumbsResolved) { index, url ->
                        val selected = index == current
                        AsyncImage(
                            model = url,
                            contentDescription = "第 ${index + 1} 页",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(44.dp)
                                .height(60.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .then(
                                    if (selected) {
                                        Modifier.border(2.dp, Color.White, RoundedCornerShape(6.dp))
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable {
                                    goTo(index)
                                    showThumbs = false
                                },
                        )
                    }
                }
            }
        }

        // 译文跟随图片，轻点画面可单独隐藏工具栏。
        if (manga && showTranslation && chromeVisible && !showThumbs && saveState == null) {
            MangaToolbar(
                current = current,
                progress = progress,
                ready = cacheReady,
                available = store != null,
                translating = translating,
                saved = saved,
                plan = missed[current],
                rendering = current !in missed,
                onTranslate = { translate(it) },
                onRepair = { translate(current, missed[current]) },
                onCancel = {
                    paused = true
                    translateJob?.cancel()
                },
                onOriginal = { showTranslation = false },
                onOpenAi = onOpenAi,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }

        // 底部状态：保存进度优先，其次页码 + 方向
        val bottomText = saveState ?: run {
            if (pages.size <= 1) null else "${current + 1} / ${pages.size}" + if (vertical) " · 竖读" else " · 左右翻页"
        }
        if (bottomText != null && ((chromeVisible && !showTranslation && !showThumbs) || saveState != null)) {
            Text(
                text = bottomText,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 13.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.42f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }

        // 保存菜单：和详情页下载按钮同一套 NexioUI 弹窗，不再用 Material 下拉。
        OverlayDialog(
            show = saveMenuOpen,
            title = t("下载"),
            summary = title.takeIf { it.isNotBlank() }?.take(64),
            liquidGlassBackdrop = dialogBackdrop,
            renderInRootScaffold = false,
            onDismissRequest = { saveMenuOpen = false },
        ) {
            val canSave = pages.getOrNull(current)?.isNotBlank() == true
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FlatTextButton(
                    text = when {
                        pages.size <= 1 -> t("保存原图")
                        else -> "${t("保存当前页")} · ${current + 1} / ${pages.size}"
                    },
                    onClick = {
                        saveMenuOpen = false
                        savePages(listOf(current))
                    },
                    enabled = canSave,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                )
                if (pages.size > 1) {
                    FlatTextButton(
                        text = t("选择页码下载"),
                        onClick = {
                            saveMenuOpen = false
                            choosePages = true
                        },
                        enabled = pages.any { it.isNotBlank() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    FlatTextButton(
                        text = "${t("保存全部")} · ${pages.size} ${t("页")}",
                        onClick = {
                            saveMenuOpen = false
                            savePages(pages.indices.toList())
                        },
                        enabled = pages.any { it.isNotBlank() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                FlatTextButton(
                    text = t("取消"),
                    onClick = { saveMenuOpen = false },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    }
}

@Composable
private fun DownloadPagePicker(
    thumbs: List<String>,
    current: Int,
    onDismiss: () -> Unit,
    onConfirm: (List<Int>) -> Unit,
) {
    val initial = current.coerceIn(thumbs.indices)
    var selected by remember(thumbs) { mutableStateOf(setOf(initial)) }
    Dialog(onDismissRequest = onDismiss) {
        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    NexioText(
                        text = t("选择页码下载"),
                        style = NexioTheme.textStyles.headline2,
                        modifier = Modifier.weight(1f),
                    )
                    val all = selected.size == thumbs.size
                    FlatTextButton(
                        text = t(if (all) "取消全选" else "全选"),
                        onClick = { selected = if (all) emptySet() else thumbs.indices.toSet() },
                    )
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(74.dp),
                    state = rememberLazyGridState(initialFirstVisibleItemIndex = initial),
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(thumbs.size) { index ->
                        val checked = index in selected
                        val outline = RoundedCornerShape(10.dp)
                        val accent = NexioTheme.colorScheme.primary
                        Box(
                            Modifier
                                .aspectRatio(0.8f)
                                .clip(outline)
                                .background(NexioTheme.colorScheme.surfaceVariant)
                                .then(if (checked) Modifier.border(3.dp, accent, outline) else Modifier)
                                .toggleable(checked, role = Role.Checkbox) {
                                    selected = if (it) selected + index else selected - index
                                },
                        ) {
                            AsyncImage(
                                model = thumbs[index],
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Text(
                                text = if (checked) "✓ ${index + 1}" else "${index + 1}",
                                color = Color.White,
                                fontSize = 13.sp,
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(5.dp)
                                    .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlatTextButton(text = t("取消"), onClick = onDismiss, modifier = Modifier.weight(1f))
                    FlatTextButton(
                        text = "${t("下载")} (${selected.size}/${thumbs.size})",
                        onClick = { onConfirm(selected.sorted()) },
                        enabled = selected.isNotEmpty(),
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        modifier = Modifier.weight(1.5f),
                    )
                }
            }
        }
    }
}

@Composable
private fun Column2(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Column { content() }
}

@Composable
private fun PagerReader(
    pages: List<String>,
    pagerState: PagerState,
    letters: List<String?>,
    onMissed: (Int, MangaPlan?) -> Unit,
    onToggleChrome: () -> Unit,
) {
    val scale = remember { mutableFloatStateOf(1f) }
    val offset = remember { mutableStateOf(Offset.Zero) }

    // 换页把缩放与位移收回，避免带着上一页的放大状态看下一页
    LaunchedEffect(pagerState.currentPage) {
        scale.floatValue = 1f
        offset.value = Offset.Zero
    }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        userScrollEnabled = scale.floatValue <= 1.01f,
        beyondViewportPageCount = 1,
    ) { index ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.count { it.pressed }
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val zoomed = scale.floatValue > 1.01f
                            if (pressed > 1 || zoomed) {
                                if (zoom != 1f) {
                                    scale.floatValue = (scale.floatValue * zoom).coerceIn(1f, 6f)
                                }
                                offset.value = if (scale.floatValue > 1f) {
                                    offset.value + pan
                                } else {
                                    Offset.Zero
                                }
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { onToggleChrome() },
                        onDoubleTap = {
                            if (scale.floatValue > 1.01f) {
                                scale.floatValue = 1f
                                offset.value = Offset.Zero
                            } else {
                                scale.floatValue = 2.5f
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            MangaPageImage(
                url = pages[index],
                description = "${index + 1} / ${pages.size}",
                lettering = letters.getOrNull(index),
                onMissed = { onMissed(index, it) },
                scale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale.floatValue
                        scaleY = scale.floatValue
                        translationX = offset.value.x
                        translationY = offset.value.y
                    },
            )
        }
    }
}

@Composable
private fun RoundIconButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
