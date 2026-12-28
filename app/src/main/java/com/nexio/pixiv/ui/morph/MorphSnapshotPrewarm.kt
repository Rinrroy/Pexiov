package com.nexio.pixiv.ui.morph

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

    /** 待冻结内容的轮询间隔。 */
    const val PollMillis = 60L

    /** 已经冻好且内容未再变化时的空闲轮询间隔：稳定页面不再高频唤醒每张卡片。 */
    const val IdlePollMillis = 120L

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

    fun detach(holder: MorphSourceBounds) {
        pooled.remove(holder)
    }

    /**
     * 由每张源卡片的 LaunchedEffect 驱动（主线程）：安静满足后向全局池申请一次冻结。
     * 返回 true 表示这次做了冻结。
     */
    suspend fun tick(holder: MorphSourceBounds): Boolean {
        if (!holder.needsPrewarm()) {
            // 内容已冻好且没再变化：只处理池内卡片滚出屏幕时的清理，避免每轮都做根坐标换算。
            if (holder in pooled && !holder.isOnScreen()) {
                pooled.remove(holder)
                holder.dropPrewarm()
            }
            return false
        }
        val now = System.nanoTime()
        if (!holder.isOnScreen()) {
            // 离屏（横页切换的邻页、滚出列表的卡片）：不预热，已预热的释放掉腾位置
            if (pooled.remove(holder)) holder.dropPrewarm()
            return false
        }
        if (!holder.quietFor(now, QuietNanos)) return false
        if (freezing || now < nextFreezeAt) return false

        // 先清退已被点击固定或已滑出屏幕但尚未轮询到的旧卡片，避免占满名额阻塞新可视卡片预热。
        val iterator = pooled.iterator()
        while (iterator.hasNext()) {
            val item = iterator.next()
            if (item.pinned) {
                iterator.remove()
            } else if (!item.isOnScreen()) {
                iterator.remove()
                item.dropPrewarm()
            }
        }

        if (pooled.size >= MaxPrewarmed && holder !in pooled) return false
        val viewport = holder.viewportPixels
        val pixels = holder.layer.size.run { width.toLong() * height }
        if (pixels <= 0 || pixels > maxCardPixels(viewport)) return false
        val retained = pooled.sumOf {
            if (it === holder) 0L else it.snapshot.frozen?.run { width.toLong() * height } ?: 0L
        }
        if (pixels + retained > maxPoolPixels(viewport)) return false
        nextFreezeAt = now + FreezeGapNanos
        freezing = true
        try {
            holder.prewarm()
        } finally {
            freezing = false
        }
        if (!holder.pinned && holder.isOnScreen() && holder.snapshot.frozen != null) {
            pooled.remove(holder)
            pooled.addLast(holder)
        }
        return true
    }
}
