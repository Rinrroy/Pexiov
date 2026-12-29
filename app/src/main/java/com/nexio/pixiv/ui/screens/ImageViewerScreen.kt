package com.nexio.pixiv.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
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
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.graphics.scale
import coil.compose.AsyncImage
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.ImageRequest
import coil.size.Precision
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.motion.OobeQuartOutEasing
import com.haooz.nexioui.motion.OobeQuartOutSoftStartEasing
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBorder
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.AiTranslationCache
import com.nexio.pixiv.data.AiTranslator
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.DownloadQueue
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.MangaLettering
import com.nexio.pixiv.data.MangaPlan
import com.nexio.pixiv.data.TranslationProgress
import com.nexio.pixiv.data.TranslationStore
import com.nexio.pixiv.ui.PexiovIcons
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.roundToInt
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
    /** 手势滑走退出：走同一套共享元素收回，但曲线用 Spring。 */
    onSwipeDismiss: () -> Unit = onDismiss,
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
    /** 看图器当前页图片在根坐标里的实际显示矩形；共享元素开合转场按它对齐起止位置。 */
    geometry: ViewerGeometry? = null,
    /** 是否由本页控制系统栏（默认按顶底栏显隐切换沉浸）。 */
    systemBarsActive: Boolean = true,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val window = LocalWindowInfo.current
    val pages = urls.ifEmpty { listOf("") }
    val thumbsResolved = if (thumbs.size == pages.size) thumbs else pages
    // 单页不竖读：横向 pager 里 Fit 才是居中的；多页才按用户设置（竖读 / 侧翻）
    val vertical = pages.size > 1 && AppSettings.readMode == 1
    // 竖读时按作品比例先占位，避免图片逐张加载把滚动位置顶得乱跳
    val pageRatio = if (aspectRatio > 0.05f) aspectRatio else 0.7f
    // 多页作品每页比例可能不同：图片加载后记下真实比例，按页占位，避免高页被裁掉一截
    val pageRatios = remember(illustId, urls) { mutableStateMapOf<Int, Float>() }
    val onPageRatio: (Int, Float) -> Unit = { index, ratio -> pageRatios[index] = ratio }
    // 侧翻每页的缩放对象提到页级：关闭看图器时要读当前页的实际显示矩形（含捏合/平移后的位置）。
    val pagerZooms = remember(illustId, urls) { HashMap<Int, PageZoom>() }
    // 竖读里放大某页：弹一层全屏放大视图（列表里的页框只有半屏高，放大后会闷在页框里）。
    // 放大层和列表页共用同一份 PageZoom，捏合手势从列表页无缝接续，和侧翻一样无极缩放。
    var zoomOverlay by remember(illustId, urls) { mutableStateOf<Int?>(null) }
    var overlayZoom by remember(illustId, urls) { mutableStateOf<PageZoom?>(null) }
    val closeZoom: () -> Unit = {
        overlayZoom?.reset()
        overlayZoom = null
        zoomOverlay = null
    }
    // 进入看图页默认露出状态栏与顶底栏，滑动翻页后再自动隐藏；单击仍可手动切换显隐。
    var chromeVisible by remember(illustId) { mutableStateOf(true) }
    if (systemBarsActive) ArtworkSystemBars(lightStatusIcons = true, immersive = !chromeVisible)
    var showThumbs by remember { mutableStateOf(false) }
    var choosePages by remember(illustId, urls) { mutableStateOf(false) }
    var saveState by remember(illustId, urls) { mutableStateOf<String?>(null) }
    var saveNotice by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val dismiss by rememberUpdatedState(onDismiss)
    val dismissSwipe by rememberUpdatedState(onSwipeDismiss)
    // 跟手退出位移：横向阅读时上下滑，纵向阅读时左右滑。
    var dismissOffset by remember(illustId, urls) { mutableStateOf(Offset.Zero) }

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

    // 用户开始滑动翻页 / 竖读滚动后自动收起顶底栏（随之隐藏状态栏）；单击画面可再唤出。
    LaunchedEffect(vertical, listState, pagerState) {
        snapshotFlow {
            if (vertical) listState.isScrollInProgress else pagerState.isScrollInProgress
        }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (scrolling) {
                    showThumbs = false
                    chromeVisible = false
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

    // 共享元素转场需要知道当前真正显示出来的那张图在哪（Fit 居中 / 竖读当前页 / 放大层）：
    // 每次重组更新闭包，读的是最新状态；宿主只在开合动画起止时调用一次，不参与重组。
    SideEffect {
        val target = geometry ?: return@SideEffect
        target.currentImageRectProvider = {
            val size = window.containerSize
            if (size.width <= 0 || size.height <= 0) {
                null
            } else {
                val screen = Rect(0f, 0f, size.width.toFloat(), size.height.toFloat())
                val zoomIndex = zoomOverlay
                val zoomState = overlayZoom
                val baseRect = when {
                    zoomIndex != null && zoomState != null -> {
                        val base = fitImageRect(screen, pageRatios[zoomIndex] ?: pageRatio)
                        applyPageZoom(base, zoomState, screen.center)
                    }
                    vertical -> {
                        val info = listState.layoutInfo
                        val item = info.visibleItemsInfo.firstOrNull { it.index == current }
                        if (item == null) {
                            null
                        } else {
                            Rect(
                                left = 0f,
                                top = item.offset.toFloat(),
                                right = size.width.toFloat(),
                                bottom = (item.offset + item.size).toFloat(),
                            )
                        }
                    }
                    else -> {
                        val base = fitImageRect(screen, pageRatios[current] ?: pageRatio)
                        val zoom = pagerZooms[current]
                        if (zoom != null) applyPageZoom(base, zoom, screen.center) else base
                    }
                }
                // 跟手拖动时图片整体平移并轻微缩小，收回起点也要跟着当前手指位置与缩放
                val fraction = viewerDismissFraction(dismissOffset, vertical, size)
                val scale = 1f - ViewerDismissShrink * fraction
                baseRect?.let { rect ->
                    val cx = screen.center.x + (rect.center.x - screen.center.x) * scale + dismissOffset.x
                    val cy = screen.center.y + (rect.center.y - screen.center.y) * scale + dismissOffset.y
                    val halfW = rect.width * scale / 2f
                    val halfH = rect.height * scale / 2f
                    Rect(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
                }
            }
        }
        target.currentBackdropAlphaProvider = {
            val size = window.containerSize
            1f - viewerDismissFraction(dismissOffset, vertical, size)
        }
        target.currentLettering = letters.getOrNull(zoomOverlay ?: current)
    }
    DisposableEffect(geometry) {
        onDispose {
            geometry?.currentImageRectProvider = null
            geometry?.currentBackdropAlphaProvider = null
            geometry?.currentLettering = null
        }
    }

    fun savePages(indices: List<Int>) {
        val added = DownloadQueue.enqueue(illustId, title, userName, illustType, pages, indices)
        saveNotice?.cancel()
        saveState = when {
            indices.none { !pages.getOrNull(it).isNullOrBlank() } -> t(R.string.no_original_image_url_available)
            DownloadQueue.errorMessage.value != null -> t(R.string.download_history_retry)
            added == 0 -> t(R.string.pages_already_queued)
            DownloadQueue.state.value.paused -> I18n.quantity(R.plurals.queue_pages, added) + " · " + t(R.string.paused)
            else -> I18n.quantity(R.plurals.queue_pages, added)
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

    val topBarBackdrop = rememberLayerBackdrop()
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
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
                .onSizeChanged { viewportSize = it },
        ) {
            // 黑底随滑动距离逐渐变淡，露出下面的详情页；不跟着图片一起缩放/平移。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = (1f - viewerDismissFraction(dismissOffset, vertical, viewportSize)).coerceIn(0f, 1f)
                    }
                    .background(Color.Black),
            )
            // 跟手退出：横向阅读上下滑、纵向阅读左右滑；释放后交给共享元素收回（Spring 曲线）
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val fraction = viewerDismissFraction(dismissOffset, vertical, viewportSize)
                        val scale = 1f - ViewerDismissShrink * fraction
                        scaleX = scale
                        scaleY = scale
                        translationX = dismissOffset.x
                        translationY = dismissOffset.y
                    }
                    .pointerInput(vertical, pages) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val blockedByZoom = if (vertical) {
                                zoomOverlay != null
                            } else {
                                pagerZooms[current]?.zoomed == true
                            }
                            if (blockedByZoom) return@awaitEachGesture
                            val slop = if (vertical) {
                                awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                                    change.consume()
                                }
                            } else {
                                awaitVerticalTouchSlopOrCancellation(down.id) { change, _ ->
                                    change.consume()
                                }
                            } ?: return@awaitEachGesture
                            var offset = if (vertical) {
                                Offset(slop.position.x - down.position.x, 0f)
                            } else {
                                Offset(0f, slop.position.y - down.position.y)
                            }
                            dismissOffset = offset
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == slop.id } ?: break
                                if (!change.pressed) break
                                val delta = change.positionChange()
                                offset += if (vertical) Offset(delta.x, 0f) else Offset(0f, delta.y)
                                dismissOffset = offset
                                change.consume()
                            }
                            dismissSwipe()
                        }
                    },
            ) {
                if (vertical) {
                    VerticalReader(
                        pages = pages,
                        thumbs = thumbsResolved,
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
                        thumbs = thumbsResolved,
                        pagerState = pagerState,
                        letters = letters,
                        ratios = pageRatios,
                        pageRatio = pageRatio,
                        pageZooms = pagerZooms,
                        onRatio = onPageRatio,
                        onMissed = { page, count -> missed[page] = count },
                        onToggleChrome = { chromeVisible = !chromeVisible },
                    )
                }
            }

            // 竖读放大层：全屏显示当前页，双指捏合 / 双击缩小到 1x 即收起
            zoomOverlay?.let { pageIndex ->
                val overlayUrl = pages.getOrNull(pageIndex)
                val zoom = overlayZoom
                if (overlayUrl != null && zoom != null) {
                    ZoomOverlay(
                        url = overlayUrl,
                        thumbUrl = thumbsResolved.getOrNull(pageIndex),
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

            // 顶栏：排版、边距、圆钮直径与图标尺寸与详情页顶栏保持一致（42dp 圆钮 / 16dp 左右边距 / 右侧间距 8dp）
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
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ViewerTopBarAction(
                        icon = PexiovIcons.Close,
                        description = t(R.string.close),
                        onClick = { dismiss() },
                        backdrop = topBarBackdrop,
                        iconSize = 28.dp,
                        performHapticFeedback = false,
                    )
                    Box(modifier = Modifier.weight(1f))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (manga) {
                            ViewerTopBarAction(
                                icon = PexiovIcons.Translate,
                                description = t(R.string.manga_translation),
                                onClick = {
                                    showThumbs = false
                                    showTranslation = !showTranslation
                                    if (showTranslation) paused = false
                                },
                                backdrop = topBarBackdrop,
                                iconTint = if (showTranslation) Color(0xFF8AB4FF) else Color.White,
                            )
                        }
                        ViewerTopBarAction(
                            icon = PexiovIcons.Downloads,
                            description = t(R.string.save),
                            onClick = { savePages(listOf(current)) },
                            backdrop = topBarBackdrop,
                            onLongClick = if (pages.size > 1) {
                                { choosePages = true }
                            } else {
                                null
                            },
                        )
                        if (pages.size > 1) {
                            ViewerTopBarAction(
                                icon = if (vertical) PexiovIcons.SwapHoriz else PexiovIcons.SwapVert,
                                description = if (vertical) t(R.string.page_horizontally) else t(R.string.read_vertically),
                                onClick = { AppSettings.updateReadMode(if (vertical) 0 else 1) },
                                backdrop = topBarBackdrop,
                            )
                        }
                        if (pages.size > 1) {
                            ViewerTopBarAction(
                                icon = PexiovIcons.GridView,
                                description = if (showThumbs) t(R.string.hide_thumbnails) else t(R.string.show_thumbnails),
                                onClick = { showThumbs = !showThumbs },
                                backdrop = topBarBackdrop,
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
                                            Modifier.continuousBorder(2.dp, Color.White, ViewerThumbnailShape)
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
                        text = t(if (all) R.string.deselect_all else R.string.select_all),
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
                                .then(if (checked) Modifier.continuousBorder(3.dp, accent, outline) else Modifier)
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
    thumbs: List<String>,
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
                    thumbUrl = thumbs.getOrNull(index),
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
    thumbUrl: String?,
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
                thumbUrl = thumbUrl,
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
    thumbs: List<String>,
    pagerState: PagerState,
    letters: List<String?>,
    ratios: Map<Int, Float>,
    pageRatio: Float,
    pageZooms: HashMap<Int, PageZoom>,
    onRatio: (Int, Float) -> Unit,
    onMissed: (Int, MangaPlan?) -> Unit,
    onToggleChrome: () -> Unit,
) {
    var zoomed by remember { mutableStateOf(false) }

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
                thumbUrl = thumbs.getOrNull(index),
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

/** 看图器顶栏圆钮：与详情页未滚过封面时的顶栏按钮同尺寸（42dp 圆钮 / 24dp 图标 / 34% 黑底）。 */
@Composable
private fun ViewerTopBarAction(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    backdrop: GlassBackdrop,
    iconTint: Color = Color.White,
    iconSize: Dp = 24.dp,
    onLongClick: (() -> Unit)? = null,
    performHapticFeedback: Boolean = true,
) {
    val scrim = Color.Black.copy(alpha = 0.34f)
    if (onLongClick == null) {
        IconButton(
            onClick = onClick,
            backdrop = backdrop,
            icon = icon,
            contentDescription = description,
            modifier = Modifier.background(scrim, ContinuousCapsule),
            iconSize = iconSize,
            backdropAlpha = 0f,
            shadowAlpha = 0f,
            iconTint = iconTint,
            performHapticFeedback = performHapticFeedback,
        )
    } else {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(ContinuousCapsule)
                .background(scrim)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = iconTint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

// ── 相册式开合转场：点击的原图位置 ↔ 看图器实际显示位置 ─────────────────────────

/** 看图器请求参数（不再是页面栈路由，由详情页内的浮层承载）。 */
data class ViewerRequest(
    val urls: List<String>,
    val startIndex: Int = 0,
    val aspectRatio: Float = 0f,
    val thumbs: List<String> = emptyList(),
    val illustId: Long = 0L,
    val title: String = "",
    val userName: String = "",
    val illustType: Int = 0,
    val mangaTag: Boolean = false,
    val startTranslation: Boolean = false,
    val onPageChange: (Int) -> Unit = {},
)

/** 打开的起始图片矩形（根坐标）。 */
@Immutable
data class ViewerOrigin(val rect: Rect, val cornerRadiusPx: Float = 0f)

/**
 * 详情页主图位置登记表：每页主图容器在布局时记下根坐标矩形，点击进入看图器时按该页宽高比
 * 算出图片真正绘制出来的位置（ContentScale.Fit 居中），作为共享元素动画的起点。
 */
@Stable
class ViewerOriginResolver {
    private val containers = HashMap<Int, Rect>()
    internal var ratioProvider: (Int) -> Float = { 0f }
    /** 当前屏幕矩形（根坐标）：横滑预组合的邻页在屏外，不能当成可见原图起点。 */
    internal var viewport: Rect = Rect.Zero

    fun putContainer(page: Int, rect: Rect) {
        if (rect.width > 1f && rect.height > 1f && rect.left.isFinite() && rect.top.isFinite()) {
            containers[page] = rect
        }
    }

    fun removePage(page: Int) {
        containers.remove(page)
    }

    fun resolve(page: Int): ViewerOrigin? {
        val container = containers[page] ?: return null
        if (viewport.width > 0f && viewport.height > 0f &&
            (
                container.right <= viewport.left || container.left >= viewport.right ||
                    container.bottom <= viewport.top || container.top >= viewport.bottom
                )
        ) {
            return null
        }
        val ratio = ratioProvider(page).takeIf { it.isFinite() && it > 0.05f } ?: return null
        return ViewerOrigin(fitImageRect(container, ratio))
    }
}

/** 看图页把自己当前实际显示的图片矩形回传给转场宿主（只在开合动画起止时读取一次）。 */
@Stable
class ViewerGeometry {
    internal var currentImageRectProvider: (() -> Rect?)? = null
    internal var currentBackdropAlphaProvider: (() -> Float)? = null
    internal var currentLettering: String? = null

    fun currentImageRect(): Rect? = currentImageRectProvider?.invoke()
    /** 跟手退出拖动期间黑底被逐渐揭开后的不透明度，收回转场从这里接着淡出，避免黑底闪一下。 */
    fun currentBackdropAlpha(): Float = currentBackdropAlphaProvider?.invoke() ?: 1f
}

@Stable
class ViewerSession internal constructor(
    val id: Long,
    val request: ViewerRequest,
    val startIndex: Int,
    val originResolver: ViewerOriginResolver?,
    val originAtOpen: ViewerOrigin?,
) {
    var currentPage by mutableIntStateOf(startIndex)
    val geometry = ViewerGeometry()
}

/** 详情页私有的看图器浮层状态：同一时间只有一个看图会话。 */
@Stable
class ViewerOverlayState {
    var session by mutableStateOf<ViewerSession?>(null)
        private set
    private var nextId = 1L

    fun open(request: ViewerRequest, originResolver: ViewerOriginResolver?) {
        if (session != null) return
        val count = request.urls.size.coerceAtLeast(1)
        val start = request.startIndex.coerceIn(0, count - 1)
        session = ViewerSession(
            id = nextId++,
            request = request,
            startIndex = start,
            originResolver = originResolver,
            originAtOpen = originResolver?.resolve(start),
        )
    }

    internal fun clear(target: ViewerSession?) {
        if (session === target) session = null
    }
}

private enum class ViewerPhase { Opening, Open, Closing }

private const val ViewerOpenMillis = 380
private const val ViewerCloseMillis = 300
private const val ViewerFadeMillis = 180
private val ViewerOpenEasing = OobeQuartOutSoftStartEasing
private val ViewerCloseEasing = OobeQuartOutEasing

/**
 * 看图器浮层：压在详情页之上（仍属于详情页所在页面层，所以再压 AI 设置页时自然被上层盖住）。
 *
 * 打开 / 关闭都不是路由转场：动画层只拿当前页图片，从点击的原图矩形连续缩放到看图器里
 * 实际显示图片的矩形，黑底随进度压暗 / 揭开详情页，落定后换成真正的看图器内容。
 */
@Composable
internal fun ViewerOverlayHost(
    state: ViewerOverlayState,
    onOpenAi: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val session = state.session ?: return
    val scope = rememberCoroutineScope()
    val pageVisible = LocalPageVisible.current
    val progress = remember(session.id) { Animatable(0f) }
    var phase by remember(session.id) { mutableStateOf(ViewerPhase.Opening) }
    var fadeMode by remember(session.id) { mutableStateOf(false) }
    var contentVisible by remember(session.id) { mutableStateOf(false) }
    var transitionVisible by remember(session.id) { mutableStateOf(false) }
    var preview by remember(session.id) { mutableStateOf<ImageBitmap?>(null) }
    var transitionFrom by remember(session.id) { mutableStateOf(session.originAtOpen?.rect ?: Rect.Zero) }
    var transitionTo by remember(session.id) { mutableStateOf<Rect?>(null) }
    var transitionPage by remember(session.id) { mutableIntStateOf(session.startIndex) }
    var transitionScrim by remember(session.id) { mutableFloatStateOf(1f) }
    // 动画协程句柄不放进 state：写入不需要触发重组（避免开合瞬间再重建整棵看图页）
    val animJobs = remember(session.id) { arrayOfNulls<Job>(2) }
    val latestSession by rememberUpdatedState(session)
    val request = session.request
    val window = LocalWindowInfo.current
    val memory = LocalContext.current.imageLoader.memoryCache

    // 关闭：当前页原图还可见就缩回原图位置；原图已滚出视野则整层淡出。
    val requestClose: (Boolean) -> Unit = { swipe ->
        if (phase != ViewerPhase.Closing) {
            val s = latestSession
            val origin = s.originResolver?.resolve(s.currentPage) ?: if (s.currentPage == s.startIndex) {
                s.originAtOpen
            } else {
                null
            }
            val target = s.geometry.currentImageRect()
            transitionScrim = s.geometry.currentBackdropAlpha()
            phase = ViewerPhase.Closing
            animJobs[0]?.cancel()
            transitionPage = s.currentPage
            val lettering = s.geometry.currentLettering
            animJobs[1] = scope.launch {
                try {
                    // 预览就绪再隐藏阅读器。嵌字位图已被缓存淘汰时，直接淡出当前画面。
                    if (origin != null && target != null) {
                        preview = s.request.transitionPreview(transitionPage, lettering, memory, window.containerSize)
                        transitionFrom = origin.rect
                        transitionTo = target
                    }
                    fadeMode = origin == null || target == null || (lettering != null && preview == null)
                    contentVisible = fadeMode
                    transitionVisible = !fadeMode
                    val closeSpec = if (swipe) {
                        spring<Float>(dampingRatio = 0.85f, stiffness = 420f)
                    } else {
                        tween(if (fadeMode) ViewerFadeMillis else ViewerCloseMillis, easing = ViewerCloseEasing)
                    }
                    progress.animateTo(0f, closeSpec)
                } finally {
                    state.clear(s)
                }
            }
        }
    }

    // 展开：等隐藏的看图页完成首帧布局（拿到它实际显示的图片矩形）后再从原图连续放大过去。
    LaunchedEffect(session.id) {
        animJobs[0] = coroutineContext[Job]
        withFrameNanos { }
        withFrameNanos { }
        if (phase != ViewerPhase.Opening) return@LaunchedEffect
        val target = session.geometry.currentImageRect()
        val origin = session.originAtOpen
        if (origin != null && target != null) {
            preview = request.transitionPreview(session.startIndex, null, memory, window.containerSize)
            transitionFrom = origin.rect
            transitionTo = target
            transitionPage = session.startIndex
            transitionScrim = 1f
            fadeMode = false
            transitionVisible = true
            contentVisible = false
            progress.snapTo(0f)
            try {
                progress.animateTo(1f, tween(ViewerOpenMillis, easing = ViewerOpenEasing))
            } catch (_: CancellationException) {
                return@LaunchedEffect
            }
            if (phase == ViewerPhase.Opening) {
                contentVisible = true
                transitionVisible = false
                preview = null
                phase = ViewerPhase.Open
            }
        } else {
            fadeMode = true
            transitionVisible = false
            contentVisible = true
            progress.snapTo(0f)
            try {
                progress.animateTo(1f, tween(ViewerFadeMillis, easing = ViewerOpenEasing))
            } catch (_: CancellationException) {
                return@LaunchedEffect
            }
            if (phase == ViewerPhase.Opening) phase = ViewerPhase.Open
        }
    }

    // 返回键只在本层可见时接管；被上层页面（如 AI 设置）盖住时让给上层。
    BackHandler(enabled = pageVisible && phase != ViewerPhase.Closing) {
        requestClose(false)
    }
    DisposableEffect(session.id) {
        onDispose {
            animJobs[0]?.cancel()
            animJobs[1]?.cancel()
        }
    }

    val contentAlpha: () -> Float = when {
        phase == ViewerPhase.Open -> {
            { 1f }
        }
        fadeMode -> {
            { progress.value }
        }
        contentVisible -> {
            { 1f }
        }
        else -> {
            { 0f }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            // 根节点占住整屏命中，转场期间下层详情页不会被点穿。
            .pointerInput(session.id) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent()
                }
            },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = contentAlpha() },
        ) {
            ImageViewerScreen(
                urls = request.urls,
                startIndex = session.startIndex,
                aspectRatio = request.aspectRatio,
                thumbs = request.thumbs,
                illustId = request.illustId,
                title = request.title,
                userName = request.userName,
                illustType = request.illustType,
                mangaTag = request.mangaTag,
                startTranslation = request.startTranslation,
                onPageChange = { page ->
                    if (session.currentPage != page) session.currentPage = page
                    request.onPageChange(page)
                },
                onDismiss = { requestClose(false) },
                onSwipeDismiss = { requestClose(true) },
                onOpenAi = onOpenAi,
                geometry = session.geometry,
                systemBarsActive = true,
            )
        }

        if (!fadeMode && transitionVisible) {
            val to = transitionTo ?: transitionFrom
            val model = request.urls.getOrNull(transitionPage).orEmpty()
                .ifBlank { request.thumbs.getOrNull(transitionPage).orEmpty() }
            GalleryTransitionLayer(
                progress = { progress.value },
                from = transitionFrom,
                to = to,
                model = model,
                preview = preview,
                scrimMultiplier = transitionScrim,
            )
        }

        if (phase != ViewerPhase.Open) {
            // 转场过程中吞掉所有触摸，避免动画还没落定就点到半透明的看图器。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(session.id, phase) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                    .changes.forEach { it.consume() }
                            }
                        }
                    },
            )
        }
    }
}

