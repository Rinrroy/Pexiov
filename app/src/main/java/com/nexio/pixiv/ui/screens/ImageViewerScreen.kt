package com.nexio.pixiv.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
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
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.runtime.MutableState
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import coil.imageLoader
import coil.memory.MemoryCache
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.motion.OobeQuartOutEasing
import com.haooz.nexioui.motion.OobeQuartOutSoftStartEasing
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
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
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 全屏看图 / 漫画阅读。
 *
 * 阅读方向（[AppSettings.readMode]，顶栏按钮可切换并记住）：
 * - 0 侧翻：[PagerReader] 用 HorizontalPager 左右翻页；未放大时单指横滑不消费，交给 pager。
 * - 1 竖读：[VerticalReader] 纵向连续滚动，一屏接一屏，末页可滚到视口顶部对齐。
 *
 * 交互：
 * - 缩放：双击 1x ↔ 2.5x、双指捏合 1x..6x、放大后单指平移；放大期间禁用翻页与跟手退出。
 *   竖读的放大层（[ZoomOverlay]）是全屏独立层，与列表页共享同一份 [PageZoom]，捏合不松手可无缝接手。
 * - 顶栏：关闭 / 翻译（漫画）/ 保存（长按选页）/ 方向切换 / 缩略图条；底部是页码胶囊。
 *   进入时全部显示，开始滑动翻页后自动收起；单击画面可切换显隐。
 * - 跟手退出：横向阅读上下滑、竖读左右滑；图片跟手平移并缩小、黑底渐隐，松手后交给共享元素转场收回。
 *
 * 性能约定（改代码时请保持）：
 * - 本函数体内不直接读取高频变化的 mutableState（当前页、顶栏显隐、保存提示、翻译进度、放大层等），
 *   统一用 `() -> T` 延迟读取，或下沉到子 Composable 里读：翻页 / 切换显隐只重组对应子层，不重组整张看图页。
 * - 跟手位移、转场进度等逐帧变化的值只在 graphicsLayer / draw 的 lambda 内读取，只失效绘制层、不触发重组。
 * - 回传给转场宿主 [geometry] 的闭包在调用时才读最新状态；宿主只在开合动画起止时调用一次。
 *
 * @param onSwipeDismiss 手势滑走退出：走同一套共享元素收回，但曲线用 Spring。
 * @param thumbs 每页缩略图（与 [urls] 等长）；缺省时退回原图。
 * @param title 保存命名用：作品标题。
 * @param userName 保存命名用：画师名。
 * @param illustType 保存分目录用：0 插画、1 漫画、2 动图。
 * @param startTranslation 打开就直接展开漫画翻译面板（详情页的「翻译」按钮传 true）。
 * @param geometry 看图器当前页图片在根坐标里的实际显示矩形；共享元素开合转场按它对齐起止位置。
 * @param systemBarsActive 是否由本页控制系统栏（默认按顶底栏显隐切换沉浸）。
 * @param contentAlpha 共享元素转场期间内容层透明度；顶栏按钮改用 [chromeAlpha] 独立淡入淡出。
 * @param chromeAlpha 顶栏 / 底部装饰透明度，转场期间跟随开合进度淡入淡出。
 * @param onDismissDragChange 跟手退出拖动开始 / 结束：拖动期间要让底层详情页恢复绘制（背景正在变透明揭开）。
 */
