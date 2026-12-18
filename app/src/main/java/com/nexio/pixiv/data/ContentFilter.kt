package com.nexio.pixiv.data

/**
 * 三态内容过滤：R-18 / R-18G / AI 各一个开关，列表渲染前统一过一遍。
 *
 * 语义是「允许显示」：R-18G 属于 R-18 的子集，只开 G 不开 R 没有意义，
 * 所以设置层做了互锁（开 G 自动开 R，关 R 自动关 G），这里仍按最严来处理。
 */
object ContentFilter {

    fun visible(illust: Illust): Boolean {
        if (illust.aiType == 2 && !AppSettings.showAi) return false
        if (illust.xRestrict >= 1 && !AppSettings.r18Enabled) return false
        if (illust.xRestrict >= 2 && !AppSettings.r18gEnabled) return false
        return true
    }

    fun visible(list: List<Illust>): List<Illust> =
        if (AppSettings.r18Enabled && AppSettings.r18gEnabled && AppSettings.showAi) {
            list
        } else {
            list.filter { visible(it) }
        }
}
