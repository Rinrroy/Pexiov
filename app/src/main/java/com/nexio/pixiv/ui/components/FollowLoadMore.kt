package com.nexio.pixiv.ui.components

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 全局跟随加载：用户向下滑动时按累计滑动距离提前续页，不等列表触尾。
 *
 * - 每累计 [threshold] 的向下滑动触发一次 [onLoadMore]，加载中不重复请求；
 * - 加载过程中继续滑动的距离会保留，页面返回后最多再预取一页，避免滑到已加载末尾就停住；
 * - 分页失败态下再次向下滑动也会触发 [onLoadMore] 重试（带 [cooldownMs] 冷却）；
 * - [resetKey] 变化（切换分类、查询词、排序等）时清空累计距离。
 */
@Composable
internal fun Modifier.followLoadMore(
    enabled: Boolean,
    loading: Boolean,
    onLoadMore: () -> Unit,
    resetKey: Any? = Unit,
    threshold: Dp = 160.dp,
    cooldownMs: Long = 600L,
): Modifier {
    val thresholdPx = with(LocalDensity.current) { threshold.toPx() }
    val currentEnabled by rememberUpdatedState(enabled)
    val currentLoading by rememberUpdatedState(loading)
    val currentThreshold by rememberUpdatedState(thresholdPx)
    val currentCooldown by rememberUpdatedState(cooldownMs)
    val currentOnLoadMore by rememberUpdatedState(onLoadMore)
    val accumulated = remember { FloatArray(1) }
    val lastRequestAt = remember { LongArray(1) }

    fun tryTrigger() {
        if (!currentEnabled || currentLoading) return
        val limit = currentThreshold
        if (accumulated[0] < limit) return
        val now = SystemClock.uptimeMillis()
        if (now - lastRequestAt[0] < currentCooldown) return
        accumulated[0] = (accumulated[0] - limit).coerceAtLeast(0f)
        lastRequestAt[0] = now
        currentOnLoadMore()
    }

    val connection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (currentEnabled && available.y < 0f) {
                    // 手指上滑（内容向下滚）时 available.y 为负
                    val limit = currentThreshold
                    accumulated[0] = (accumulated[0] - available.y).coerceAtMost(limit * 2f)
                    tryTrigger()
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (currentEnabled && available.y < 0f) {
                    val limit = currentThreshold
                    accumulated[0] = (accumulated[0] - available.y).coerceAtMost(limit * 2f)
                    tryTrigger()
                }
                return Offset.Zero
            }
        }
    }

    LaunchedEffect(resetKey) {
        accumulated[0] = 0f
    }
    LaunchedEffect(enabled, loading) {
        if (!enabled) {
            accumulated[0] = 0f
        } else if (!loading) {
            tryTrigger()
        }
    }

    return this.nestedScroll(connection)
}
