package com.nexio.pixiv.data

/**
 * 解析选页下载里的「页码范围」输入。
 *
 * 支持 `2-5`、`1,3,5-8`、`3`（逗号/顿号/分号/空白分隔，全角数字与破折号会自动归一）。
 * 返回 0 起的页下标集合（升序去重）；格式错误、为空、或超出 `1..totalPages` 返回 null。
 */
internal fun parsePageRange(input: String, totalPages: Int): Set<Int>? {
    if (totalPages <= 0) return null
    val normalized = buildString {
        input.forEach { ch ->
            append(
                when (ch) {
                    in '０'..'９' -> '0' + (ch - '０')
                    '－', '–', '—', '−', '〜', '～' -> '-'
                    '，', '、', '；', ';', '　' -> ','
                    else -> ch
                },
            )
        }
        // 「1 - 3」这种数字两侧带空格的范围写法也接受；逗号/空白作为分隔符的语义不变。
    }.trim().replace(Regex("""(?<=\d)\s*-\s*(?=\d)"""), "-")
    if (normalized.isEmpty()) return null
    val result = sortedSetOf<Int>()
    normalized.split(',', ' ', '\t', '\n').filter { it.isNotBlank() }.forEach { raw ->
        val token = raw.trim()
        val dash = token.indexOf('-')
        if (dash < 0) {
            val page = token.toIntOrNull() ?: return null
            if (page !in 1..totalPages) return null
            result += page - 1
        } else {
            val startText = token.substring(0, dash).trim()
            val endText = token.substring(dash + 1).trim()
            // 「1-2-3」这类多段连字符也按非法处理
            if ('-' in endText) return null
            val start = startText.toIntOrNull() ?: return null
            val end = endText.toIntOrNull() ?: return null
            if (start !in 1..totalPages || end !in 1..totalPages || start > end) return null
            for (page in start..end) result += page - 1
        }
    }
    return result.ifEmpty { null }
}
