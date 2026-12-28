package com.nexio.pixiv.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntSize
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
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.nexio.pixiv.R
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
import com.nexio.pixiv.ui.PexiovIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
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
    /** 打开就直接展开漫画翻译面板（详情页的「翻译」按钮传 true）。 */
    startTranslation: Boolean = false,
    onPageChange: (Int) -> Unit = {},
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
    // 多页作品每页比例可能不同：图片加载后记下真实比例，按页占位，避免高页被裁掉一截
    val pageRatios = remember(illustId, urls) { mutableStateMapOf<Int, Float>() }
    val onPageRatio: (Int, Float) -> Unit = { index, ratio -> pageRatios[index] = ratio }
    // 竖读里放大某页：弹一层全屏放大视图（列表里的页框只有半屏高，放大后会闷在页框里）。
    // 放大层和列表页共用同一份 PageZoom，捏合手势从列表页无缝接续，和侧翻一样无极缩放。
    var zoomOverlay by remember(illustId, urls) { mutableStateOf<Int?>(null) }
    var overlayZoom by remember(illustId, urls) { mutableStateOf<PageZoom?>(null) }
    val closeZoom: () -> Unit = {
        overlayZoom?.reset()
        overlayZoom = null
        zoomOverlay = null
    }
    var chromeVisible by remember(illustId, startTranslation) { mutableStateOf(startTranslation) }
    ArtworkSystemBars(lightStatusIcons = true, immersive = !chromeVisible)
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

    val reportPage by rememberUpdatedState(onPageChange)
    LaunchedEffect(current) {
        if (current in pages.indices) reportPage(current)
    }

    fun goTo(index: Int) {
        val target = index.coerceIn(0, pages.lastIndex)
        scope.launch {
            if (vertical) listState.animateScrollToItem(target) else pagerState.animateScrollToPage(target)
        }
    }

    // ── 漫画逐页 AI 翻译：视觉模型识图译文，与小说共用引擎 / 规则 / 缓存断点 ──
    val manga = (illustType == 1 || mangaTag) && urls.isNotEmpty()
    val missed = remember(illustId, urls, AiSettings.resolvedTargetLang, AiSettings.activeRules) { mutableStateMapOf<Int, MangaPlan?>() }
    var paused by remember(illustId, urls) { mutableStateOf(false) }
    var showTranslation by remember(illustId, urls) { mutableStateOf(startTranslation) }
    val language = AiSettings.resolvedTargetLang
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
            android.widget.Toast.makeText(context, t(R.string.translation_setup_hint), android.widget.Toast.LENGTH_SHORT).show()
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
                                android.widget.Toast.makeText(
                                    context,
                                    t(R.string.translation_retry_failed),
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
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
                android.widget.Toast.makeText(context, t(R.string.translation_stopped), android.widget.Toast.LENGTH_SHORT).show()
            } finally {
                translateJob = null
            }
        }
    }

    // 仅在翻页停稳后请求。若上一页仍在翻译，完成后继续处理当前页。
    // 滚动状态在 snapshotFlow 内读取：避免 isScrollInProgress 每帧翻转触发整个阅读器顶层重组。
    LaunchedEffect(showTranslation, vertical, cacheReady, manga, paused, AiSettings.profile) {
        snapshotFlow {
            val movingNow = if (vertical) listState.isScrollInProgress else pagerState.isScrollInProgress
            TranslateTrigger(
                moving = movingNow,
                page = current,
                hasStore = store != null,
                hasLines = progress.lines.getOrNull(current) != null,
                hasIssue = current in progress.issues,
                busy = translateJob != null,
            )
        }
            .distinctUntilChanged()
            .collectLatest { trigger ->
                if (showTranslation && manga && cacheReady && trigger.hasStore && !trigger.moving &&
                    !paused && !trigger.busy && !trigger.hasLines && !trigger.hasIssue && AiSettings.isReady()
                ) {
                    // collectLatest 会在滚动开始/翻页/条件变化时自动取消上次 delay，杜绝滑动中误触发。
                    delay(180)
                    val stillMoving = if (vertical) listState.isScrollInProgress else pagerState.isScrollInProgress
                    if (!stillMoving && current == trigger.page && progress.lines.getOrNull(trigger.page) == null &&
                        trigger.page !in progress.issues && translateJob == null
                    ) {
                        translate(trigger.page)
                    }
                }
            }
    }
    val letters = if (showTranslation && manga) progress.lines else emptyList()

    fun savePages(indices: List<Int>) {
        val added = DownloadQueue.enqueue(illustId, title, userName, illustType, pages, indices)
        saveNotice?.cancel()
        saveState = when {
            indices.none { !pages.getOrNull(it).isNullOrBlank() } -> t(R.string.no_original_image_url_available)
            DownloadQueue.errorMessage.value != null -> t(R.string.download_history_retry)
            added == 0 -> t(R.string.pages_already_queued)
            DownloadQueue.state.value.paused -> "${t(
                R.string.added_download_queue,
            )} · $added ${t(R.string.local_ui_0140)} · ${t(R.string.paused)}"
            else -> "${t(R.string.added_download_queue)} · $added ${t(R.string.local_ui_0140)}"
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
                VerticalReader(
                    pages = pages,
                    listState = listState,
                    isPageActive = { index -> index == current },
                    letters = letters,
                    ratios = pageRatios,
                    pageRatio = pageRatio,
                    onRatio = onPageRatio,
                    onMissed = { index, plan -> missed[index] = plan },
                    onToggleChrome = { chromeVisible = !chromeVisible },
                    onOpenZoom = { index, zoom ->
                        overlayZoom = zoom
                        zoomOverlay = index
                    },
                    onDismissZoom = closeZoom,
                )
            } else {
                PagerReader(
                    pages = pages,
                    pagerState = pagerState,
                    letters = letters,
                    ratios = pageRatios,
                    pageRatio = pageRatio,
                    onRatio = onPageRatio,
                    onMissed = { page, count -> missed[page] = count },
                    onToggleChrome = { chromeVisible = !chromeVisible },
                )
            }

            // 竖读放大层：全屏显示当前页，双指捏合 / 双击缩小到 1x 即收起
            zoomOverlay?.let { pageIndex ->
                val overlayUrl = pages.getOrNull(pageIndex)
                val zoom = overlayZoom
                if (overlayUrl != null && zoom != null) {
                    ZoomOverlay(
                        url = overlayUrl,
                        description = "${pageIndex + 1} / ${pages.size}",
                        lettering = letters.getOrNull(pageIndex),
                        ratio = pageRatios[pageIndex] ?: pageRatio,
                        zoom = zoom,
                        onMissed = { missed[pageIndex] = it },
                        onPageSize = { w, h -> if (w > 0 && h > 0) onPageRatio(pageIndex, w.toFloat() / h) },
                        onDismiss = closeZoom,
                        onTap = { chromeVisible = !chromeVisible },
                    )
                    BackHandler(onBack = closeZoom)
                }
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
                            imageVector = PexiovIcons.Close,
                            contentDescription = t(R.string.close),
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
                                imageVector = PexiovIcons.Translate,
                                contentDescription = t(R.string.manga_translation),
                                tint = if (showTranslation) Color(0xFF8AB4FF) else Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    RoundIconButton(onClick = { saveMenuOpen = true }) {
                        Icon(
                            imageVector = PexiovIcons.Downloads,
                            contentDescription = t(R.string.save),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    if (pages.size > 1) {
                        RoundIconButton(
                            onClick = { AppSettings.updateReadMode(if (vertical) 0 else 1) },
                        ) {
                            Icon(
                                imageVector = if (vertical) PexiovIcons.SwapHoriz else PexiovIcons.SwapVert,
                                contentDescription = if (vertical) t(R.string.page_horizontally) else t(R.string.read_vertically),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    if (pages.size > 1) {
                        RoundIconButton(onClick = { showThumbs = !showThumbs }) {
                            Icon(
                                imageVector = PexiovIcons.GridView,
                                contentDescription = if (showThumbs) t(R.string.hide_thumbnails) else t(R.string.show_thumbnails),
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // 缩略图条：点哪页跳哪页
            AnimatedVisibility(
                visible = chromeVisible && showThumbs && pages.size > 1,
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
                                contentDescription = t(R.string.page_number).format(index + 1),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(44.dp)
                                    .height(60.dp)
                                    .clip(ViewerThumbnailShape)
                                    .then(
                                        if (selected) {
                                            Modifier.border(2.dp, Color.White, ViewerThumbnailShape)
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
                if (pages.size <= 1) null else "${current + 1} / ${pages.size}" + if (vertical) t(R.string.vertical) else t(R.string.swipe)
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
                        .clip(ContinuousCapsule)
                        .background(Color.Black.copy(alpha = 0.42f))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }

            // 保存菜单：和详情页下载按钮同一套 NexioUI 弹窗，不再用 Material 下拉。
            OverlayDialog(
                show = saveMenuOpen,
                title = t(R.string.download),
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
                            pages.size <= 1 -> t(R.string.save_original)
                            else -> "${t(R.string.save_current_page)} · ${current + 1} / ${pages.size}"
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
                            text = t(R.string.select_pages_download),
                            onClick = {
                                saveMenuOpen = false
                                choosePages = true
                            },
                            enabled = pages.any { it.isNotBlank() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FlatTextButton(
                            text = "${t(R.string.save_all)} · ${pages.size} ${t(R.string.local_ui_0140)}",
                            onClick = {
                                saveMenuOpen = false
                                savePages(pages.indices.toList())
                            },
                            enabled = pages.any { it.isNotBlank() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    FlatTextButton(
                        text = t(R.string.cancel),
                        onClick = { saveMenuOpen = false },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

private val ViewerThumbnailShape = ContinuousRoundedRectangle(6.dp)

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
                        text = t(R.string.select_pages_download),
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
                        val outline = ContinuousRoundedRectangle(10.dp)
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
                                    .background(Color.Black.copy(alpha = 0.72f), ViewerThumbnailShape)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlatTextButton(text = t(R.string.cancel), onClick = onDismiss, modifier = Modifier.weight(1f))
                    FlatTextButton(
                        text = "${t(R.string.download)} (${selected.size}/${thumbs.size})",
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

/**
 * 竖读：纵向连续滚动，每页按自己的真实比例占位。
 * 双指捏合 / 双击在列表页上直接接管成一份 [PageZoom]，同时弹出全屏放大层；
 * 捏合手势不松手就继续缩放到放大层里，跟侧翻一样无极缩放。
 */
@Composable
private fun VerticalReader(
    pages: List<String>,
    listState: LazyListState,
    isPageActive: (Int) -> Boolean,
    letters: List<String?>,
    ratios: Map<Int, Float>,
    pageRatio: Float,
    onRatio: (Int, Float) -> Unit,
    onMissed: (Int, MangaPlan?) -> Unit,
    onToggleChrome: () -> Unit,
    onOpenZoom: (index: Int, zoom: PageZoom) -> Unit,
    onDismissZoom: () -> Unit,
) {
    val openZoom by rememberUpdatedState(onOpenZoom)
    val dismissZoom by rememberUpdatedState(onDismissZoom)
    val toggleChrome by rememberUpdatedState(onToggleChrome)
    val window = LocalWindowInfo.current.containerSize
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(pages, key = { index, url -> "$index:$url" }) { index, url ->
            val ratio = ratios[index] ?: pageRatio
            // 每页一份缩放：放大层和列表页共享，收起后 reset，下次再开还是 1x
            val zoom = remember(index, url) { PageZoom() }
            zoom.ratio = ratio
            // 列表里是 FillWidth（宽度铺满），放大层是 Fit；捏合开始时先垫到两者的比例，画面不跳
            val anchor = remember(ratio, window) { fillWidthAnchor(ratio, window) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .pointerInput(index, zoom, anchor) {
                        awaitEachGesture {
                            var opened = false
                            do {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.count { it.pressed }
                                if (pressed > 1) {
                                    val factor = event.calculateZoom()
                                    val pan = event.calculatePan()
                                    if (!opened) {
                                        zoom.zoomTo(anchor)
                                        openZoom(index, zoom)
                                        opened = true
                                    }
                                    if (factor != 1f) zoom.zoomBy(factor)
                                    zoom.panBy(pan)
                                    event.changes.forEach { change ->
                                        if (change.positionChanged()) change.consume()
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                            if (opened && !zoom.zoomed) {
                                zoom.reset()
                                dismissZoom()
                            }
                        }
                    }
                    .pointerInput(index, zoom) {
                        detectTapGestures(
                            onTap = { toggleChrome() },
                            onDoubleTap = {
                                zoom.zoomTo(2.5f)
                                openZoom(index, zoom)
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                MangaPageImage(
                    url = url,
                    description = "${index + 1} / ${pages.size}",
                    lettering = letters.getOrNull(index),
                    isActive = { isPageActive(index) },
                    isScrolling = { listState.isScrollInProgress },
                    onMissed = { onMissed(index, it) },
                    onPageSize = { w, h -> if (w > 0 && h > 0) onRatio(index, w.toFloat() / h) },
                    scale = ContentScale.FillWidth,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

private data class TranslateTrigger(
    val moving: Boolean,
    val page: Int,
    val hasStore: Boolean,
    val hasLines: Boolean,
    val hasIssue: Boolean,
    val busy: Boolean,
)

/**
 * 竖读页（FillWidth）和放大层（Fit）之间的初始缩放：高图在 Fit 下会缩到视口高度，
 * FillWidth 下是满宽；两者宽度比就是放大层该垫的倍数，宽图不垫（1）。
 */

internal fun fillWidthAnchor(ratio: Float, viewport: IntSize): Float {
    if (viewport.width <= 0 || viewport.height <= 0) return 1f
    val w = viewport.width.toFloat()
    val h = viewport.height.toFloat()
    val safe = ratio.coerceIn(0.1f, 10f)
    val fitWidth = minOf(w, h * safe)
    if (fitWidth <= 0f) return 1f
    return (w / fitWidth).coerceAtLeast(1f)
}

/** 竖读放大层：全屏、Fit，跟列表页共用同一份 [PageZoom]；缩回 1x（双击或捏合）或按返回键收起。 */
@Composable
private fun ZoomOverlay(
    url: String,
    description: String,
    lettering: String?,
    ratio: Float,
    zoom: PageZoom,
    onMissed: (MangaPlan?) -> Unit,
    onPageSize: (width: Int, height: Int) -> Unit,
    onDismiss: () -> Unit,
    onTap: () -> Unit,
) {
    zoom.ratio = ratio
    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        ZoomablePage(
            zoom = zoom,
            onTap = onTap,
            onZoomedChange = { zoomed -> if (!zoomed) onDismiss() },
            modifier = Modifier.fillMaxSize(),
        ) {
            MangaPageImage(
                url = url,
                description = description,
                lettering = lettering,
                onMissed = onMissed,
                onPageSize = onPageSize,
                scale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoom.scale
                        scaleY = zoom.scale
                        translationX = zoom.offset.x
                        translationY = zoom.offset.y
                    },
            )
        }
    }
}

/** 侧翻：HorizontalPager 左右翻页，每页各自一份缩放状态，放大时只有当前页缩放且不拖出页外。 */
@Composable
private fun PagerReader(
    pages: List<String>,
    pagerState: PagerState,
    letters: List<String?>,
    ratios: Map<Int, Float>,
    pageRatio: Float,
    onRatio: (Int, Float) -> Unit,
    onMissed: (Int, MangaPlan?) -> Unit,
    onToggleChrome: () -> Unit,
) {
    var zoomed by remember { mutableStateOf(false) }
    val pageZooms = remember { HashMap<Int, PageZoom>() }

    // 停稳换页才把非当前页缩放收回；预组合邻页的 PageZoom 对象本身不因翻页重建
    LaunchedEffect(pagerState.settledPage) {
        zoomed = false
        val settled = pagerState.settledPage
        pageZooms.forEach { (i, z) -> if (i != settled) z.reset() }
    }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        userScrollEnabled = !zoomed,
        beyondViewportPageCount = 1,
    ) { index ->
        // 每页独立状态：相邻预组合页不会跟着当前页一起放大（以前共用一个 scale，放大后能看到旁边页）
        val zoom = remember(index) { PageZoom() }
        DisposableEffect(index, zoom) {
            pageZooms[index] = zoom
            onDispose { if (pageZooms[index] === zoom) pageZooms.remove(index) }
        }
        val ratio = ratios[index] ?: pageRatio
        zoom.ratio = ratio
        ZoomablePage(
            zoom = zoom,
            onTap = onToggleChrome,
            onZoomedChange = { if (index == pagerState.currentPage) zoomed = it },
            modifier = Modifier.fillMaxSize(),
        ) {
            MangaPageImage(
                url = pages[index],
                description = "${index + 1} / ${pages.size}",
                lettering = letters.getOrNull(index),
                isActive = { !pagerState.isScrollInProgress && index == pagerState.settledPage },
                onMissed = { onMissed(index, it) },
                onPageSize = { w, h -> if (w > 0 && h > 0) onRatio(index, w.toFloat() / h) },
                scale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoom.scale
                        scaleY = zoom.scale
                        translationX = zoom.offset.x
                        translationY = zoom.offset.y
                    },
            )
        }
    }
}

/**
 * 单页缩放：scale 1–6，位移按当前页里图片实际占的区域夹住（Fit / FillWidth 都算），
 * 放大后拖到头也只会停在图边，不会露出邻页或黑边。
 */
internal class PageZoom {
    var scale by mutableFloatStateOf(1f)
    var offset by mutableStateOf(Offset.Zero)
    /** 图片宽高比（宽 / 高），由页面比例或加载结果更新；不参与重组，只给夹取用。 */
    var ratio: Float = 0.7f
    private var viewport = IntSize.Zero

    val zoomed: Boolean get() = scale > 1.01f

    fun reset() {
        scale = 1f
        offset = Offset.Zero
    }

    fun setViewport(size: IntSize) {
        viewport = size
        clamp()
    }

    fun zoomBy(factor: Float) {
        scale = (scale * factor).coerceIn(1f, 6f)
        if (scale <= 1.01f) {
            scale = 1f
            offset = Offset.Zero
        } else {
            clamp()
        }
    }

    fun zoomTo(target: Float) {
        scale = target.coerceIn(1f, 6f)
        if (scale <= 1.01f) {
            scale = 1f
            offset = Offset.Zero
        } else {
            clamp()
        }
    }

    fun toggleZoom() {
        if (zoomed) reset() else zoomTo(2.5f)
    }

    fun panBy(delta: Offset) {
        if (!zoomed) return
        offset += delta
        clamp()
    }

    private fun clamp() {
        if (viewport.width <= 0 || viewport.height <= 0) return
        val safeRatio = ratio.coerceIn(0.1f, 10f)
        val shownWidth = minOf(viewport.width.toFloat(), viewport.height * safeRatio)
        val shownHeight = shownWidth / safeRatio
        val maxX = shownWidth * (scale - 1f) / 2f
        val maxY = shownHeight * (scale - 1f) / 2f
        offset = Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
    }
}

/**
 * 一页的缩放容器：捏合缩放、放大后单指平移、双击 1x ↔ 2.5x、单击切换顶栏。
 * 未放大时的单指横滑 / 竖滑不消费，交给外面的 Pager 或列表。
 */
@Composable
private fun ZoomablePage(
    zoom: PageZoom,
    onTap: () -> Unit,
    onZoomedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val reportZoom by rememberUpdatedState(onZoomedChange)
    val reportTap by rememberUpdatedState(onTap)
    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { zoom.setViewport(it) }
            .pointerInput(zoom) {
                awaitEachGesture {
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        val factor = event.calculateZoom()
                        val pan = event.calculatePan()
                        if (pressed > 1 || zoom.zoomed) {
                            if (factor != 1f) zoom.zoomBy(factor)
                            zoom.panBy(pan)
                            event.changes.forEach { change ->
                                if (change.positionChanged()) change.consume()
                            }
                            reportZoom(zoom.zoomed)
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .pointerInput(zoom) {
                detectTapGestures(
                    onTap = { reportTap() },
                    onDoubleTap = {
                        zoom.toggleZoom()
                        reportZoom(zoom.zoomed)
                    },
                )
            },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
private fun RoundIconButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(ContinuousCapsule)
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
