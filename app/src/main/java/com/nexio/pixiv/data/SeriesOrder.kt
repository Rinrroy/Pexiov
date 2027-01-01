package com.nexio.pixiv.data

import java.time.OffsetDateTime

/**
 * 系列章节的稳定阅读顺序。
 *
 * pixiv 的漫画系列接口按「倒序（最新在前）」返回，小说多数正序，且部分章节缺少 `series.order`。
 * 这里统一按「有效话数 → 发布时间 → 作品 id」排成正序（第一话在前），倒序即其反转；
 * 目录页、阅读器「下一话」、上一话 / 下一话补全共用同一比较规则，避免跳话。
 */
internal object SeriesOrder {
    data class Key(
        val hasOrder: Boolean,
        val order: Long,
        val timestamp: Long,
        val id: Long,
    ) : Comparable<Key> {
        override fun compareTo(other: Key): Int {
            if (hasOrder != other.hasOrder) return if (hasOrder) -1 else 1
            if (order != other.order) return order.compareTo(other.order)
            if (timestamp != other.timestamp) return timestamp.compareTo(other.timestamp)
            return id.compareTo(other.id)
        }
    }

    private fun parseTime(raw: String): Long =
        runCatching { OffsetDateTime.parse(raw).toInstant().toEpochMilli() }.getOrDefault(0L)

    fun chapterKey(chapter: SeriesChapter): Key {
        val summary = chapter.summary
        val rawOrder = chapter.novel?.seriesOrder ?: chapter.illust?.seriesOrder ?: 0
        val timestamp = parseTime(chapter.novel?.createDate.orEmpty()).takeIf { it != 0L }
            ?: parseTime(chapter.illust?.createDate.orEmpty()).takeIf { it != 0L }
            ?: parseTime(summary.date)
        return Key(rawOrder > 0, (if (rawOrder > 0) rawOrder else 0).toLong(), timestamp, summary.id)
    }

    fun novelKey(novel: Novel): Key {
        val order = novel.seriesOrder ?: 0
        return Key(order > 0, (if (order > 0) order else 0).toLong(), parseTime(novel.createDate), novel.id)
    }

    fun sortChapters(chapters: List<SeriesChapter>, ascending: Boolean): List<SeriesChapter> {
        val sorted = chapters.sortedBy(::chapterKey)
        return if (ascending) sorted else sorted.asReversed()
    }

    fun sortNovels(novels: List<Novel>, ascending: Boolean): List<Novel> {
        val sorted = novels.sortedBy(::novelKey)
        return if (ascending) sorted else sorted.asReversed()
    }

    /** 目录页完整章节：部分响应里 `latest` 单独给出、不在 `chapters` 内，合并去重后再排序。 */
    fun pageChapters(page: SeriesPage?, ascending: Boolean): List<SeriesChapter> =
        sortChapters((page?.chapters.orEmpty() + listOfNotNull(page?.latest)).distinctBy { it.summary.id }, ascending)

    /** 阅读顺序上的「下一话」（按正序找紧邻后一篇，不受展示正/倒序开关影响）。 */
    fun nextChapterChapters(chapters: List<SeriesChapter>, currentId: Long): SeriesChapter? {
        val ordered = sortChapters(chapters.distinctBy { it.summary.id }, ascending = true)
        val index = ordered.indexOfFirst { it.summary.id == currentId }
        return if (index >= 0) ordered.getOrNull(index + 1) else null
    }

    fun prevChapterChapters(chapters: List<SeriesChapter>, currentId: Long): SeriesChapter? {
        val ordered = sortChapters(chapters.distinctBy { it.summary.id }, ascending = true)
        val index = ordered.indexOfFirst { it.summary.id == currentId }
        return if (index > 0) ordered[index - 1] else null
    }

    fun nextNovel(novels: List<Novel>, currentId: Long, currentOrder: Int): Novel? {
        val ordered = sortNovels(novels.distinctBy { it.id }, ascending = true)
        val index = ordered.indexOfFirst { it.id == currentId }
        if (index >= 0) return ordered.getOrNull(index + 1)
        val orderKey = if (currentOrder > 0) currentOrder else Int.MAX_VALUE
        return ordered.firstOrNull { (it.seriesOrder ?: Int.MAX_VALUE) > orderKey }
    }
}
