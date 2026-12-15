package com.nexio.pixiv.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.compose.LocalImageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.progressindicator.InfiniteProgressIndicator
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.Illust
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 网格卡片：照搬 MGAide「近期上新」卡片的倒影玻璃口径，并按瀑布流改成「完整封面 + 下方倒影带」：
 *
 * · 封面按作品自身比例完整铺满上方，不裁切；
 * · 封面 2/3 高度处起柔化淡入倒影（封面镜像 + mesh 扭曲 + 模糊），接缝处不硬切；
 * · 信息区底色 = 封面主色压暗 48%，倒影淡出后露出底色衬托文字；
 * · 文字（标题 / 名次 / 作者 / 收藏数）全部编排在倒影带内，不压在封面图上；
 * · 资源未就绪时显示灰色占位卡 + 无限旋转动画；图片、主色、倒影全部就绪后才整体淡入。
 */
@Composable
fun IllustTile(
    illust: Illust,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    // 封面比例：优先用作品原始宽高比，极端长图做适度收敛
    val ratio = remember(illust.id) {
        if (illust.width > 0 && illust.height > 0) {
            (illust.width.toFloat() / illust.height.toFloat()).coerceIn(0.5f, 1.6f)
        } else {
            0.75f
        }
    }
    // 行高系数：紧凑 0.85 / 标准 1.0 / 宽松 1.2（作用在倒影带高度上）
    val scale = when (AppSettings.gridRowScale) {
        0 -> 0.85f
        1 -> 1.0f
        2 -> 1.2f
        else -> 1.0f
    }
    val dense = AppSettings.gridColumns >= 4
    val bandHeight = (if (dense) 42.dp else 54.dp) * scale

    val context = LocalContext.current
    // 必须用应用注入的 ImageLoader（带 Referer）：全局单例取 i.pximg.net 会 403
    val imageLoader = LocalImageLoader.current
    val url = if (AppSettings.masterImage) illust.masterUrl else illust.thumbUrl

    val cached = remember(url) { CardCache.peek(url) }
    val artwork by produceState<CardArtwork?>(initialValue = cached, key1 = url) {
        if (value != null) return@produceState
        value = CardCache.load(context, imageLoader, url)
    }
    val ready = artwork != null
    // 完整就绪（图片 + 主色 + 倒影 + 模糊都在）才整体淡入
    val fade by animateFloatAsState(
        targetValue = if (ready) 1f else 0f,
        animationSpec = tween(durationMillis = 260),
        label = "tileFade",
    )

    Box(modifier = modifier.fillMaxWidth()) {
        // 占位卡：灰色 + 无限旋转；就绪后停转并垫在下面，淡入完成即被完全覆盖
        TilePlaceholder(
            ratio = ratio,
            bandHeight = bandHeight,
            showSpinner = !ready,
        )
        if (artwork != null) {
            val card = artwork!!
            Card(
                onClick = onClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = fade },
                insideMargin = PaddingValues(0.dp),
                colors = CardDefaults.defaultColors(
                    color = card.infoColor,
                    contentColor = Color.White,
                ),
            ) {
                Box(modifier = Modifier.fillMaxWidth().clipToBounds()) {
                    Column {
                        // 封面：按作品原始比例完整显示
                        Spacer(modifier = Modifier.fillMaxWidth().aspectRatio(ratio))
                        // 倒影带占位
                        Spacer(modifier = Modifier.fillMaxWidth().height(bandHeight))
                    }
                    // 封面 + 柔化倒影一体绘制
                    IllustReflectionArtwork(
                        clearArtwork = card.bitmap,
                        reflectedArtwork = card.reflection,
                        bandHeight = bandHeight,
                        modifier = Modifier.matchParentSize(),
                    )

                    // 信息区：全部编排在底部倒影带内
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(bandHeight)
                            .padding(
                                start = if (dense) 8.dp else 12.dp,
                                end = if (dense) 8.dp else 12.dp,
                                top = 4.dp,
                                bottom = if (dense) 6.dp else 8.dp,
                            ),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        NexioText(
                            text = illust.title,
                            style = if (dense) NexioTheme.textStyles.footnote1 else NexioTheme.textStyles.body2,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (illust.rank > 0) {
                                NexioText(
                                    text = "#${illust.rank}",
                                    style = NexioTheme.textStyles.footnote2,
                                    color = Color.White.copy(alpha = 0.68f),
                                    maxLines = 1,
                                )
                            }
                            if (!dense) {
                                NexioText(
                                    text = illust.userName,
                                    style = NexioTheme.textStyles.footnote2,
                                    color = Color.White.copy(alpha = 0.68f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                            }
                            if (illust.bookmarkCount > 0) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Icon(
                                        imageVector = NexioIcons.Favorites,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.68f),
                                        modifier = Modifier.size(if (dense) 10.dp else 12.dp),
                                    )
                                    NexioText(
                                        text = formatCount(illust.bookmarkCount),
                                        style = NexioTheme.textStyles.footnote2,
                                        color = Color.White.copy(alpha = 0.68f),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 占位卡：灰色卡面 + 居中无限旋转（miuix InfiniteProgressIndicator）。 */
@Composable
private fun TilePlaceholder(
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
private class CardArtwork(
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
private object CardCache {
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
private fun dominantCardColor(bitmap: Bitmap): Color = runCatching {
    val dominant = Palette.from(bitmap)
        .maximumColorCount(8)
        .generate()
        .getDominantColor(Color.Black.toArgb())
    lerp(Color(dominant), Color.Black, 0.48f)
}.getOrDefault(Color.Black)

/** 推荐标签卡片：缩略图当底，标签名压在上面。 */
@Composable
fun TagTile(
    tag: String,
    thumbUrl: String,
    bookmarkCount: Int,
    modifier: Modifier = Modifier,
    /** 传 null 时用父容器给的高度，便于做纵向不对称排布。 */
    aspectRatio: Float? = 1.1f,
    onClick: () -> Unit = {},
) {
    Card(
        onClick = onClick,
        modifier = modifier,
        insideMargin = PaddingValues(0.dp),
    ) {
        Box(
            modifier = if (aspectRatio != null) {
                Modifier.fillMaxWidth().aspectRatio(aspectRatio)
            } else {
                Modifier.fillMaxSize()
            },
        ) {
            if (thumbUrl.isEmpty()) {
                // 未登录没有缩略图：用主题色渐变兜底，不做灰块
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    NexioTheme.colorScheme.primary.copy(alpha = 0.85f),
                                    NexioTheme.colorScheme.primary.copy(alpha = 0.45f),
                                ),
                            ),
                        ),
                )
            }
            if (thumbUrl.isNotEmpty()) {
                AsyncImage(
                    model = thumbUrl,
                    contentDescription = tag,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                NexioText(
                    text = tag,
                    fontSize = 10.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (bookmarkCount > 0) {
                    NexioText(
                        text = "${formatCount(bookmarkCount)} 收藏",
                        fontSize = 9.sp,
                        color = Color.White.copy(alpha = 0.85f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/** 1.2万 这类紧凑数字。 */
fun formatCount(value: Int): String = when {
    value >= 10000 -> "%.1f万".format(value / 10000f)
    value >= 1000 -> "%.1fk".format(value / 1000f)
    else -> value.toString()
}