@Composable
fun ImageViewerScreen(
    urls: List<String>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onSwipeDismiss: () -> Unit = onDismiss,
    startIndex: Int = 0,
    aspectRatio: Float = 0f,
    thumbs: List<String> = emptyList(),
    illustId: Long = 0L,
    title: String = "",
    userName: String = "",
    illustType: Int = 0,
    mangaTag: Boolean = false,
    startTranslation: Boolean = false,
    onPageChange: (Int) -> Unit = {},
    onOpenAi: () -> Unit = {},
    geometry: ViewerGeometry? = null,
    systemBarsActive: Boolean = true,
    contentAlpha: () -> Float = { 1f },
    chromeAlpha: () -> Float = { 1f },
    onDismissDragChange: (Boolean) -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val window = LocalWindowInfo.current

    // ── 基础派生数据 ──────────────────────────────────────────────────────────
    val pages = remember(urls) { urls.ifEmpty { listOf("") } }
    val thumbsResolved = remember(thumbs, pages) { if (thumbs.size == pages.size) thumbs else pages }
    // 单页不竖读：横向 pager 里 Fit 才是居中的；多页才按用户设置（竖读 / 侧翻）
    val vertical = pages.size > 1 && AppSettings.readMode == 1
    // 竖读占位比例：优先作品比例；多页作品每页加载后按真实比例更新到 pageRatios，避免高页被裁掉一截
    val pageRatio = if (aspectRatio > 0.05f) aspectRatio else 0.7f
    val pageRatios = remember(illustId, urls) { mutableStateMapOf<Int, Float>() }
    val onPageRatio: (Int, Float) -> Unit = { index, ratio -> pageRatios[index] = ratio }
    // 侧翻每页的缩放对象提到页级：退出时转场宿主按页读取实际显示矩形（含捏合 / 平移后的姿态）
    val pagerZooms = remember(illustId, urls) { HashMap<Int, PageZoom>() }
    val manga = (illustType == 1 || mangaTag) && urls.isNotEmpty()

    // ── 页面 / 装饰状态（只持有 State 对象并向下传递，本函数体内不读值） ──────────────
    val pagerState = rememberPagerState(
        initialPage = startIndex.coerceIn(0, pages.lastIndex),
        pageCount = { pages.size },
    )
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = startIndex.coerceIn(0, pages.lastIndex),
    )
    // 当前页：竖读取“顶部离视口顶部最近”的页（稳定，不随页高差偏向更长的那一页）；侧翻取 pager 当前页
    val currentState = remember(vertical, listState, pagerState) {
        derivedStateOf {
            if (vertical) {
                val info = listState.layoutInfo
                val viewportTop = info.viewportStartOffset
                info.visibleItemsInfo.minByOrNull { abs(it.offset - viewportTop) }?.index
                    ?: listState.firstVisibleItemIndex
            } else {
                pagerState.currentPage
            }
        }
    }
    // 顶栏 / 底部条：进入默认显示，滑动翻页后自动收起，单击画面可再唤出
    val chromeVisible = remember(illustId) { mutableStateOf(true) }
    val showThumbs = remember { mutableStateOf(false) }
    val choosePages = remember(illustId, urls) { mutableStateOf(false) }
    val saveState = remember(illustId, urls) { mutableStateOf<String?>(null) }
    val saveNotice = remember { mutableStateOf<Job?>(null) }
    // 跟手退出位移：横向阅读上下滑，竖读左右滑
    val dismissOffset = remember(illustId, urls) { mutableStateOf(Offset.Zero) }
    // 竖读放大层：目标页与共享的缩放对象合成一个状态，避免两次写入之间出现半开半关的中间态
    val zoomOverlay = remember(illustId, urls) { mutableStateOf<ZoomOverlayTarget?>(null) }
    val dismiss by rememberUpdatedState(onDismiss)
    val dismissSwipe by rememberUpdatedState(onSwipeDismiss)
    val dismissDragChange by rememberUpdatedState(onDismissDragChange)

    // ── 漫画逐页 AI 翻译（视觉模型识图译文，与小说共用引擎 / 规则 / 缓存断点） ────────────
    val language = AiSettings.resolvedTargetLang
    val rules = AiSettings.activeRules
    // 面板开合 / 暂停只跟作品走：切换语言或规则时保留
    val panel = remember(illustId, urls) { ViewerTranslationPanel(startTranslation) }
    // 缓存 / 进度 / 任务跟（作品, 语言, 规则）绑定：配置变化时整体重建并重新加载对应缓存
    val translation = remember(illustId, urls, language, rules) { ViewerTranslationSession(pages) }

    LaunchedEffect(illustId, urls, language, rules) {
        if (!manga || pages.isEmpty()) return@LaunchedEffect
        try {
            val (cache, snapshot) = withContext(Dispatchers.IO) {
                // 旧版缓存没有气泡坐标，不能直接用来嵌字：缓存键带上嵌字版本前缀
                val cache = AiTranslationCache.open(context, -illustId, language, rules, pages.map { "${MangaLettering.VERSION}:$it" })
                cache to cache.load()
            }
            if (snapshot != null) translation.progress = snapshot
            translation.store = cache
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            translation.store = null
        }
        translation.cacheReady = true
    }
    DisposableEffect(illustId, urls, language, rules) {
        onDispose { translation.job?.cancel() }
    }
    val translate: (Int?, MangaPlan?) -> Unit = { only, repair ->
        startMangaTranslation(scope, context, panel, translation, pages, rules, language, only, repair, onOpenAi)
    }

    // 按页取当前译文：在页面组合里才读翻译状态，译文更新只重组对应页，不重组整张看图页
    val letterAt: (Int) -> String? = { index ->
        if (manga && panel.visible) translation.progress.lines.getOrNull(index) else null
    }

    val goTo: (Int) -> Unit = { index ->
        val target = index.coerceIn(0, pages.lastIndex)
        scope.launch {
            if (vertical) listState.animateScrollToItem(target) else pagerState.animateScrollToPage(target)
        }
    }
    val openZoom: (Int, PageZoom) -> Unit = { index, zoom -> zoomOverlay.value = ZoomOverlayTarget(index, zoom) }
    val closeZoom: () -> Unit = {
        zoomOverlay.value?.zoom?.reset()
        zoomOverlay.value = null
    }
    val toggleChrome: () -> Unit = { chromeVisible.value = !chromeVisible.value }

    fun savePages(indices: List<Int>) {
        val added = DownloadQueue.enqueue(illustId, title, userName, illustType, pages, indices)
        saveNotice.value?.cancel()
        saveState.value = when {
            indices.none { !pages.getOrNull(it).isNullOrBlank() } -> t(R.string.no_original_image_url_available)
            DownloadQueue.errorMessage.value != null -> t(R.string.download_history_retry)
            added == 0 -> t(R.string.pages_already_queued)
            DownloadQueue.state.value.paused -> I18n.quantity(R.plurals.queue_pages, added) + " · " + t(R.string.paused)
            else -> I18n.quantity(R.plurals.queue_pages, added)
        }
        saveNotice.value = scope.launch {
            delay(2600)
            saveState.value = null
        }
    }

    // ── 把“当前实际显示的图片矩形 / 位图”回传给转场宿主 ───────────────────────────────
    // 闭包在调用时才读最新状态，宿主只在开合动画起止时调用；本页重组不重建闭包内容。
    SideEffect {
        val target = geometry ?: return@SideEffect
        target.currentImageRectProvider = { pageHint ->
            val size = window.containerSize
            if (size.width <= 0 || size.height <= 0) {
                null
            } else {
                val screen = Rect(0f, 0f, size.width.toFloat(), size.height.toFloat())
                val overlay = zoomOverlay.value
                val pageIndex = pageHint ?: currentState.value
                val baseRect = when {
                    // 竖读放大层：全屏 Fit 矩形再叠加该页共享的缩放
                    pageHint == null && overlay != null -> {
                        val base = fitImageRect(screen, pageRatios[overlay.page] ?: pageRatio)
                        applyPageZoom(base, overlay.zoom, screen.center)
                    }
                    vertical -> {
                        val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == pageIndex }
                        item?.let {
                            Rect(0f, it.offset.toFloat(), size.width.toFloat(), (it.offset + it.size).toFloat())
                        }
                    }
                    else -> {
                        val base = fitImageRect(screen, pageRatios[pageIndex] ?: pageRatio)
                        val zoom = pagerZooms[pageIndex]
                        if (pageHint == null && zoom != null) applyPageZoom(base, zoom, screen.center) else base
                    }
                }
                // 跟手拖动时图片整体平移并轻微缩小，收回起点也要跟着当前手指位置与缩放
                val offset = dismissOffset.value
                val fraction = viewerDismissFraction(offset, vertical, size)
                val scale = 1f - ViewerDismissShrink * fraction
                baseRect?.let { rect ->
                    val cx = screen.center.x + (rect.center.x - screen.center.x) * scale + offset.x
                    val cy = screen.center.y + (rect.center.y - screen.center.y) * scale + offset.y
                    val halfW = rect.width * scale / 2f
                    val halfH = rect.height * scale / 2f
                    Rect(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
                }
            }
        }
        target.currentBackdropAlphaProvider = {
            1f - viewerDismissFraction(dismissOffset.value, vertical, window.containerSize)
        }
        target.currentPageProvider = { currentState.value }
        target.isScrollingProvider = {
            if (vertical) listState.isScrollInProgress else pagerState.isScrollInProgress
        }
        target.stopScrollProvider = {
            scope.launch {
                if (vertical) {
                    listState.scrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
                } else {
                    pagerState.scrollToPage(pagerState.currentPage, pagerState.currentPageOffsetFraction)
                }
            }
        }
        target.currentBitmapProvider = {
            val idx = zoomOverlay.value?.page ?: currentState.value
            pages.getOrNull(idx)?.let { url ->
                val letter = if (manga && panel.visible) translation.progress.lines.getOrNull(idx) else null
                peekViewerPageBitmap(url, letter)
            }
        }
    }
    DisposableEffect(geometry) {
        onDispose { geometry?.detach() }
    }

    // ── 界面 ──────────────────────────────────────────────────────────────────
    ViewerPagePickerHost(
        open = { choosePages.value },
        thumbs = thumbsResolved,
        current = { currentState.value },
        onDismiss = { choosePages.value = false },
        onConfirm = { indices ->
            choosePages.value = false
            savePages(indices)
        },
    )

    ViewerSystemBarsHost(active = systemBarsActive, chromeVisible = { chromeVisible.value })

    // 自己的 Scaffold 当弹层宿主：根 Scaffold 的宿主在主层里，二级页推开后会被缩放裁切。
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { NexioPopupHost() },
    ) {
        ViewerDismissLayer(
            vertical = vertical,
            pages = pages,
            thumbs = thumbsResolved,
            listState = listState,
            pagerState = pagerState,
            pagerZooms = pagerZooms,
            current = { currentState.value },
            pageCount = pages.size,
            pageRatios = pageRatios,
            pageRatio = pageRatio,
            onPageRatio = onPageRatio,
            onToggleChrome = toggleChrome,
            onOpenZoom = openZoom,
            onDismissZoom = closeZoom,
            zoomOverlay = zoomOverlay,
            dismissOffsetState = dismissOffset,
            contentAlpha = contentAlpha,
            dismissSwipe = dismissSwipe,
            dismissDragChange = dismissDragChange,
            manga = manga,
            panel = panel,
            translation = translation,
            letterAt = letterAt,
            chromeVisible = { chromeVisible.value },
            showThumbs = { showThumbs.value },
            showTranslation = { panel.visible },
            saveState = { saveState.value },
            chromeAlpha = chromeAlpha,
            translate = translate,
            onCancel = {
                panel.paused = true
                translation.job?.cancel()
            },
            onOriginal = { panel.visible = false },
            onOpenAi = onOpenAi,
            onClose = { dismiss() },
            onToggleTranslation = {
                showThumbs.value = false
                panel.visible = !panel.visible
                if (panel.visible) panel.paused = false
            },
            onSaveCurrent = { savePages(listOf(currentState.value)) },
            onChoosePages = { choosePages.value = true },
            onToggleDirection = { AppSettings.updateReadMode(if (vertical) 0 else 1) },
            onToggleThumbs = { showThumbs.value = !showThumbs.value },
            onSelect = { index ->
                goTo(index)
                showThumbs.value = false
            },
            modifier = Modifier.fillMaxSize(),
        )
    }

    // 滑动翻页自动收起顶底栏；翻页停稳后把最终页上报给详情页
    ViewerPageEffectHost(
        vertical = vertical,
        listState = listState,
        pagerState = pagerState,
        current = { currentState.value },
        pageCount = pages.size,
        onScrolling = {
            showThumbs.value = false
            chromeVisible.value = false
        },
        onPageSettled = onPageChange,
    )
    // 漫画翻译自动触发：仅当译文面板开着且当前页未翻译、页面停稳时请求
    ViewerTranslationTrigger(
        enabled = manga,
        vertical = vertical,
        listState = listState,
        pagerState = pagerState,
        current = { currentState.value },
        panel = panel,
        translation = translation,
        onTranslate = { page -> translate(page, null) },
    )
}

/** 竖读放大层目标：页下标 + 与列表页共享的缩放对象。 */
private data class ZoomOverlayTarget(val page: Int, val zoom: PageZoom)

/** 漫画翻译面板的显隐与暂停：只跟作品走，切换翻译配置（语言 / 规则）时保留。 */
@Stable
private class ViewerTranslationPanel(startVisible: Boolean) {
    var visible by mutableStateOf(startVisible)
    var paused by mutableStateOf(false)
}

/** 与翻译配置绑定的缓存 / 进度 / 任务状态：配置或作品变化时随 remember 键整体重建。 */
@Stable
private class ViewerTranslationSession(pages: List<String>) {
    val missed = mutableStateMapOf<Int, MangaPlan?>()
    var store by mutableStateOf<TranslationStore?>(null)
    var progress by mutableStateOf(TranslationProgress(List(pages.size) { null }))
    var job by mutableStateOf<Job?>(null)
    var saved by mutableStateOf(true)
    var cacheReady by mutableStateOf(false)
    val translating: Boolean get() = job != null
}

/** 翻译自动触发用的状态快照：只有这些字段都相同才视为“不需要动”。 */
private data class TranslateTrigger(
    val moving: Boolean,
    val page: Int,
    val hasStore: Boolean,
    val hasLines: Boolean,
    val hasIssue: Boolean,
    val busy: Boolean,
)

/**
 * 发起一页（[only] 非空）或全篇（[only] 为空）翻译；[repair] 非空时只补该页缺失的对话框。
 * 翻译结果按页断点写回缓存，同一时刻只允许一个翻译任务。
 */
