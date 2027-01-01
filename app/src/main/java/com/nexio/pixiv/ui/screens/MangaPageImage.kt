package com.nexio.pixiv.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.RectF
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.drawable.toDrawable
import androidx.core.graphics.scale
import coil.compose.AsyncImage
import coil.decode.BitmapFactoryDecoder
import coil.decode.DecodeResult
import coil.decode.Decoder
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.Options
import coil.request.SuccessResult
import coil.size.Scale
import coil.size.Size
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.progressindicator.ProgressIndicatorDefaults
import com.haooz.softglass.shape.ContinuousCapsule
import com.nexio.pixiv.data.MangaBubble
import com.nexio.pixiv.data.MangaInk
import com.nexio.pixiv.data.MangaLettering
import com.nexio.pixiv.data.MangaPlan
import com.nexio.pixiv.data.MaxInkPlanPixels
import com.nexio.pixiv.data.PixivOriginal
import com.nexio.pixiv.data.cleanPlacedTiles
import com.nexio.pixiv.data.inkPlanDimensions
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 阅读器原图与嵌字结果共享缓存：竖读列表页、放大层（ZoomOverlay）与侧翻页共用同一套原分辨率位图，
 * 避免双击/捏合放大瞬间闪烁或二次下载，同时显式跳过 Coil 内存缓存防止软件位图双份驻留。
 */
private data class PageKey(
    val url: String,
    val originalUrls: List<String>,
    val lettering: String?,
)

private data class PageImage(val bitmap: Bitmap, val plan: MangaPlan? = null)

private object PageBitmapCache {
    private const val CacheMaxBytes = 64 * 1024 * 1024

    // 原图和不同语言的嵌字由 PageKey 隔离，共享一个总预算，优先保留最近看过的页面。
    private val pages = object : LruCache<PageKey, PageImage>(CacheMaxBytes) {
        override fun sizeOf(key: PageKey, value: PageImage): Int = value.bitmap.allocationByteCount
    }

    fun clear() = pages.evictAll()

    // 嵌字额外占用像素分析工作区，同一时刻只排一页。普通原图用固定槽位的分段锁去重并发请求，不泄漏历史键。
    private val letteringLock = Mutex()
    private val plainLocks = Array(32) { Mutex() }

    fun peek(key: PageKey): PageImage? = pages.get(key)

    suspend fun load(key: PageKey, decode: suspend () -> PageImage?): PageImage? {
        val lock = if (key.lettering != null) {
            letteringLock
        } else {
            plainLocks[(key.url.hashCode() and Int.MAX_VALUE) % plainLocks.size]
        }
        return lock.withLock {
            peek(key) ?: decode()?.also {
                // 高色深位图可能超过预算，直接展示，避免一次插入清空整个缓存。
                if (it.bitmap.allocationByteCount <= CacheMaxBytes) pages.put(key, it)
            }
        }
    }
}

internal fun clearReaderImageCache() = PageBitmapCache.clear()

/** 与阅读器使用同一缓存键，避免命中其他语言的嵌字或在原文模式显示译文。 */
internal fun peekViewerPageBitmap(url: String, lettering: String? = null): Bitmap? {
    if (url.isBlank()) return null
    return PageBitmapCache.peek(PageKey(url, emptyList(), lettering))?.bitmap
}

/** 竖读连续慢滑时主视口页停留超过此窗口即加载原图；快速飞滑掠过的中间页在窗口内失活，不发冗余请求。 */
private const val ActiveScrollDebounceMillis = 140L

private suspend fun awaitPageReady(
    isActive: () -> Boolean,
    isScrolling: () -> Boolean,
) {
    while (true) {
        snapshotFlow { isActive() }.first { it }
        if (!isScrolling()) return
        val changed = withTimeoutOrNull(ActiveScrollDebounceMillis) {
            snapshotFlow { !isActive() || !isScrolling() }.first { it }
        }
        if (changed == null) {
            if (isActive()) return
        } else if (isActive() && !isScrolling()) {
            return
        }
    }
}

