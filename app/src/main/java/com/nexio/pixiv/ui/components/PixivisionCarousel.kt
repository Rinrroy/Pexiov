package com.nexio.pixiv.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.PixivisionItem
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/**
 * 推荐页顶部的 pixivision 卡片：大图 + 站名 + 标题，下面一排圆点。
 *
 * 用手写的横向拖动而不是 HorizontalPager：主页本身是左右切 tab 的 pager，
 * 两层 pager 叠在一起时手势会互相抢，滑到边界就漏给外层、直接翻到排行页。
 * 这里把拖动事件全部 consume 掉，只让卡片自己动。
 */
@Composable
fun PixivisionCarousel(
    items: List<PixivisionItem>,
    onOpen: (PixivisionItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    var index by remember(items.size) { mutableIntStateOf(0) }
    var drag by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val pageWidth = with(density) { constraints.maxWidth.toFloat() }

        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .continuousClip(18.dp)
                    .pointerInput(items.size, pageWidth) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val moved = drag
                                index = when {
                                    moved < -pageWidth * 0.25f -> (index + 1).coerceAtMost(items.lastIndex)
                                    moved > pageWidth * 0.25f -> (index - 1).coerceAtLeast(0)
                                    else -> index
                                }
                                drag = 0f
                            },
                            onHorizontalDrag = { change, amount ->
                                // 吃掉这次拖动，外层切 tab 的 pager 就收不到
                                change.consume()
                                drag = (drag + amount).coerceIn(-pageWidth, pageWidth)
                            },
                        )
                    },
            ) {
                items.forEachIndexed { page, item ->
                    val base = (page - index) * pageWidth + drag
                    if (abs(base) <= pageWidth * 1.1f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .offset { IntOffset(base.roundToInt(), 0) }
                                .clickable { onOpen(item) },
                        ) {
                            AsyncImage(
                                model = item.coverUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            0.35f to Color.Transparent,
                                            1f to Color.Black.copy(alpha = 0.72f),
                                        ),
                                    ),
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                NexioText(
                                    text = "pixivision",
                                    style = NexioTheme.textStyles.footnote2,
                                    color = Color.White.copy(alpha = 0.85f),
                                )
                                NexioText(
                                    text = item.title,
                                    style = NexioTheme.textStyles.body1,
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            if (items.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .height(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(items.size) { page ->
                        val active = page == index
                        Box(
                            modifier = Modifier
                                .size(if (active) 7.dp else 6.dp)
                                .background(
                                    color = if (active) {
                                        NexioTheme.colorScheme.onSurface
                                    } else {
                                        NexioTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                    },
                                    shape = CircleShape,
                                ),
                        )
                    }
                }
            }
        }
    }
}
