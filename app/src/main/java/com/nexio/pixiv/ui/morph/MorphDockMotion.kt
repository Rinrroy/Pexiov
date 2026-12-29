package com.nexio.pixiv.ui.morph

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import com.haooz.nexioui.motion.ParallelMorphCoordinator
import com.nexio.pixiv.ui.components.DockMotionEasing
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

internal enum class DockPhase { Home, Detail, Returning }

/** 中途返回时，以松手那一刻的卡片进度为起点。弹簧短暂过冲时底栏也不会反向闪一下。 */
internal fun dockReturnFraction(start: Float, progress: Float): Float =
    if (start <= 0f) 0f else (progress / start).coerceIn(0f, 1f)

@Stable
internal class MorphDockMotion(
    private val phase: () -> DockPhase,
    private val progress: () -> Float,
) {
    private val hide = Animatable(0f)
    private val blur = Animatable(0f)
    private val returnStart = mutableFloatStateOf(-1f)

    // 两条曲线共享一次会话遍历。只有退场时才逐帧读取卡片几何进度。
    private val remaining by derivedStateOf {
        val start = returnStart.floatValue
        if (start < 0f) 1f else dockReturnFraction(start, progress())
    }
    val away: Float get() = hide.value * remaining
    val blurFactor: Float get() = blur.value * remaining
    val hidden by derivedStateOf { phase() == DockPhase.Detail && away >= 0.999f }

    suspend fun run() {
        snapshotFlow { phase() }.collectLatest { phase ->
            when (phase) {
                DockPhase.Home -> {
                    hide.snapTo(0f)
                    blur.snapTo(0f)
                    returnStart.floatValue = -1f
                }
                DockPhase.Returning -> {
                    // collectLatest 已停下进入动画，保留各自当前值，避免切换到不同曲线的绝对进度。
                    returnStart.floatValue = progress()
                }
                DockPhase.Detail -> {
                    // 缩回途中再次点开时，从底栏当前的视觉位置续播。
                    if (returnStart.floatValue >= 0f) {
                        val fraction = remaining
                        hide.snapTo(hide.value * fraction)
                        blur.snapTo(blur.value * fraction)
                        returnStart.floatValue = -1f
                    }
                    coroutineScope {
                        launch { hide.animateTo(1f, tween(400, easing = DockMotionEasing)) }
                        launch { blur.animateTo(1f, tween(150, easing = LinearEasing)) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun rememberMorphDockMotion(coordinator: ParallelMorphCoordinator<DetailMorphPayload>): MorphDockMotion {
    val motion = remember(coordinator) {
        MorphDockMotion(
            phase = {
                when {
                    !coordinator.hasSessions -> DockPhase.Home
                    coordinator.sessions.any { !it.exiting } -> DockPhase.Detail
                    else -> DockPhase.Returning
                }
            },
            progress = {
                val sessions = coordinator.sessions
                var value = 0f
                for (i in sessions.indices) {
                    value = maxOf(value, sessions[i].morph?.state?.value?.progress ?: 0f)
                }
                value.coerceAtMost(1f)
            },
        )
    }
    LaunchedEffect(motion) { motion.run() }
    return motion
}