/** 普通页复用详情主图，译文页按当前嵌字内容匹配。放大后的退出矩形可能远大于窗口。 */
private suspend fun ViewerRequest.transitionPreview(
    page: Int,
    lettering: String?,
    memory: MemoryCache?,
    viewport: IntSize,
): ImageBitmap? {
    if (viewport.width <= 0 || viewport.height <= 0) return null
    val model = urls.getOrNull(page).orEmpty()
    val source = if (lettering != null) {
        peekViewerPageBitmap(model, lettering)
    } else {
        val thumb = thumbs.getOrNull(page)?.takeIf { it.isNotBlank() }
        val master = memory?.get(MemoryCache.Key(model))?.bitmap
        master?.takeIf { maxOf(it.width, it.height) >= 540 }
            ?: peekViewerPageBitmap(model)
            ?: thumb?.let { memory?.get(MemoryCache.Key(it))?.bitmap }
            ?: master
    }
    if (source == null || source.isRecycled) return null
    val size = transitionPreviewSize(source.width, source.height, viewport.width, viewport.height)
    if (size.width == source.width && size.height == source.height) return source.asImageBitmap()
    return withContext(Dispatchers.Default) {
        try {
            source.scale(size.width, size.height, filter = true).asImageBitmap()
        } catch (_: IllegalArgumentException) {
            // 普通页回退到限定窗口尺寸的 Coil 请求，译文页保留阅读器淡出。
            null
        }
    }
}

