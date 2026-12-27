package com.nexio.pixiv.ui.components

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Pause
import com.haooz.nexioui.icon.extended.Play
import com.haooz.nexioui.navstack.LocalContentFrozen
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.progressindicator.InfiniteProgressIndicator
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.UgoiraDecoder
import com.nexio.pixiv.data.UgoiraTimeline
import com.nexio.pixiv.data.withUgoira
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

/** 调用方与静态主图共用 fillMaxWidth、aspectRatio 和裁切。点击动图切换播放状态。 */
@Composable
internal fun UgoiraPlayer(illust: Illust, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    val visible = LocalPageVisible.current && !LocalContentFrozen.current &&
        lifecycle == Lifecycle.State.RESUMED && LocalWindowInfo.current.isWindowFocused
    val active by rememberUpdatedState(visible)
    var attempt by remember(illust.id) { mutableIntStateOf(0) }
    var paused by rememberSaveable(illust.id) { mutableStateOf(false) }

    key(illust.id, attempt) {
        var frame by remember { mutableStateOf<Bitmap?>(null) }
        var failed by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            try {
                snapshotFlow { active }.first { it }
                withUgoira(context, illust.id) { decoder ->
                    var position = 0L
                    val timeline = UgoiraTimeline(decoder.frames)
                    snapshotFlow { active to paused }.collectLatest { (visibleNow, pausedNow) ->
                        if (!visibleNow) {
                            // 离屏释放帧缓存防内存堆积，但保留最后一帧画面，回来时先秒显再无缝接续，不闪空白。
                            decoder.clear()
                            return@collectLatest
                        }
                        val initial = decoder.decode(timeline.indexAt(position))
                        currentCoroutineContext().ensureActive()
                        frame = initial
                        if (pausedNow || decoder.frames.size == 1) return@collectLatest
                        val start = SystemClock.uptimeMillis() - position
                        try {
                            decoder.loop(timeline, start) { frame = it }
                        } finally {
                            position = SystemClock.uptimeMillis() - start
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                frame = null
                failed = true
            }
        }

        Box(modifier.background(NexioTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
            when {
                failed -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NexioText(text = I18n.t(R.string.animation_load_failed), color = NexioTheme.colorScheme.onSurfaceVariant)
                    FlatTextButton(text = I18n.t(R.string.retry), onClick = { attempt++ })
                }
                frame != null -> {
                    val action = I18n.t(if (paused) R.string.play else R.string.pause)
                    val currentFrame = checkNotNull(frame)
                    val imageBitmap = remember(currentFrame) { currentFrame.asImageBitmap() }
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = illust.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.matchParentSize().clickable(role = Role.Button, onClickLabel = action) {
                            paused = !paused
                        },
                    )
                    Icon(
                        imageVector = if (paused) NexioIcons.Play else NexioIcons.Pause,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp)
                            .size(36.dp).background(Color.Black.copy(alpha = 0.56f), CircleShape).padding(8.dp),
                    )
                }
                visible -> InfiniteProgressIndicator(color = NexioTheme.colorScheme.primary)
            }
        }
    }
}

/**
 * 滑动窗口预解码未来 4 个帧边界（后台 Default 线程并行解码，zip 用位置读线程安全）；
 * 到点只 await 已解码结果，落后时跳过已过期的边界直接追帧，绝不在同一拍串行二次解码。
 */
private suspend fun UgoiraDecoder.loop(timeline: UgoiraTimeline, start: Long, display: (Bitmap) -> Unit) {
    coroutineScope {
        val lookahead = 4
        val targetTimes = ArrayDeque<Long>()
        val jobs = LinkedHashMap<Long, Deferred<Bitmap>>()
        try {
            while (true) {
                currentCoroutineContext().ensureActive()
                // 若某帧解码比帧间隔还慢，丢弃已经完全过期的目标边界，保证单调时钟不累积漂移。
                while (targetTimes.size > 1 && start + targetTimes[1] <= SystemClock.uptimeMillis()) {
                    val stale = targetTimes.removeFirst()
                    jobs.remove(stale)?.cancel()
                }
                while (targetTimes.size < lookahead) {
                    val last = targetTimes.lastOrNull()
                    val t = if (last == null) {
                        val now = SystemClock.uptimeMillis() - start
                        now + timeline.remainingMs(now)
                    } else {
                        last + timeline.remainingMs(last)
                    }
                    targetTimes.addLast(t)
                    jobs[t] = async(Dispatchers.Default) { decode(timeline.indexAt(t)) }
                }
                val head = targetTimes.first()
                delay((start + head - SystemClock.uptimeMillis()).coerceAtLeast(0L))
                val deferred = jobs[head] ?: async(Dispatchers.Default) { decode(timeline.indexAt(head)) }
                val bitmap = deferred.await()
                currentCoroutineContext().ensureActive()
                display(bitmap)
                jobs.remove(head)
                targetTimes.remove(head)
            }
        } finally {
            jobs.values.forEach { it.cancel() }
        }
    }
}
