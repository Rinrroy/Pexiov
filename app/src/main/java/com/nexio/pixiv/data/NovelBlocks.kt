package com.nexio.pixiv.data

/** 小说正文里的行内标记（pixiv 小说语法），阅读器按 span 渲染。 */
sealed interface NovelSpan {
    data class Text(
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
    ) : NovelSpan

    /** `[[rb:汉字 > かんじ]]` 与 `｜汉字《かんじ》`。 */
    data class Ruby(
        val base: String,
        val ruby: String,
    ) : NovelSpan

    /** `[[emphasismark:文字 > ﹅]]` 与 `《《文字》》`：每字上方叠一个着重号。 */
    data class Emphasis(
        val text: String,
        val mark: String = DEFAULT_MARK,
    ) : NovelSpan

    /** `[jump:2]`：跳到第 n 个 `[newpage]` 分节。 */
    data class JumpPage(val page: Int) : NovelSpan

    /** `[[jumpuri:文字 > https://...]]`。 */
    data class JumpUri(
        val label: String,
        val url: String,
    ) : NovelSpan

    companion object {
        const val DEFAULT_MARK = "﹅"
    }
}

/** 正文按块拆开：目录、分页、查找、纯文本导出共用。 */
sealed interface NovelBlock {

    /** `[chapter:标题]`。 */
    data class Chapter(val title: String) : NovelBlock

    /**
     * 一段正文（超长段按 [NovelBlocks.build] 的 chunkSize 切开）。
     * [leadingWhitespace] 保留作者自己写的行首空白，[first] 标记这是原段的开头。
     */
    data class Paragraph(
        val text: String,
        val first: Boolean,
        val leadingWhitespace: String = "",
        val spans: List<NovelSpan> = if (text.isEmpty()) emptyList() else listOf(NovelSpan.Text(text)),
    ) : NovelBlock

    /** `[uploadedimage:ID]` / `[pixivimage:ID-PAGE]` 插图标记。 */
    data class Image(
        val imageId: String,
        val pixivIllustId: String? = null,
        val pixivPage: Int = 1,
    ) : NovelBlock

    /** `[newpage]` 分节符。 */
    data object PageBreak : NovelBlock
}

/** 目录条目：[blockIndex] 指向 [NovelBlock] 列表。 */
data class NovelChapterEntry(
    val blockIndex: Int,
    val title: String,
    val isPrologue: Boolean = false,
)

/** 全文查找命中的一段。 */
data class NovelSearchHit(
    val blockIndex: Int,
    val start: Int,
    val end: Int,
    val snippet: String,
)

/**
 * pixiv 小说正文的纯逻辑解析（不依赖 Android，可直接 JVM 单测）。
 *
 * 认这些标记：
 * - `[chapter:标题]`、`[newpage]`、`[uploadedimage:ID]`、`[pixivimage:ID-PAGE]`
 * - `[[rb:汉字 > かんじ]]`、`｜汉字《かんじ》`
 * - `[[emphasismark:文字 > ﹅]]`、`《《文字》》`
 * - `[b:粗体]`、`[i:斜体]`、`[jump:2]`、`[[jumpuri:文字 > https://...]]`
 */
object NovelBlocks {

    private val imageMarker = Regex("""\[(uploadedimage|pixivimage):(\d+)(?:-(\d+))?]""")
    private val chapterMarker = Regex("""^\[chapter:(.+)]$""")
    private val newPageMarker = Regex("""^\[newpage]$""")

    private val rubyMarker = Regex("""\[\[rb:([^>\r\n\]]+?)\s*>\s*([^\r\n\]]+?)]]""")
    private val emphasisMarker = Regex("""\[\[emphasismark:([^>\r\n\]]+?)(?:\s*>\s*([^\r\n\]]+?))?]]""")
    private val jumpUriMarker = Regex("""\[\[jumpuri:([^>\r\n\]]+?)\s*>\s*(https?://[^\r\n\]]+?)]]""", RegexOption.IGNORE_CASE)
    private val jumpPageMarker = Regex("""\[jump:(\d+)]""")
    private val boldMarker = Regex("""\[b:([^\r\n\]]+?)]""")
    private val italicMarker = Regex("""\[i:([^\r\n\]]+?)]""")
    private val shorthandEmphasisMarker = Regex("""《《([^\r\n《》]+?)》》""")
    private val shorthandRubyMarker = Regex("""[｜|]([^\r\n｜|《》]+?)《([^\r\n《》]+?)》""")

