package com.nexio.pixiv.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.progressindicator.InfiniteProgressIndicator
import com.haooz.nexioui.theme.NexioTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 占位卡：灰色卡面 + 居中无限旋转（miuix InfiniteProgressIndicator）。 */
@Composable
internal fun TilePlaceholder(
    ratio: Float,
    bandHeight: Dp,
    showSpinner: Boolean,
) {
    val isDark = NexioTheme.colorScheme.surface.luminance() < 0.5f
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(
            color = if (isDark) Color(0xFF2B2B30) else Color(0xFFE7E7EC),
            contentColor = NexioTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.fillMaxWidth().aspectRatio(ratio))
                Spacer(modifier = Modifier.fillMaxWidth().height(bandHeight))
            }
            if (showSpinner) {
                InfiniteProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
    }
}

/** 一张卡片的完整素材：封面位图 + 倒影位图 + 信息区底色，三者同时就绪才算加载成功。 */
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
 * · 解码与 blur 最多 4 路并发，避免一屏几十张同时抢占 CPU/IO。
 */
internal object CardCache {
    private val cache = object : LruCache<String, CardArtwork>(28 * 1024 * 1024) {
        override fun sizeOf(key: String, value: CardArtwork): Int = value.byteSize
    }

    private val loadDispatcher = Dispatchers.IO.limitedParallelism(4)

    fun peek(url: String): CardArtwork? = cache.get(url)

    suspend fun load(
        context: Context,
        imageLoader: ImageLoader,
        url: String,
    ): CardArtwork? {
        if (url.isBlank()) return null
        cache.get(url)?.let { return it }
        return withContext(loadDispatcher) {
            cache.get(url)?.let { return@withContext it }
            val artwork = buildCardArtwork(context, imageLoader, url) ?: return@withContext null
            cache.put(url, artwork)
            artwork
        }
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
        CardArtwork(bitmap, reflection, dominantCardColor(small))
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
