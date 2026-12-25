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

    /** 小说只按标签 / xRestrict 判断分级后套用「仅显示 R-18」开关（供只有标签的场景用）。 */
    fun novelAllowed(tags: List<String>): Boolean = r18OnlyAllows(ratingOfTags(tags))

    fun visible(novel: Novel): Boolean {
        if (MuteStore.hidden(novel.id, novel.userId, novel.tags, novel = true)) return false
        if (novel.aiType == 2 && !AppSettings.showAi) return false
        val rating = ratingOf(novel)
        if (!ratingAllowed(rating)) return false
        if (!r18OnlyAllows(rating)) return false
        return true
    }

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

    /** 小说分级：优先用接口给的 x_restrict / xRestrict；缺失（0）时退回标签兜底。 */
    fun ratingOf(novel: Novel): Int {
        if (novel.xRestrict > 0) return novel.xRestrict
        return ratingOfTags(novel.tags)
    }

    /** 仅基于标签的分级兜底（无 xRestrict 时使用）。 */
    fun ratingOfTags(tags: List<String>): Int {
        if (tags.any { it.equals("R-18G", ignoreCase = true) }) return 2
        if (tags.any { it.equals("R-18", ignoreCase = true) }) return 1
        return 0
    }

    // 分级和 AI 都允许显示时，本地屏蔽仍然生效。
    fun visible(list: List<Illust>): List<Illust> = list.filter { visible(it) }

    fun visibleNovels(list: List<Novel>): List<Novel> = list.filter { visible(it) }
}