    private val plainChapterRegex = Regex(
        """^(?:第[零一二三四五六七八九十百千万〇两兩0-9]+[章节回話话巻卷集部节節幕](?:[\s　:：·\-—.].*)?|""" +
            """(?:序章|序幕|序言|楔子|引子|终章|終章|尾声|尾聲|番外|后记|後記|あとがき|プロローグ|エピローグ)(?:[\s　:：·\-—.].*)?|""" +
            """(?:Chapter|Ch\.?|Episode|Ep\.?|Part|Prologue|Epilogue)\s*\d*(?:[\s:：·\-—.].*)?)$""",
        RegexOption.IGNORE_CASE,
    )

    private enum class InlineKind(val priority: Int) {
        RUBY(0),
        EMPHASIS(0),
        JUMP_URI(0),
        SHORTHAND_EMPHASIS(1),
        SHORTHAND_RUBY(2),
        JUMP_PAGE(3),
        BOLD(4),
        ITALIC(4),
    }

    /**
     * 把正文拆成块。
     *
     * @param chunkSize 超长段按这个字数切开，避免一次排版上万字的段落。
     *   详情页、阅读器与译文缓存共用同一份段落，改这个值会让旧译文缓存对不上。
     */
    fun build(content: String, chunkSize: Int = 4000): List<NovelBlock> {
        if (content.isEmpty()) return emptyList()
        val blocks = ArrayList<NovelBlock>()
        content.split('\n').forEach { rawLine ->
            val noCr = rawLine.trimEnd('\r')
            val leadingCount = countLeadingWhitespace(noCr)
            val body = noCr.substring(leadingCount).trimEnd()
            if (body.isEmpty()) return@forEach

            if (newPageMarker.matches(body)) {
                blocks += NovelBlock.PageBreak
                return@forEach
            }

            chapterMarker.matchEntire(body)?.let { match ->
                val title = match.groupValues[1].trim()
                if (title.isNotEmpty()) blocks += NovelBlock.Chapter(title)
                return@forEach
            }

            val leadingWhitespace = normalizeLeadingWhitespace(noCr.substring(0, leadingCount))
            val matches = imageMarker.findAll(body).toList()
            if (matches.isEmpty()) {
                appendParagraph(blocks, leadingWhitespace, parseInlineSpans(body), chunkSize)
                return@forEach
            }

            var cursor = 0
            var usedLeading = false
            matches.forEach { match ->
                if (match.range.first > cursor) {
                    val before = body.substring(cursor, match.range.first).trimEnd()
                    if (before.isNotEmpty()) {
                        val lead = if (!usedLeading) leadingWhitespace else ""
                        usedLeading = true
                        appendParagraph(blocks, lead, parseInlineSpans(before), chunkSize)
                    }
                }
                val kind = match.groupValues[1]
                val targetId = match.groupValues[2]
                val pageStr = match.groupValues[3]
                if (kind == "pixivimage") {
                    val page = (pageStr.toIntOrNull() ?: 1).coerceAtLeast(1)
                    val key = if (pageStr.isNotEmpty()) "$targetId-$page" else targetId
                    blocks += NovelBlock.Image(imageId = key, pixivIllustId = targetId, pixivPage = page)
                } else {
                    blocks += NovelBlock.Image(imageId = targetId)
                }
                cursor = match.range.last + 1
            }
            if (cursor < body.length) {
                val tail = body.substring(cursor).trimEnd()
                if (tail.isNotEmpty()) {
                    val lead = if (!usedLeading) leadingWhitespace else ""
                    appendParagraph(blocks, lead, parseInlineSpans(tail), chunkSize, first = !usedLeading)
                }
            }
        }
        return blocks
    }