private fun startMangaTranslation(
    scope: CoroutineScope,
    context: Context,
    panel: ViewerTranslationPanel,
    translation: ViewerTranslationSession,
    pages: List<String>,
    rules: String,
    language: String,
    only: Int?,
    repair: MangaPlan?,
    onOpenAi: () -> Unit,
) {
    val cache = translation.store ?: return
    if (translation.job != null || (only == null && translation.progress.complete)) return
    if (!AiSettings.isReady()) {
        Toast.makeText(context, t(R.string.translation_setup_hint), Toast.LENGTH_SHORT).show()
        onOpenAi()
        return
    }
    val engine = AiSettings.snapshot()
    panel.paused = false
    val previous = translation.progress
    val before = if (only != null) {
        previous.copy(lines = previous.lines.toMutableList().apply { this[only] = null })
    } else {
        previous
    }
    translation.job = scope.launch {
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
                            Toast.makeText(context, t(R.string.translation_retry_failed), Toast.LENGTH_SHORT).show()
                        } else {
                            if (only != null && previous.lines[only] != snapshot.lines[only]) translation.missed.remove(only)
                            translation.progress = snapshot
                        }
                        translation.saved = persisted
                    }
                }
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            panel.paused = true
            Toast.makeText(context, t(R.string.translation_stopped), Toast.LENGTH_SHORT).show()
        } finally {
            translation.job = null
        }
    }
}

// ── 子层：只在自己的组合作用域里读对应状态，避免牵动整张看图页重组 ─────────────────────

/** 系统栏显隐：沉浸式跟随顶底栏显隐切换，图标固定浅色。 */
@Composable
private fun ViewerSystemBarsHost(active: Boolean, chromeVisible: () -> Boolean) {
    if (active) ArtworkSystemBars(lightStatusIcons = true, immersive = !chromeVisible())
}

/** 翻页副作用：开始滑动时收起顶底栏；翻页停稳后把最终页上报给详情页。 */
@Composable
private fun ViewerPageEffectHost(
    vertical: Boolean,
    listState: LazyListState,
    pagerState: PagerState,
    current: () -> Int,
    pageCount: Int,
    onScrolling: () -> Unit,
    onPageSettled: (Int) -> Unit,
) {
    val scrollingCallback by rememberUpdatedState(onScrolling)
    val reportPage by rememberUpdatedState(onPageSettled)
    // 用户开始滑动翻页 / 竖读滚动后自动收起顶底栏（随之隐藏状态栏）；单击画面可再唤出。
    LaunchedEffect(vertical, listState, pagerState) {
        snapshotFlow {
            if (vertical) listState.isScrollInProgress else pagerState.isScrollInProgress
        }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (scrolling) scrollingCallback()
            }
    }
    // 快速滚动时 page 会连续跨过多页：等滚动停下再上报最终页，避免详情页底下跟随的 Pager 每跨一页都联动布局。
    // 滑动状态与页码都在 snapshotFlow 里读，横滑跨页不会重组本节点、也不会反复重启 effect。
    LaunchedEffect(vertical, listState, pagerState) {
        var lastReported = -1
        snapshotFlow {
            val moving = if (vertical) listState.isScrollInProgress else pagerState.isScrollInProgress
            if (moving) -1 else current()
        }
            .distinctUntilChanged()
            .collect { page ->
                if (page >= 0 && page in 0 until pageCount && page != lastReported) {
                    lastReported = page
                    reportPage(page)
                }
            }
    }
}

/** 翻译自动触发：页面停稳、译文面板开着且当前页还没有译文时自动请求。 */
@Composable
private fun ViewerTranslationTrigger(
    enabled: Boolean,
    vertical: Boolean,
    listState: LazyListState,
    pagerState: PagerState,
    current: () -> Int,
    panel: ViewerTranslationPanel,
    translation: ViewerTranslationSession,
    onTranslate: (Int) -> Unit,
) {
    val requestTranslate by rememberUpdatedState(onTranslate)
    // 仅在翻页停稳后请求；若上一页仍在翻译，完成后继续处理当前页。
    // 滚动状态与进度都在 snapshotFlow 内读取：避免 isScrollInProgress 每帧翻转触发重组。
    LaunchedEffect(panel.visible, vertical, translation.cacheReady, enabled, panel.paused, AiSettings.profile) {
        snapshotFlow {
            val movingNow = if (vertical) listState.isScrollInProgress else pagerState.isScrollInProgress
            val page = current()
            TranslateTrigger(
                moving = movingNow,
                page = page,
                hasStore = translation.store != null,
                hasLines = translation.progress.lines.getOrNull(page) != null,
                hasIssue = page in translation.progress.issues,
                busy = translation.job != null,
            )
        }
            .distinctUntilChanged()
            .collectLatest { trigger ->
                if (panel.visible && enabled && translation.cacheReady && trigger.hasStore && !trigger.moving &&
                    !panel.paused && !trigger.busy && !trigger.hasLines && !trigger.hasIssue && AiSettings.isReady()
                ) {
                    // collectLatest 会在滚动开始 / 翻页 / 条件变化时自动取消上次 delay，杜绝滑动中误触发。
                    delay(180)
                    val stillMoving = if (vertical) listState.isScrollInProgress else pagerState.isScrollInProgress
                    if (!stillMoving && current() == trigger.page && translation.progress.lines.getOrNull(trigger.page) == null &&
                        trigger.page !in translation.progress.issues && translation.job == null
                    ) {
                        requestTranslate(trigger.page)
                    }
                }
            }
    }
}

/** 竖读放大层：只在放大目标非空时组合 [ZoomOverlay] 并接管返回键。 */
@Composable
private fun ViewerZoomOverlayLayer(
    overlay: () -> ZoomOverlayTarget?,
    pages: List<String>,
    thumbs: List<String>,
    letterAt: (Int) -> String?,
    ratios: Map<Int, Float>,
    pageRatio: Float,
    onMissed: (Int, MangaPlan?) -> Unit,
    onPageRatio: (Int, Float) -> Unit,
    onDismiss: () -> Unit,
    onToggleChrome: () -> Unit,
    contentAlpha: () -> Float,
) {
    val target = overlay() ?: return
    val pageIndex = target.page
    val url = pages.getOrNull(pageIndex) ?: return
    ZoomOverlay(
        url = url,
        thumbUrl = thumbs.getOrNull(pageIndex),
        description = "${pageIndex + 1} / ${pages.size}",
        lettering = letterAt(pageIndex),
        ratio = ratios[pageIndex] ?: pageRatio,
        zoom = target.zoom,
        onMissed = { onMissed(pageIndex, it) },
        onPageSize = { w, h -> if (w > 0 && h > 0) onPageRatio(pageIndex, w.toFloat() / h) },
        onDismiss = onDismiss,
        onTap = onToggleChrome,
        modifier = Modifier.graphicsLayer { alpha = contentAlpha() },
    )
    BackHandler(onBack = onDismiss)
}

/** 顶栏：关闭 / 翻译 / 保存（长按选页）/ 方向切换 / 缩略图条开关。 */
@Composable
private fun ViewerTopBarLayer(
    visible: () -> Boolean,
    manga: Boolean,
    showTranslation: () -> Boolean,
    showThumbs: () -> Boolean,
    vertical: Boolean,
    pageCount: Int,
    chromeAlpha: () -> Float,
    onClose: () -> Unit,
    onToggleTranslation: () -> Unit,
    onSaveCurrent: () -> Unit,
    onChoosePages: () -> Unit,
    onToggleDirection: () -> Unit,
    onToggleThumbs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible(),
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.graphicsLayer { alpha = chromeAlpha() },
    ) {
        val translationOn = showTranslation()
        val thumbsOn = showThumbs()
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
                onClick = onClose,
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
                        onClick = onToggleTranslation,
                        iconTint = if (translationOn) Color(0xFF8AB4FF) else Color.White,
                    )
                }
                ViewerTopBarAction(
                    icon = PexiovIcons.Downloads,
                    description = t(R.string.save),
                    onClick = onSaveCurrent,
                    onLongClick = if (pageCount > 1) onChoosePages else null,
                )
                if (pageCount > 1) {
                    ViewerTopBarAction(
                        icon = if (vertical) PexiovIcons.SwapHoriz else PexiovIcons.SwapVert,
                        description = if (vertical) t(R.string.page_horizontally) else t(R.string.read_vertically),
                        onClick = onToggleDirection,
                    )
                }
                if (pageCount > 1) {
                    ViewerTopBarAction(
                        icon = PexiovIcons.GridView,
                        description = if (thumbsOn) t(R.string.hide_thumbnails) else t(R.string.show_thumbnails),
                        onClick = onToggleThumbs,
                    )
                }
            }
        }
    }
}

