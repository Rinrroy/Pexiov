package com.nexio.pixiv.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.RectF
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.core.graphics.scale
import coil.compose.AsyncImage
import coil.decode.BitmapFactoryDecoder
import coil.decode.Decoder
import coil.imageLoader
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import coil.size.Size
import com.nexio.pixiv.data.MangaBubble
import com.nexio.pixiv.data.MangaInk
import com.nexio.pixiv.data.MangaLettering
import com.nexio.pixiv.data.MangaPlan
import com.nexio.pixiv.data.MaxInkPlanPixels
import com.nexio.pixiv.data.PixivOriginal
import com.nexio.pixiv.data.cleanPlacedTiles
import com.nexio.pixiv.data.inkPlanDimensions
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

    private fun cache() = object : LruCache<PageKey, PageImage>(CacheMaxBytes) {
        override fun sizeOf(key: PageKey, value: PageImage): Int = value.bitmap.allocationByteCount
    }

    private val plain = cache()
    private val typeset = cache()

    // 嵌字额外占用像素分析工作区，同一时刻只排一页。普通原图用固定槽位的分段锁去重并发请求，不泄漏历史键。
    private val letteringLock = Mutex()
    private val plainLocks = Array(32) { Mutex() }

    fun peek(key: PageKey): PageImage? =
        if (key.lettering != null) typeset.get(key) else plain.get(key)

    /** 按页面 URL 找缓存里的任意位图（看图器共享元素转场需要同步拿当前显示的那一帧）。 */
    fun peekByUrl(url: String): Bitmap? {
        plain.snapshot().entries.firstOrNull { it.key.url == url }?.value?.let { return it.bitmap }
        typeset.snapshot().entries.firstOrNull { it.key.url == url }?.value?.let { return it.bitmap }
        return null
    }

    suspend fun load(key: PageKey, decode: suspend () -> PageImage?): PageImage? {
        val lock = if (key.lettering != null) {
            letteringLock
        } else {
            plainLocks[(key.url.hashCode() and Int.MAX_VALUE) % plainLocks.size]
        }
        return lock.withLock {
            peek(key) ?: decode()?.also {
                val target = if (key.lettering != null) typeset else plain
                target.put(key, it)
            }
        }
    }
}

/** 看图器共享元素转场用：同步取当前页已解码的位图（优先当前语言嵌字结果，没有则退回任意缓存 / 异步加载）。 */
internal fun peekViewerPageBitmap(url: String, lettering: String? = null): Bitmap? {
    if (url.isBlank()) return null
    if (lettering != null) {
        PageBitmapCache.peek(PageKey(url, emptyList(), lettering))?.let { return it.bitmap }
    }
    PageBitmapCache.peek(PageKey(url, emptyList(), null))?.let { return it.bitmap }
    return PageBitmapCache.peekByUrl(url)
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

    if (!direct) {
        LaunchedEffect(key) {
            val loaded = result ?: run {
                awaitPageReady(active, scrolling)
                PageBitmapCache.load(key) { decodePage(context, candidates, key) }
            }
            result = loaded
            failed = loaded == null
            if (lettering != null) report(loaded?.plan)
            loaded?.bitmap?.let { reportSize?.invoke(it.width, it.height) }
        }
    }

    val bitmap = result?.bitmap
    if (bitmap != null) {
        Image(
            remember(bitmap) { bitmap.asImageBitmap() },
            contentDescription = description,
            contentScale = scale,
            modifier = modifier,
            filterQuality = FilterQuality.Medium,
        )
    } else {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            // 原图（或嵌字结果）还没好时，先显示已经加载过的低分辨率缩略图，不空白等原图。
            val placeholderUrl = thumbUrl?.takeIf { it.isNotBlank() && it != url }
            val placeholder = remember(context, placeholderUrl) {
                placeholderUrl?.let {
                    context.imageLoader.memoryCache?.get(MemoryCache.Key(it))?.bitmap
                        ?.takeIf { bmp -> maxOf(bmp.width, bmp.height) >= 540 }
                }
            }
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
                )
            }
            if (!singleSource || direct || failed) {
                // 无法推导独立原图地址时，由单节点负责预览与原尺寸升级，协程内监听激活态避免滚动期每帧触发重组。
                var directReady by remember(key) { mutableStateOf(!direct) }
                if (direct && !directReady) {
                    LaunchedEffect(key) {
                        awaitPageReady(active, scrolling)
                        directReady = true
                    }
                }
                val request = remember(context, url, direct, directReady) {
                    ImageRequest.Builder(context)
                        .data(url)
                        .placeholderMemoryCacheKey(url)
                        .apply {
                            if (direct && directReady) {
                                size(Size.ORIGINAL).decoderFactory(readerDecoder)
                            }
                        }
                        .build()
                }
                AsyncImage(
                    model = request,
                    contentDescription = description,
                    contentScale = scale,
                    modifier = Modifier.fillMaxSize(),
                    onSuccess = { state ->
                        val drawable = state.result.drawable
                        val w = drawable.intrinsicWidth
                        val h = drawable.intrinsicHeight
                        if (w > 0 && h > 0) reportSize?.invoke(w, h)
                    },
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
                    .decoderFactory(readerDecoder)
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

private val readerDecoder = Decoder.Factory { result, options, _ ->
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    result.source.source().peek().inputStream().use { BitmapFactory.decodeStream(it, null, bounds) }
    val size = readerDecodeSize(bounds.outWidth, bounds.outHeight) ?: return@Factory null
    BitmapFactoryDecoder(result.source, options.copy(size = size, scale = Scale.FIT, allowInexactSize = true))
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