    /** 正文段落文字列表：翻译、断点、目录查找都以这份为下标。 */
    fun paragraphLines(blocks: List<NovelBlock>): List<String> =
        blocks.filterIsInstance<NovelBlock.Paragraph>().map { it.text }

    /**
     * 送去翻译的行：章节标题（`[chapter:]`）与段落都算。
     *
     * 双语模式下章节标题也要原文 / 译文对照，所以翻译任务把它们一起翻；
     * 下标对应 [blocks] 里的 Chapter / Paragraph（阅读器自己维护下标表）。
     */
    fun translationLines(blocks: List<NovelBlock>): List<String> = blocks.mapNotNull { block ->
        when (block) {
            is NovelBlock.Chapter -> block.title
            is NovelBlock.Paragraph -> block.text
            else -> null
        }
    }

    /** 作者是否自己控制缩进（大量行首空白或长缩进），是的话阅读器不再自动加两个全角空格。 */
    fun hasExplicitAuthorIndentation(blocks: List<NovelBlock>): Boolean {
        var totalFirst = 0
        var explicitFirst = 0
        var maxLeadingCols = 0
        blocks.forEach { block ->
            if (block is NovelBlock.Paragraph && block.first) {
                totalFirst++
                if (block.leadingWhitespace.isNotEmpty()) {
                    explicitFirst++
                    val cols = block.leadingWhitespace.sumOf { ch ->
                        when (ch) {
                            '\u3000' -> 2
                            '\t' -> 4
                            else -> 1
                        }
                    }
                    if (cols > maxLeadingCols) maxLeadingCols = cols
                }
            }
        }
        if (explicitFirst == 0) return false
        return maxLeadingCols >= 6 || (explicitFirst >= 3 && explicitFirst * 4 >= totalFirst)
    }

    /** 这一段要加的行首空白：作者写的优先，自动缩进只作用于段首且作者没自己缩进时。 */
    fun resolveIndentPrefix(
        paragraph: NovelBlock.Paragraph,
        indentSetting: Boolean,
        hasExplicitAuthorIndent: Boolean,
    ): String = when {
        paragraph.leadingWhitespace.isNotEmpty() -> paragraph.leadingWhitespace
        paragraph.first && indentSetting && !hasExplicitAuthorIndent -> "\u3000\u3000"
        else -> ""
    }

    /** `[jump:N]` 的 N 是 1 起的 `[newpage]` 分节号，换算成块下标。 */
    fun blockIndexForSectionPage(blocks: List<NovelBlock>, sectionPage: Int): Int? {
        if (sectionPage <= 0 || blocks.isEmpty()) return null
        if (sectionPage == 1) return 0
        var breaks = 0
        blocks.forEachIndexed { index, block ->
            if (block is NovelBlock.PageBreak) {
                breaks++
                if (breaks == sectionPage - 1) {
                    val next = index + 1
                    return if (next <= blocks.lastIndex) next else index
                }
            }
        }
        return null
    }

    /**
     * 目录：优先用 `[chapter:...]`；一个都没有且 [plainHeadingFallback] 开着时，
     * 把「第一章 …」「序章」这类独立短行当章节标题。首个标题前有正文就补一条序章。
     */
    fun resolveChapters(
        blocks: List<NovelBlock>,
        prologueLabel: String,
        plainHeadingFallback: Boolean = true,
    ): List<NovelChapterEntry> {
        if (blocks.isEmpty()) return emptyList()
        val explicit = blocks.mapIndexedNotNull { idx, block ->
            (block as? NovelBlock.Chapter)?.let { NovelChapterEntry(idx, it.title) }
        }
        val detected = if (explicit.isNotEmpty()) {
            explicit
        } else if (plainHeadingFallback) {
            blocks.mapIndexedNotNull { idx, block ->
                val p = block as? NovelBlock.Paragraph ?: return@mapIndexedNotNull null
                if (!p.first) return@mapIndexedNotNull null
                val candidate = p.text.trim()
                if (isPlainChapterHeading(candidate)) NovelChapterEntry(idx, candidate) else null
            }
        } else {
            emptyList()
        }
        if (detected.isEmpty()) return emptyList()
        val firstChapterIdx = detected.first().blockIndex
        val hasSubstantiveBefore = firstChapterIdx > 0 && (0 until firstChapterIdx).any { idx ->
            when (val block = blocks[idx]) {
                is NovelBlock.Paragraph -> block.text.any { !it.isWhitespace() }
                is NovelBlock.Image -> true
                is NovelBlock.Chapter, NovelBlock.PageBreak -> false
            }
        }
        return if (hasSubstantiveBefore) {
            listOf(NovelChapterEntry(blockIndex = 0, title = prologueLabel, isPrologue = true)) + detected
        } else {
            detected
        }
    }

