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
import androidx.compose.ui.graphics.lerp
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

/** 预览小图的轻微盒式模糊半径（64px 图上 1px，放大铺满卡片后是柔和的色块）。 */
private const val PreviewBlurRadius = 1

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

/** 占位格：灰底圆角卡（高 = 宽 × 2）+ 脉冲特效，数据 / 预览没回来前先占住网格。 */
@Composable
internal fun TileSkeleton(modifier: Modifier = Modifier) {
    val isDark = NexioTheme.colorScheme.surface.luminance() < 0.5f
    val base = if (isDark) Color(0xFF2B2B30) else Color(0xFFE7E7EC)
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

/** 卡片等待首张预览时的脉冲层：叠在占位灰底上，只在绘制期读动画值。 */
@Composable
internal fun TilePulseOverlay(
    isDark: Boolean,
    pulse: State<Float>,
    modifier: Modifier = Modifier,
) {
    val maxAlpha = if (isDark) 0.09f else 0.55f
    Box(
        modifier = modifier
            .graphicsLayer { alpha = pulse.value * maxAlpha }
            .background(if (isDark) Color(0xFF3A3A44) else Color.White),
    )
}

/** 预览阶段素材：极小模糊位图 + 由它取出的信息区主色。 */
internal class CardPreview(
    val bitmap: Bitmap,
    val infoColor: Color,
) {
    val byteSize: Int get() = bitmap.byteCount
}

/** 完整素材：封面位图 + 倒影位图 + 信息区底色，三者同时就绪才算加载成功。 */
internal class CardArtwork(
    val bitmap: Bitmap,
    val reflection: Bitmap,
    val infoColor: Color,
) {
    val byteSize: Int get() = bitmap.byteCount + reflection.byteCount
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
        // 极小图先轻微模糊一遍：放大铺满卡片后是柔和色块，不会出现像素阶梯
        val soft = raw.copy(Bitmap.Config.ARGB_8888, true)
        if (soft != null) blurInPlace(soft, PreviewBlurRadius)
        val previewBitmap = soft ?: raw
        CardPreview(previewBitmap, dominantCardColor(previewBitmap))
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
            .size(IllustArtworkSizePx)
            .allowHardware(false)
            .build()
        val bitmap = (imageLoader.execute(request) as? SuccessResult)?.drawable?.toBitmap()
            ?: return null
        // 同一张 96px 小图干两件事：取主色 + 造倒影（避免扫两遍 512px 位图）
        val small = bitmap.centerCropAndScale(ReflectionSizePx)
        val reflection = runCatching { createIllustReflectionFromSmall(small) }.getOrElse { small }
        val color = dominantCardColor(small)
        bitmap.prepareToDraw()
        reflection.prepareToDraw()
        CardArtwork(bitmap, reflection, color)
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (_: Exception) {
        null
    }
}

/** 信息区底色 = 封面主色压暗 48%（MGAide / Melox 口径），取不到用纯黑。必须后台调用。 */
internal fun dominantCardColor(bitmap: Bitmap): Color = runCatching {
    val dominant = Palette.from(bitmap)
        .maximumColorCount(8)
        .generate()
        .getDominantColor(Color.Black.toArgb())
    lerp(Color(dominant), Color.Black, 0.48f)
}.getOrDefault(Color.Black)
