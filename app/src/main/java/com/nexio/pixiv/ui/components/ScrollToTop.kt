package com.nexio.pixiv.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.scrolledge.scrollEdge as nexioScrollEdge
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import kotlin.math.sqrt
import kotlinx.coroutines.launch

/**
 * 页面级「点击顶栏回到顶部」入口。
 *
 * 页面壳（[DetailPageBackdrop]、主页分页）在根部提供一份控制器；所有经本包 [scrollEdge]
 * 接线的滚动容器自动登记成回顶目标，顶栏点击时逐个触发。一页同时挂多个容器
 * （列表 / 网格二选一、分栏并列）时，已在顶部的容器本身就是 no-op。
 */
@Stable
class ScrollToTopController {
    private val targets = mutableListOf<ScrollTarget>()
    private var nextToken = 0L

    /** 悬浮「回到顶部」按钮是否可见：至少一个已登记滚动容器越过阈值。 */
    var canScrollToTop by mutableStateOf(false)
        private set

    /** 登记一个回顶动作，返回注销句柄。 */
    fun register(target: () -> Unit): () -> Unit {
        val entry = ScrollTarget(target = target)
        targets += entry
        return { targets -= entry }
    }

    /** 登记一个参与距离跟踪的滚动容器；回顶动作由 scrollEdge 的节点登记。 */
    internal fun registerTracked(): TrackedScrollRegistration {
        val token = nextToken++
        targets += ScrollTarget(token = token, target = {})
        return TrackedScrollRegistration(this, token)
    }

    internal fun updateTracked(token: Long, scrolled: Boolean) {
        val entry = targets.firstOrNull { it.token == token } ?: return
        if (entry.scrolled == scrolled) return
        entry.scrolled = scrolled
        refreshVisibility()
    }

    internal fun unregisterTracked(token: Long) {
        if (targets.removeAll { it.token == token }) refreshVisibility()
    }

    private fun refreshVisibility() {
        canScrollToTop = targets.any { it.scrolled }
    }

    fun scrollToTop() {
        targets.toList().forEach { it.target() }
    }

    private class ScrollTarget(
        val token: Long? = null,
        val target: () -> Unit,
        var scrolled: Boolean = false,
    )
}

/** 距离跟踪登记句柄：注销幂等，重复更新注销后无效。 */
internal class TrackedScrollRegistration(
    private val controller: ScrollToTopController,
    private val token: Long,
) {
    private var active = true

    fun updateScrolled(scrolled: Boolean) {
        if (active) controller.updateTracked(token, scrolled)
    }

    fun unregister() {
        if (!active) return
        active = false
        controller.unregisterTracked(token)
    }
}

/** 页面壳下发的回顶控制器；不在任何页面壳内时为 null，滚动容器只接边缘上报。 */
val LocalScrollToTopController = compositionLocalOf<ScrollToTopController?> { null }

/**
 * 自定义沉浸式顶栏的「整条可点回顶」：无涟漪、不裁圆角，加在顶栏 Row 上（位于状态栏留白之后、
 * 内边距之前）；返回键、搜索等子按钮与标题自身的点击优先响应，互不影响。
 */
internal fun Modifier.topBarClickToTop(label: String, onClick: () -> Unit): Modifier = clickable(
    interactionSource = null,
    indication = null,
    role = Role.Button,
    onClickLabel = label,
    onClick = onClick,
)

/** 与 NexioUI 的 scrollEdge 同签名，额外把滚动容器登记为当前页面顶栏的回顶目标。 */
fun Modifier.scrollEdge(
    state: LazyListState,
    behavior: SharedScrollBehavior?,
    overscroll: Boolean = true,
    nestedScrollToParent: Boolean = true,
): Modifier = this.nexioScrollEdge(state, behavior, overscroll, nestedScrollToParent)
    .then(ScrollTopTargetElement { density -> state.smoothScrollToTop(density) })
    .trackBackToTop(ScrollTopSource.LazyList(state))

/** 见上（交错网格版）。 */
fun Modifier.scrollEdge(
    state: LazyStaggeredGridState,
    behavior: SharedScrollBehavior?,
    overscroll: Boolean = true,
    nestedScrollToParent: Boolean = true,
): Modifier = this.nexioScrollEdge(state, behavior, overscroll, nestedScrollToParent)
    .then(ScrollTopTargetElement { density -> state.smoothScrollToTop(density) })
    .trackBackToTop(ScrollTopSource.StaggeredGrid(state))

