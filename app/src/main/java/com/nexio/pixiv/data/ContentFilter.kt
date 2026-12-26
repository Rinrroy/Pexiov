package com.nexio.pixiv.data

/**
 * 三态内容过滤：R-18 / R-18G / AI 各一个开关，列表渲染前统一过一遍。
 *
 * 语义是「允许显示」：R-18G 属于 R-18 的子集，只开 G 不开 R 没有意义，
 * 所以设置层做了互锁（开 G 自动开 R，关 R 自动关 G），这里仍按最严来处理。
 */
object ContentFilter {

    private fun maxRating(): Int = when {
        !AppSettings.r18Enabled -> 0
        !AppSettings.r18gEnabled -> 1
        else -> Int.MAX_VALUE
    }

    fun visible(illust: Illust): Boolean = visible(illust, MuteStore.activeRules, AppSettings.showAi, maxRating())

    fun visible(novel: Novel): Boolean = visible(novel, MuteStore.activeRules, AppSettings.showAi, maxRating())

    private fun visible(illust: Illust, mutes: MuteRules?, showAi: Boolean, maxRating: Int): Boolean {
        if (!showAi && illust.aiType == 2) return false
        if (mutes?.hidden(illust.id, illust.userId, illust.tags) == true) return false
        return maxRating == Int.MAX_VALUE || ratingOf(illust) <= maxRating
    }

    private fun visible(novel: Novel, mutes: MuteRules?, showAi: Boolean, maxRating: Int): Boolean {
        if (!showAi && novel.aiType == 2) return false
        if (mutes?.hidden(novel.id, novel.userId, novel.tags, novel = true) == true) return false
        return maxRating == Int.MAX_VALUE || ratingOf(novel) <= maxRating
    }

    /** 当前 R-18 / R-18G 开关下，这个分级允不允许显示。 */
    fun ratingAllowed(rating: Int): Boolean = rating <= maxRating()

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
        var rating = 0
        for (tag in tags) {
            if (tag.equals("R-18G", ignoreCase = true)) return 2
            if (tag.equals("R-18", ignoreCase = true)) rating = 1
        }
        return rating
    }

    fun visible(list: List<Illust>): List<Illust> = filterVisible(list, ::visible)

    fun visibleNovels(list: List<Novel>): List<Novel> = filterVisible(list, ::visible)

    internal fun visibleEntries(entries: List<FeedEntry>): List<FeedEntry> =
        filterVisible(entries) { entry, rules, ai, rating -> visible(entry.work, rules, ai, rating) }

    /** 同一批条目共用一份设置和屏蔽规则，避免为每个条目重复读取 Compose 状态。 */
    private inline fun <T> filterVisible(
        list: List<T>,
        include: (T, MuteRules?, Boolean, Int) -> Boolean,
    ): List<T> {
        if (list.isEmpty()) return emptyList()
        val mutes = MuteStore.activeRules
        val showAi = AppSettings.showAi
        val maxRating = maxRating()
        if (mutes == null && showAi && maxRating == Int.MAX_VALUE) return list
        return list.filter { include(it, mutes, showAi, maxRating) }
    }
}
