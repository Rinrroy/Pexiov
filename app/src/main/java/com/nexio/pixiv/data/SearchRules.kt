package com.nexio.pixiv.data

import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t

/**
 * 搜索「检索范围」：普通关键词按什么匹配，对齐官方 Pixiv App「搜索条件」里的四档。
 * `#标签` 语法始终按标签完全一致，不受本设置影响；默认 [DEFAULT]（[EXACT_TAG]，标签完全一致）。
 */
enum class SearchTarget(val id: Int) {
    /** 标签（部分一致）：普通词直接按标签部分匹配，解决不写 `#` 混入标题/简介命中的问题（issue #71）。 */
    PARTIAL_TAG(0),

    /** 标签（完全一致）。 */
    EXACT_TAG(1),

    /** 标题、说明文字：插画走 `title_and_caption`；小说端点无此档，按小说官方 `keyword` 匹配。 */
    TITLE_CAPTION(2),

    /** 标签、标题、说明文字：插画省略 `search_target` 走关键词合并；小说沿用原有默认。 */
    KEYWORD(3),
    ;

    /** 插画端点的 `search_target`（null = 不传参数，服务端合并标签与标题/简介命中）。 */
    fun illustTarget(): String? = when (this) {
        PARTIAL_TAG -> "partial_match_for_tags"
        EXACT_TAG -> "exact_match_for_tags"
        TITLE_CAPTION -> "title_and_caption"
        KEYWORD -> null
    }

    /** 小说端点的 `search_target`：小说端无 `title_and_caption`，官方「关键词」档值为 `keyword`。 */
    fun novelTarget(): String = when (this) {
        PARTIAL_TAG -> "partial_match_for_tags"
        EXACT_TAG -> "exact_match_for_tags"
        TITLE_CAPTION -> "keyword"
        KEYWORD -> "partial_match_for_tags"
    }

    /** 网页端 `s_mode`：部分一致走标签搜索 `s_tag`（网页无纯部分标签档，用标签检索最接近）；默认档沿用原 `s_tc`。 */
    fun webMode(): String = when (this) {
        PARTIAL_TAG -> "s_tag"
        EXACT_TAG -> "s_tag_full"
        TITLE_CAPTION -> "s_tc"
        KEYWORD -> "s_tc"
    }

    companion object {
        /** 默认检索范围：标签（完全一致）。 */
        val DEFAULT: SearchTarget = EXACT_TAG

        fun fromId(value: Int): SearchTarget = values().firstOrNull { it.id == value } ?: DEFAULT
    }
}

/**
 * 搜索筛选 / 翻页的纯规则（无 Android 依赖，可直接 JVM 单测）。
 * PixivRepository.searchFiltered 的循环条件全部委托这里，行为与抽离前一致。
 */
internal object SearchRules {

    /** 一页结果不足这个条数（app-api 30 条 / 网页 36 条一页）视为最后一页。 */
    const val MIN_PAGE_SIZE = 20

    /** 收藏数门槛选项，0 = 不限；最大到十万级（相当于高段 users入り）。 */
    val BOOKMARK_LEVELS = listOf(0, 250, 500, 1000, 5000, 10000, 50000, 100000)

    /** 收藏数门槛的短标签：1 万以上折成「N万+」，和卡片上的收藏数写法一致。 */
    fun bookmarkLabel(level: Int): String = when {
        level <= 0 -> t(R.string.any)
        I18n.locale.language == "en" -> t(R.string.search_threshold, level)
        level % 10000 == 0 -> t(R.string.filter_ten_thousand, level / 10000)
        level >= 10000 -> t(R.string.filter_thousand, level / 1000)
        else -> "$level+"
    }

    /** 收藏数、浏览量与标签（混合搜索里的 #标签）同时达标才保留。 */
    fun matches(
        illust: Illust,
        minBookmarks: Int,
        minViews: Int,
        requiredTags: List<String> = emptyList(),
    ): Boolean {
        if (illust.bookmarkCount < minBookmarks || illust.viewCount < minViews) return false
        if (requiredTags.isEmpty()) return true
        val own = illust.tags.map { it.lowercase() }.toSet()
        return requiredTags.all { it.lowercase() in own }
    }

