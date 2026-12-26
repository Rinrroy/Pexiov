package com.nexio.pixiv.data

/** GitHub 的 latest 跳转只用来确定正式版本。下载地址由固定仓库和校验过的版本生成。 */
internal object ReleasePage {
    const val BASE = "https://github.com/Rinrroy/Pexiov/releases"
    const val LATEST = "$BASE/latest"
    private const val PREFIX = "$BASE/tag/"
    private val checksum = Regex("""(?i)SHA-256\s*[:：]?\s*([0-9a-f]{64})\b""")
    private val bytes = Regex("""(?<![0-9,])([0-9]{1,3}(?:,[0-9]{3}){1,3}|[0-9]{1,10})\s*(?:字节|位元組|bytes)\s*$""", RegexOption.IGNORE_CASE)
    private val htmlTag = Regex("""<[^>]{1,2048}>""")
    private val lineBreak = Regex("""(?i)</(?:p|li|h[1-6]|pre)>|<br\s*/?>""")
    private val blankLines = Regex("\\n{3,}")

    fun tag(location: String?): String? {
        if (location == null) return null
        val absolute = if (location.startsWith('/')) "https://github.com$location" else location
        if (!absolute.startsWith(PREFIX)) return null
        return absolute.removePrefix(PREFIX).takeIf(UpdateChecker::isStable)
    }

    fun parse(tag: String, html: String): UpdateInfo {
        require(UpdateChecker.isStable(tag))
        val marker = "data-test-selector=\"body-content\""
        val start = html.indexOf(marker)
        if (start < 0) return UpdateInfo(tag, "", null)
        val from = html.indexOf('>', start)
        val end = html.indexOf("</div>", from)
        if (from < 0 || end <= from || end - from > 128 * 1024) return UpdateInfo(tag, "", null)
        val notes = html.substring(from + 1, end)
            .replace("<li>", "• ")
            .replace(lineBreak, "\n")
            .replace(htmlTag, "")
            .replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ")
            .replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
            .replace(blankLines, "\n\n").trim()
        val name = "Pexiov-${tag.trimStart('v', 'V')}.apk"
        // 只接受同一校验段内的精确字节数与 SHA-256，绝不从四舍五入的 MB 推算。
        val lines = notes.lines().map(String::trim).filter(String::isNotBlank)
        val candidates = lines.mapIndexedNotNull { index, line ->
            if (!line.startsWith(name) || line.getOrNull(name.length)?.isWhitespace() != true) return@mapIndexedNotNull null
            val length = bytes.find(line)?.groupValues?.get(1)?.replace(",", "")?.toLongOrNull() ?: return@mapIndexedNotNull null
            if (length !in 1L..256L * 1024 * 1024) return@mapIndexedNotNull null
            val digest = checksum.find(lines.getOrNull(index + 1).orEmpty())?.groupValues?.get(1) ?: return@mapIndexedNotNull null
            UpdateAsset("$BASE/download/$tag/$name", length, digest.lowercase())
        }
        return UpdateInfo(tag, notes, candidates.singleOrNull())
    }
}
