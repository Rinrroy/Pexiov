package com.nexio.pixiv.data

/**
 * 搜索筛选 / 翻页的纯规则（无 Android 依赖，可直接 JVM 单测）。
 * PixivRepository.searchFiltered 的循环条件全部委托这里，行为与抽离前一致。
 */
internal object SearchRules {

    /** 一页结果不足这个条数（app-api 30 条 / 网页 36 条一页）视为最后一页。 */
    const val MIN_PAGE_SIZE = 20

    /** 「Nusers入り」量级选项，0 = 不限；最大到十万级。 */
    val USERS_NYU_LEVELS = listOf(0, 100, 500, 1000, 5000, 10000, 20000, 50000, 100000)

    /** 量级对应的 pixiv 标签名，0 或负数返回 null。 */
    fun usersNyuTag(level: Int): String? = if (level > 0) "${level}users入り" else null

    /** 把「Nusers入り」标签并进搜索词；已经写过同一个标签就不重复加。 */
    fun withUsersNyu(query: String, level: Int): String {
        val tag = usersNyuTag(level) ?: return query
        val parsed = SearchQuery.parse(query)
        if (parsed.tags.any { it.equals(tag, ignoreCase = true) }) return query
        val trimmed = query.trim()
        return if (trimmed.isEmpty()) SearchQuery.tagToken(tag) else "$trimmed ${SearchQuery.tagToken(tag)}"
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

    /** 这一页是不是最后一页。 */
    fun isLastPage(batchSize: Int): Boolean = batchSize < MIN_PAGE_SIZE
}