    /** 小说混合搜索（关键词 + #标签）的本机标签过滤：大小写无关，全部命中才保留。 */
    fun matchesNovel(
        novel: Novel,
        requiredTags: List<String> = emptyList(),
    ): Boolean {
        if (requiredTags.isEmpty()) return true
        val own = novel.tags.map { it.lowercase() }.toSet()
        return requiredTags.all { it.lowercase() in own }
    }

    /** 把一页里达标且没见过的小说追加进 out（保持页内顺序），返回实际新增条数。 */
    fun appendFilteredNovels(
        out: MutableList<Novel>,
        seen: MutableSet<Long>,
        batch: List<Novel>,
        requiredTags: List<String> = emptyList(),
    ): Int {
        var added = 0
        batch.forEach { item ->
            if (matchesNovel(item, requiredTags) && seen.add(item.id)) {
                out.add(item)
                added += 1
            }
        }
        return added
    }

    /** 实际翻页预算：无门槛只取 1 页；有门槛或标签筛选时限制在 1..10（requested 可超 10，会被压回）。 */
    fun pageBudget(minBookmarks: Int, minViews: Int, requested: Int, hasTagFilter: Boolean = false): Int =
        if (minBookmarks > 0 || minViews > 0 || hasTagFilter) requested.coerceIn(1, 10) else 1

    /** 把一页里达标且没见过的作品追加进 out（保持页内顺序），返回实际新增条数。 */
    fun appendFiltered(
        out: MutableList<Illust>,
        seen: MutableSet<Long>,
        batch: List<Illust>,
        minBookmarks: Int,
        minViews: Int,
        requiredTags: List<String> = emptyList(),
    ): Int {
        var added = 0
        batch.forEach { item ->
            if (matches(item, minBookmarks, minViews, requiredTags) && seen.add(item.id)) {
                out.add(item)
                added += 1
            }
        }
        return added
    }

    /**
     * 把从 [start] 起新增的条目按累计位置重编序号（解析器给的是页内序号，每页从 1 起）。
     * 跨页续接时序号接着已有结果往下排，不再从 1 重来。
     */
    fun renumberFrom(out: MutableList<Illust>, start: Int) {
        for (i in start.coerceAtLeast(0) until out.size) {
            out[i] = out[i].copy(rank = i + 1)
        }
    }

    /** 这一页是不是最后一页。 */
    fun isLastPage(batchSize: Int): Boolean = batchSize < MIN_PAGE_SIZE
}

/**
 * 搜索页「R-18 限制」三档（移植自 Pixiv-Shaft）：只按真实年龄分级 [Illust.xRestrict] 判定，
 * 不往搜索词里拼 `R-18` 关键字——那只会命中字面标签，把蹭标签的全年龄作品混进来。
 *
 * 纯渲染期过滤：档位变了原地重新筛屏上已有结果，不发请求。能否拿到 R-18 作品仍由账号的
 * 浏览设置决定，这里只决定「拿到的这批里显示哪些」。
 */
enum class SearchR18Mode(val id: Int) {
    /** 跟随全局「显示 R-18 / R-18G」开关（默认）。 */
    ALL(0),

    /** 仅安全：只要全年龄，无论全局开关怎么设。 */
    SAFE_ONLY(1),

    /** 仅 R-18：只要分级 ≥ 1 的作品；全局「显示 R-18」关着也让路，R-18G 仍受全局 R-18G 开关管。 */
    R18_ONLY(2),
    ;

    /**
     * 这一档放不放行某个分级。`ALL` 恒放行（分级交给全局开关在别处卡），
     * `SAFE_ONLY` 只认 0，`R18_ONLY` 认 1，2 及以上看全局 R-18G 开关。
     */
    fun accepts(rating: Int, r18gEnabled: Boolean): Boolean = when (this) {
        ALL -> true
        SAFE_ONLY -> rating <= 0
        R18_ONLY -> rating == 1 || (rating >= 2 && r18gEnabled)
    }

    companion object {
        val DEFAULT: SearchR18Mode = ALL

        fun fromId(value: Int): SearchR18Mode = entries.firstOrNull { it.id == value } ?: DEFAULT
    }
}
