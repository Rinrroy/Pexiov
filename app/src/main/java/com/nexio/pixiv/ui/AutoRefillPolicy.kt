package com.nexio.pixiv.ui

/**
 * 过滤后自动补页的纯状态机（原整页被隐藏时补页逻辑的推广）。
 *
 * - 默认（[fillPage] = false）只在过滤后一条都不剩时补页；
 * - 开启「只看已关注画师」后按首页原始条数作为目标，补到满一页为止；
 * - 同一 rawCount（新页还没到 / 加载失败 / 去重后没新增）只触发一次，最多连续补 [maxHops] 页。
 */
internal class AutoRefillPolicy(private val maxHops: Int = MAX_AUTO_REFILL_HOPS) {
    private var hops = 0
    private var lastRaw = -1
    private var triggerRaw = -1
    private var pageSize = 0
    private var lastFillPage: Boolean? = null

    private fun reset() {
        hops = 0
        lastRaw = -1
        triggerRaw = -1
        pageSize = 0
    }

    fun shouldLoad(rawCount: Int, shownCount: Int, canLoadMore: Boolean, fillPage: Boolean): Boolean {
        val raw = rawCount.coerceAtLeast(0)
        val shown = shownCount.coerceAtLeast(0)
        // 刷新 / 换页后条目变少：视为新一轮，重新记录首页页大小。
        if (raw < lastRaw) reset()
        if (fillPage != lastFillPage) {
            lastFillPage = fillPage
            hops = 0
            triggerRaw = -1
        }
        lastRaw = raw
        if (raw == 0) return false
        if (pageSize == 0) pageSize = raw
        val target = if (fillPage) pageSize else 1
        if (shown >= target) {
            hops = 0
            triggerRaw = -1
            return false
        }
        if (!canLoadMore) return false
        if (raw == triggerRaw) return false
        if (hops >= maxHops) return false
        hops++
        triggerRaw = raw
        return true
    }
}

internal const val MAX_AUTO_REFILL_HOPS = 5
