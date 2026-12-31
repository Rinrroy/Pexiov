package com.nexio.pixiv.data

/**
 * 搜索提交边界上的输入策略：规整空白/控制字符、限制长度，并判定纯数字关键词能否作为 PID 直开。
 * 纯 JVM，不依赖 Android，可直接单测长串、全角数字和数值溢出等边界。
 */
internal object SearchInputPolicy {
    const val MAX_QUERY_LENGTH = 200
    private const val MIN_PID_LENGTH = 6
    private const val MAX_PID_DIGITS = 19

    /** 折叠任意空白为单个半角空格、去掉控制字符并按 UTF-16 长度截断（不会留下半个代理对）。 */
    fun sanitize(raw: String): String {
        val out = StringBuilder(minOf(raw.length, MAX_QUERY_LENGTH))
        var pendingSpace = false
        for (ch in raw) {
            if (out.length >= MAX_QUERY_LENGTH) break
            if (ch.isWhitespace()) {
                pendingSpace = out.isNotEmpty()
                continue
            }
            if (ch.isISOControl()) continue
            if (pendingSpace) {
                out.append(' ')
                pendingSpace = false
                if (out.length >= MAX_QUERY_LENGTH) break
            }
            out.append(ch)
        }
        while (out.isNotEmpty() && (out.last() == ' ' || out.last().isHighSurrogate())) {
            out.setLength(out.length - 1)
        }
        return out.toString()
    }

    /** 仅在「单个、6 位以上、纯 ASCII 数字、可放入 Long 且为正数」的关键词时返回 PID。 */
    fun pidSearchId(input: SearchInput): Long? {
        if (!input.isKeywordOnly || input.keywords.size != 1) return null
        val word = input.keywordWord
        if (word.length !in MIN_PID_LENGTH..MAX_PID_DIGITS) return null
        if (!word.all { it in '0'..'9' }) return null
        return word.toLongOrNull()?.takeIf { it > 0L }
    }
}
