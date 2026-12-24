package com.nexio.pixiv.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.theme.NexioTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** 未拿到图片比例前的占位格比例：高 = 宽 × 2。 */
internal const val TilePlaceholderRatio = 0.5f

/** 预览阶段向服务端要的极小边长：够快回来，放大后就是一层糊的颜色像素。 */
private const val PreviewRequestPx = 64

/** 完整卡片封面的目标长边。 */
internal const val TileArtworkSizePx = 512

/** 仅用于取主色的采样位图边长。 */
private const val PaletteSampleSizePx = 96

/** 占位格（骨架 / 卡片等待首张预览）的脉冲透明度：0.35 ↔ 1 循环。 */
@Composable
internal fun rememberTilePulse(): State<Float> =
    rememberInfiniteTransition(label = "tilePulse").animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 760, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "tilePulseAlpha",
    )

/** 占位格：NexioUI 卡片底色（surfaceContainer）+ 脉冲特效，数据 / 预览没回来前先占住网格。 */
@Composable
internal fun TileSkeleton(modifier: Modifier = Modifier) {
    val isDark = NexioTheme.colorScheme.surface.luminance() < 0.5f
    val base = NexioTheme.colorScheme.surfaceContainer
    val pulse = rememberTilePulse()
    Card(
        modifier = modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(
            color = base,
            contentColor = NexioTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(TilePlaceholderRatio)) {
            TilePulseOverlay(isDark = isDark, pulse = pulse, modifier = Modifier.matchParentSize())
        }
    }
}

/** 卡片等待首张预览时的脉冲层：叠在占位底色上，只在绘制期读动画值。 */
@Composable
internal fun TilePulseOverlay(
    isDark: Boolean,
    pulse: State<Float>,
    modifier: Modifier = Modifier,
) {
    val maxAlpha = if (isDark) 0.55f else 0.75f
    Box(
        modifier = modifier
            .graphicsLayer { alpha = pulse.value * maxAlpha }
            .background(NexioTheme.colorScheme.surfaceContainerHighest),
    )
}

/** 预览阶段素材：清晰小图 + 由它取出的信息区主色。 */
internal class CardPreview(
    val bitmap: Bitmap,
    val infoColor: Color,
) {
    val byteSize: Int get() = bitmap.byteCount
}

/** 完整素材：清晰封面位图 + 信息区主色。 */
internal class CardArtwork(
    val bitmap: Bitmap,
    val infoColor: Color,
) {
    val byteSize: Int get() = bitmap.byteCount
}

/**
 * 卡片素材缓存 + 并发限流：
 * · 列表滚动回来不再重复下载/解码/取色/做倒影，降低卡顿与功耗；
 * · 解码与 blur 最多 4 路并发，避免一屏几十张同时抢占 CPU/IO；
 * · 两段加载：先 64px 预览（色块先回来淡入），再 512px 完整素材（倒影 + 主色就绪后整卡淡入）。
 */
internal object CardCache {
    private val cache = object : LruCache<String, CardArtwork>(28 * 1024 * 1024) {
        override fun sizeOf(key: String, value: CardArtwork): Int = value.byteSize
    }

    private val previewCache = object : LruCache<String, CardPreview>(4 * 1024 * 1024) {
        override fun sizeOf(key: String, value: CardPreview): Int = value.byteSize
    }

    // 加载挂起时仍占一个名额。详情页的 Coil 请求不会排在整批缩略图之后。
    private val slots = Semaphore(4)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private class Flight {
        val observers = mutableListOf<(CardPreview) -> Unit>()
        lateinit var result: Deferred<CardArtwork?>
    }

    // 仅在 Main 上访问。所有卡片共用相同的预览、封面尺寸和材质参数。
    private val flights = mutableMapOf<String, Flight>()

    fun peek(url: String): CardArtwork? = cache.get(url)

    fun peekPreview(url: String): CardPreview? = previewCache.get(url)

    /**
     * 先回预览（命中缓存则跳过），通过 [onPreview] 在主线程回调；再拿完整素材。
     * 取消（滚出屏幕）时协程取消，不再发后续请求。
     */
    suspend fun load(
        context: Context,
        imageLoader: ImageLoader,
        url: String,
        onPreview: (CardPreview) -> Unit,
    ): CardArtwork? {
        if (url.isBlank()) return null
        return withContext(Dispatchers.Main.immediate) {
            cache.get(url)?.let { return@withContext it }
            val flight = flights.getOrPut(url) {
                val next = Flight()
                next.result = scope.async(Dispatchers.IO) {
                    slots.withPermit {
                        loadOnce(context.applicationContext, imageLoader, url, next)
                    }
                }
                next
            }
            flight.observers.add(onPreview)
            try {
                previewCache.get(url)?.let(onPreview)
                flight.result.await()
            } finally {
                flight.observers.remove(onPreview)
                if (flight.observers.isEmpty()) {
                    flights.remove(url)
                    flight.result.cancel()
                }
            }
        }
    }