/** 预组合页先显示缓存或 master 预览；静止直出、慢滑顺畅加载、飞滑跳过中间页。原图与嵌字互斥，失败时保留预览。 */
@Composable
internal fun MangaPageImage(
    url: String,
    description: String,
    lettering: String?,
    scale: ContentScale,
    modifier: Modifier,
    onMissed: (MangaPlan?) -> Unit,
    originalUrls: List<String> = emptyList(),
    isActive: () -> Boolean = { true },
    isScrolling: () -> Boolean = { false },
    onPageSize: ((width: Int, height: Int) -> Unit)? = null,
    /** 540 长边缩略图：原图解码完成前先垫着这张低分辨率图（与详情页原图加载体验一致）。 */
    thumbUrl: String? = null,
) {
    val context = LocalContext.current
    val active by rememberUpdatedState(isActive)
    val scrolling by rememberUpdatedState(isScrolling)
    val report by rememberUpdatedState(onMissed)
    val reportSize by rememberUpdatedState(onPageSize)
    val key = remember(url, originalUrls, lettering) {
        PageKey(url, originalUrls, lettering)
    }
    val candidates = remember(url, originalUrls) {
        originalUrls.ifEmpty { PixivOriginal.candidates(url, -1) }.filter { it.isNotBlank() }
    }
    val singleSource = candidates.singleOrNull() == url
    val direct = singleSource && lettering == null
    var result by remember(key) { mutableStateOf(PageBitmapCache.peek(key)) }
    var failed by remember(key) { mutableStateOf(false) }
    // 原图（或嵌字结果）解码中：加载指示圈只在真正发起请求后出现，滚动等待期不闪圈。
    var sourceLoading by remember(key) { mutableStateOf(false) }

    if (!direct) {
        LaunchedEffect(key) {
            val loaded = result ?: run {
                awaitPageReady(active, scrolling)
                sourceLoading = true
                try {
                    PageBitmapCache.load(key) { decodePage(context, candidates, key) }
                } finally {
                    sourceLoading = false
                }
            }
            result = loaded
            failed = loaded == null
            if (lettering != null) report(loaded?.plan)
            loaded?.bitmap?.let { reportSize?.invoke(it.width, it.height) }
        }
    }

    val bitmap = result?.bitmap
    // 低分辨率缩略图作为最底层稳定垫图；原图 / 预览图依次叠在上面淡入，淡入完成前不撤垫图，避免切图闪一下。
    val placeholderUrl = thumbUrl?.takeIf { it.isNotBlank() && it != url }
    val placeholder = remember(context, placeholderUrl) {
        placeholderUrl?.let {
            context.imageLoader.memoryCache?.get(MemoryCache.Key(it))?.bitmap
                ?.takeIf { bmp -> maxOf(bmp.width, bmp.height) >= 540 }
        }
    }
    // 低清图比例就是该页真实比例：先上报给页面占位，避免沿用上一页/作品默认比例把垫图压扁，也避免高图加载后高度跳变。
    val currentResult by rememberUpdatedState(result)
    LaunchedEffect(placeholder) {
        val bmp = placeholder ?: return@LaunchedEffect
        if (currentResult == null && bmp.width > 0 && bmp.height > 0) {
            reportSize?.invoke(bmp.width, bmp.height)
        }
    }
    // 直连原图等滚动停下后再发起，期间只显示已缓存低清图。
    var directReady by remember(key) { mutableStateOf(!direct) }
    if (direct && !directReady) {
        LaunchedEffect(key) {
            awaitPageReady(active, scrolling)
            directReady = true
        }
    }
    val bitmapReveal = remember(key) { Animatable(if (result != null) 1f else 0f) }
    var bitmapFullyShown by remember(key) { mutableStateOf(result != null) }
    // 快速滑动时只显示 540 缩略图，停下后再开始拉 1200 预览图，避免飞滑过程中每页并发两路大图解码拖慢列表。
    // 只在 effect 里读滚动状态：预览已放行的页面不再订阅 isScrollInProgress，横滑起止不会重组预组合邻页。
    var previewAllowed by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) {
        if (scrolling()) snapshotFlow { scrolling() }.first { !it }
        previewAllowed = true
    }
    // 非直连场景先加载 1200 预览图垫着，且原图完全淡入前不撤预览图；直连场景等滚动停下后直接解码原图。
    val showPreviewAsync = previewAllowed && !direct && (!singleSource || failed) && !bitmapFullyShown
    val showDirectAsync = bitmap == null && direct && directReady
    val showAsync = showPreviewAsync || showDirectAsync
    val request = remember(context, url, direct, directReady) {
        ImageRequest.Builder(context)
            .data(url)
            // 关闭 Coil 自带淡入：草稿层自己控制 alpha，才能和底部垫图严格叠着淡入，不出现空白帧。
            .crossfade(false)
            .apply {
                if (direct && directReady) {
                    size(Size.ORIGINAL).decoderFactory(readerDecoder)
                }
            }
            .build()
    }
    var asyncLoaded by remember(request) { mutableStateOf(false) }
    var asyncFailed by remember(request) { mutableStateOf(false) }
    val asyncReveal = remember(request) { Animatable(0f) }
    var asyncFullyShown by remember(request) { mutableStateOf(false) }
    LaunchedEffect(request, asyncLoaded) {
        if (asyncLoaded) {
            asyncReveal.animateTo(1f, tween(durationMillis = 160))
            asyncFullyShown = true
        }
    }
    LaunchedEffect(key, bitmap) {
        if (bitmap != null) {
            bitmapReveal.animateTo(1f, tween(durationMillis = 200))
            bitmapFullyShown = true
        }
    }
    val showPlaceholder = !(bitmapFullyShown || asyncFullyShown)
    // 原图加载中（高分辨率位图或直连原图尚未就绪）：叠一个白色加载圈，结束或失败后淡出。
    val loadingOriginal = if (direct) {
        directReady && !asyncLoaded && !asyncFailed
    } else {
        sourceLoading && !failed
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (showPlaceholder) {
            if (placeholder != null) {
                Image(
                    bitmap = remember(placeholder) { placeholder.asImageBitmap() },
                    contentDescription = null,
                    contentScale = scale,
                    modifier = Modifier.fillMaxSize(),
                    filterQuality = FilterQuality.Medium,
                )
            } else if (placeholderUrl != null) {
                val thumbRequest = remember(context, placeholderUrl) {
                    ImageRequest.Builder(context)
                        .data(placeholderUrl)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = thumbRequest,
                    contentDescription = null,
                    contentScale = scale,
                    modifier = Modifier.fillMaxSize(),
                    onSuccess = { state ->
                        val drawable = state.result.drawable
                        val w = drawable.intrinsicWidth
                        val h = drawable.intrinsicHeight
                        if (currentResult == null && w > 0 && h > 0) reportSize?.invoke(w, h)
                    },
                )
            }
        }
        if (showAsync && !bitmapFullyShown) {
            AsyncImage(
                model = request,
                contentDescription = description,
                contentScale = scale,
                // 淡入完成后撤掉图层，横滑时每页少一层 RenderNode；底色仍是透明背景不闪。
                modifier = if (asyncFullyShown) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.fillMaxSize().graphicsLayer { alpha = asyncReveal.value }
                },
                onSuccess = { state ->
                    asyncLoaded = true
                    val drawable = state.result.drawable
                    val w = drawable.intrinsicWidth
                    val h = drawable.intrinsicHeight
                    if (w > 0 && h > 0) reportSize?.invoke(w, h)
                },
                onError = { if (direct) asyncFailed = true },
            )
        }
        if (bitmap != null) {
            Image(
                remember(bitmap) { bitmap.asImageBitmap() },
                contentDescription = description,
                contentScale = scale,
                // 淡入完成后撤掉图层，横滑时每页少一层 RenderNode；底色仍是透明背景不闪。
                modifier = if (bitmapFullyShown) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.fillMaxSize().graphicsLayer { alpha = bitmapReveal.value }
                },
                filterQuality = FilterQuality.Medium,
            )
        }
        AnimatedVisibility(
            visible = loadingOriginal,
            enter = fadeIn(tween(durationMillis = 120)),
            exit = fadeOut(tween(durationMillis = 180)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(ContinuousCapsule)
                    .background(Color.Black.copy(alpha = 0.42f)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(26.dp),
                    strokeWidth = 2.4.dp,
                    size = 26.dp,
                    colors = ProgressIndicatorDefaults.progressIndicatorColors(
                        foregroundColor = Color.White,
                        backgroundColor = Color.White.copy(alpha = 0.24f),
                    ),
                )
            }
        }
    }
}

