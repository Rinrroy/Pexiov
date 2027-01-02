package com.nexio.pixiv.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.PixivisionItem
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 推荐页顶部的 pixivision 卡片：大图 + 站名 + 标题，下面一排圆点。
 *
 * 用 HorizontalPager 但页数开到极大、取模映射，等于无限循环：既保留库自带的甩动曲线，
 * 又永远到不了首尾——到边界不消费手势就会漏给主页切 tab 的 pager，那才是「滑着滑着跳到排行」的根因。
 */
@Composable
fun PixivisionCarousel(
    items: List<PixivisionItem>,
    onOpen: (PixivisionItem) -> Unit,
    onOpenArchive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val count = items.size
    val startPage = remember(count) { Int.MAX_VALUE / 2 - (Int.MAX_VALUE / 2) % count }
    val pagerState = rememberPagerState(initialPage = startPage) { Int.MAX_VALUE }

    // 四页常驻后推荐页离屏仍在组合中：页面不可见时停掉自动轮播，避免后台翻页/加载图片。
    val pageVisible = LocalPageVisible.current
    // 自动轮播：用户正在拖动时等松手后再重新计时，避免刚划完立刻又被自动翻走
    LaunchedEffect(pagerState, count, pageVisible) {
        if (count <= 1 || !pageVisible) return@LaunchedEffect
        while (true) {
            delay(AutoPlayIntervalMillis)
            if (pagerState.isScrollInProgress) {
                snapshotFlow { pagerState.isScrollInProgress }.first { !it }
                delay(AutoPlaySettleDelayMillis)
            }
            try {
                pagerState.animateScrollToPage(
                    page = pagerState.currentPage + 1,
                    animationSpec = tween(AutoPlayScrollMillis, easing = FastOutSlowInEasing),
                )
            } catch (cancel: CancellationException) {
                if (!isActive) throw cancel
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            // 轮播容器本身全宽（翻页不被页面内边距裁切），卡片左右保留 16dp 留白
            contentPadding = PaddingValues(horizontal = 16.dp),
            pageSpacing = 10.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val item = items[page % count]
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .continuousClip(18.dp)
                    .combinedClickable(
                        onClick = { onOpen(item) },
                        onLongClick = onOpenArchive,
                    ),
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
                                0.55f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.64f),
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
        if (count > 1) {
            PixivisionPageIndicator(pagerState = pagerState, count = count)
        }
    }
}

private const val AutoPlayIntervalMillis = 6_000L
private const val AutoPlayScrollMillis = 650
private const val AutoPlaySettleDelayMillis = 1_200L

/**
 * 翻页指示器：参考 NexioSchedule 小组件页的 PagerPageIndicator。
 * 位置用 pager 的连续页码，圆点宽度与颜色按重合度逐帧插值，相邻两页切换时宽度连续流动；
 * 位置在绘制阶段读取，拖动只脏这条 Canvas，点圆点也能跳页。
 */
@Composable
private fun PixivisionPageIndicator(
    pagerState: androidx.compose.foundation.pager.PagerState,
    count: Int,
) {
    if (count <= 1) return
    val hapticFeedback = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val activeColor = NexioTheme.colorScheme.onSurface
    val inactiveColor = NexioTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .height(DotSize)
            .pointerInput(pagerState, count) {
                detectTapGestures { offset ->
                    val dotPx = DotSize.toPx()
                    val gapPx = DotGap.toPx()
                    val stretchPx = IndicatorStretch.toPx()
                    val total = dotPx * count + stretchPx + gapPx * (count - 1)
                    val position = carouselPosition(pagerState, count)
                    var left = (size.width - total) / 2f
                    for (index in 0 until count) {
                        val width = dotPx + stretchPx * indicatorWeight(index, position, count)
                        if (offset.x in left..(left + width)) {
                            if (index != position.roundToInt().mod(count)) {
                                hapticFeedback.performHapticFeedback(HapticFeedbackType.VirtualKey)
                                val currentBase = Math.floorMod(pagerState.currentPage, count)
                                val diff = Math.floorMod(index - currentBase, count)
                                val target = pagerState.currentPage + if (diff > count / 2) diff - count else diff
                                scope.launch {
                                    pagerState.animateScrollToPage(
                                        page = target,
                                        animationSpec = tween(450, easing = FastOutSlowInEasing),
                                    )
                                }
                            }
                            break
                        }
                        left += width + gapPx
                    }
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val dotPx = DotSize.toPx()
            val gapPx = DotGap.toPx()
            val stretchPx = IndicatorStretch.toPx()
            val total = dotPx * count + stretchPx + gapPx * (count - 1)
            val position = carouselPosition(pagerState, count)
            var left = (size.width - total) / 2f
            val centerY = size.height / 2f
            for (index in 0 until count) {
                val weight = indicatorWeight(index, position, count)
                val width = dotPx + stretchPx * weight
                val color = lerp(inactiveColor, activeColor, weight)
                if (weight == 0f) {
                    drawCircle(color, dotPx / 2f, Offset(left + dotPx / 2f, centerY))
                } else {
                    val outline = ContinuousCapsule.createOutline(Size(width, dotPx), layoutDirection, this)
                    translate(left, centerY - dotPx / 2f) { drawOutline(outline, color) }
                }
                left += width + gapPx
            }
        }
    }
}

/** 无限循环页映射到 [0, count) 的连续位置；先取模再叠加偏移，避免 Int.MAX_VALUE 转 Float 丢精度。 */
private fun carouselPosition(
    pagerState: androidx.compose.foundation.pager.PagerState,
    count: Int,
): Float {
    val currentBase = Math.floorMod(pagerState.currentPage, count)
    val raw = currentBase + pagerState.currentPageOffsetFraction
    val size = count.toFloat()
    return ((raw % size) + size) % size
}

private fun indicatorWeight(index: Int, position: Float, count: Int): Float {
    val raw = abs(position - index)
    val distance = min(raw, count - raw)
    return (1f - distance).coerceIn(0f, 1f)
}

private val DotSize = 6.dp
private val DotGap = 6.dp
private val IndicatorStretch = 12.dp
