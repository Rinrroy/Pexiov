package com.nexio.pixiv.data

/**
 * 搜索输入解析：默认是关键词搜索；以 `#`（或全角 `＃`）开头的词是标签，可写多个做标签搜索。
 * 例：`猫 部屋` 是关键词搜索，`#猫 #女の子` 是两个标签同时满足，`猫 #女の子` 是关键词 + 标签。
 */
internal data class SearchInput(
    val keywords: List<String>,
    val tags: List<String>,
) {
    val hasKeywords: Boolean get() = keywords.isNotEmpty()
    val hasTags: Boolean get() = tags.isNotEmpty()
    val isEmpty: Boolean get() = keywords.isEmpty() && tags.isEmpty()
    val isKeywordOnly: Boolean get() = hasKeywords && !hasTags
    val isTagOnly: Boolean get() = hasTags && !hasKeywords
    val isMixed: Boolean get() = hasKeywords && hasTags

    /** 关键词部分，空格分隔（pixiv 多词 AND 搜索）。 */
    val keywordWord: String get() = keywords.joinToString(" ")

    /** 标签部分，去掉 `#` 后空格分隔（pixiv 多标签 AND 搜索）。 */
    val tagWord: String get() = tags.joinToString(" ")

    /** 关键词与标签都保留的纯文本形式。 */
    val word: String get() = (keywords + tags).joinToString(" ")
}

/** 搜索输入解析工具（无 Android 依赖，可直接 JVM 单测）。 */
internal object SearchQuery {

    fun parse(raw: String): SearchInput {
        val keywords = mutableListOf<String>()
        val tags = mutableListOf<String>()
        val seenKeywords = HashSet<String>()
        val seenTags = HashSet<String>()
        tokens(raw).forEach { token ->
            val first = token.first()
            if (first == '#' || first == '＃') {
                val tag = token.trimStart('#', '＃')
                if (tag.isNotEmpty() && seenTags.add(tag.lowercase())) tags.add(tag)
            } else if (seenKeywords.add(token.lowercase())) {
                keywords.add(token)
            }
        }
        return SearchInput(keywords, tags)
    }

    /** 把标签名转成搜索词里的标签写法（半角 `#`）；已经带 `#` / `＃` 的保留前缀。 */
    fun tagToken(tag: String): String {
        val name = tag.trim()
        if (name.isEmpty()) return ""
        if (name.startsWith("#") || name.startsWith("＃")) {
            val rest = name.trimStart('#', '＃')
            return if (rest.isEmpty()) "" else "#$rest"
        }
        return "#$name"
    }

    private fun tokens(raw: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        raw.forEach { ch ->
            if (ch.isWhitespace()) {
                if (sb.isNotEmpty()) {
                    out.add(sb.toString())
                    sb.clear()
                }
            } else {
                sb.append(ch)
            }
        }
        if (sb.isNotEmpty()) out.add(sb.toString())
        return out
    }
}
