package com.nexio.pixiv.data

/**
 * 小说「相关推荐」的纯排序逻辑：从按标签搜到的候选里挑出和当前小说最相关的几本。
 *
 * 规则：
 * - 去掉当前作品自己、同作者的作品（作者的其他小说在上面单独一栏）与没有共同标签的条目；
 * - 按共同标签数从多到少，其次按收藏数、再按 id（新作优先）排；
 * - 同一个 id 只留一条。
 */
internal object NovelRelated {
    fun pick(current: Novel, candidates: List<Novel>, limit: Int = 8): List<Novel> {
        if (limit <= 0) return emptyList()
        val mine = current.tags.filter { it.isNotBlank() }.toSet()
        if (mine.isEmpty()) return emptyList()
        return candidates.asSequence()
            .filter { it.id > 0 && it.id != current.id }
            .filter { current.userId <= 0 || it.userId != current.userId }
            .distinctBy { it.id }
            .map { novel -> novel to novel.tags.count { it in mine } }
            .filter { it.second > 0 }
            .sortedWith(
                compareByDescending<Pair<Novel, Int>> { it.second }
                    .thenByDescending { it.first.bookmarkCount }
                    .thenByDescending { it.first.id },
            )
            .map { it.first }
            .take(limit)
            .toList()
    }

    /** 从当前小说标签里挑出用来找相关作品的搜索标签（最多 [max] 个、去重、去掉空串）。 */
    fun seedTags(tags: List<String>, max: Int = 3): List<String> =
        tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(max)
}