/** 见上（ScrollState 版）。 */
fun Modifier.scrollEdge(
    state: ScrollState,
    behavior: SharedScrollBehavior?,
    overscroll: Boolean = true,
    nestedScrollToParent: Boolean = true,
): Modifier = this.nexioScrollEdge(state, behavior, overscroll, nestedScrollToParent)
    .then(ScrollTopTargetElement { density -> state.smoothScrollToTop(density) })
    .trackBackToTop(ScrollTopSource.Scroll(state))

private class ScrollTopTargetElement(
    private val scroll: suspend (Density) -> Unit,
) : ModifierNodeElement<ScrollTopTargetNode>() {
    override fun create(): ScrollTopTargetNode = ScrollTopTargetNode(scroll)

    override fun update(node: ScrollTopTargetNode) {
        node.update(scroll)
    }

    override fun equals(other: Any?): Boolean = other is ScrollTopTargetElement && other.scroll === scroll

    override fun hashCode(): Int = scroll.hashCode()
}

private class ScrollTopTargetNode(
    private var scroll: suspend (Density) -> Unit,
) : Modifier.Node(), CompositionLocalConsumerModifierNode {
    private var controller: ScrollToTopController? = null
    private var unregister: (() -> Unit)? = null

    override fun onAttach() {
        bind()
    }

    override fun onDetach() {
        unbind()
    }

    fun update(scroll: suspend (Density) -> Unit) {
        this.scroll = scroll
        if (isAttached) bind()
    }

    private fun bind() {
        val target = currentValueOf(LocalScrollToTopController)
        if (target === controller) return
        unbind()
        if (target == null) return
        controller = target
        unregister = target.register {
            val density = currentValueOf(LocalDensity)
            coroutineScope.launch { scroll(density) }
        }
    }

    private fun unbind() {
        unregister?.invoke()
        unregister = null
        controller = null
    }
}

/** 回顶速度参数：远离顶部时加速到上限，顶部进入视口后按剩余距离连续减速到 0。 */
private class TopScrollSpeeds(density: Density) {
    val max = with(density) { 5200.dp.toPx() }
    val acceleration = with(density) { 26000.dp.toPx() }
    val deceleration = with(density) { 32000.dp.toPx() }
    val min = with(density) { 140.dp.toPx() }

    fun next(speed: Float, remaining: Float?, dt: Float): Float = if (remaining != null) {
        val braking = sqrt(2f * deceleration * remaining)
        val desired = minOf(max, maxOf(min, braking))
        if (speed > desired) {
            (speed - deceleration * dt).coerceAtLeast(desired)
        } else {
            (speed + acceleration * dt).coerceAtMost(desired)
        }
    } else {
        (speed + acceleration * dt).coerceAtMost(max)
    }
}

/**
 * 一次连续动画回到顶部（与详情页同一套曲线）。
 *
 * 框架自带的 animateScrollToItem 每次最多按 2500dp 分段，远距离时每段都重新从 0 加速再减速，
 * 看起来是一截一截地停。这里在同一段滚动会话里连续控制速度，全程只改变一次方向。
 */
internal suspend fun LazyListState.smoothScrollToTop(density: Density) {
    if (firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset <= 0) return
    val speeds = TopScrollSpeeds(density)
    scroll {
        var speed = 0f
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.032f)
            last = now
            val topItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }
            val remaining = topItem?.let { (-it.offset).coerceAtLeast(0).toFloat() }
            if (remaining != null && remaining <= 0.5f) break
            speed = speeds.next(speed, remaining, dt)
            if (dt <= 0f) continue
            if (scrollBy(-speed * dt) >= -0.01f) break
        }
    }
}

/** 交错网格版：判据与 [LazyListState.smoothScrollToTop] 一致，offset 取纵轴分量。 */
internal suspend fun LazyStaggeredGridState.smoothScrollToTop(density: Density) {
    if (firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset <= 0) return
    val speeds = TopScrollSpeeds(density)
    scroll {
        var speed = 0f
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.032f)
            last = now
            val topItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }
            val remaining = topItem?.let { (-it.offset.y).coerceAtLeast(0).toFloat() }
            if (remaining != null && remaining <= 0.5f) break
            speed = speeds.next(speed, remaining, dt)
            if (dt <= 0f) continue
            if (scrollBy(-speed * dt) >= -0.01f) break
        }
    }
}

/** 纵向 scroll 版（设置类页面的 verticalScroll 容器）。 */
internal suspend fun ScrollState.smoothScrollToTop(density: Density) {
    if (value <= 0) return
    val speeds = TopScrollSpeeds(density)
    scroll {
        var speed = 0f
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.032f)
            last = now
            val remaining = value.coerceAtLeast(0).toFloat()
            if (remaining <= 0.5f) break
            speed = speeds.next(speed, remaining, dt)
            if (dt <= 0f) continue
            if (scrollBy(-speed * dt) >= -0.01f) break
        }
    }
}
