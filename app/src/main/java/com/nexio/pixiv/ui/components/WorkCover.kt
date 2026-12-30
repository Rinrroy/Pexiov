package com.nexio.pixiv.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import coil.compose.AsyncImage
import coil.fetch.Fetcher
import coil.request.ImageRequest
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.ContinuousCapsule
import com.nexio.pixiv.R
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.PexiovIcons
import java.util.concurrent.ArrayBlockingQueue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val StripWidth = 160
private const val StripHeight = 64
private const val MaxStripCacheBytes = 6 * 1024 * 1024

/** 上缘保留细节，往下逐行增大模糊半径。每次调用覆盖上次的输出，工作区由一个任务独占。 */
internal class CoverStripBlur(private val width: Int, private val height: Int) {
    val pixels = IntArray(width * height)
    private val output = IntArray(pixels.size)
    private val columns = LongArray(width)

    // 半径最大为 11，单通道总和最多 23 × 23 × 255。每通道留 20 位，增减整行时不会串色。
    private fun addRow(y: Int, sign: Int) {
        val offset = y * width
        for (x in columns.indices) {
            val color = pixels[offset + x].toLong()
            val packed = ((color and 0xff0000) shl 24) or ((color and 0xff00) shl 12) or (color and 255)
            columns[x] += packed * sign
        }
    }

    fun blur(): IntArray {
        columns.fill(0)
        var top = 0
        var bottom = 0
        for (y in 0 until height) {
            val radius = y * 12 / height
            val start = (y - radius).coerceAtLeast(0)
            val end = (y + radius + 1).coerceAtMost(height)
            while (top < start) addRow(top++, -1)
            while (top > start) addRow(--top, 1)
            while (bottom < end) addRow(bottom++, 1)

            // 横向滑窗只增减边缘两列，三个颜色通道一次求和。
            var sum = 0L
            var left = 0
            var right = 0
            for (x in columns.indices) {
                if (left < x - radius) sum -= columns[left++]
                val limit = minOf(width, x + radius + 1)
                while (right < limit) sum += columns[right++]
                val area = (right - left) * (bottom - top)
                val r = (sum ushr 40).toInt() / area
                val g = ((sum ushr 20).toInt() and 0xfffff) / area
                val b = (sum.toInt() and 0xfffff) / area
                output[y * width + x] = 0xff000000.toInt() or (r shl 16) or (g shl 8) or b
            }
        }
        return output
    }
}

// 按解码后的像素占用限容（约 6 MB），提分辨率后内存仍有上限，不会无限涨。
private val strips = object : android.util.LruCache<String, ImageBitmap>(MaxStripCacheBytes) {
    override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
}
private const val StripWorkers = 2
private val stripDispatcher = Dispatchers.Default.limitedParallelism(StripWorkers)
private val stripBuffers = ArrayBlockingQueue<CoverStripBlur>(StripWorkers)

internal fun clearCoverStripCache() {
    strips.evictAll()
    stripBuffers.clear()
}

private fun coverStrip(bitmap: Bitmap): ImageBitmap {
    val sample = createBitmap(StripWidth, StripHeight)
    val canvas = Canvas(sample)
    val src = Rect(0, (bitmap.height - bitmap.width / 2).coerceAtLeast(0), bitmap.width, bitmap.height)
    canvas.scale(1f, -1f, 0f, StripHeight / 2f)
    canvas.drawBitmap(bitmap, src, Rect(0, 0, StripWidth, StripHeight), Paint(Paint.FILTER_BITMAP_FLAG))
    val buffer = stripBuffers.poll() ?: CoverStripBlur(StripWidth, StripHeight)
    try {
        sample.getPixels(buffer.pixels, 0, StripWidth, 0, 0, StripWidth, StripHeight)
        sample.setPixels(buffer.blur(), 0, StripWidth, 0, 0, StripWidth, StripHeight)
    } finally {
        stripBuffers.offer(buffer)
    }
    return sample.asImageBitmap()
}

internal class WorkArt(val url: String) {
    var strip by mutableStateOf(strips.get(url))
        private set

