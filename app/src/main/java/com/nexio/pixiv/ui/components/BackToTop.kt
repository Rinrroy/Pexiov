package com.nexio.pixiv.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.topappbar.CollapsibleTopAppBarDefaults
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.PexiovIcons
import kotlin.math.abs

/** 长列表滑离顶部超过该距离（dp）后显示悬浮回到顶部按钮。 */
internal const val BackToTopThresholdDp = 480f

/** 顶部双击判定的最短 / 最长间隔（毫秒），与手指抬起时间戳比较。 */
internal const val TopDoubleTapMinIntervalMs = 40L
internal const val TopDoubleTapMaxIntervalMs = 300L

/** 应用可控顶区比折叠顶栏多覆盖的高度，容纳展开的大标题。 */
internal val TopDoubleTapExtraHeight: Dp = 30.dp

/** 顶部双击区域高度：系统栏顶部 inset + 折叠顶栏 + 大标题余量。 */
@Composable
internal fun rememberTopDoubleTapAreaHeight(): Dp {
    val topInset = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    return topInset + CollapsibleTopAppBarDefaults.CollapsedHeight + TopDoubleTapExtraHeight
}

/**
 * 通过嵌套滚动增量累计「离顶部距离」的纯状态机。
 *
 * - 列表在顶部（或首页首项可见）时用首项偏移校准精确距离；
 * - 远离顶部后用嵌套滚动增量累计，避免依赖可见项高度；
 * - 恢复现场 / 程序化跳转等没有滚动增量的场景无从得知真实距离，
 *   标记为未知并保守地保持按钮可见，直到列表回到首项再由快照校准。
 */
internal class BackToTopDistanceTracker(private val thresholdPx: Float) {
    private var distancePx = 0f
    private var distanceKnown = false
    private var scrollVersion = 0L
    private var reconciledVersion = -1L
    private var hasObservation = false
    private var lastIndex = 0
    private var lastOffset = 0

    val isVisible: Boolean
        get() = distancePx >= thresholdPx

    /** @param scrolledDownPx 向列表后方滚动的像素增量，负值表示向顶部回滚。 */
    fun onScroll(scrolledDownPx: Float) {
        if (scrolledDownPx == 0f) return
        scrollVersion++
        distancePx = if (distanceKnown) {
            (distancePx + scrolledDownPx).coerceAtLeast(0f)
        } else {
            (distancePx + scrolledDownPx).coerceAtLeast(thresholdPx)
        }
    }

    /** 用滚动容器快照校准：[firstVisibleItemIndex] 为 0 时可直接得到离顶部距离。 */
    fun reconcile(firstVisibleItemIndex: Int, firstVisibleItemScrollOffset: Int) {
        val offset = firstVisibleItemScrollOffset.coerceAtLeast(0)
        val positionChanged = !hasObservation || firstVisibleItemIndex != lastIndex || offset != lastOffset
        val scrolledSinceReconcile = reconciledVersion != scrollVersion
        when {
            !hasObservation -> {
                if (firstVisibleItemIndex <= 0) {
                    distancePx = offset.toFloat()
                    distanceKnown = true
                } else {
                    distanceKnown = false
                    distancePx = maxOf(distancePx, thresholdPx)
                }
            }
            firstVisibleItemIndex <= 0 -> {
                distancePx = offset.toFloat()
                distanceKnown = true
            }
            !distanceKnown -> {
                distancePx = maxOf(distancePx, thresholdPx)
            }
            positionChanged && !scrolledSinceReconcile -> {
                // 程序化跳转（如 scrollToItem）不经过嵌套滚动增量，无法换算精确距离。
                distanceKnown = false
                distancePx = maxOf(distancePx, thresholdPx)
            }
        }
        hasObservation = true
        lastIndex = firstVisibleItemIndex
        lastOffset = offset
        reconciledVersion = scrollVersion
    }
}

/**
 * 顶部区域内双击抬起判定（纯逻辑，不消费原始指针事件）。
 * 命中后清空上一次记录，避免三连击触发两次。
 */
internal class TopDoubleTapTracker(
    private val maxDistancePx: Float,
    private val minIntervalMs: Long = TopDoubleTapMinIntervalMs,
    private val maxIntervalMs: Long = TopDoubleTapMaxIntervalMs,
) {
    private var lastTapTimeMs = Long.MIN_VALUE
    private var lastTapX = 0f
    private var lastTapY = 0f

    fun onTap(timeMs: Long, x: Float, y: Float): Boolean {
        val previousTime = lastTapTimeMs
        val isDoubleTap = previousTime != Long.MIN_VALUE &&
            timeMs >= previousTime &&
            (timeMs - previousTime) in minIntervalMs..maxIntervalMs &&
            abs(x - lastTapX) <= maxDistancePx &&
            abs(y - lastTapY) <= maxDistancePx
        if (isDoubleTap) {
            reset()
            return true
        }
        lastTapTimeMs = timeMs
        lastTapX = x
        lastTapY = y
        return false
    }

    fun reset() {
        lastTapTimeMs = Long.MIN_VALUE
    }
}