private suspend fun decodePage(context: Context, candidates: List<String>, key: PageKey): PageImage? =
    withContext(Dispatchers.IO) {
        for (candidate in candidates) {
            ensureActive()
            try {
                // 解码结果统一归入 PageBitmapCache，禁用 Coil 内存缓存避免同一张软件位图驻留两份。
                val request = ImageRequest.Builder(context)
                    .data(candidate)
                    .size(Size.ORIGINAL)
                    .allowHardware(false)
                    .crossfade(false)
                    .memoryCachePolicy(CachePolicy.DISABLED)
                    .decoderFactory(if (key.lettering != null) letteringDecoder else readerDecoder)
                    .build()
                val response = context.imageLoader.execute(request) as? SuccessResult ?: continue
                val bitmap = response.drawable.toBitmap()
                if (bitmap.width <= 0 || bitmap.height <= 0) continue
                PixivOriginal.recordHit(candidate)
                val lettering = key.lettering ?: return@withContext PageImage(bitmap)
                return@withContext withContext(Dispatchers.Default) {
                    ensureActive()
                    typeset(bitmap, lettering)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                // 图片格式或扩展名不匹配时继续尝试下一个候选。
            }
        }
        null
    }

// 常规高清图与条漫（≤ 1600 万像素，约 61 MiB）保持 100% 原分辨率；仅对超巨幅扫图做安全封顶，
// 防止单张位图超过 64 MiB 缓存上限被立即驱逐或触发 Android RecordingCanvas 100 MB 绘制崩溃。
internal const val MaxReaderPixels = 16_000_000L
internal const val MaxLetteringPixels = MaxInkPlanPixels

// 只允许绕过 Coil 内存缓存的嵌字请求原地改写像素。大图解码并发独立限流。
private val readerSlots = Semaphore(2)
private val readerDecoder = pageDecoder(mutable = false)
private val letteringDecoder = pageDecoder(mutable = true)

private fun pageDecoder(mutable: Boolean) = Decoder.Factory { result, options, _ ->
    Decoder {
        readerSlots.withPermit {
            result.source.fileOrNull()?.let { path ->
                val decoded = runInterruptible { decodeReaderFile(path.toFile(), options, mutable) }
                if (decoded != null) return@withPermit decoded
            }
            // 没有磁盘快照的网络流不另写临时文件，也不整张读进堆。
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            result.source.source().peek().inputStream().use { BitmapFactory.decodeStream(it, null, bounds) }
            val size = readerDecodeSize(bounds.outWidth, bounds.outHeight)
            val target = if (size == null) options else options.copy(size = size, scale = Scale.FIT, allowInexactSize = true)
            BitmapFactoryDecoder(result.source, target).decode()
        }
    }
}

/** 直接使用 Coil 持有的磁盘快照。读头、应用 EXIF 方向和限制像素都在同一次解码内完成。 */
internal fun decodeReaderFile(file: File, options: Options, mutable: Boolean): DecodeResult? {
    var sampled = false
    val bitmap = try {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            if (mutable || options.config != Bitmap.Config.HARDWARE) {
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            decoder.isMutableRequired = mutable
            inkPlanDimensions(info.size.width, info.size.height, MaxReaderPixels)?.let { (w, h) ->
                decoder.setTargetSize(w, h)
                sampled = true
            }
        }
    } catch (_: IOException) {
        // 文件解码失败时仍可通过 Coil 的原始数据源重试。
        return null
    }
    val resources = options.context.resources
    bitmap.density = resources.displayMetrics.densityDpi
    return DecodeResult(bitmap.toDrawable(resources), sampled)
}

internal fun readerDecodeSize(width: Int, height: Int, maxPixels: Long = MaxReaderPixels): Size? =
    inkPlanDimensions(width, height, maxPixels)?.let { (w, h) -> Size(w, h) }

/** 共享元素转场预览位图的像素尺寸：塞进目标框且不放大原图，避免每帧对超大原图做全屏缩放采样（issue #65）。 */
internal fun transitionPreviewSize(srcW: Int, srcH: Int, maxW: Int, maxH: Int): IntSize {
    if (srcW <= 0 || srcH <= 0) return IntSize.Zero
    if (maxW <= 0 || maxH <= 0) return IntSize(srcW, srcH)
    val ratio = minOf(maxW.toFloat() / srcW, maxH.toFloat() / srcH, 1f)
    return IntSize(
        (srcW * ratio).roundToInt().coerceIn(1, srcW),
        (srcH * ratio).roundToInt().coerceIn(1, srcH),
    )
}

internal fun letteringDecodeSize(width: Int, height: Int): Size? =
    readerDecodeSize(width, height, MaxLetteringPixels)

private fun typeset(source: Bitmap, lettering: String): PageImage {
    val bubbles = MangaLettering.decode(lettering)
    val w = source.width
    val h = source.height
    if (w <= 0 || h <= 0) return PageImage(source)
    val scaledSize = inkPlanDimensions(w, h, MaxLetteringPixels)
    if (scaledSize == null) {
        val input = IntArray(w * h)
        source.getPixels(input, 0, w, 0, 0, w, h)
        val ink = MangaInk(input, w, h)
        val plan = ink.plan(bubbles)
        if (plan.placed.isEmpty()) return PageImage(source, plan)
        val output = ink.copyForRendering()
        val patches = plan.placed.mapNotNull { bubble -> ink.clean(bubble, output)?.let { it to bubble } }
        if (patches.isEmpty()) return PageImage(source, plan)
        val result = if (source.isMutable && source.config == Bitmap.Config.ARGB_8888) {
            source
        } else {
            createBitmap(w, h)
        }
        result.setPixels(output, 0, w, 0, 0, w, h)
        drawPatches(result, patches)
        return PageImage(result, plan)
    }

    // 超 300 万像素的高清漫或长条漫：先在降采样副本上完成全页定位与漏译检测并立即释放临时缓冲，
    // 再于原尺寸位图上按单气泡局部邻域做 1:1 精擦与矢量绘字，兼顾低峰值内存与原图级锐度。
    val (planW, planH) = scaledSize
    val plan = run {
        val sample = source.scale(planW, planH)
        val planInput = try {
            IntArray(planW * planH).also { sample.getPixels(it, 0, planW, 0, 0, planW, planH) }
        } finally {
            if (sample !== source) sample.recycle()
        }
        MangaInk(planInput, planW, planH).plan(bubbles)
    }
    if (plan.placed.isEmpty()) return PageImage(source, plan)
    val result = if (source.isMutable && source.config == Bitmap.Config.ARGB_8888) {
        source
    } else {
        source.copy(Bitmap.Config.ARGB_8888, true) ?: return PageImage(source, plan)
    }
    val patches = cleanPlacedTiles(
        pageWidth = w,
        pageHeight = h,
        placed = plan.placed,
        readTile = { tile ->
            IntArray(tile.area).also {
                result.getPixels(it, 0, tile.width, tile.left, tile.top, tile.width, tile.height)
            }
        },
        writeTile = { tile, output ->
            result.setPixels(output, 0, tile.width, tile.left, tile.top, tile.width, tile.height)
        },
    )
    if (patches.isEmpty()) {
        if (result !== source) result.recycle()
        return PageImage(source, plan)
    }
    drawPatches(result, patches)
    return PageImage(result, plan)
}

private fun drawPatches(target: Bitmap, patches: List<Pair<MangaInk.Patch, MangaBubble>>) {
    val w = target.width
    val h = target.height
    val canvas = Canvas(target)
    for ((patch, bubble) in patches) {
        val area = patch.bounds.run { RectF(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat()) }
        val vertical = bubble.vertical && bubble.text.any { it.code in 0x3000..0x9fff || it.code in 0xac00..0xd7af }
        val maxSize = minOf(w, h) * if (patch.bold) .052f else .039f
        drawMangaText(canvas, area, bubble.text, vertical, patch.ink, patch.bold, maxSize)
    }
}
