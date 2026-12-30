package com.nexio.pixiv.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import coil.compose.AsyncImage
import coil.decode.DataSource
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
import kotlinx.coroutines.CoroutineStart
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

    // 缓存命中只表示倒影可用。封面和倒影共用同一个显示进度，避免任意一侧抢先出现。
    var progress by mutableFloatStateOf(0f)
        private set
    var pulse by mutableStateOf<State<Float>?>(null)
    var failed by mutableStateOf(false)

    suspend fun prepare(bitmap: Bitmap) {
        if (strip != null || url.isBlank()) return
        strip = withContext(stripDispatcher) {
            strips.get(url) ?: coverStrip(bitmap).also { strips.put(url, it) }
        }
    }

    suspend fun reveal(bitmap: Bitmap?, fromMemory: Boolean) {
        if (progress == 1f) return
        if (bitmap != null) {
            try {
                prepare(bitmap)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // 取样失败时仍显示原图和可读的信息栏。
            }
        }
        if (fromMemory) {
            progress = 1f
        } else {
            animate(0f, 1f, animationSpec = tween(160)) { value, _ -> progress = value }
        }
    }
}

/** 封面和信息栏共用不透明占位色与脉冲，只在绘制时读取动画，避免逐帧重组卡片。 */
@Composable
internal fun Modifier.coverReveal(art: WorkArt): Modifier {
    val colors = NexioTheme.colorScheme
    val base = lerp(colors.surfaceContainer, colors.onSurface, 0.045f)
    val highlight = colors.surfaceContainerHighest
    val maxAlpha = if (NexioTheme.isDark) 0.55f else 0.75f
    return drawWithContent {
        val progress = if (art.failed) 1f else art.progress
        if (progress > 0f) drawContent()
        if (progress < 1f) {
            val pulse = (art.pulse?.value ?: 0f) * maxAlpha
            drawRect(lerp(base, highlight, pulse), alpha = 1f - progress)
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
) = key(art) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var attempt by remember { mutableIntStateOf(0) }
    var loading by remember(attempt) { mutableStateOf(true) }
    // 软件位图仍由 Coil 预上传给 GPU。色带就绪后不重建请求，避免重复触发 onSuccess。
    val request = remember(context, art, attempt, needsStrip, gridState) {
        ImageRequest.Builder(context).data(art.url)
            .allowHardware(!needsStrip || art.strip != null)
            .setParameter("attempt", attempt, memoryCacheKey = null)
            .apply {
                // 带倒影的卡片由 coverReveal 统一淡入，关闭 Coil 独立的封面动画。
                if (needsStrip) crossfade(false)
                // 只对滚动中刚进入的卡片安装，已显示的卡片不订阅滚动状态，手动重试也不等待。
                if (attempt == 0 && gridState != null && Snapshot.withoutReadObservation { gridState.isScrollInProgress }) {
                    fetcherFactory<Uri> { _, _, _ -> scrollingCoverFetcher(isScrolling = { gridState.isScrollInProgress }) }
                }
            }
            .build()
    }
    Box(modifier.background(NexioTheme.colorScheme.onSurface.copy(alpha = 0.045f)), contentAlignment = Alignment.Center) {
        AsyncImage(
            model = request,
            contentDescription = title,
            contentScale = scale,
            filterQuality = FilterQuality.Medium,
            modifier = if (needsStrip) Modifier.fillMaxSize().coverReveal(art) else Modifier.fillMaxSize(),
            onError = {
                loading = false
                art.failed = true
                onReady()
            },
            onSuccess = { state ->
                art.failed = false
                val bitmap = (state.result.drawable as? BitmapDrawable)?.bitmap
                if (bitmap != null && bitmap.width > 0 && bitmap.height > 0) {
                    onBitmap?.invoke(bitmap.asImageBitmap())
                    onSize?.invoke(bitmap.width, bitmap.height)
                }
                if (!needsStrip) {
                    loading = false
                    onReady()
                } else {
                    val fromMemory = state.result.dataSource == DataSource.MEMORY_CACHE
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        art.reveal(bitmap, fromMemory)
                        loading = false
                        onReady()
                    }
                }
            },
        )
        if (loading) {
            var waiting by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) {
                delay(160)
                waiting = art.progress == 0f
            }
            if (waiting) {
                val pulse = rememberTilePulse()
                if (needsStrip) {
                    DisposableEffect(art, pulse) {
                        art.pulse = pulse
                        onDispose { art.pulse = null }
                    }
                } else {
                    TilePulseOverlay(NexioTheme.isDark, pulse, Modifier.matchParentSize())
                }
            }
        }
        if (art.failed && allowRetry) {
            Icon(
                NexioIcons.Refresh,
                t(R.string.local_ui_0138),
                Modifier.size(44.dp).clip(ContinuousCapsule).clickable(role = Role.Button) {
                    art.failed = false
                    attempt++
                }.padding(12.dp),
                tint = NexioTheme.colorScheme.onSurface.copy(alpha = 0.6f),
            )
        }
    }
}

/** 封面保持原比例，底部纹理向信息区延伸，暗色渐变保证浅色作品上的白字对比度。 */
@Composable
internal fun Modifier.coverBand(art: WorkArt) = coverReveal(art).drawWithCache {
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
        if (strip != null && !art.failed) {
            drawImage(strip, dstSize = dstSize, filterQuality = FilterQuality.Low)
            // 上方 16dp 跨出了信息栏的占位遮罩，也要跟随封面淡入。
            drawRect(fade, topLeft = fadeTopLeft, size = fadeSize, alpha = art.progress)
        } else {
            drawRect(Color(0xFF606A78))
        }
    }
}

internal fun Modifier.coverWash(art: WorkArt, surface: Color) = drawWithCache {
    val strip = art.strip
    val mask = Brush.horizontalGradient(listOf(surface.copy(alpha = 0f), surface), endX = size.width * 0.9f)
    onDrawBehind {
        if (strip != null && art.progress > 0f) {
            drawImage(
                strip,
                dstOffset = IntOffset.Zero,
                dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                alpha = 0.13f * art.progress,
            )
            drawRect(mask, alpha = art.progress)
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
