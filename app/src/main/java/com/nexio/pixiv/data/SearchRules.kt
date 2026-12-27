package com.nexio.pixiv.data

import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t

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
