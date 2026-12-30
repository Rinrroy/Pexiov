package com.nexio.pixiv.ui.morph

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay

/** 主线程单消费者。只在休眠时登记，连续重绘不排队，重新检查时直接读取最新图层。 */
internal class PrewarmSignal {
    private var waiter: CompletableDeferred<Unit>? = null

    fun wake() {
        waiter?.complete(Unit)
    }

    suspend fun awaitChange() {
        val pending = CompletableDeferred<Unit>()
        waiter = pending
        try {
            pending.await()
        } finally {
            if (waiter === pending) waiter = null
        }
    }
}

/**
 * 一镜到底源卡片的空闲快照预热。
 *
 * 点击卡片后 `autoStartSignal` 要等源卡片图层被 `freezeSource()` 光栅化成 frozen 位图才放行；在点击瞬间
 * 临时做会占住主线程（还会引起首帧前的停顿）。这里在卡片内容稳定（连续一段时间没重绘）后于空闲帧里
 * 提前冻结，点击时 `frozen` 已就绪，形变立即起步。
 *
 * 同时限制预热张数与按当前视口面积换算的总像素预算，并限制同一帧只冻结一张，避免滚动停下后集中掉帧。
 */
internal object MorphSnapshotPrewarm {
    /** 内容最后一次重绘后安静多久才值得冻结（图片加载、信息栏颜色过渡结束之后）。 */
    const val QuietNanos = 150_000_000L

    /** 两次冻结之间至少间隔约 6 帧：滚动刚停下的衔接窗口不连续占主线程光栅化，给下一次轻触/点击让路。 */
    private const val FreezeGapNanos = 96_000_000L

    /** 最多同时保留几张预热位图，总像素预算随屏幕分辨率动态伸缩（保底 3 MiPx，适配 1.5K / 2K 屏）。 */
    private const val MaxPrewarmed = 4
    private const val MinPoolPixels = 3L * 1024 * 1024

    private val pooled = ArrayDeque<MorphSourceBounds>()
    private var freezing = false
    private var nextFreezeAt = 0L

    internal fun maxPoolPixels(viewportPixels: Long): Long =
        maxOf(MinPoolPixels, viewportPixels * 2L)

    internal fun maxCardPixels(viewportPixels: Long): Long =
        maxOf(MinPoolPixels, viewportPixels * 3L / 2L)

    private val waiting = mutableSetOf<PrewarmSignal>()

    private fun capacityChanged() {
        if (waiting.isEmpty()) return
        val pending = waiting.toList()
        waiting.clear()
        pending.forEach { it.wake() }
    }

    private suspend fun waitForSpace(signal: PrewarmSignal) {
        waiting.add(signal)
        try {
            signal.awaitChange()
        } finally {
            waiting.remove(signal)
        }
    }

    fun detach(holder: MorphSourceBounds) {
        if (pooled.remove(holder)) capacityChanged()
    }

    /** 每次只做一件事：等待变化、等到静默窗口结束，或冻结一张。挂起后由调用者重新检查滚动状态。 */
    suspend fun step(holder: MorphSourceBounds) {
        val signal = holder.prewarmSignal
        if (holder.pinned) return signal.awaitChange()
        if (!holder.isOnScreen()) {
            detach(holder)
            holder.dropPrewarm()
            return signal.awaitChange()
        }
        if (!holder.needsPrewarm()) return signal.awaitChange()

        val remaining = maxOf(holder.quietAtNanos, nextFreezeAt) - System.nanoTime()
        if (remaining > 0) return delay((remaining + 999_999L) / 1_000_000L)
        if (freezing) return waitForSpace(signal)

        // 可见性变化可能比对应卡片的协程更早到达，申请名额时顺手清退。
        val removed = pooled.removeAll { item ->
            when {
                item.pinned -> true
                !item.isOnScreen() -> {
                    item.dropPrewarm()
                    true
                }
                else -> false
            }
        }
        if (removed) capacityChanged()

        if (pooled.size >= MaxPrewarmed && holder !in pooled) return waitForSpace(signal)
        val viewport = holder.viewportPixels
        val pixels = holder.layer.size.run { width.toLong() * height }
        if (pixels <= 0 || pixels > maxCardPixels(viewport)) return signal.awaitChange()
        val retained = pooled.sumOf {
            if (it === holder) 0L else it.snapshot.frozen?.run { width.toLong() * height } ?: 0L
        }
        if (pixels + retained > maxPoolPixels(viewport)) return waitForSpace(signal)
        nextFreezeAt = System.nanoTime() + FreezeGapNanos
        freezing = true
        try {
            holder.prewarm()
            pooled.remove(holder)
            if (!holder.pinned && holder.isOnScreen() && holder.snapshot.frozen != null) {
                pooled.addLast(holder)
            }
        } finally {
            freezing = false
            capacityChanged()
        }
    }
}
