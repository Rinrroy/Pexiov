package com.nexio.pixiv.data

/**
 * 漫画相关标签识别：特辑的「本文标签」或分类里出现这些词，就按漫画特辑对待。
 * 覆盖简繁中文、日文与英文常见写法，大小写不敏感。
 */
object MangaTags {
    private val keywords = listOf(
        "漫画", "漫畫", "四格", "条漫", "條漫", "连环画", "連環畫",
        "マンガ", "コミック", "劇画", "4コマ", "４コマ", "四コマ",
        "manga", "comic", "webtoon", "yonkoma", "4-koma", "4koma",
    )

    fun isManga(tag: String): Boolean {
        val normalized = tag.lowercase()
        return keywords.any { normalized.contains(it) }
    }

    fun anyManga(tags: List<String>): Boolean = tags.any(::isManga)
}
