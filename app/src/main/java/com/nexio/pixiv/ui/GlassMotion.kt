package com.nexio.pixiv.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.haooz.nexioui.navstack.NavTransitionState
import com.haooz.softglass.backdrop.LocalGlassScale
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// 不消费手势。一次滚动只创建一个计时协程，惯性滚动持续延后恢复时间。
private class GlassMotion(private val scope: CoroutineScope) : NestedScrollConnection {
    var moving by mutableStateOf(false)
        private set
    private var until = 0L
    private var lastDepth = 0

    fun onDepthChanged(depth: Int) {
        // 将高分辨率恢复与导航结束时的布局、数据更新分开，避免它们争抢同一帧。
        if (depth != lastDepth) extend(if (depth > lastDepth) 740L else 420L)
        lastDepth = depth
    }

    // 点按切页时，指示器回弹会晚于 Pager 停止。
    fun onPagerSettled() = extend(260L)

    private fun extend(durationMillis: Long) {
        if (!AppMaterialSettings.motionGlass) return
        until = maxOf(until, SystemClock.uptimeMillis() + durationMillis)
        if (moving) return
        moving = true
        scope.launch {
            while (true) {
                val remaining = until - SystemClock.uptimeMillis()
                if (remaining <= 0L) break
                delay(remaining)
            }
            moving = false
        }
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (available != Offset.Zero) extend(260L)
        return Offset.Zero
    }
}

@Composable
internal fun MotionAwareContent(
    pagerState: PagerState,
    depth: Int,
    pageTransition: NavTransitionState,
    content: @Composable BoxScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val motion = remember(scope) { GlassMotion(scope) }
    LaunchedEffect(depth) { motion.onDepthChanged(depth) }
    LaunchedEffect(motion, pagerState) {
        var wasScrolling = false
        snapshotFlow { pagerState.isScrollInProgress }.collect { scrolling ->
            if (wasScrolling && !scrolling) motion.onPagerSettled()
            wasScrolling = scrolling
        }
    }
    // 仅玻璃节点读取状态。跟随转场实际进度，包括预测性返回和系统延长的动画。
    val transitioning = remember(pageTransition) {
        derivedStateOf { pageTransition.value > 0f && pageTransition.value < 1f }
    }
    val scale = remember(motion, pagerState, transitioning) {
        {
            if (AppMaterialSettings.motionGlass && (motion.moving || pagerState.isScrollInProgress || transitioning.value)) {
                1f / 3f
            } else {
                1f
            }
        }
    }
    CompositionLocalProvider(LocalGlassScale provides scale) {
        Box(Modifier.fillMaxSize().nestedScroll(motion), content = content)
    }
}
