package com.nexio.pixiv.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import top.yukonga.miuix.kmp.basic.PullToRefresh

/** 空态、登录提示和可重试的缺省页共用排版。操作保留页面自己的行为。 */
@Composable
internal fun EmptyState(
    text: String,
    modifier: Modifier = Modifier,
    detail: String? = null,
    color: Color = NexioTheme.colorScheme.onSurface.copy(alpha = 0.76f),
    action: (@Composable () -> Unit)? = null,
) {
    StateContent(text, modifier, color, loading = false, detail = detail, action = action)
}

@Composable
internal fun LoadingNote(
    modifier: Modifier = Modifier,
    text: String? = null,
    color: Color = NexioTheme.colorScheme.onSurface.copy(alpha = 0.76f),
) {
    StateContent(text ?: t(R.string.loading_progress), modifier, color, loading = true)
}

@Composable
private fun StateContent(
    text: String,
    modifier: Modifier,
    color: Color,
    loading: Boolean,
    detail: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Box(modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.widthIn(max = 320.dp).padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            StateMark(loading)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                NexioText(
                    text = text,
                    style = NexioTheme.textStyles.body2.copy(lineBreak = LineBreak.Heading),
                    fontWeight = if (loading) FontWeight.Normal else FontWeight.Medium,
                    color = color,
                    textAlign = TextAlign.Center,
                )
                if (!detail.isNullOrBlank()) {
                    NexioText(
                        detail,
                        style = NexioTheme.textStyles.footnote1,
                        color = color.copy(alpha = color.alpha * 0.8f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            action?.invoke()
        }
    }
}

/** 同一只猫：空闲时闭眼，加载时睁眼，外圈使用 NexioUI 的不定进度动画和语义。 */
@Composable
private fun StateMark(loading: Boolean) {
    val accent = NexioTheme.colorScheme.primary
    val face = remember {
        Path().apply {
            moveTo(6f, 21f)
            cubicTo(5f, 17f, 5f, 6f, 8f, 6f)
            cubicTo(10f, 6f, 15f, 10f, 17f, 12f)
            quadraticTo(24f, 10f, 31f, 12f)
            cubicTo(33f, 10f, 38f, 6f, 40f, 6f)
            cubicTo(43f, 6f, 43f, 17f, 42f, 21f)
            cubicTo(50f, 38f, 36f, 41f, 24f, 41f)
            cubicTo(12f, 41f, -2f, 38f, 6f, 21f)
            close()
        }
    }
    val mouth = remember {
        Path().apply {
            moveTo(20f, 29f)
            quadraticTo(22f, 32f, 24f, 29f)
            quadraticTo(26f, 32f, 28f, 29f)
        }
    }
    Box(Modifier.size(60.dp), contentAlignment = Alignment.Center) {
        if (loading) CircularProgressIndicator(size = 60.dp, strokeWidth = 2.dp)
        Canvas(Modifier.size(if (loading) 36.dp else 50.dp)) {
            scale(size.width / 48f, pivot = Offset.Zero) {
                val stroke = Stroke(width = 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                drawPath(face, accent.copy(alpha = 0.10f))
                drawPath(face, accent, style = stroke)
                for (xPos in 15..33 step 18) {
                    val x = xPos.toFloat()
                    if (loading) {
                        drawCircle(accent, 2f, Offset(x, 24f))
                    } else {
                        drawLine(accent, Offset(x - 2f, 24f), Offset(x + 2f, 24f), 2.4f, StrokeCap.Round)
                    }
                }
                drawPath(mouth, accent, style = stroke)
            }
        }
    }
}

/** 列表坐标里的静止起点。只加前方留白，不抵消滚动、下拉或越界回弹的位移。 */
internal data class StateSpace(
    val height: Int,
    val top: Int,
    val bottom: Int,
    val viewportWidth: Int = 0,
    val reservedScrollPx: Int = 0,
    val positioned: Boolean = true,
) {
    companion object {
        // 两个坐标同时随滚动变化，取差值才能得到静止时的起点。
        fun itemTop(height: Int, padding: Int, firstOffset: Int?, itemOffset: Int): Int =
            if (firstOffset == null) height else padding + itemOffset - firstOffset
    }

    // 平板主页在列表外给侧栏让位，末端对称留白；空间紧张时保证文案和按钮的宽度。
    fun railCompensation(windowWidth: Int, availableWidth: Int, minContentWidth: Int): Int =
        (windowWidth - viewportWidth).coerceIn(0, (availableWidth - minContentWidth).coerceAtLeast(0))

    fun leadingSpace(contentHeight: Int): Int {
        val start = top - reservedScrollPx
        return ((height - contentHeight) / 2 - start).coerceIn(0, (height - bottom - start - contentHeight).coerceAtLeast(0))
    }

    // 吸顶后换榜，加载和空态也必须留出同样的可滚动距离，否则 Lazy 布局会自动回滚。
    fun itemHeight(contentHeight: Int): Int {
        // 纯占位项只补齐不足一屏的内容。正常长列表滚到底时不额外撑开一屏。
        if (contentHeight == 0 && !positioned) return 0
        val natural = leadingSpace(contentHeight) + contentHeight
        return if (reservedScrollPx > 0) maxOf(natural, height - bottom - top + reservedScrollPx) else natural
    }
}

@Composable
private fun StateItem(space: () -> StateSpace?, content: @Composable () -> Unit) {
    val area = remember(space) { derivedStateOf(space) }
    val railWindowWidth = if (LocalHasBottomBar.current) 0 else LocalWindowInfo.current.containerSize.width
    Box(
        Modifier.fillMaxWidth().layout { measurable, constraints ->
            val bounds = area.value
            val end = bounds?.railCompensation(railWindowWidth, constraints.maxWidth, 320.dp.roundToPx()) ?: 0
            val width = constraints.maxWidth - end
            val child = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
            layout(constraints.maxWidth, bounds?.itemHeight(child.height) ?: child.height) {
                // 首次测量时 Lazy 布局尚未发布本项坐标，避免先在页头闪现一帧。
                if (bounds?.positioned == true) child.placeRelative(0, bounds.leadingSpace(child.height))
            }
        },
    ) { content() }
}

// 用状态项和首项的相对距离计入可变高度的页头、分段、间距等。首项已离屏时按自然顺序排版。
internal fun LazyListScope.stateItem(
    state: LazyListState,
    key: Any = "page-state",
    reservedScrollPx: Int = 0,
    content: @Composable () -> Unit,
) {
    item(key = key) {
        StateItem({
            val info = state.layoutInfo
            val first = info.visibleItemsInfo.firstOrNull { it.index == 0 }
            val item = info.visibleItemsInfo.firstOrNull { it.key == key }
            if (item == null && reservedScrollPx == 0) null else StateSpace(
                height = info.viewportSize.height,
                top = item?.let {
                    StateSpace.itemTop(info.viewportSize.height, info.beforeContentPadding, first?.offset, it.offset)
                } ?: info.beforeContentPadding,
                positioned = item != null,
                reservedScrollPx = reservedScrollPx,
                bottom = info.afterContentPadding,
                viewportWidth = info.viewportSize.width,
            )
        }, content)
    }
}

internal fun LazyStaggeredGridScope.stateItem(
    state: LazyStaggeredGridState,
    key: Any = "page-state",
    reservedScrollPx: Int = 0,
    content: @Composable () -> Unit,
) {
    item(key = key, span = StaggeredGridItemSpan.FullLine) {
        StateItem({
            val info = state.layoutInfo
            val first = info.visibleItemsInfo.firstOrNull { it.index == 0 }
            val item = info.visibleItemsInfo.firstOrNull { it.key == key }
            if (item == null && reservedScrollPx == 0) null else StateSpace(
                height = info.viewportSize.height,
                top = item?.let {
                    StateSpace.itemTop(info.viewportSize.height, info.beforeContentPadding, first?.offset?.y, it.offset.y)
                } ?: info.beforeContentPadding,
                positioned = item != null,
                reservedScrollPx = reservedScrollPx,
                bottom = info.afterContentPadding,
                viewportWidth = info.viewportSize.width,
            )
        }, content)
    }
}

/** 独占页面时也走滚动容器，沿用页面顶栏联动和回弹。 */
@Composable
internal fun ScrollablePageState(
    modifier: Modifier = Modifier,
    behavior: SharedScrollBehavior? = null,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable () -> Unit,
) {
    val state = rememberLazyListState()
    LazyColumn(
        state = state,
        modifier = modifier.fillMaxSize().scrollEdge(state, behavior)
            .then(if (behavior == null) Modifier else Modifier.nestedScroll(behavior.nestedScrollConnection)),
        contentPadding = padding,
    ) {
        stateItem(state, content = content)
    }
}

/** 已有内容时只显示顶部手势反馈，不遮挡或重置列表。 */
@Composable
internal fun PagePullToRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    contentPadding: PaddingValues,
    content: @Composable () -> Unit,
) {
    val color = NexioTheme.colorScheme.onSurface.copy(alpha = 0.76f)
    PullToRefresh(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
        contentPadding = contentPadding,
        color = NexioTheme.colorScheme.primary,
        refreshTexts = listOf(t(R.string.pull_refresh), t(R.string.release_refresh), t(R.string.local_ui_0075), t(R.string.local_ui_0032)),
        refreshTextStyle = NexioTheme.textStyles.footnote1.copy(fontWeight = FontWeight.Medium, color = color),
        content = content,
    )
}