/** 缩略图条：底部一排小图，点哪页跳哪页，当前页带白色描边。 */
@Composable
private fun ViewerThumbnailStripLayer(
    visible: () -> Boolean,
    thumbs: List<String>,
    current: () -> Int,
    contentAlpha: () -> Float,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible(),
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier.graphicsLayer { alpha = contentAlpha() },
    ) {
        Column {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .navigationBarsPadding()
                    .padding(vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                itemsIndexed(thumbs) { index, url ->
                    val selected = index == current()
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
                            .clickable { onSelect(index) },
                    )
                }
            }
        }
    }
}

/** 译文工具栏：漫画 + 译文开启 + 顶栏可见 + 没开缩略图条 + 没有保存提示 时才显示。 */
@Composable
private fun ViewerMangaToolbarLayer(
    enabled: Boolean,
    panel: ViewerTranslationPanel,
    translation: ViewerTranslationSession,
    current: () -> Int,
    chromeVisible: () -> Boolean,
    showThumbs: () -> Boolean,
    saveState: () -> String?,
    chromeAlpha: () -> Float,
    translate: (Int?, MangaPlan?) -> Unit,
    onCancel: () -> Unit,
    onOriginal: () -> Unit,
    onOpenAi: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!enabled || !panel.visible || !chromeVisible() || showThumbs() || saveState() != null) return
    val page = current()
    MangaToolbar(
        current = page,
        progress = translation.progress,
        ready = translation.cacheReady,
        available = translation.store != null,
        translating = translation.translating,
        saved = translation.saved,
        plan = translation.missed[page],
        rendering = page !in translation.missed,
        onTranslate = { only -> translate(only, null) },
        onRepair = { translate(page, translation.missed[page]) },
        onCancel = onCancel,
        onOriginal = onOriginal,
        onOpenAi = onOpenAi,
        modifier = modifier.graphicsLayer { alpha = chromeAlpha() },
    )
}

