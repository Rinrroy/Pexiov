package com.nexio.pixiv.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.ui.glass.AppMaterialSettings

/**
 * 材质档的示意缩略图：彩色底上盖一枚小胶囊，四档的透明度 / 边光 / 折射感各不相同，
 * 让「柔光 / 液态 / 清透磨砂 / 无材质」在选项里一眼能看出来（不采真实页面，省得下拉里再起一层玻璃）。
 */
@Composable
internal fun MaterialPreviewThumb(
    level: String,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    val isNone = level == AppMaterialSettings.NONE
    Box(
        modifier = modifier
            .size(width = 46.dp, height = 32.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF7CC7FF), Color(0xFFB79CFF), Color(0xFFFFB7A8)),
                ),
            ),
    ) {
        // 底上的色块：无材质档会被实色完全盖住，其余档会透出来多少不一
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(Color(0xFF3E6BFF).copy(alpha = 0.55f), radius = size.minDimension * 0.34f, center = Offset(size.width * 0.22f, size.height * 0.78f))
            drawCircle(Color(0xFFFF5C8A).copy(alpha = 0.55f), radius = size.minDimension * 0.28f, center = Offset(size.width * 0.82f, size.height * 0.26f))
        }
        val fill: Brush = when (level) {
            AppMaterialSettings.BEST -> Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.24f)),
            )
            AppMaterialSettings.LIQUID -> Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.12f)),
            )
            AppMaterialSettings.BALANCED -> Brush.linearGradient(
                listOf(Color.White.copy(alpha = 0.68f), Color.White.copy(alpha = 0.55f)),
            )
            else -> Brush.linearGradient(
                listOf(NexioTheme.colorScheme.surfaceContainerHigh, NexioTheme.colorScheme.surfaceContainerHigh),
            )
        }
        val edge = when (level) {
            AppMaterialSettings.BEST -> Color.White.copy(alpha = 0.85f)
            AppMaterialSettings.LIQUID -> Color.White.copy(alpha = 0.95f)
            AppMaterialSettings.BALANCED -> Color.White.copy(alpha = 0.55f)
            else -> NexioTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
        }
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(width = 30.dp, height = 16.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(fill)
                .border(1.dp, edge, RoundedCornerShape(8.dp)),
        ) {
            if (!isNone && level != AppMaterialSettings.BALANCED) {
                // 顶边高光：柔光 / 液态的边光
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .size(width = 10.dp, height = 2.dp)
                        .background(Color.White.copy(alpha = 0.9f), RoundedCornerShape(1.dp)),
                )
            }
        }
    }
}

/** 顶栏「渐进模糊样式」的示意缩略图：默认样式逐像素渐隐，COUI 样式是两遍高斯的硬一点的分段。 */
@Composable
internal fun BlurStylePreviewThumb(
    defaultStyle: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        modifier = modifier
            .size(width = 46.dp, height = 32.dp)
            .clip(shape)
            .background(Color(0xFFE7EEF9)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stops = if (defaultStyle) {
                arrayOf(0f to 0.85f, 0.35f to 0.55f, 0.7f to 0.22f, 1f to 0f)
            } else {
                arrayOf(0f to 0.85f, 0.28f to 0.8f, 0.42f to 0.45f, 0.58f to 0.42f, 0.78f to 0.12f, 1f to 0f)
            }
            drawRect(
                brush = Brush.verticalGradient(
                    colorStops = stops.map { (f, a) -> f to Color(0xFF5C6B82).copy(alpha = a) }.toTypedArray(),
                ),
            )
        }
        // 底下压一行小字块，显得是「滚动内容」
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .size(width = 26.dp, height = 4.dp)
                .background(Color(0xFF5C6B82).copy(alpha = 0.35f), RoundedCornerShape(2.dp)),
        )
    }
}
