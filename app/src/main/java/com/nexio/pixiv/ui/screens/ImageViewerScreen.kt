package com.nexio.pixiv.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nexio.pixiv.data.AppSettings

/**
 * 全屏看图 / 漫画阅读。
 *
 * 两种阅读方向（[AppSettings.readMode]，顶栏按钮可切换，选择会记住）：
 * - 0 侧翻：HorizontalPager 左右翻页，单指横滑且未放大时**不消费事件**，交给 pager；
 *   只有双指捏合或放大后的单指拖动才消费，用来平移（之前用 transformable 会无条件拦下拖动，翻不动）。
 * - 1 竖读：纵向连续滚动，一屏接一屏往下看。
 *
 * 交互：单击 = 显隐顶栏 / 页码，双击 = 1x ↔ 2.5x（侧翻模式），顶栏关闭按钮或系统返回退出。
 */
@Composable
fun ImageViewerScreen(
    urls: List<String>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    startIndex: Int = 0,
    /** 单页宽高比（宽 / 高），预留给竖读加载占位。 */
    @Suppress("UNUSED_PARAMETER") aspectRatio: Float = 0f,
) {
    val pages = urls.ifEmpty { listOf("") }
    val vertical = AppSettings.readMode == 1
    var chromeVisible by remember { mutableStateOf(true) }
    val dismiss by rememberUpdatedState(onDismiss)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (vertical) {
            val listState = rememberLazyListState(
                initialFirstVisibleItemIndex = startIndex.coerceIn(0, pages.lastIndex),
            )
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(onTap = { chromeVisible = !chromeVisible })
                    },
            ) {
                itemsIndexed(pages) { index, url ->
                    // 竖读：宽度铺满，高度按每页真实比例自适应（各页比例不一定相同）
                    AsyncImage(
                        model = url,
                        contentDescription = "${index + 1} / ${pages.size}",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .wrapContentHeight(),
                    )
                }
            }
        } else {
            PagerReader(
                pages = pages,
                startIndex = startIndex,
                onToggleChrome = { chromeVisible = !chromeVisible },
            )
        }

        AnimatedVisibility(
            visible = chromeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundIconButton(onClick = { dismiss() }) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "关闭",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Box(modifier = Modifier.weight(1f))
                RoundIconButton(
                    onClick = { AppSettings.updateReadMode(if (vertical) 0 else 1) },
                ) {
                    Icon(
                        imageVector = if (vertical) Icons.Filled.SwapHoriz else Icons.Filled.SwapVert,
                        contentDescription = if (vertical) "切换为侧翻" else "切换为竖读",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        if (pages.size > 1 && !vertical) {
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Text(
                    text = "${pages.size}P · 左右翻页",
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 13.sp,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(bottom = 24.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.42f))
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                )
            }
        }
    }
}

@Composable
private fun PagerReader(
    pages: List<String>,
    startIndex: Int,
    onToggleChrome: () -> Unit,
) {
    val pagerState = rememberPagerState(
        initialPage = startIndex.coerceIn(0, pages.lastIndex),
        pageCount = { pages.size },
    )
    val scale = remember { mutableFloatStateOf(1f) }
    val offset = remember { mutableStateOf(Offset.Zero) }

    // 换页把缩放与位移收回，避免带着上一页的放大状态看下一页
    LaunchedEffect(pagerState.currentPage) {
        scale.floatValue = 1f
        offset.value = Offset.Zero
    }

    Box(modifier = Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = scale.floatValue <= 1.01f,
            beyondViewportPageCount = 1,
        ) { index ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            do {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.count { it.pressed }
                                val zoom = event.calculateZoom()
                                val pan = event.calculatePan()
                                val zoomed = scale.floatValue > 1.01f
                                if (pressed > 1 || zoomed) {
                                    if (zoom != 1f) {
                                        scale.floatValue = (scale.floatValue * zoom).coerceIn(1f, 6f)
                                    }
                                    offset.value = if (scale.floatValue > 1f) {
                                        offset.value + pan
                                    } else {
                                        Offset.Zero
                                    }
                                    event.changes.forEach { change ->
                                        if (change.positionChanged()) change.consume()
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { onToggleChrome() },
                            onDoubleTap = {
                                if (scale.floatValue > 1.01f) {
                                    scale.floatValue = 1f
                                    offset.value = Offset.Zero
                                } else {
                                    scale.floatValue = 2.5f
                                }
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = pages[index],
                    contentDescription = "${index + 1} / ${pages.size}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale.floatValue
                            scaleY = scale.floatValue
                            translationX = offset.value.x
                            translationY = offset.value.y
                        },
                )
            }
        }

        if (pages.size > 1) {
            Text(
                text = "${pagerState.currentPage + 1} / ${pages.size}",
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 13.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.42f))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun RoundIconButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.42f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}