    private fun isPlainChapterHeading(trimmed: String): Boolean {
        if (trimmed.isEmpty() || trimmed.length > 42) return false
        val first = trimmed[0]
        if (first == '「' || first == '『' || first == '“' || first == '"') return false
        if (trimmed.contains('。')) return false
        return plainChapterRegex.matches(trimmed)
    }

    /** 全文查找：章节标题与段落都找，返回带上下文的片段。 */
    fun search(blocks: List<NovelBlock>, query: String): List<NovelSearchHit> {
        val needle = query.trim()
        if (needle.isEmpty() || blocks.isEmpty()) return emptyList()
        val hits = ArrayList<NovelSearchHit>()
        blocks.forEachIndexed { blockIdx, block ->
            val source = when (block) {
                is NovelBlock.Chapter -> block.title
                is NovelBlock.Paragraph -> block.text
                is NovelBlock.Image, NovelBlock.PageBreak -> return@forEachIndexed
            }
            var fromIndex = 0
            while (fromIndex < source.length) {
                val found = source.indexOf(needle, startIndex = fromIndex, ignoreCase = true)
                if (found < 0) break
                val end = found + needle.length
                val snipStart = (found - 16).coerceAtLeast(0)
                val snipEnd = (end + 28).coerceAtMost(source.length)
                val snippet = buildString {
                    if (snipStart > 0) append('…')
                    append(source, snipStart, snipEnd)
                    if (snipEnd < source.length) append('…')
                }
                hits += NovelSearchHit(blockIndex = blockIdx, start = found, end = end, snippet = snippet)
                fromIndex = end.coerceAtLeast(found + 1)
            }
        }
        return hits
    }

    /** 导出纯文本：保留章节与段落，标记丢掉。 */
    fun toPlainText(blocks: List<NovelBlock>): String = buildString {
        blocks.forEach { block ->
            when (block) {
                is NovelBlock.Chapter -> {
                    append(block.title)
                    append("\n\n")
                }
                is NovelBlock.Paragraph -> {
                    append(block.leadingWhitespace)
                    append(block.text)
                    append("\n\n")
                }
                NovelBlock.PageBreak -> append("---\n\n")
                is NovelBlock.Image -> Unit
            }
        }
    }.trimEnd()

    // 只有粗斜体时，直接找右括号；未知或未闭合的标签仍留在同一段普通文字里。
    private fun parseStyledText(segment: String): List<NovelSpan> {
        val spans = ArrayList<NovelSpan>()
        var cursor = 0
        var start = segment.indexOf('[')
        while (start >= 0 && start + 3 < segment.length) {
            val style = segment[start + 1]
            if ((style != 'b' && style != 'i') || segment[start + 2] != ':') {
                start = segment.indexOf('[', start + 1)
                continue
            }
            val end = segment.indexOf(']', start + 3)
            if (end < 0) break
            if (end > start + 3) {
                if (start > cursor) spans += NovelSpan.Text(segment.substring(cursor, start))
                spans += NovelSpan.Text(segment.substring(start + 3, end), bold = style == 'b', italic = style == 'i')
                cursor = end + 1
            }
            start = segment.indexOf('[', end + 1)
        }
        if (cursor < segment.length) spans += NovelSpan.Text(segment.substring(cursor))
        return spans
    }