/**
 * 应用可控顶部区域双击回顶。
 *
 * 仅在 Initial pass 只读观察指针，不消费 down/up/move：单击仍交给顶栏与子按钮，
 * 下拉超过 touchSlop 即取消双击候选，不会干扰下拉刷新。Android 系统状态栏由 SystemUI
 * 接管，应用无法保证拦截落在那里的触摸；这里覆盖的是窗口内系统栏 inset 与顶栏范围。
 */
internal fun Modifier.topAreaDoubleTapToTop(
    controller: ScrollToTopController,
    topAreaHeight: Dp,
): Modifier = pointerInput(controller, topAreaHeight) {
    val topAreaPx = topAreaHeight.toPx()
    val touchSlop = viewConfiguration.touchSlop
    val tracker = TopDoubleTapTracker(maxDistancePx = touchSlop * 2f)
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (down.position.y > topAreaPx) {
            tracker.reset()
            return@awaitEachGesture
        }
        var moved = false
        var multiTouch = false
        var upTimeMs: Long? = null
        var upX = 0f
        var upY = 0f
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.changes.size > 1) multiTouch = true
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if ((change.position - down.position).getDistance() > touchSlop) moved = true
            if (!change.pressed) {
                upTimeMs = change.uptimeMillis
                upX = change.position.x
                upY = change.position.y
                break
            }
        }
        val time = upTimeMs
        if (!moved && !multiTouch && time != null) {
            if (tracker.onTap(time, upX, upY)) controller.scrollToTop()
        } else {
            tracker.reset()
        }
    }
}

/** 长列表悬浮「回到顶部」玻璃圆钮：可见时淡入缩放，点击触发当前页面控制器。 */
@Composable
internal fun BackToTopButton(
    controller: ScrollToTopController,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = controller.canScrollToTop,
        modifier = modifier,
        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.82f, animationSpec = tween(180)),
        exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.82f, animationSpec = tween(140)),
    ) {
        IconButton(
            onClick = { controller.scrollToTop() },
            backdrop = backdrop,
            icon = PexiovIcons.ToTop,
            contentDescription = t(R.string.back_top),
            iconSize = 24.dp,
            buttonHeight = 52.dp,
        )
    }
}

/** 滚动容器状态快照来源，用于在首项重新可见时校准距离。 */
internal sealed interface ScrollTopSource {
    val position: Pair<Int, Int>

    data class LazyList(val state: LazyListState) : ScrollTopSource {
        override val position: Pair<Int, Int>
            get() = state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset
    }

    data class StaggeredGrid(val state: LazyStaggeredGridState) : ScrollTopSource {
        override val position: Pair<Int, Int>
            get() = state.firstVisibleItemIndex to state.firstVisibleItemScrollOffset
    }

    data class Scroll(val state: ScrollState) : ScrollTopSource {
        override val position: Pair<Int, Int>
            get() = 0 to state.value
    }
}

/** 接入 [ScrollTopSource] 的滚动距离跟踪；页面壳提供控制器后自动登记可见性与回顶目标。 */
internal fun Modifier.trackBackToTop(source: ScrollTopSource): Modifier = composed {
    val controller = LocalScrollToTopController.current
    val density = LocalDensity.current
    val tracker = remember(source) {
        BackToTopDistanceTracker(with(density) { BackToTopThresholdDp.dp.toPx() })
    }
    val registration = remember(controller, tracker) { controller?.registerTracked() }
    DisposableEffect(registration) {
        onDispose { registration?.unregister() }
    }
    LaunchedEffect(registration, source, tracker) {
        snapshotFlow { source.position }
            .collect { (index, offset) ->
                tracker.reconcile(index, offset)
                registration?.updateScrolled(tracker.isVisible)
            }
    }
    val connection = remember(tracker, registration) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                // Compose 嵌套滚动坐标中 y > 0 表示向列表开头回滚，取反得到向后滚动增量。
                tracker.onScroll(-consumed.y)
                registration?.updateScrolled(tracker.isVisible)
                return Offset.Zero
            }
        }
    }
    this.then(Modifier.nestedScroll(connection))
}
