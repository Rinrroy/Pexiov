package com.nexio.pixiv.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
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
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.ContinuousCapsule
import com.nexio.pixiv.R
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.PexiovIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val StripWidth = 160
private const val StripHeight = 64
private const val MaxStripCacheBytes = 6 * 1024 * 1024

/** 用积分图在常数时间内求任意半径的均值。上缘保留细节，往下逐行增大模糊半径。 */
internal fun blurCoverStrip(pixels: IntArray, width: Int, height: Int): IntArray {
    require(width > 0 && height > 0 && pixels.size == width * height)
    val stride = width + 1
    val sums = IntArray(stride * (height + 1))
    val out = IntArray(pixels.size) { 0xff000000.toInt() }
    for (shift in 0..16 step 8) {
        for (y in 0 until height) {
            var row = 0
            for (x in 0 until width) {
                row += (pixels[y * width + x] ushr shift) and 255
                val pos = (y + 1) * stride + x + 1
                sums[pos] = row + sums[pos - stride]
            }
        }
        for (y in 0 until height) {
            val radius = y * 12 / height
            val top = (y - radius).coerceAtLeast(0)
            val bottom = (y + radius + 1).coerceAtMost(height)
            for (x in 0 until width) {
                val left = (x - radius).coerceAtLeast(0)
                val right = (x + radius + 1).coerceAtMost(width)
                val sum = sums[bottom * stride + right] - sums[top * stride + right] -
                    sums[bottom * stride + left] + sums[top * stride + left]
                val average = sum / ((right - left) * (bottom - top))
                val index = y * width + x
                out[index] = out[index] or (average shl shift)
            }
        }
    }
    return out
}

// 按解码后的像素占用限容（约 6 MB），提分辨率后内存仍有上限，不会无限涨。
private val strips = object : android.util.LruCache<String, ImageBitmap>(MaxStripCacheBytes) {
    override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
}
private val stripDispatcher = Dispatchers.Default.limitedParallelism(2)

private fun coverStrip(bitmap: Bitmap): ImageBitmap {
    val sample = createBitmap(StripWidth, StripHeight)
    val canvas = Canvas(sample)
    val src = Rect(0, (bitmap.height - bitmap.width / 2).coerceAtLeast(0), bitmap.width, bitmap.height)
    canvas.scale(1f, -1f, 0f, StripHeight / 2f)
    canvas.drawBitmap(bitmap, src, Rect(0, 0, StripWidth, StripHeight), Paint(Paint.FILTER_BITMAP_FLAG))
    val pixels = IntArray(StripWidth * StripHeight)
    sample.getPixels(pixels, 0, StripWidth, 0, 0, StripWidth, StripHeight)
    sample.setPixels(blurCoverStrip(pixels, StripWidth, StripHeight), 0, StripWidth, 0, 0, StripWidth, StripHeight)
    return sample.asImageBitmap()
}

internal class WorkArt(val url: String) {
    var strip by mutableStateOf(strips.get(url))
        private set

    /**
     * 色带取样：单独拉一张 160px 宽的软件位图，只让这张小图走 CPU 解码，
     * 展示用封面继续用硬件位图，不再为了取像素把全量封面都关掉硬件加速。
     */
    suspend fun prepare(context: Context) {
        if (strip != null || url.isBlank()) return
        val bitmap = withContext(Dispatchers.IO) {
            val request = ImageRequest.Builder(context)
                .data(url)
                // 色带取样只有 160px，不能写进展示封面的内存缓存键（Coil 默认键只按 URL，不含尺寸），
                // 否则详情页占位直接取到这张 160px 小图，比列表缩略图还糊。
                .memoryCacheKey("cover-strip:$url")
                .size(StripWidth)
                .allowHardware(false)
                .build()
            ((context.imageLoader.execute(request) as? SuccessResult)?.drawable as? BitmapDrawable)?.bitmap
        } ?: return
        strip = withContext(stripDispatcher) {
            strips.get(url) ?: coverStrip(bitmap).also { strips.put(url, it) }
        }
    }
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
    onBitmap: ((ImageBitmap) -> Unit)? = null,
    onReady: () -> Unit = {},
    onSize: ((width: Int, height: Int) -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = key(art) { rememberCoroutineScope() }
    var attempt by remember(art) { mutableIntStateOf(0) }
    var failed by remember(art, attempt) { mutableStateOf(false) }
    var loading by remember(art, attempt) { mutableStateOf(true) }
    val request = remember(context, art, attempt, gridState) {
        ImageRequest.Builder(context).data(art.url)
            .setParameter("attempt", attempt, memoryCacheKey = null)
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
                if (bitmap == null || art.strip != null) {
                    onReady()
                } else {
                    scope.launch {
                        try {
                            if (gridState != null && gridState.isScrollInProgress) {
                                snapshotFlow { gridState.isScrollInProgress }.first { !it }
                            }
                            art.prepare(context)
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