/** 预览图按原始矩形做几何变换，缩图只影响纹理分辨率。 */
@Composable
private fun GalleryTransitionLayer(
    progress: () -> Float,
    from: Rect,
    to: Rect,
    model: String,
    preview: ImageBitmap?,
    scrimMultiplier: Float = 1f,
) {
    val context = LocalContext.current
    val safeTo = if (to.width > 1f && to.height > 1f) to else from
    val safeFrom = if (from.width > 1f && from.height > 1f) from else safeTo
    val targetW = safeTo.width.roundToInt().coerceAtLeast(1)
    val targetH = safeTo.height.roundToInt().coerceAtLeast(1)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                val p = progress().coerceIn(0f, 1f)
                val alpha = (p * scrimMultiplier).coerceIn(0f, 1f)
                if (alpha > 0.001f) {
                    drawRect(Color.Black.copy(alpha = alpha))
                }
            },
    ) {
        if (safeTo.width > 1f && safeTo.height > 1f) {
            Box(
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(Constraints.fixed(targetW, targetH))
                        layout(constraints.maxWidth, constraints.maxHeight) {
                            placeable.place(safeTo.left.roundToInt(), safeTo.top.roundToInt())
                        }
                    }
                    .graphicsLayer {
                        val p = progress().coerceIn(0f, 1f)
                        val startScaleX = (safeFrom.width / safeTo.width).coerceIn(0.05f, 20f)
                        val startScaleY = (safeFrom.height / safeTo.height).coerceIn(0.05f, 20f)
                        scaleX = startScaleX + (1f - startScaleX) * p
                        scaleY = startScaleY + (1f - startScaleY) * p
                        translationX =
                            (safeFrom.center.x + (safeTo.center.x - safeFrom.center.x) * p) - safeTo.center.x
                        translationY =
                            (safeFrom.center.y + (safeTo.center.y - safeFrom.center.y) * p) - safeTo.center.y
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (preview != null) {
                    Image(
                        bitmap = preview,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        filterQuality = FilterQuality.Medium,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (model.isNotBlank()) {
                    val viewport = LocalWindowInfo.current.containerSize
                    val request = remember(context, model, viewport) {
                        ImageRequest.Builder(context)
                            .data(model)
                            .size(viewport.width.coerceAtLeast(1), viewport.height.coerceAtLeast(1))
                            .precision(Precision.EXACT)
                            .crossfade(false)
                            .build()
                    }
                    AsyncImage(
                        model = request,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

/** 跟手退出时图片最多缩到 74%，黑底同步淡出到透明。 */
private const val ViewerDismissShrink = 0.26f

/** 滑动退出进度：横向阅读按上下位移 / 视口高，纵向阅读按左右位移 / 视口宽，夹在 0..1。 */
private fun viewerDismissFraction(offset: Offset, vertical: Boolean, size: IntSize): Float {
    if (size.width <= 0 || size.height <= 0) return 0f
    val axis = if (vertical) offset.x else offset.y
    val extent = (if (vertical) size.width else size.height).toFloat()
    return (abs(axis) / extent).coerceIn(0f, 1f)
}

/** 按 [ContentScale.Fit] 居中算图片在容器里真正占的矩形（容器与宽/高比 → 根坐标矩形）。 */
internal fun fitImageRect(container: Rect, ratio: Float): Rect {
    if (container.width <= 0f || container.height <= 0f) return container
    val safe = ratio.coerceIn(0.05f, 20f)
    val width: Float
    val height: Float
    if (container.width / container.height > safe) {
        height = container.height
        width = height * safe
    } else {
        width = container.width
        height = width / safe
    }
    val left = container.left + (container.width - width) / 2f
    val top = container.top + (container.height - height) / 2f
    return Rect(left, top, left + width, top + height)
}

/** 把页面缩放（缩放围绕全屏中心，再按 offset 平移）作用到图片实际显示的矩形上。 */
private fun applyPageZoom(base: Rect, zoom: PageZoom, pivot: Offset): Rect {
    val scale = zoom.scale
    val cx = pivot.x + (base.center.x - pivot.x) * scale + zoom.offset.x
    val cy = pivot.y + (base.center.y - pivot.y) * scale + zoom.offset.y
    val halfWidth = base.width * scale / 2f
    val halfHeight = base.height * scale / 2f
    return Rect(cx - halfWidth, cy - halfHeight, cx + halfWidth, cy + halfHeight)
}
