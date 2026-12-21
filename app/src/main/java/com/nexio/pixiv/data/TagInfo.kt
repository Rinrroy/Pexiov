package com.nexio.pixiv.data

/**
 * 一个标签的元信息（网页 `ajax/search/tags/{tag}` 的 `pixpedia` 块）。
 *
 * pixiv 没有独立的「标签详情页」接口，这份数据就是能拿到的全部：
 * 官方简介、官方封面图、以及标签本身。计数由搜索结果里的 total 另取。
 */
data class TagInfo(
    val tag: String,
    val abstract: String = "",
    val coverUrl: String = "",
    /** 是否有官方 pixpedia 词条（没有时 abstract 为空，前端不展示简介卡）。 */
    val hasPixpedia: Boolean = false,
    /** 当前界面语言的标签译名（没有就是空串）。 */
    val translation: String = "",
    /** 日文读音假名（仅 pixpedia 有）。 */
    val yomigana: String = "",
    /** 罗马字拼写（仅 pixpedia 有）。 */
    val romaji: String = "",
    /** pixpedia 详述正文（已拼成纯文本，标签片段写成 #标签）。 */
    val description: String = "",
    /** 同级标签（兄弟标签）。 */
    val siblings: List<String> = emptyList(),
    /** 下级 / 派生标签。 */
    val children: List<String> = emptyList(),
    /** 上级标签（pixpedia 的 parentTag），没有就是空串。 */
    val parentTag: String = "",
    /** 译名来自哪种语言：zh / zh_tw / en；没译名为空串。 */
    val translationLang: String = "",
    /** 该标签下的作品总数（网页搜索结果里的 total，取不到为 0）。 */
    val workCount: Int = 0,
)