/** 底部状态胶囊：保存提示优先；否则显示“当前页 / 总页数 + 方向”，顶栏被隐藏或开缩略图条 / 译文栏时让位。 */
@Composable
private fun ViewerBottomStatusLayer(
    pageCount: Int,
    vertical: Boolean,
    current: () -> Int,
    saveState: () -> String?,
    chromeVisible: () -> Boolean,
    showThumbs: () -> Boolean,
    showTranslation: () -> Boolean,
    chromeAlpha: () -> Float,
    modifier: Modifier = Modifier,
) {
    val saved = saveState()
    // 隐藏态先早退：横滑翻页时没必要因为 current() 变化重组这个节点。
    if (saved == null && !(chromeVisible() && !showTranslation() && !showThumbs())) return
    val text = saved ?: if (pageCount <= 1) {
        null
    } else {
        "${current() + 1} / $pageCount" + if (vertical) t(R.string.vertical) else t(R.string.swipe)
    }
    if (text == null) return
    Text(
        text = text,
        color = Color.White.copy(alpha = 0.92f),
        fontSize = 13.sp,
        modifier = modifier
            .graphicsLayer { alpha = chromeAlpha() }
            .navigationBarsPadding()
            .padding(bottom = 24.dp)
            .clip(ContinuousCapsule)
            .background(Color.Black.copy(alpha = 0.42f))
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

/** 跟手退出层：直接读写父级下传的拖拽位移 / 放大层状态，位移只在绘制与手势阶段读取，拖拽不牵动父级重组。 */
@Composable
private fun ViewerDismissLayer(
    vertical: Boolean,
    pages: List<String>,
    thumbs: List<String>,
    listState: LazyListState,
    pagerState: PagerState,
    pagerZooms: HashMap<Int, PageZoom>,
    current: () -> Int,
    pageCount: Int,
    pageRatios: Map<Int, Float>,
    pageRatio: Float,
    onPageRatio: (Int, Float) -> Unit,
    onToggleChrome: () -> Unit,
    onOpenZoom: (Int, PageZoom) -> Unit,
    onDismissZoom: () -> Unit,
    zoomOverlay: MutableState<ZoomOverlayTarget?>,
    dismissOffsetState: MutableState<Offset>,
    contentAlpha: () -> Float,
    dismissSwipe: () -> Unit,
    dismissDragChange: (Boolean) -> Unit,
    manga: Boolean,
    panel: ViewerTranslationPanel,
    translation: ViewerTranslationSession,
    letterAt: (Int) -> String?,
    chromeVisible: () -> Boolean,
    showThumbs: () -> Boolean,
    showTranslation: () -> Boolean,
    saveState: () -> String?,
    onClose: () -> Unit,
    onToggleTranslation: () -> Unit,
    onChoosePages: () -> Unit,
    onToggleDirection: () -> Unit,
    onToggleThumbs: () -> Unit,
    onSaveCurrent: () -> Unit,
    onSelect: (Int) -> Unit,
    chromeAlpha: () -> Float,
    translate: (Int?, MangaPlan?) -> Unit,
    onCancel: () -> Unit,
    onOriginal: () -> Unit,
    onOpenAi: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var dismissOffset by dismissOffsetState
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { viewportSize = it },
    ) {
        // 黑底随滑动距离逐渐变淡，露出下面的详情页；不跟着图片一起缩放 / 平移
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = (1f - viewerDismissFraction(dismissOffset, vertical, viewportSize))
                        .coerceIn(0f, 1f) * contentAlpha()
                }
                .background(Color.Black),
        )
        // 跟手退出层：横向阅读上下滑、竖读左右滑；释放后交给共享元素收回（Spring 曲线）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val fraction = viewerDismissFraction(dismissOffset, vertical, viewportSize)
                    val scale = 1f - ViewerDismissShrink * fraction
                    alpha = contentAlpha()
                    scaleX = scale
                    scaleY = scale
                    translationX = dismissOffset.x
                    translationY = dismissOffset.y
                }
                .pointerInput(vertical, pages) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        // 放大状态下禁用跟手退出：竖读看放大层是否开着，侧翻看当前页是否已放大
                        val blockedByZoom = if (vertical) {
                            zoomOverlay.value != null
                        } else {
                            pagerZooms[current()]?.zoomed == true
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
                        var raw = slop.position - down.position
                        dismissOffset = viewerDismissOffset(raw, vertical)
                        dismissDragChange(true)
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == slop.id } ?: break
                                if (!change.pressed) break
                                raw += change.positionChange()
                                dismissOffset = viewerDismissOffset(raw, vertical)
                                change.consume()
                            }
                        } finally {
                            dismissDragChange(false)
                        }
                        dismissSwipe()
                    }
                },
        ) {
            if (vertical) {
                VerticalReader(
                    pages = pages,
                    thumbs = thumbs,
                    listState = listState,
                    isPageActive = { index -> index == current() },
                    letterAt = letterAt,
                    ratios = pageRatios,
                    pageRatio = pageRatio,
                    onRatio = onPageRatio,
                    onMissed = { index, plan -> translation.missed[index] = plan },
                    onToggleChrome = onToggleChrome,
                    onOpenZoom = { index, zoom -> onOpenZoom(index, zoom) },
                    onDismissZoom = onDismissZoom,
                )
            } else {
                PagerReader(
                    pages = pages,
                    thumbs = thumbs,
                    pagerState = pagerState,
                    letterAt = letterAt,
                    ratios = pageRatios,
                    pageRatio = pageRatio,
                    pageZooms = pagerZooms,
                    onRatio = onPageRatio,
                    onMissed = { page, plan -> translation.missed[page] = plan },
                    onToggleChrome = onToggleChrome,
                )
            }

            // 竖读放大层：全屏显示当前页，双指捏合 / 双击缩小到 1x 即收起
            ViewerZoomOverlayLayer(
                overlay = { zoomOverlay.value },
                pages = pages,
                thumbs = thumbs,
                letterAt = letterAt,
                ratios = pageRatios,
                pageRatio = pageRatio,
                onMissed = { index, plan -> translation.missed[index] = plan },
                onPageRatio = onPageRatio,
                onDismiss = onDismissZoom,
                onToggleChrome = onToggleChrome,
                contentAlpha = contentAlpha,
            )

            // 顶栏
            ViewerTopBarLayer(
                visible = chromeVisible,
                manga = manga,
                showTranslation = showTranslation,
                showThumbs = showThumbs,
                vertical = vertical,
                pageCount = pageCount,
                chromeAlpha = chromeAlpha,
                onClose = onClose,
                onToggleTranslation = onToggleTranslation,
                onSaveCurrent = onSaveCurrent,
                onChoosePages = onChoosePages,
                onToggleDirection = onToggleDirection,
                onToggleThumbs = onToggleThumbs,
                modifier = Modifier.align(Alignment.TopCenter),
            )

            // 缩略图条：点哪页跳哪页
            ViewerThumbnailStripLayer(
                visible = { chromeVisible() && showThumbs() && pageCount > 1 },
                thumbs = thumbs,
                current = { current() },
                contentAlpha = contentAlpha,
                onSelect = onSelect,
                modifier = Modifier.align(Alignment.BottomCenter),
            )

            // 译文工具栏跟随图片，轻点画面可单独隐藏工具栏
            ViewerMangaToolbarLayer(
                enabled = manga,
                panel = panel,
                translation = translation,
                current = { current() },
                chromeVisible = chromeVisible,
                showThumbs = showThumbs,
                saveState = saveState,
                chromeAlpha = chromeAlpha,
                translate = translate,
                onCancel = onCancel,
                onOriginal = onOriginal,
                onOpenAi = onOpenAi,
                modifier = Modifier.align(Alignment.BottomCenter),
            )

            // 底部状态：保存进度优先，其次页码 + 方向
            ViewerBottomStatusLayer(
                pageCount = pageCount,
                vertical = vertical,
                current = { current() },
                saveState = saveState,
                chromeVisible = chromeVisible,
                showThumbs = showThumbs,
                showTranslation = showTranslation,
                chromeAlpha = chromeAlpha,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/** 选页下载弹窗宿主：只在选择器打开时组合 Dialog，避免状态值把关闭态也牵进父级重组。 */
@Composable
private fun ViewerPagePickerHost(
    open: () -> Boolean,
    thumbs: List<String>,
    current: () -> Int,
    onDismiss: () -> Unit,
    onConfirm: (List<Int>) -> Unit,
) {
    if (!open()) return
    DownloadPagePicker(
        thumbs = thumbs,
        current = current(),
        onDismiss = onDismiss,
        onConfirm = onConfirm,
    )
}

/** 顶栏圆钮：与详情页未滚过封面时的顶栏按钮同尺寸（42dp 圆钮 / 24dp 图标 / 34% 黑底）。 */
@Composable
private fun ViewerTopBarAction(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    iconTint: Color = Color.White,
    iconSize: Dp = 24.dp,
    onLongClick: (() -> Unit)? = null,
    performHapticFeedback: Boolean = true,
) {
    val scrim = Color.Black.copy(alpha = 0.34f)
    // 42dp 黑底圆钮 + 图标，不挂玻璃材质；避免每个顶栏按钮各自创建一套玻璃图层。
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

// ── 选页下载 ────────────────────────────────────────────────────────────────────

private val ViewerThumbnailShape = ContinuousRoundedRectangle(6.dp)
private val ViewerPickerItemShape = ContinuousRoundedRectangle(10.dp)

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
                        val accent = NexioTheme.colorScheme.primary
                        Box(
                            Modifier
                                .aspectRatio(0.8f)
                                .clip(ViewerPickerItemShape)
                                .background(NexioTheme.colorScheme.surfaceVariant)
                                .then(if (checked) Modifier.continuousBorder(3.dp, accent, ViewerPickerItemShape) else Modifier)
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

// ── 阅读页：竖读列表 / 侧翻 pager / 放大层 ───────────────────────────────────────

/**
 * 竖读：纵向连续滚动，每页按自己的真实比例占位。
 *
 * 每页两个手势节点：
 * - 双指捏合：列表页自己接管成一份 [PageZoom]，同时弹全屏放大层 [ZoomOverlay]；
 *   手势不松手就继续缩放到放大层里，衔接到列表页与 Fit 放大层之间的初始倍率（[fillWidthAnchor]），和侧翻一样无极缩放。
 * - 单击 / 双击：单击切换顶栏，双击直接放大到 2.5x 并打开放大层。
 *
 * @param letterAt 按页取当前译文（嵌字结果）；延迟读取，避免翻译进度更新时重组整个列表。
 */
@Composable
internal fun VerticalReader(
    pages: List<String>,
    thumbs: List<String>,
    listState: LazyListState,
    isPageActive: (Int) -> Boolean,
    letterAt: (Int) -> String?,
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
    val scope = rememberCoroutineScope()
    val window = LocalWindowInfo.current.containerSize
    // 末尾留出“视口高度 - 最后一页高度”的空白，让最后一页也能滚到顶部对齐；
    // 否则 LazyColumn 会把最后一项夹在屏幕底部，初始滚动位置和展开目标矩形都会偏。
    val lastRatio = (ratios[pages.lastIndex] ?: pageRatio).coerceIn(0.05f, 20f)
    val lastHeight = if (window.width > 0 && lastRatio > 0f) window.width / lastRatio else 0f
    val trailing = (window.height - lastHeight).coerceAtLeast(0f)
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(pages, key = { index, url -> "$index:$url" }) { index, url ->
            val ratio = ratios[index] ?: pageRatio
            // 每页一份缩放：放大层与列表页共享，收起后 reset，下次再开还是 1x
            val zoom = remember(index, url) { PageZoom() }
            zoom.ratio = ratio
            // 列表里是 FillWidth（满宽），放大层是 Fit；捏合开始时先垫到两者的比例，画面不跳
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
                    .pointerInput(index, zoom, pages.size) {
                        detectViewerTaps(
                            isZoomed = { false },
                            hasPrev = { index > 0 },
                            hasNext = { index < pages.lastIndex },
                            onPrev = { scope.launch { listState.animateScrollToItem(index - 1) } },
                            onNext = { scope.launch { listState.animateScrollToItem(index + 1) } },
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
                    lettering = letterAt(index),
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
        if (trailing > 0.5f) {
            item(key = "__vertical_end_spacer") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(with(LocalDensity.current) { trailing.toDp() }),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = t(R.string.viewer_end_of_pages),
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 14.sp,
                    )
                }
            }
        }
    }
}

/**
 * 竖读放大层：全屏、Fit，与列表页共用同一份 [PageZoom]。
 * 缩回 1x（双击 / 捏合）或按返回键收起；放大层不参与跟手退出。
 */
@Composable
internal fun ZoomOverlay(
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
    modifier: Modifier = Modifier,
) {
    zoom.ratio = ratio
    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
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

/**
 * 侧翻：HorizontalPager 左右翻页，每页各自一份 [PageZoom]。
 * 放大时只有当前页缩放（[ZoomablePage] 消费手势）且禁止翻页；翻页停稳后把非当前页的缩放收回。
 */
@Composable
internal fun PagerReader(
    pages: List<String>,
    thumbs: List<String>,
    pagerState: PagerState,
    letterAt: (Int) -> String?,
    ratios: Map<Int, Float>,
    pageRatio: Float,
    pageZooms: HashMap<Int, PageZoom>,
    onRatio: (Int, Float) -> Unit,
    onMissed: (Int, MangaPlan?) -> Unit,
    onToggleChrome: () -> Unit,
) {
    var zoomed by remember { mutableStateOf(false) }

    // 停稳换页才把非当前页缩放收回；预组合邻页的 PageZoom 对象本身不因翻页重建。
    // settledPage 在 snapshotFlow 里读：避免每次停稳都重组整个 PagerReader。
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { settled ->
            zoomed = false
            pageZooms.forEach { (i, z) -> if (i != settled) z.reset() }
        }
    }

    val missedCallback = rememberUpdatedState(onMissed)
    val ratioCallback = rememberUpdatedState(onRatio)
    val toggleCallback = rememberUpdatedState(onToggleChrome)
    val scope = rememberCoroutineScope()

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
        // 比例在 snapshotFlow 里写进 PageZoom，不在组合期读 ratios：邻页加载完上报尺寸时不会让当前页跟着重组。
        LaunchedEffect(index, ratios, pageRatio) {
            snapshotFlow { ratios[index] ?: pageRatio }.collect { zoom.ratio = it }
        }
        // 页面级回调按 index 记住，PagerReader 因缩放状态重组时不会连带给预组合邻页换参重组。
        val isPageActive = remember(index, pagerState) {
            { !pagerState.isScrollInProgress && index == pagerState.settledPage }
        }
        val isPagerScrolling = remember(pagerState) { { pagerState.isScrollInProgress } }
        val onMissedPage = remember(index) { { plan: MangaPlan? -> missedCallback.value(index, plan) } }
        val onPageSize = remember(index) {
            { w: Int, h: Int -> if (w > 0 && h > 0) ratioCallback.value(index, w.toFloat() / h) }
        }
        val onTapPage = remember(index) { { toggleCallback.value() } }
        val onPrevPage = remember(index, pagerState) {
            if (index > 0) {
                {
                    scope.launch { pagerState.animateScrollToPage(index - 1, animationSpec = pageTapTween) }
                    Unit
                }
            } else {
                null
            }
        }
        val onNextPage = remember(index, pagerState) {
            if (index < pages.lastIndex) {
                {
                    scope.launch { pagerState.animateScrollToPage(index + 1, animationSpec = pageTapTween) }
                    Unit
                }
            } else {
                null
            }
        }
        val onZoomedChange = remember(index) {
            { value: Boolean -> if (index == pagerState.currentPage) zoomed = value }
        }
        ZoomablePage(
            zoom = zoom,
            onTap = onTapPage,
            onZoomedChange = onZoomedChange,
            onPrev = onPrevPage,
            onNext = onNextPage,
            modifier = Modifier.fillMaxSize(),
        ) {
            MangaPageImage(
                url = pages[index],
                description = "${index + 1} / ${pages.size}",
                lettering = letterAt(index),
                isActive = isPageActive,
                isScrolling = isPagerScrolling,
                onMissed = onMissedPage,
                onPageSize = onPageSize,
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
 * 单页缩放状态：scale 1x..6x，位移按当前视口里图片实际占的区域夹住（Fit / FillWidth 都算），
 * 放大后拖到头也只会停在图边，不会露出邻页或黑边。
 *
 * 不进组合：scale / offset 是 Compose 状态，供 graphicsLayer 与捏合手势直接读写；
 * ratio / viewport 只在夹取时用，更新它们不触发重组。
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
    /** 单击左右边缘翻页；为空表示没有上一页 / 下一页，点按仍切换顶栏。 */
    onPrev: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val reportZoom by rememberUpdatedState(onZoomedChange)
    val reportTap by rememberUpdatedState(onTap)
    val reportPrev by rememberUpdatedState(onPrev)
    val reportNext by rememberUpdatedState(onNext)
    val canPrev = onPrev != null
    val canNext = onNext != null
    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { zoom.setViewport(it) }
            .pointerInput(zoom) {
                awaitEachGesture {
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.count { it.pressed }
                        if (pressed > 1 || zoom.zoomed) {
                            val factor = event.calculateZoom()
                            val pan = event.calculatePan()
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
            .pointerInput(zoom, canPrev, canNext) {
                detectViewerTaps(
                    isZoomed = { zoom.zoomed },
                    hasPrev = { canPrev },
                    hasNext = { canNext },
                    onPrev = { reportPrev?.invoke() },
                    onNext = { reportNext?.invoke() },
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

// ── 缩放 / 转场的几何计算（纯函数，单测直接覆盖） ─────────────────────────────

/** 点按翻页的短动画：默认弹簧偏慢，点按翻页 180ms 就到位。 */
private val pageTapTween = tween<Float>(180)

/**
 * 看图器单击手势：未放大时点两侧立即翻页（不等双击判定，点按零延迟）；
 * 点中间或放大中任意位置时等双击超时——双击交给 [onDoubleTap]，单击才 [onTap] 切顶栏。
 */
internal suspend fun PointerInputScope.detectViewerTaps(
    isZoomed: () -> Boolean,
    hasPrev: () -> Boolean,
    hasNext: () -> Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        // 按下后手指滑走（拖拽 \/ 滑动翻页）不算单击
        val up = waitForUpOrCancellation() ?: return@awaitEachGesture
        val zone = if (isZoomed()) {
            ViewerTapZone.CHROME
        } else {
            viewerTapZone(up.position.x, size.width.toFloat(), hasPrev(), hasNext())
        }
        when (zone) {
            ViewerTapZone.PREV -> onPrev()
            ViewerTapZone.NEXT -> onNext()
            ViewerTapZone.CHROME -> {
                val second = withTimeoutOrNull(viewConfiguration.doubleTapTimeoutMillis) {
                    awaitFirstDown(requireUnconsumed = false)
                }
                if (second == null) {
                    onTap()
                } else {
                    waitForUpOrCancellation()
                    onDoubleTap()
                }
            }
        }
    }
}

/** 看图器单击落点分区：两侧各三成翻页，中间四成切换顶栏。 */
internal enum class ViewerTapZone { PREV, CHROME, NEXT }

/**
 * 单击位置落在哪一区；没有上一页 / 下一页时对应一侧退回切顶栏，避免点了没反应。
 *
 * @param x 相对页面左边的点击横坐标
 * @param width 页面宽度，<=0 时按切顶栏处理
 */
internal fun viewerTapZone(x: Float, width: Float, hasPrev: Boolean, hasNext: Boolean): ViewerTapZone {
    if (width <= 0f) return ViewerTapZone.CHROME
    val ratio = x / width
    return when {
        ratio < 0.3f && hasPrev -> ViewerTapZone.PREV
        ratio > 0.7f && hasNext -> ViewerTapZone.NEXT
        else -> ViewerTapZone.CHROME
    }
}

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

/** 按 [ContentScale.Fit] 居中算图片在容器里真正占的矩形（容器与宽/高比 → 同一坐标系的矩形）。 */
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

/** 按 [ContentScale.Crop] 铺满容器时，完整图片对应的虚拟矩形（居中且至少覆盖容器）。 */
internal fun coverImageRect(container: Rect, ratio: Float): Rect {
    if (container.width <= 0f || container.height <= 0f) return container
    val safe = ratio.coerceIn(0.05f, 20f)
    val width: Float
    val height: Float
    if (container.width / container.height > safe) {
        width = container.width
        height = width / safe
    } else {
        height = container.height
        width = height * safe
    }
    val left = container.left + (container.width - width) / 2f
    val top = container.top + (container.height - height) / 2f
    return Rect(left, top, left + width, top + height)
}

/** 把页面缩放（缩放围绕全屏中心，再按 offset 平移）作用到图片实际显示的矩形上。 */
internal fun applyPageZoom(base: Rect, zoom: PageZoom, pivot: Offset): Rect {
    val scale = zoom.scale
    val cx = pivot.x + (base.center.x - pivot.x) * scale + zoom.offset.x
    val cy = pivot.y + (base.center.y - pivot.y) * scale + zoom.offset.y
    val halfWidth = base.width * scale / 2f
    val halfHeight = base.height * scale / 2f
    return Rect(cx - halfWidth, cy - halfHeight, cx + halfWidth, cy + halfHeight)
}

/** 跟手退出进度对应的图片缩小量：最多缩到 74%，黑底同步淡出到透明。 */
internal const val ViewerDismissShrink = 0.26f

/** 跟手退出时非退出轴的位移阻力：横向阅读允许左右滑、竖读允许上下滑，但只跟手一小段。 */
private const val ViewerDismissCrossResistance = 0.32f

/** 退出轴完整跟手，非退出轴保留跟手位移但叠加阻力。 */
internal fun viewerDismissOffset(raw: Offset, vertical: Boolean): Offset {
    val cross = (if (vertical) raw.y else raw.x) * ViewerDismissCrossResistance
    return if (vertical) Offset(raw.x, cross) else Offset(cross, raw.y)
}

/** 滑动退出进度：横向阅读按上下位移 / 视口高，竖读按左右位移 / 视口宽，夹在 0..1。 */
internal fun viewerDismissFraction(offset: Offset, vertical: Boolean, size: IntSize): Float {
    if (size.width <= 0 || size.height <= 0) return 0f
    val axis = if (vertical) offset.x else offset.y
    val extent = (if (vertical) size.width else size.height).toFloat()
    return (abs(axis) / extent).coerceIn(0f, 1f)
}

// ── 看图器请求与共享元素转场宿主 ──────────────────────────────────────────────────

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

/** 打开的起始图片矩形（根坐标）。[imageRect] 为完整图片虚拟矩形（Crop 起点会比可见容器大），缺省与 [rect] 一致。 */
@Immutable
data class ViewerOrigin(
    val rect: Rect,
    val cornerRadiusPx: Float = 0f,
    val imageRect: Rect? = null,
)

/**
 * 详情页主图位置登记表：每页主图容器在布局时记下根坐标矩形，点击进入看图器时按该页宽高比
 * 算出图片真正绘制出来的位置（ContentScale.Fit 居中），作为共享元素动画的起点。
 */
@Stable
class ViewerOriginResolver {
    private val containers = HashMap<Int, Rect>()
    internal var ratioProvider: (Int) -> Float = { 0f }

    /** 来源图片是否按 Crop 铺满容器（头像 / 头图 / 工作台照片）。 */
    internal var cropProvider: (Int) -> Boolean = { false }

    /** 来源图片容器的圆角（px），用于共享元素开合时从圆角 / 圆形过渡到直角。 */
    internal var cornerRadiusProvider: (Int) -> Float = { 0f }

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
        val cornerRadius = cornerRadiusProvider(page)
        return if (cropProvider(page)) {
            ViewerOrigin(
                rect = container,
                cornerRadiusPx = cornerRadius,
                imageRect = coverImageRect(container, ratio),
            )
        } else {
            ViewerOrigin(fitImageRect(container, ratio), cornerRadiusPx = cornerRadius)
        }
    }
}

/** 看图页把自己当前实际显示的图片矩形回传给转场宿主（只在开合动画起止时读取一次）。 */
@Stable
class ViewerGeometry {
    internal var currentImageRectProvider: ((Int?) -> Rect?)? = null
    internal var currentBitmapProvider: (() -> Bitmap?)? = null
    internal var currentBackdropAlphaProvider: (() -> Float)? = null
    internal var currentPageProvider: (() -> Int)? = null
    internal var isScrollingProvider: (() -> Boolean)? = null
    internal var stopScrollProvider: (() -> Unit)? = null

    // 同一张源位图复用同一个 ImageBitmap 包装：转场层把结果当 remember 的 key，反复包装会白重建一次图像节点。
    private var bitmapSource: Bitmap? = null
    private var bitmapWrapper: ImageBitmap? = null

    /** [pageHint] 不为空时读取指定页的显示矩形（展开动画要的是点击页，而不是竖读列表里“当前最可见页”）。 */
    fun currentImageRect(pageHint: Int? = null): Rect? = currentImageRectProvider?.invoke(pageHint)

    fun currentPage(): Int = currentPageProvider?.invoke() ?: 0

    fun isScrolling(): Boolean = isScrollingProvider?.invoke() ?: false

    fun stopScroll() {
        stopScrollProvider?.invoke()
    }

    fun currentBitmap(): ImageBitmap? {
        val source = currentBitmapProvider?.invoke() ?: return null
        if (source !== bitmapSource) {
            bitmapSource = source
            bitmapWrapper = source.asImageBitmap()
        }
        return bitmapWrapper
    }

    /** 跟手退出拖动期间黑底被逐渐揭开后的不透明度，收回转场从这里接着淡出，避免黑底闪一下。 */
    fun currentBackdropAlpha(): Float = currentBackdropAlphaProvider?.invoke() ?: 1f

    internal fun detach() {
        currentImageRectProvider = null
        currentBitmapProvider = null
        currentBackdropAlphaProvider = null
        currentPageProvider = null
        isScrollingProvider = null
        stopScrollProvider = null
        bitmapSource = null
        bitmapWrapper = null
    }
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

    /** 看图器完全落定并盖住整屏时为 true：详情页底层可跳过绘制，避免每帧叠画整张详情页。 */
    var detailCovered by mutableStateOf(false)
        private set

    /** 退出拖动 / 收回转场期间为 true：详情页主图恢复显示，避免背景空白；打开阶段仍隐藏。 */
    var backdropRevealed by mutableStateOf(false)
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

    internal fun setDetailCovered(covered: Boolean) {
        detailCovered = covered
    }

    internal fun setBackdropRevealed(revealed: Boolean) {
        backdropRevealed = revealed
    }

    internal fun clear(target: ViewerSession?) {
        if (session === target) {
            session = null
            detailCovered = false
            backdropRevealed = false
        }
    }
}

private enum class ViewerPhase { Opening, Open, Closing }

private const val ViewerOpenMillis = 380
private const val ViewerCloseMillis = 300
private const val ViewerFadeMillis = 180
private val ViewerOpenEasing = OobeQuartOutSoftStartEasing
private val ViewerCloseEasing = OobeQuartOutEasing

/** 展开 / 收起两条动画协程的句柄。不放进 State：写入不需要触发重组。 */
private class ViewerTransitionJobs {
    var open: Job? = null
    var close: Job? = null
}

/**
 * 看图器浮层：压在详情页之上（仍属于详情页所在页面层，所以再压 AI 设置页时自然被上层盖住）。
 *
 * 打开 / 关闭都不是路由转场：动画层只拿当前页图片，从点击的原图矩形连续缩放到看图器里
 * 实际显示图片的矩形，黑底随进度压暗 / 揭开详情页，落定后换成真正的看图器内容。
 *
 * 性能约定：传给 [ImageViewerScreen] 的回调与透明度提供器在整个会话内保持稳定（remember / rememberUpdatedState），
 * 宿主因转场状态重组时不会连带重组整张看图页；转场进度只在图层 / 绘制 lambda 里读，逐帧动画不触发重组。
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
    // 动画进度 0 = 位于原图位置（黑底透明），1 = 位于看图器实际显示位置（全黑底）
    val progress = remember(session.id) { Animatable(0f) }
    var phase by remember(session.id) { mutableStateOf(ViewerPhase.Opening) }
    // 跟手拖动退出时背景正在变透明露出详情页，此时必须立即恢复详情页绘制，不能等松手进入 Closing。
    var dismissDragging by remember(session.id) { mutableStateOf(false) }
    // 在组合里读取 dismissDragging，宿主才会随拖动状态重组并刷新 detailCovered。
    val coverDetail = phase == ViewerPhase.Open && !dismissDragging
    val revealBackdrop = phase == ViewerPhase.Closing || dismissDragging
    SideEffect {
        state.setDetailCovered(coverDetail)
        state.setBackdropRevealed(revealBackdrop)
    }
    var fadeMode by remember(session.id) { mutableStateOf(false) }
    var contentVisible by remember(session.id) { mutableStateOf(false) }
    var transitionVisible by remember(session.id) { mutableStateOf(true) }
    var transitionFrom by remember(session.id) { mutableStateOf(session.originAtOpen?.rect ?: Rect.Zero) }
    var transitionFromImage by remember(session.id) {
        mutableStateOf(session.originAtOpen?.let { it.imageRect ?: it.rect } ?: Rect.Zero)
    }
    var transitionFromCorner by remember(session.id) {
        mutableFloatStateOf(session.originAtOpen?.cornerRadiusPx ?: 0f)
    }
    var transitionTo by remember(session.id) { mutableStateOf<Rect?>(null) }
    var transitionPage by remember(session.id) { mutableIntStateOf(session.startIndex) }
    var transitionScrim by remember(session.id) { mutableFloatStateOf(1f) }
    val jobs = remember(session.id) { ViewerTransitionJobs() }
    val latestSession = rememberUpdatedState(session)
    val request = session.request

    // 关闭：当前页原图还可见就缩回原图位置；原图已滚出视野则整层淡出。
    val requestClose: (Boolean) -> Unit = { swipe ->
        if (phase != ViewerPhase.Closing) {
            val s = latestSession.value
            val wasScrolling = s.geometry.isScrolling()
            if (wasScrolling) s.geometry.stopScroll()
            val pageCount = s.request.urls.size.coerceAtLeast(1)
            val page = s.geometry.currentPage().coerceIn(0, pageCount - 1)
            if (s.currentPage != page) s.currentPage = page
            val origin = s.originResolver?.resolve(page) ?: if (page == s.startIndex) {
                s.originAtOpen
            } else {
                null
            }
            val target = if (wasScrolling) null else s.geometry.currentImageRect()
            transitionScrim = s.geometry.currentBackdropAlpha()
            phase = ViewerPhase.Closing
            jobs.open?.cancel()
            transitionPage = page
            val closeSpec = if (swipe) {
                spring<Float>(dampingRatio = 0.85f, stiffness = 420f)
            } else {
                tween(ViewerCloseMillis, easing = ViewerCloseEasing)
            }
            if (wasScrolling) {
                // 滚动（含惯性飞滑）中直接返回：先停住列表，等详情页同步到当前页、原图位置和当前显示矩形稳定后再收回。
                fadeMode = true
                contentVisible = true
                transitionVisible = false
                jobs.close = scope.launch {
                    try {
                        request.onPageChange(page)
                        var found: ViewerOrigin? = null
                        var stable: Rect? = null
                        for (i in 0 until 12) {
                            withFrameNanos { }
                            if (s.geometry.isScrolling()) continue
                            val o = s.originResolver?.resolve(page) ?: if (page == s.startIndex) s.originAtOpen else null
                            // 必须按同一个 page 取目标矩形：滚动停下瞬间 current 可能切到邻页，混用会让转场层按错误比例拉伸。
                            val r = s.geometry.currentImageRect(page)?.takeIf { it.width > 1f && it.height > 1f }
                            if (o != null && r != null) {
                                if (stable == r) {
                                    found = o
                                    break
                                }
                                stable = r
                            } else {
                                stable = null
                            }
                        }
                        if (found != null && stable != null) {
                            fadeMode = false
                            contentVisible = false
                            transitionVisible = true
                            transitionFrom = found.rect
                            transitionFromImage = found.imageRect ?: found.rect
                            transitionFromCorner = found.cornerRadiusPx
                            transitionTo = stable
                            withFrameNanos { }
                        } else {
                            fadeMode = true
                            contentVisible = true
                            transitionVisible = false
                        }
                        val closeAnim = if (found != null && stable != null) {
                            closeSpec
                        } else {
                            tween(ViewerFadeMillis, easing = ViewerCloseEasing)
                        }
                        progress.animateTo(0f, closeAnim)
                    } finally {
                        state.clear(s)
                    }
                }
            } else if (origin != null && target != null) {
                fadeMode = false
                contentVisible = false
                transitionVisible = true
                transitionFrom = origin.rect
                transitionFromImage = origin.imageRect ?: origin.rect
                transitionFromCorner = origin.cornerRadiusPx
                transitionTo = target
                jobs.close = scope.launch {
                    try {
                        // 先让转场层按当前拖拽后的图片矩形完整绘制一帧，再开始收回到原图，避免首帧就跳进屏幕内。
                        withFrameNanos { }
                        progress.animateTo(0f, closeSpec)
                    } finally {
                        state.clear(s)
                    }
                }
            } else {
                fadeMode = true
                contentVisible = true
                transitionVisible = false
                jobs.close = scope.launch {
                    try {
                        progress.animateTo(0f, tween(ViewerFadeMillis, easing = ViewerCloseEasing))
                    } finally {
                        state.clear(s)
                    }
                }
            }
        }
    }
    // 给下面传给看图页的回调提供一个稳定入口：宿主重组不影响看图页跳过重组。
    val closeRequested by rememberUpdatedState(requestClose)

    // 展开：等隐藏的看图页完成首帧布局并让目标矩形稳定（纵向阅读页比例上报后高度会变）再开始放大；
    // 动画期间也持续跟随当前实际矩形，避免低清/原图比例更新后目标位置停在旧位置。
    LaunchedEffect(session.id) {
        jobs.open = coroutineContext[Job]
        var target: Rect? = null
        var prev: Rect? = null
        var stableFrames = 0
        for (i in 0 until 12) {
            withFrameNanos { }
            val next = session.geometry.currentImageRect(session.startIndex)?.takeIf { it.width > 1f && it.height > 1f }
            if (next != null) {
                target = next
                if (prev != null && next == prev) {
                    stableFrames++
                    if (stableFrames >= 2) break
                } else {
                    stableFrames = 0
                }
                prev = next
            }
        }
        if (phase != ViewerPhase.Opening) return@LaunchedEffect
        val origin = session.originAtOpen
        if (origin != null && target != null) {
            transitionFrom = origin.rect
            transitionFromImage = origin.imageRect ?: origin.rect
            transitionFromCorner = origin.cornerRadiusPx
            transitionTo = target
            transitionPage = session.startIndex
            transitionScrim = 1f
            fadeMode = false
            transitionVisible = true
            contentVisible = false
            progress.snapTo(0f)
            val follow = scope.launch {
                while (isActive) {
                    withFrameNanos { }
                    val latest = session.geometry.currentImageRect(session.startIndex)
                    if (latest != null && latest.width > 1f && latest.height > 1f && latest != transitionTo) {
                        transitionTo = latest
                    }
                }
            }
            try {
                progress.animateTo(1f, tween(ViewerOpenMillis, easing = ViewerOpenEasing))
            } catch (_: CancellationException) {
                return@LaunchedEffect
            } finally {
                follow.cancel()
            }
            val latest = session.geometry.currentImageRect(session.startIndex)
            if (latest != null && latest.width > 1f && latest.height > 1f) transitionTo = latest
            if (phase == ViewerPhase.Opening) {
                contentVisible = true
                transitionVisible = false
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
            jobs.open?.cancel()
            jobs.close?.cancel()
            state.setDetailCovered(false)
            session.geometry.detach()
        }
    }

    // 透明度提供器在整个会话内保持同一个实例，内部按绘制时的 phase / progress 现算，逐帧动画只失效图层不触发重组。
    val contentAlpha: () -> Float = remember(session.id) {
        {
            when {
                phase == ViewerPhase.Open -> 1f
                fadeMode -> progress.value
                contentVisible -> 1f
                else -> 0f
            }
        }
    }
    val chromeAlpha: () -> Float = remember(session.id) {
        { if (phase == ViewerPhase.Open) 1f else progress.value }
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
        // 动画层先画：图片展开 / 收回期间，看图器内容层保持透明，顶栏按钮叠在上面随进度淡入淡出。
        if (!fadeMode && transitionVisible) {
            val to = transitionTo ?: transitionFrom
            val model = request.urls.getOrNull(transitionPage).orEmpty()
                .ifBlank { request.thumbs.getOrNull(transitionPage).orEmpty() }
            val thumb = request.thumbs.getOrNull(transitionPage)
            GalleryTransitionLayer(
                progress = { progress.value },
                from = transitionFrom,
                fromImageRect = transitionFromImage,
                fromCornerRadiusPx = transitionFromCorner,
                to = to,
                model = model,
                thumb = thumb,
                bitmapHint = { session.geometry.currentBitmap() },
                scrimMultiplier = transitionScrim,
            )
        }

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
            onDismiss = { closeRequested(false) },
            onSwipeDismiss = { closeRequested(true) },
            onOpenAi = onOpenAi,
            geometry = session.geometry,
            systemBarsActive = true,
            contentAlpha = contentAlpha,
            chromeAlpha = chromeAlpha,
            onDismissDragChange = { drag -> dismissDragging = drag },
        )

        if (phase != ViewerPhase.Open) {
            // 转场过程中吞掉所有触摸，避免动画还没落定就点到半透明的看图器。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(session.id, phase) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Initial)
                                    .changes.forEach { it.consume() }
                            }
                        }
                    },
            )
        }
    }
}

/** 动画层：只画当前页图片与黑底，位置 / 大小按 [progress] 在 [from] 与 [to] 之间连续插值。 */
@Composable
private fun GalleryTransitionLayer(
    progress: () -> Float,
    from: Rect,
    fromImageRect: Rect,
    fromCornerRadiusPx: Float,
    to: Rect,
    model: String,
    thumb: String?,
    bitmapHint: () -> ImageBitmap?,
    scrimMultiplier: Float = 1f,
) {
    val context = LocalContext.current
    // 提示位图（同一源位图复用同一个包装实例，身份稳定）优先；没有再从 Coil 内存缓存 / 阅读器位图缓存里同步找。
    val hint = bitmapHint()
    val bitmap: ImageBitmap? = remember(model, thumb, hint) {
        hint ?: run {
            val memory = context.imageLoader.memoryCache
            val cached = memory?.get(MemoryCache.Key(model))?.bitmap
                ?: thumb?.takeIf { it != model }?.let { memory?.get(MemoryCache.Key(it))?.bitmap }
                ?: peekViewerPageBitmap(model)
                ?: thumb?.let { peekViewerPageBitmap(it) }
            cached?.asImageBitmap()
        }
    }
    val safeTo = if (to.width > 1f && to.height > 1f) to else from
    val safeFrom = if (from.width > 1f && from.height > 1f) from else safeTo
    val safeFromImage = if (fromImageRect.width > 1f && fromImageRect.height > 1f) fromImageRect else safeFrom
    var asyncAspect by remember(model, thumb) { mutableStateOf<Float?>(null) }
    // 真实位图比例优先：详情页画框比例不一定等于图片比例，转场层必须按位图自身比例 Fit 进动画矩形，不能拉伸填满。
    val imageAspect = bitmap?.let { it.width.toFloat() / it.height.coerceAtLeast(1) }
        ?.takeIf { it.isFinite() && it > 0.05f }
        ?: asyncAspect?.takeIf { it.isFinite() && it > 0.05f }
        ?: (safeTo.width / safeTo.height).takeIf { it.isFinite() && it > 0.05f }
        ?: 0.7f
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
            // 始终以全屏图层承载图片，再按 from/to 矩形做缩放平移；
            // 目标矩形滑出屏幕一部分时也不会被重新布局或夹回屏内，首帧与拖拽后的画面完全一致。
            // 外层按 from → to 的可见窗口裁切并让圆角随进度收成直角，Crop 来源（头像 / 头图）首帧与页面上的裁切一致。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        val p = progress().coerceIn(0f, 1f)
                        val width = safeFrom.width + (safeTo.width - safeFrom.width) * p
                        val height = safeFrom.height + (safeTo.height - safeFrom.height) * p
                        val cx = safeFrom.center.x + (safeTo.center.x - safeFrom.center.x) * p
                        val cy = safeFrom.center.y + (safeTo.center.y - safeFrom.center.y) * p
                        if (width > 1f && height > 1f) {
                            val clipRect = Rect(
                                cx - width / 2f,
                                cy - height / 2f,
                                cx + width / 2f,
                                cy + height / 2f,
                            )
                            val radius = (fromCornerRadiusPx * (1f - p)).coerceAtLeast(0f)
                            val path = Path().apply {
                                addRoundRect(RoundRect(clipRect, CornerRadius(radius, radius)))
                            }
                            clipPath(path) {
                                this@drawWithContent.drawContent()
                            }
                        }
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = progress().coerceIn(0f, 1f)
                            val ratio = imageAspect.coerceIn(0.05f, 20f)
                            val base = fitImageRect(Rect(0f, 0f, size.width, size.height), ratio)
                            if (base.width > 0f && base.height > 0f) {
                                val width = safeFromImage.width + (safeTo.width - safeFromImage.width) * p
                                val height = safeFromImage.height + (safeTo.height - safeFromImage.height) * p
                                val cx = safeFromImage.center.x + (safeTo.center.x - safeFromImage.center.x) * p
                                val cy = safeFromImage.center.y + (safeTo.center.y - safeFromImage.center.y) * p
                                // 动画插值出的矩形也先按图片真实比例 Fit 一次，再整体等比缩放，避免目标画框比例不同把图拉扁/拉长。
                                val frame = Rect(
                                    cx - width / 2f,
                                    cy - height / 2f,
                                    cx + width / 2f,
                                    cy + height / 2f,
                                )
                                val target = fitImageRect(frame, ratio)
                                val scale = (target.width / base.width).takeIf { it.isFinite() && it > 0f }
                                    ?: (target.height / base.height)
                                scaleX = scale
                                scaleY = scale
                                translationX = target.center.x - base.center.x
                                translationY = target.center.y - base.center.y
                            }
                        },
                ) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else if (model.isNotBlank()) {
                        AsyncImage(
                            model = model,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                            onSuccess = { state ->
                                val drawable = state.result.drawable
                                val w = drawable.intrinsicWidth
                                val h = drawable.intrinsicHeight
                                if (w > 0 && h > 0) asyncAspect = w.toFloat() / h
                            },
                        )
                    }
                }
            }
        }
    }
}
