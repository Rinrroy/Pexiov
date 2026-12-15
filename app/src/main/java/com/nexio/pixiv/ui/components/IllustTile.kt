package com.nexio.pixiv.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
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
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.Illust
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 网格卡片：照搬 MGAide「近期上新」卡片口径。
 *
 * · 方形封面 + 底部「倒影玻璃」模糊带（见 [IllustReflectionArtwork]）；
 * · 文字全部编排在底部模糊带内，不在平铺图上盖渐变；
 * · 信息区底色 = 封面主色压暗 48%，取不到用黑；
 * · 角标（名次 / 收藏数）也都收进底部模糊带里，不压在上方图片上。
 */
@Composable
fun IllustTile(
    illust: Illust,
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    // 行高系数：紧凑 0.85 / 标准 1.0 / 宽松 1.2（沿用设置页「排列行高」）
    val scale = when (AppSettings.gridRowScale) {
        0 -> 0.85f
        1 -> 1.0f
        2 -> 1.2f
        else -> 1.0f
    }
    // 四列起格子收窄：信息区改为单行标题 + 收藏数同行
    val dense = AppSettings.gridColumns >= 4

    val context = LocalContext.current
    val url = if (AppSettings.masterImage) illust.masterUrl else illust.thumbUrl

    // ① 封面位图（512px，软件位图 —— 取色和 mesh 都要读像素）
    val artwork by produceState<CardArtwork?>(initialValue = null, key1 = url) {
        if (url.isBlank()) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(url)
                    .size(IllustArtworkSizePx)
                    .allowHardware(false)
                    .build()
                val bitmap =
                    (context.imageLoader.execute(request) as? SuccessResult)?.drawable?.toBitmap()
                bitmap?.let { CardArtwork(it, dominantCardColor(it)) }
            } catch (_: Exception) {
                null
            }
        }
    }

    // ② 倒影（mesh + 模糊，放后台算）
    val reflection by produceState<Bitmap?>(initialValue = null, key1 = artwork) {
        val source = artwork?.bitmap
        if (source == null) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.Default) {
            runCatching { createIllustReflection(source) }.getOrNull()
        }
    }

    val cardArtwork = artwork
    val fallbackColor = remember(illust.id) { fallbackCardColor(illust.id) }

    Card(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f / (1f + CardInfoFraction * scale)),
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(
            color = cardArtwork?.infoColor ?: fallbackColor,
            contentColor = Color.White,
        ),
    ) {
        Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
            val clear = cardArtwork?.bitmap
            val reflected = reflection
            if (clear != null && reflected != null) {
                IllustReflectionArtwork(
                    clearArtwork = clear,
                    reflectedArtwork = reflected,
                    clearArtworkHeight = Dp.Unspecified,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (clear != null) {
                Image(
                    bitmap = remember(clear) { clear.asImageBitmap() },
                    contentDescription = illust.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                AsyncImage(
                    model = url,
                    contentDescription = illust.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // 信息区：压在底部模糊带上，标题在上、作者 + 收藏数在下
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(
                        start = if (dense) 8.dp else 12.dp,
                        end = if (dense) 8.dp else 12.dp,
                        bottom = if (dense) 8.dp else 12.dp,
                        top = if (dense) 8.dp else 12.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                NexioText(
                    text = illust.title,
                    style = if (dense) NexioTheme.textStyles.footnote1 else NexioTheme.textStyles.body2,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = if (dense) 1 else 2,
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

/** 信息区占卡片高度比例（卡高 = 宽 × (1 + 比例 × 行高系数)，标准档 220:290 同 MGAide 近期上新）。 */
private const val CardInfoFraction = 0.32f

/** 一张卡片所需的两样东西：封面位图 + 信息区底色（必须同时就绪，避免先出图再变色）。 */
private class CardArtwork(
    val bitmap: Bitmap,
    val infoColor: Color,
)

/** 信息区底色 = 封面主色压暗 48%（MGAide / Melox 口径），取不到用纯黑。必须后台调用。 */
private fun dominantCardColor(bitmap: Bitmap): Color = runCatching {
    val dominant = Palette.from(bitmap)
        .generate()
        .getDominantColor(Color.Black.toArgb())
    lerp(Color(dominant), Color.Black, 0.48f)
}.getOrDefault(Color.Black)

/** 封面未就绪时的占位色：按 id 取一个偏冷的深色，不做灰块。 */
private fun fallbackCardColor(id: Long): Color = when ((id % 6).toInt()) {
    0 -> Color(0xFF2C3E50)
    1 -> Color(0xFF34495E)
    2 -> Color(0xFF3B3F5C)
    3 -> Color(0xFF2F4858)
    4 -> Color(0xFF4A3F5C)
    else -> Color(0xFF3A4A3F)
}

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