    private suspend fun loadOnce(
        context: Context,
        imageLoader: ImageLoader,
        url: String,
        flight: Flight,
    ): CardArtwork? {
        cache.get(url)?.let { return it }
        if (previewCache.get(url) == null) {
            val preview = buildPreview(context, imageLoader, url)
            if (preview != null) {
                withContext(Dispatchers.Main.immediate) {
                    previewCache.put(url, preview)
                    flight.observers.forEach { it(preview) }
                }
            }
        }
        currentCoroutineContext().ensureActive()
        val artwork = buildCardArtwork(context, imageLoader, url) ?: return null
        currentCoroutineContext().ensureActive()
        cache.put(url, artwork)
        previewCache.remove(url)
        return artwork
    }

    private suspend fun buildPreview(
        context: Context,
        imageLoader: ImageLoader,
        url: String,
    ): CardPreview? = try {
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(PreviewRequestPx)
            .allowHardware(false)
            .build()
        val raw = (imageLoader.execute(request) as? SuccessResult)?.drawable?.toBitmap()
            ?: return null
        // 预览也保持清晰；完整图回来前仅用小图等比预览，信息栏主色同步从预览取。
        CardPreview(raw, dominantCardColor(raw))
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        null
    }

    private suspend fun buildCardArtwork(
        context: Context,
        imageLoader: ImageLoader,
        url: String,
    ): CardArtwork? = try {
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(TileArtworkSizePx)
            .allowHardware(false)
            .build()
        val bitmap = (imageLoader.execute(request) as? SuccessResult)?.drawable?.toBitmap()
            ?: return null
        // 中心采样只用来取信息栏主色，不额外保留小图。
        val sample = bitmap.centerCropAndScale(PaletteSampleSizePx)
        val color = dominantCardColor(sample)
        bitmap.prepareToDraw()
        CardArtwork(bitmap, color)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        null
    }
}

/**
 * 信息区底色：从封面取主色后做「低饱和 + 中明度」处理（不是系统莫奈取色）：
 * 色相沿用原图气质，饱和度收到 30% 以内、亮度提到 39%–45%，不再压成脏黑块；白字对比度仍够用。
 * 取不到主色时回落中性灰蓝。必须后台调用。
 */
internal fun dominantCardColor(bitmap: Bitmap): Color = runCatching {
    val dominant = Palette.from(bitmap)
        .maximumColorCount(8)
        .generate()
        .getDominantColor(Color(0xFF6B7280).toArgb())
    mutedCardColor(Color(dominant))
}.getOrDefault(Color(0xFF454C58))

/** 把任意颜色压成低饱和、中明度的卡片底色：keep 原色相，饱和度最多 30%，亮度 39–45%。 */
internal fun mutedCardColor(color: Color): Color {
    val r = color.red
    val g = color.green
    val b = color.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val lightness = (max + min) / 2f
    val delta = max - min
    val saturation = if (delta == 0f) 0f else delta / (1f - kotlin.math.abs(2f * lightness - 1f))
    val hue = when {
        delta == 0f -> 0f
        max == r -> ((((g - b) / delta) % 6f) + 6f) % 6f
        max == g -> (b - r) / delta + 2f
        else -> (r - g) / delta + 4f
    } / 6f
    val outSaturation = (saturation * 0.42f).coerceIn(0.04f, 0.30f)
    val outLightness = (0.40f + (lightness - 0.5f) * 0.10f).coerceIn(0.39f, 0.45f)
    return hslToColor(hue.coerceIn(0f, 1f), outSaturation, outLightness)
}

/** HSL → Compose Color（h/s/l 均在 0..1）。 */
private fun hslToColor(h: Float, s: Float, l: Float): Color {
    val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
    val hp = h * 6f
    val x = c * (1f - kotlin.math.abs(hp % 2f - 1f))
    val (r1, g1, b1) = when {
        hp < 1f -> Triple(c, x, 0f)
        hp < 2f -> Triple(x, c, 0f)
        hp < 3f -> Triple(0f, c, x)
        hp < 4f -> Triple(0f, x, c)
        hp < 5f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    val m = l - c / 2f
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = 1f,
    )
}

/** 取中心方形并缩到指定边长，仅用于取色。 */
private fun Bitmap.centerCropAndScale(sizePx: Int): Bitmap {
    val cropSize = minOf(width, height).coerceAtLeast(1)
    val cropped = Bitmap.createBitmap(
        this,
        (width - cropSize) / 2,
        (height - cropSize) / 2,
        cropSize,
        cropSize,
    )
    val scaled = Bitmap.createScaledBitmap(cropped, sizePx, sizePx, true)
    if (cropped !== this && cropped !== scaled) cropped.recycle()
    return scaled
}