    internal fun parseInlineSpans(segment: String): List<NovelSpan> {
        if (segment.isEmpty()) return emptyList()
        if (!mayContainInlineMarkup(segment)) return listOf(NovelSpan.Text(segment))
        val hasDoubleBracket = segment.contains("[[")
        val hasSingleBracket = segment.contains('[')
        val hasShorthandRuby = segment.contains('《') && (segment.contains('｜') || segment.contains('|'))
        val hasShorthandEmphasis = segment.contains("《《")
        if (hasSingleBracket && !hasDoubleBracket && !hasShorthandRuby && !hasShorthandEmphasis &&
            !segment.contains("[jump:") && '\r' !in segment && '\n' !in segment
        ) return parseStyledText(segment)
        val spans = ArrayList<NovelSpan>()
        // 每种标记只向前找。没找到就不用再扫后缀；被其他标记覆盖的匹配从新游标重找。
        val next = arrayOfNulls<MatchResult>(InlineKind.entries.size)
        var cursor = 0
        while (cursor < segment.length) {
            var bestKind: InlineKind? = null
            var bestMatch: MatchResult? = null
            fun consider(kind: InlineKind, regex: Regex) {
                val cached = next[kind.ordinal]
                if (cursor == 0 || (cached != null && cached.range.first < cursor)) {
                    next[kind.ordinal] = regex.find(segment, cursor)
                }
                val match = next[kind.ordinal] ?: return
                val cur = bestMatch
                if (cur == null ||
                    match.range.first < cur.range.first ||
                    (match.range.first == cur.range.first && kind.priority < bestKind!!.priority)
                ) {
                    bestKind = kind
                    bestMatch = match
                }
            }
            if (hasDoubleBracket) {
                consider(InlineKind.RUBY, rubyMarker)
                consider(InlineKind.EMPHASIS, emphasisMarker)
                consider(InlineKind.JUMP_URI, jumpUriMarker)
            }
            if (hasShorthandEmphasis) consider(InlineKind.SHORTHAND_EMPHASIS, shorthandEmphasisMarker)
            if (hasShorthandRuby) consider(InlineKind.SHORTHAND_RUBY, shorthandRubyMarker)
            if (hasSingleBracket) {
                consider(InlineKind.JUMP_PAGE, jumpPageMarker)
                consider(InlineKind.BOLD, boldMarker)
                consider(InlineKind.ITALIC, italicMarker)
            }
            val kind = bestKind
            val match = bestMatch
            if (kind == null || match == null) {
                spans += NovelSpan.Text(segment.substring(cursor))
                break
            }
            if (match.range.first > cursor) {
                spans += NovelSpan.Text(segment.substring(cursor, match.range.first))
            }
            when (kind) {
                InlineKind.RUBY, InlineKind.SHORTHAND_RUBY -> {
                    val base = match.groupValues[1].trim()
                    val ruby = match.groupValues[2].trim()
                    if (ruby.isEmpty() || ruby == base) {
                        if (base.isNotEmpty()) spans += NovelSpan.Text(base)
                    } else {
                        spans += NovelSpan.Ruby(base, ruby)
                    }
                }
                InlineKind.EMPHASIS -> {
                    val body = match.groupValues[1]
                    val rawMark = match.groupValues[2].trim()
                    val mark = if (rawMark.isEmpty()) {
                        NovelSpan.DEFAULT_MARK
                    } else {
                        rawMark.substring(0, rawMark.offsetByCodePoints(0, 1))
                    }
                    if (body.isNotEmpty()) spans += NovelSpan.Emphasis(body, mark)
                }
                InlineKind.SHORTHAND_EMPHASIS -> {
                    val body = match.groupValues[1]
                    if (body.isNotEmpty()) spans += NovelSpan.Emphasis(body)
                }
                InlineKind.JUMP_URI -> {
                    val label = match.groupValues[1].trim()
                    val url = match.groupValues[2].trim()
                    if (label.isNotEmpty()) spans += NovelSpan.JumpUri(label, url)
                }
                InlineKind.JUMP_PAGE -> {
                    val page = match.groupValues[1].toIntOrNull()
                    if (page != null && page > 0) {
                        spans += NovelSpan.JumpPage(page)
                    } else {
                        spans += NovelSpan.Text(match.value)
                    }
                }
                InlineKind.BOLD -> {
                    val body = match.groupValues[1]
                    if (body.isNotEmpty()) spans += NovelSpan.Text(body, bold = true)
                }
                InlineKind.ITALIC -> {
                    val body = match.groupValues[1]
                    if (body.isNotEmpty()) spans += NovelSpan.Text(body, italic = true)
                }
            }
            cursor = match.range.last + 1
        }
        return spans
    }