    // 只在滚动停止后读取展示位图，避免为色带再次加载、解码和缓存同一 URL。
    suspend fun prepare(bitmap: Bitmap) {
        if (strip != null || url.isBlank()) return
        strip = withContext(stripDispatcher) {
            strips.get(url) ?: coverStrip(bitmap).also { strips.put(url, it) }
        }
    }
}

// Coil 在内存缓存未命中后才调用 Fetcher。短暂停留就离屏时，取消会在读盘或下载前生效。
// 停止滚动立即放行；慢滑时最多等 64ms，不必等到手指松开。返回 null 交回默认 Fetcher。
internal const val CoverScrollWaitMillis = 64L

internal fun scrollingCoverFetcher(
    isScrolling: () -> Boolean,
    waitMillis: Long = CoverScrollWaitMillis,
) = Fetcher {
    if (isScrolling()) {
        withTimeoutOrNull(waitMillis) { snapshotFlow { isScrolling() }.first { !it } }
    }
    null
}

/** 只重用 Coil 已解码的封面。缓存里每张图仅保存一条 160 × 64 像素的渐进模糊带，按字节数限容。 */
@Composable
internal fun WorkCover(
    art: WorkArt,
    title: String,
    modifier: Modifier,
    gridState: LazyStaggeredGridState? = null,
    scale: ContentScale = ContentScale.Crop,
    allowRetry: Boolean = true,
    needsStrip: Boolean = true,
    onBitmap: ((ImageBitmap) -> Unit)? = null,
    onReady: () -> Unit = {},
    onSize: ((width: Int, height: Int) -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = key(art) { rememberCoroutineScope() }
    var attempt by remember(art) { mutableIntStateOf(0) }
    var failed by remember(art, attempt) { mutableStateOf(false) }
    var loading by remember(art, attempt) { mutableStateOf(true) }
    // 软件位图仍由 Coil 预上传给 GPU。色带就绪后不重建请求，避免重复触发 onSuccess。
    val request = remember(context, art, attempt, needsStrip, gridState) {
        ImageRequest.Builder(context).data(art.url)
            .allowHardware(!needsStrip || art.strip != null)
            .setParameter("attempt", attempt, memoryCacheKey = null)
            .apply {
                // 只对滚动中刚进入的卡片安装，已显示的卡片不订阅滚动状态，手动重试也不等待。
                if (attempt == 0 && gridState != null && Snapshot.withoutReadObservation { gridState.isScrollInProgress }) {
                    fetcherFactory<Uri> { _, _, _ -> scrollingCoverFetcher(isScrolling = { gridState.isScrollInProgress }) }
                }
            }
            .build()
    }
    val dark = NexioTheme.isDark
    Box(modifier.background(NexioTheme.colorScheme.onSurface.copy(alpha = 0.045f)), contentAlignment = Alignment.Center) {
        AsyncImage(
            model = request,
            contentDescription = title,
            contentScale = scale,
            filterQuality = FilterQuality.Medium,
            modifier = Modifier.fillMaxSize(),
            onError = {
                loading = false
                failed = true
                onReady()
            },
            onSuccess = { state ->
                loading = false
                failed = false
                val bitmap = (state.result.drawable as? BitmapDrawable)?.bitmap
                if (bitmap != null && bitmap.width > 0 && bitmap.height > 0) {
                    onBitmap?.invoke(bitmap.asImageBitmap())
                    onSize?.invoke(bitmap.width, bitmap.height)
                }
                if (!needsStrip || bitmap == null || art.strip != null) {
                    onReady()
                } else {
                    scope.launch {
                        try {
                            if (gridState != null && gridState.isScrollInProgress) {
                                snapshotFlow { gridState.isScrollInProgress }.first { !it }
                            }
                            art.prepare(bitmap)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            // 取样失败仍可打开原图，文字区域使用默认底色。
                        } finally {
                            onReady()
                        }
                    }
                }
            },
        )
        if (loading) {
            var waiting by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(160)
                waiting = true
            }
            if (waiting) TilePulseOverlay(dark, rememberTilePulse(), Modifier.matchParentSize())
        }
        if (failed && allowRetry) {
            Icon(
                NexioIcons.Refresh,
                t(R.string.local_ui_0138),
                Modifier.size(44.dp).clip(ContinuousCapsule).clickable(role = Role.Button) { attempt++ }.padding(12.dp),
                tint = NexioTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
        }
    }
}

/** 封面保持原比例，底部纹理向信息区延伸，暗色渐变保证浅色作品上的白字对比度。 */
internal fun Modifier.coverBand(art: WorkArt) = drawWithCache {
    val strip = art.strip
    val overlap = 16.dp.roundToPx()
    val dstSize = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
    val fadeTopLeft = androidx.compose.ui.geometry.Offset(0f, -overlap.toFloat())
    val fadeSize = androidx.compose.ui.geometry.Size(size.width, size.height + overlap)
    // 底部遮罩：整体淡出提前，信息带上缘基本透出镜像纹理，深色只压在下半部保证白字可读。
    val fade = Brush.verticalGradient(
        0f to Color.Transparent,
        0.30f to Color(0x4013161F),
        0.62f to Color(0x8F13161F),
        0.86f to Color(0xC213161F),
        1f to Color(0xCC10121A),
        startY = -overlap.toFloat(),
        endY = size.height,
    )
    onDrawBehind {
        if (strip != null) {
            drawImage(strip, dstSize = dstSize, filterQuality = FilterQuality.Low)
        } else {
            drawRect(Color(0xFF727B8A))
        }
        drawRect(fade, topLeft = fadeTopLeft, size = fadeSize)
    }
}

internal fun Modifier.coverWash(art: WorkArt, surface: Color) = drawWithCache {
    val strip = art.strip
    val mask = Brush.horizontalGradient(listOf(surface.copy(alpha = 0f), surface), endX = size.width * 0.9f)
    onDrawBehind {
        if (strip != null) {
            drawImage(
                strip,
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                alpha = 0.13f,
            )
            drawRect(mask)
        }
    }
}

@Composable
internal fun WorkHeart(
    work: Illust,
    store: FavoritesStore,
    modifier: Modifier = Modifier,
    overImage: Boolean = false,
    dense: Boolean = false,
) {
    // 按作品 id 派生，避免任意作品收藏变化都把屏幕上所有爱心一起重组。
    val liked by remember(store, work.id) { derivedStateOf { store.contains(work.id) } }
    val retry by remember(store, work.id) { derivedStateOf { store.needsRetry(work.id) } }
    val syncing by remember(store, work.id) { derivedStateOf { store.syncing(work.id) } }
    val colors = NexioTheme.colorScheme
    val pink = if (NexioTheme.isDark || overImage) Color(0xFFFF7797) else Color(0xFFD33963)
    val tint = when {
        liked -> pink
        overImage -> Color.White
        else -> colors.onSurface.copy(alpha = 0.8f)
    }
    val pulse by animateFloatAsState(if (liked) 1.12f else 1f, label = "workHeart")
    val label = when {
        retry -> t(R.string.sync_retry_hint)
        syncing -> t(R.string.syncing)
        liked -> t(R.string.liked)
        else -> t(R.string.like)
    }
    Box(modifier.clip(ContinuousCapsule).bookmarkGesture(store, work), contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(if (dense) 21.dp else 32.dp).background(
                if (overImage) Color.Black.copy(alpha = 0.43f) else tint.copy(alpha = 0.09f),
                ContinuousCapsule,
            ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (liked) PexiovIcons.HeartFilled else PexiovIcons.Heart,
                label,
                Modifier.size(if (dense) 13.dp else 18.dp).graphicsLayer {
                    scaleX = pulse
                    scaleY = pulse
                },
                tint = tint,
            )
            if (retry || syncing) {
                Box(
                    Modifier.align(Alignment.TopEnd).size(7.dp)
                        .background(if (retry) Color(0xFFFFB64A) else colors.primary, ContinuousCapsule),
                )
            }
        }
    }
}
