package com.nexio.pixiv.ui.morph

/**
 * 一镜到底源卡片的空闲快照预热。
 *
 * 点击卡片后 `autoStartSignal` 要等源卡片图层被 `freezeSource()` 光栅化成 frozen 位图才放行；在点击瞬间
 * 临时做会占住主线程（还会引起首帧前的停顿）。这里在卡片内容稳定（连续一段时间没重绘）后于空闲帧里
 * 提前冻结，点击时 `frozen` 已就绪，形变立即起步。
 *
 * 只保留少量最近预热的位图（单张约 2-3MB），并限制同一帧只冻结一张，避免滚动停下后集中掉帧。
 */
internal object MorphSnapshotPrewarm {
    /** 内容最后一次重绘后安静多久才值得冻结（图片加载、信息栏颜色过渡结束之后）。 */
    const val QuietNanos = 150_000_000L

    /** 轮询间隔。 */
    const val PollMillis = 60L

    /** 两次冻结之间至少间隔约 6 帧：滚动刚停下的衔接窗口不连续占主线程光栅化，给下一次轻触/点击让路。 */
    private const val FreezeGapNanos = 96_000_000L

    /** 最多同时保留几张预热位图。 */
    private const val MaxPrewarmed = 4

    private val pooled = ArrayDeque<MorphSourceBounds>()
    private var nextFreezeAt = 0L

    fun detach(holder: MorphSourceBounds) {
        pooled.remove(holder)
    }

    /**
     * 由每张源卡片的 LaunchedEffect 驱动（主线程）：安静满足后向全局池申请一次冻结。
     * 返回 true 表示这次做了冻结。
     */
    suspend fun tick(holder: MorphSourceBounds): Boolean {
        val now = System.nanoTime()
        if (!holder.isOnScreen()) {
            // 离屏（横页切换的邻页、滚出列表的卡片）：不预热，已预热的释放掉腾位置
            if (pooled.remove(holder)) holder.dropPrewarm()
            return false
        }
        if (!holder.quietFor(now, QuietNanos) || !holder.needsPrewarm()) return false
        if (now < nextFreezeAt) return false
        // 池满后不再给新卡片预热（滚动离开后 detach 腾出位置，后面的卡片才有机会），
        // 已经在池里的卡片内容变了可以重新冻结。
        if (pooled.size >= MaxPrewarmed && holder !in pooled) return false
        nextFreezeAt = now + FreezeGapNanos
        holder.prewarm()
        if (holder.snapshot.frozen != null) {
            pooled.remove(holder)
            pooled.addLast(holder)
        }
        return true
    }
}