    private fun appendParagraph(
        blocks: MutableList<NovelBlock>,
        leadingWhitespace: String,
        spans: List<NovelSpan>,
        chunkSize: Int,
        first: Boolean = true,
    ) {
        if (spans.isEmpty()) return
        val fullPlain = spansPlainText(spans)
        if (fullPlain.isEmpty()) return
        if (fullPlain.length <= chunkSize) {
            blocks += NovelBlock.Paragraph(
                text = fullPlain,
                first = first,
                leadingWhitespace = leadingWhitespace,
                spans = spans,
            )
            return
        }
        // 超长段按 chunkSize 切开，不拆坏行内标记。
        var currentSpans = ArrayList<NovelSpan>()
        var currentLen = 0
        var isFirst = first
        fun flush() {
            if (currentSpans.isEmpty()) return
            val plain = spansPlainText(currentSpans)
            if (plain.isNotEmpty()) {
                blocks += NovelBlock.Paragraph(
                    text = plain,
                    first = isFirst,
                    leadingWhitespace = if (isFirst) leadingWhitespace else "",
                    spans = currentSpans,
                )
                isFirst = false
            }
            currentSpans = ArrayList()
            currentLen = 0
        }
        spans.forEach { span ->
            if (span is NovelSpan.Text) {
                var offset = 0
                while (offset < span.text.length) {
                    val room = (chunkSize - currentLen).coerceAtLeast(1)
                    val end = minOf(offset + room, span.text.length)
                    currentSpans += span.copy(text = span.text.substring(offset, end))
                    currentLen += end - offset
                    offset = end
                    if (currentLen >= chunkSize) flush()
                }
            } else {
                val len = spanPlainLength(span)
                if (currentLen > 0 && currentLen + len > chunkSize) flush()
                currentSpans += span
                currentLen += len
                if (currentLen >= chunkSize) flush()
            }
        }
        flush()
    }

    private fun spanPlainText(span: NovelSpan): String = when (span) {
        is NovelSpan.Text -> span.text
        is NovelSpan.Ruby -> "${span.base}（${span.ruby}）"
        is NovelSpan.Emphasis -> span.text
        is NovelSpan.JumpPage -> ""
        is NovelSpan.JumpUri -> span.label
    }

    private fun spanPlainLength(span: NovelSpan): Int = when (span) {
        is NovelSpan.Text -> span.text.length
        is NovelSpan.Ruby -> span.base.length
        is NovelSpan.Emphasis -> span.text.length
        is NovelSpan.JumpPage -> 4
        is NovelSpan.JumpUri -> span.label.length
    }

    private fun spansPlainText(spans: List<NovelSpan>): String = buildString {
        spans.forEach { append(spanPlainText(it)) }
    }

    private fun mayContainInlineMarkup(segment: String): Boolean {
        for (i in segment.indices) {
            when (segment[i]) {
                '[', '｜', '|', '《' -> return true
            }
        }
        return false
    }

    private fun countLeadingWhitespace(line: String): Int {
        var idx = 0
        while (idx < line.length) {
            val ch = line[idx]
            if (ch == ' ' || ch == '\u3000' || ch == '\t') idx++ else break
        }
        return idx
    }

    private fun normalizeLeadingWhitespace(raw: String): String {
        if (raw.isEmpty() || !raw.contains('\t')) return raw
        return raw.replace("\t", "\u3000\u3000")
    }
}
