package com.nexio.pixiv.data

/** 简介里的一段：普通文字或可点链接（[url] 为可打开的完整地址）。 */
internal data class BioSegment(val text: String, val url: String? = null)

/**
 * 从画师简介里挑出链接（无 Android 依赖，可直接 JVM 单测）。
 *
 * 认三种写法：`https://…`、`http://…`、`www.…`；中文标点和成对括号不吞进链接。
 */
internal object BioLinks {
    private val pattern = Regex("""(?i)(https?://|www\.)[^\s<>"'“”「」『』（）【】\[\]{}，。、；：！？]+""")

    private val trailing = ".,;:!?'\"…。，、；：！？」』】》〉]}>"

    fun parse(raw: String): List<BioSegment> {
        if (raw.isEmpty()) return emptyList()
        val out = mutableListOf<BioSegment>()
        var cursor = 0
        for (match in pattern.findAll(raw)) {
            var start = match.range.first
            var end = match.range.last + 1
            // 链接后面紧跟英文标点时去掉；末尾多出来的半括号也不属于链接
            while (end > start && raw[end - 1] in trailing) end--
            end = trimUnbalanced(raw, start, end)
            if (end <= start) continue
            val plain = raw.substring(start, end)
            val url = normalizeUrl(plain) ?: continue
            if (start > cursor) out += BioSegment(raw.substring(cursor, start))
            out += BioSegment(plain, url)
            cursor = end
        }
        if (cursor < raw.length) out += BioSegment(raw.substring(cursor))
        return out
    }

    /** 统一小写协议头（Android Intent 匹配区分大小写），并过滤掉剥离标点后无主机的空前缀。 */
    private fun normalizeUrl(plain: String): String? = when {
        plain.startsWith("https://", ignoreCase = true) ->
            plain.substring(8).takeIf { it.isNotEmpty() }?.let { "https://$it" }
        plain.startsWith("http://", ignoreCase = true) ->
            plain.substring(7).takeIf { it.isNotEmpty() }?.let { "http://$it" }
        plain.startsWith("www.", ignoreCase = true) ->
            plain.substring(4).takeIf { it.isNotEmpty() }?.let { "https://www.$it" }
        else -> null
    }

    /** 末尾的 `)` 只有在链接里本身有对应的 `(` 时才保留。 */
    private fun trimUnbalanced(raw: String, start: Int, end: Int): Int {
        var stop = end
        while (stop > start) {
            val ch = raw[stop - 1]
            if (ch != ')' && ch != '）') break
            val open = if (ch == ')') '(' else '（'
            val close = ch
            var openCount = 0
            var closeCount = 0
            for (i in start until stop) {
                if (raw[i] == open) openCount++
                if (raw[i] == close) closeCount++
            }
            if (closeCount > openCount) stop-- else break
        }
        return stop
    }
}
