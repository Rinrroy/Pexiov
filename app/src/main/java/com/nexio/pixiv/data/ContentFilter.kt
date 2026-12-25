package com.nexio.pixiv.data

/**
 * 三态内容过滤：R-18 / R-18G / AI 各一个开关，列表渲染前统一过一遍。
 *
 * 语义是「允许显示」：R-18G 属于 R-18 的子集，只开 G 不开 R 没有意义，
 * 所以设置层做了互锁（开 G 自动开 R，关 R 自动关 G），这里仍按最严来处理。
 */
object ContentFilter {

    fun visible(illust: Illust): Boolean {
        if (MuteStore.hidden(illust.id, illust.userId, illust.tags)) return false
        if (illust.aiType == 2 && !AppSettings.showAi) return false
        val rating = ratingOf(illust)
        if (!ratingAllowed(rating)) return false
        if (AppSettings.r18Only && rating < 1) return false
        return true
    }

    /**
     * 「仅显示 R-18」在列表 / 搜索里是否要滤掉这个分级：开关关掉时一律保留；
     * 打开时只留下 R-18（rating 1）与已允许显示的 R-18G（rating 2）。
     */
    fun r18OnlyAllows(rating: Int): Boolean = !AppSettings.r18Only || rating >= 1

    /** 小说没有 xRestrict，只按标签判断分级后套用「仅显示 R-18」开关。 */
    fun novelAllowed(tags: List<String>): Boolean = r18OnlyAllows(ratingOfTags(tags))

    /** 当前 R-18 / R-18G 开关下，这个分级允不允许显示。 */
    fun ratingAllowed(rating: Int): Boolean {
        if (rating >= 1 && !AppSettings.r18Enabled) return false
        if (rating >= 2 && !AppSettings.r18gEnabled) return false
        return true
    }

    /**
     * 分级：优先用接口给的 xRestrict；缺失（0）时退回标签兜底——
     * 有些条目接口不带分级但确实挂着 R-18 / R-18G 标签，不兜底就会漏过去。
     */
    fun ratingOf(illust: Illust): Int {
        if (illust.xRestrict > 0) return illust.xRestrict
        return ratingOfTags(illust.tags)
    }

    /** 小说没有 xRestrict，只能靠标签兜底。 */
    fun ratingOfTags(tags: List<String>): Int {
        if (tags.any { it.equals("R-18G", ignoreCase = true) }) return 2
        if (tags.any { it.equals("R-18", ignoreCase = true) }) return 1
        return 0
    }

    // 分级和 AI 都允许显示时，本地屏蔽仍然生效。
    fun visible(list: List<Illust>): List<Illust> = list.filter { visible(it) }
}
