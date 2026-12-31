package com.nexio.pixiv.data

/**
 * 三态内容过滤：R-18 / R-18G / AI 各一个开关，列表渲染前统一过一遍。
 *
 * 语义是「允许显示」：R-18G 属于 R-18 的子集，只开 G 不开 R 没有意义，
 * 所以设置层做了互锁（开 G 自动开 R，关 R 自动关 G），这里仍按最严来处理。
 *
 * 在其之上还有全局「R-18 限制」三档（[R18Scope]）：跟随开关 / 仅安全 / 仅 R-18。
 * 它同样是「渲染期」口径，全站所有列表（排行、推荐、漫画、小说、动态、收藏、
 * 作者页、详情推荐……）都经由这里过滤，切档不需要重发请求。
 */
object ContentFilter {

    /**
     * 当前口径下允许出现的分级区间（含两端）。
     *
     * - [R18Scope.ALL]：跟随 R-18 / R-18G 两个开关；
     * - [R18Scope.SAFE_ONLY]：只看全年龄；
     * - [R18Scope.R18_ONLY]：只看 R-18，全局「R-18 作品」关着也让路，R-18G 仍看全局 R-18G 开关。
     */
    fun allowedRange(): IntRange = allowedRange(AppSettings.r18Enabled, AppSettings.r18gEnabled, AppSettings.r18Scope)

    /** [allowedRange] 的纯参数版：后台进程没有 Compose 状态时直接用偏好文件里的值算。 */
    fun allowedRange(r18Enabled: Boolean, r18gEnabled: Boolean, scopeId: Int): IntRange =
        when (R18Scope.fromId(scopeId)) {
            R18Scope.ALL -> when {
                !r18Enabled -> 0..0
                !r18gEnabled -> 0..1
                else -> 0..Int.MAX_VALUE
            }
            R18Scope.SAFE_ONLY -> 0..0
            R18Scope.R18_ONLY -> if (r18gEnabled) 1..Int.MAX_VALUE else 1..1
        }

    /** 这个分级在当前口径下允不允许显示。 */
    fun ratingAllowed(rating: Int): Boolean = rating in allowedRange()

    /**
     * R-18 内容还值不值得拉（决定排行的 R-18 榜入口等）：口径挡掉 R-18 时为 false；
     * 「仅 R-18」档下即使账号级 R-18 开关没开，也想看 R-18 榜单。
     */
    fun r18Wanted(): Boolean {
        val scope = R18Scope.fromId(AppSettings.r18Scope)
        return scope != R18Scope.SAFE_ONLY && (AppSettings.r18Enabled || scope == R18Scope.R18_ONLY)
    }

    fun visible(illust: Illust): Boolean = visible(illust, MuteStore.activeRules, AppSettings.showAi, allowedRange())

    fun visible(novel: Novel): Boolean = visible(novel, MuteStore.activeRules, AppSettings.showAi, allowedRange())

    private fun visible(illust: Illust, mutes: MuteRules?, showAi: Boolean, range: IntRange): Boolean {
        if (!showAi && illust.aiType == 2) return false
        if (mutes?.hidden(illust.id, illust.userId, illust.tags) == true) return false
        return ratingOf(illust) in range
    }

    private fun visible(novel: Novel, mutes: MuteRules?, showAi: Boolean, range: IntRange): Boolean {
        if (!showAi && novel.aiType == 2) return false
        if (mutes?.hidden(novel.id, novel.userId, novel.tags, novel = true) == true) return false
        return ratingOf(novel) in range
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
        var rating = 0
        for (tag in tags) {
            if (tag.equals("R-18G", ignoreCase = true)) return 2
            if (tag.equals("R-18", ignoreCase = true)) rating = 1
        }
        return rating
    }

    fun visible(list: List<Illust>): List<Illust> = filterVisible(list, ::visible)

    fun visibleNovels(list: List<Novel>): List<Novel> = filterVisible(list, ::visible)

    /**
     * 小说列表过滤；[authorId] 非空时屏蔽规则按作者主页 ID 判（作者页的作品用主页 ID），
     * 其余口径与 [visibleNovels] 完全一致。
     */
    fun visibleNovels(list: List<Novel>, authorId: Long): List<Novel> {
        if (list.isEmpty()) return emptyList()
        val mutes = MuteStore.activeRules
        val showAi = AppSettings.showAi
        val range = allowedRange()
        if (mutes == null && showAi && range.first == 0 && range.last == Int.MAX_VALUE) return list
        return list.filter { novel ->
            if (!showAi && novel.aiType == 2) return@filter false
            if (mutes?.hidden(novel.id, authorId, novel.tags, novel = true) == true) return@filter false
            ratingOf(novel) in range
        }
    }

    internal fun visibleEntries(entries: List<FeedEntry>): List<FeedEntry> =
        filterVisible(entries) { entry, rules, ai, range -> visible(entry.work, rules, ai, range) }

    /** 同一批条目共用一份设置和屏蔽规则，避免为每个条目重复读取 Compose 状态。 */
    private inline fun <T> filterVisible(
        list: List<T>,
        include: (T, MuteRules?, Boolean, IntRange) -> Boolean,
    ): List<T> {
        if (list.isEmpty()) return emptyList()
        val mutes = MuteStore.activeRules
        val showAi = AppSettings.showAi
        val range = allowedRange()
        if (mutes == null && showAi && range.first == 0 && range.last == Int.MAX_VALUE) return list
        return list.filter { include(it, mutes, showAi, range) }
    }
}
