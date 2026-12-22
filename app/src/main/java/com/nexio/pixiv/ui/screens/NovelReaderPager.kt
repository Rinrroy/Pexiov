package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexio.pixiv.data.NovelBlock
import com.nexio.pixiv.data.NovelBlocks
import com.nexio.pixiv.data.NovelSpan
import com.nexio.pixiv.data.ReaderFont
import com.nexio.pixiv.data.ReaderPaper
import com.nexio.pixiv.data.ReaderStyle
import java.text.BreakIterator
import java.util.Locale
import kotlin.math.roundToInt

/** 阅读器纸面配色：背景、墨色、次要文字、浮层底色。 */
internal data class ReaderPalette(
    val background: Color,
    val ink: Color,
    val subtle: Color,
    val chrome: Color,
    val dark: Boolean,
)

internal fun readerPalette(paper: ReaderPaper, appDark: Boolean): ReaderPalette = when (paper) {
    ReaderPaper.PAPER -> ReaderPalette(Color(0xFFFCFBF8), Color(0xFF1F1F1F), Color(0x991F1F1F), Color(0xFFFFFFFF), false)
    ReaderPaper.IVORY -> ReaderPalette(Color(0xFFF7F2E7), Color(0xFF2A251D), Color(0x992A251D), Color(0xFFFFFBF2), false)
    ReaderPaper.SAGE -> ReaderPalette(Color(0xFFE7F0E6), Color(0xFF1F2D21), Color(0x991F2D21), Color(0xFFF4FBF3), false)
    ReaderPaper.DARK -> ReaderPalette(Color(0xFF0B0B0C), Color(0xFFE8E6E1), Color(0x99E8E6E1), Color(0xFF1C1C1E), true)
    ReaderPaper.SYSTEM -> if (appDark) {
        ReaderPalette(Color(0xFF0B0B0C), Color(0xFFE8E6E1), Color(0x99E8E6E1), Color(0xFF1C1C1E), true)
    } else {
        ReaderPalette(Color(0xFFF7F5F0), Color(0xFF232323), Color(0x99232323), Color(0xFFFFFFFF), false)
    }
}

internal fun readerFontFamily(font: ReaderFont): FontFamily = when (font) {
    ReaderFont.SERIF -> FontFamily.Serif
    ReaderFont.SANS -> FontFamily.SansSerif
    ReaderFont.SYSTEM -> FontFamily.Default
}

/** 链接色：固定蓝色，深浅纸面都能读；不随纸面变，换纸面时不用重新分页。 */
internal val ReaderLinkColor = Color(0xFF3B82F6)

/** 正文墨色：排版时样式不带颜色，绘制时从这里取，换纸面/深浅色不触发重新分页。 */
internal val LocalReaderInk = staticCompositionLocalOf { Color.Unspecified }

/** 正文样式：行高 = 字号 × 倍率，去掉字体自带上下留白，分页切片与渲染才对得上。颜色留给绘制时叠。 */
internal fun readerBodyStyle(style: ReaderStyle, family: FontFamily, color: Color = Color.Unspecified): TextStyle = TextStyle(
    color = color,
    fontSize = style.fontSize.sp,
    lineHeight = (style.fontSize * style.lineSpacing).sp,
    fontWeight = FontWeight(style.weight),
    fontFamily = family,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)

/** 一个段落排好版的产物：可切片的 AnnotatedString + 注音内联内容。 */
internal data class RenderedParagraph(
    val text: AnnotatedString,
    val inline: Map<String, InlineTextContent>,
    val placeholders: List<AnnotatedString.Range<Placeholder>>,
)

/**
 * 把一段正文排成 AnnotatedString。
 *
 * - 纯文字段落走快路径，不建内联内容；
 * - 注音/着重号每字上方叠小字（[StackedAnnotationText]）；
 * - `[jump:n]` 与外部链接可点。
 */
internal fun buildReaderParagraph(
    paragraph: NovelBlock.Paragraph,
    overrideText: String?,
    indentPrefix: String,
    fontSizeSp: Int,
    baseWeight: Int,
    bodyStyle: TextStyle,
    linkColor: Color,
    showRuby: Boolean,
    density: Density,
    measurer: TextMeasurer,
    onJumpPage: (Int) -> Unit,
    onJumpUri: (String) -> Unit,
    highlightQuery: String = "",
    highlightColor: Color = Color.Unspecified,
): RenderedParagraph {
    if (overrideText != null && overrideText != paragraph.text) {
        val plain = buildAnnotatedString {
            append(indentPrefix)
            append(overrideText)
        }
        return RenderedParagraph(applyReaderHighlight(plain, highlightQuery, highlightColor), emptyMap(), emptyList())
    }
    val spans = paragraph.spans
    val plainOnly = spans.all { span ->
        when (span) {
            is NovelSpan.Text -> !span.bold && !span.italic
            is NovelSpan.Ruby -> !showRuby
            else -> false
        }
    }
    if (plainOnly) {
        val plain = buildAnnotatedString {
            append(indentPrefix)
            spans.forEach { span ->
                when (span) {
                    is NovelSpan.Text -> append(span.text)
                    is NovelSpan.Ruby -> append(span.base)
                    else -> Unit
                }
            }
        }
        return RenderedParagraph(applyReaderHighlight(plain, highlightQuery, highlightColor), emptyMap(), emptyList())
    }

    val inline = LinkedHashMap<String, InlineTextContent>()
    val placeholders = ArrayList<AnnotatedString.Range<Placeholder>>()
    val inlineBase = bodyStyle.copy(lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified)
    val rubySizeSp = (fontSizeSp * 0.46f).coerceAtLeast(7f)
    val rubyStyle = bodyStyle.copy(
        fontSize = rubySizeSp.sp,
        lineHeight = (rubySizeSp * 1.15f).sp,
        fontWeight = FontWeight.Normal,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
    )
    val boldWeight = if (baseWeight >= 700) FontWeight.ExtraBold else FontWeight.Bold
    val linkStyle = TextLinkStyles(
        style = SpanStyle(color = linkColor, fontWeight = FontWeight.Medium, textDecoration = TextDecoration.Underline),
    )
    val extraWidthPx = with(density) { 2.dp.roundToPx() }
    var inlineIndex = 0

    fun AnnotatedString.Builder.appendStacked(topText: String, bottomText: String, alternate: String) {
        val id = "nr_${inlineIndex++}"
        val baseMeasured = measurer.measure(bottomText, inlineBase, maxLines = 1, softWrap = false)
        val topMeasured = measurer.measure(topText, rubyStyle, maxLines = 1, softWrap = false)
        val boxWidthPx = maxOf(baseMeasured.size.width, topMeasured.size.width) + extraWidthPx
        val boxHeightPx = baseMeasured.size.height + topMeasured.size.height
        val placeholder = with(density) {
            Placeholder(
                width = boxWidthPx.toSp(),
                height = boxHeightPx.toSp(),
                placeholderVerticalAlign = PlaceholderVerticalAlign.TextBottom,
            )
        }
        val start = length
        appendInlineContent(id, alternate)
        val end = length
        placeholders += AnnotatedString.Range(placeholder, start, end)
        inline[id] = InlineTextContent(placeholder) {
            StackedAnnotationText(topText = topText, bottomText = bottomText, topStyle = rubyStyle, bottomStyle = inlineBase)
        }
    }

    val annotated = buildAnnotatedString {
        if (indentPrefix.isNotEmpty()) append(indentPrefix)
        spans.forEach { span ->
            when (span) {
                is NovelSpan.Text -> if (!span.bold && !span.italic) {
                    append(span.text)
                } else {
                    withStyle(
                        SpanStyle(
                            fontWeight = if (span.bold) boldWeight else null,
                            fontStyle = if (span.italic) FontStyle.Italic else null,
                        ),
                    ) { append(span.text) }
                }

                is NovelSpan.Ruby -> if (showRuby) {
                    appendStacked(topText = span.ruby, bottomText = span.base, alternate = "${span.base}(${span.ruby})")
                } else {
                    append(span.base)
                }

                is NovelSpan.Emphasis -> {
                    if (showRuby) {
                        splitGraphemes(span.text).forEach { ch ->
                            if (ch.isBlank()) append(ch) else appendStacked(topText = span.mark, bottomText = ch, alternate = ch)
                        }
                    } else {
                        append(span.text)
                    }
                }

                is NovelSpan.JumpPage -> withLink(
                    LinkAnnotation.Clickable(
                        tag = "jump:${span.page}",
                        styles = linkStyle,
                        linkInteractionListener = { onJumpPage(span.page) },
                    ),
                ) {
                    append("〔跳转第 ${span.page} 节〕")
                }

                is NovelSpan.JumpUri -> withLink(
                    LinkAnnotation.Clickable(
                        tag = "uri:${span.url}",
                        styles = linkStyle,
                        linkInteractionListener = { onJumpUri(span.url) },
                    ),
                ) {
                    append(span.label)
                }
            }
        }
    }
    return RenderedParagraph(applyReaderHighlight(annotated, highlightQuery, highlightColor), inline, placeholders)
}

internal fun applyReaderHighlight(base: AnnotatedString, query: String, highlightColor: Color): AnnotatedString {
    val needle = query.trim()
    if (needle.isEmpty() || base.text.isEmpty() || highlightColor == Color.Unspecified) return base
    val text = base.text
    var firstMatch = text.indexOf(needle, startIndex = 0, ignoreCase = true)
    if (firstMatch < 0) return base
    return buildAnnotatedString {
        append(base)
        while (firstMatch >= 0) {
            val end = firstMatch + needle.length
            addStyle(SpanStyle(background = highlightColor), firstMatch, end)
            firstMatch = text.indexOf(needle, startIndex = end.coerceAtLeast(firstMatch + 1), ignoreCase = true)
        }
    }
}

/** 注音/着重号：上方小字 + 下方正文，底对齐。 */
@Composable
internal fun StackedAnnotationText(
    topText: String,
    bottomText: String,
    topStyle: TextStyle,
    bottomStyle: TextStyle,
) {
    val ink = LocalReaderInk.current
    val top = if (topStyle.color == Color.Unspecified) topStyle.copy(color = ink) else topStyle
    val bottom = if (bottomStyle.color == Color.Unspecified) bottomStyle.copy(color = ink) else bottomStyle
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
            BasicText(text = topText, style = top, maxLines = 1, softWrap = false)
            BasicText(text = bottomText, style = bottom, maxLines = 1, softWrap = false)
        }
    }
}

private fun splitGraphemes(text: String): List<String> {
    if (text.isEmpty()) return emptyList()
    val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
    iterator.setText(text)
    val result = ArrayList<String>(text.length)
    var start = iterator.first()
    var end = iterator.next()
    while (end != BreakIterator.DONE) {
        result += text.substring(start, end)
        start = end
        end = iterator.next()
    }
    return result
}

/** 分页后的一小块内容。 */
internal sealed interface ReaderSlice {
    val blockIndex: Int

    /** 首屏的书名与作者（照 Hikari 阅读器：正文最上面是大标题 + 作者）。 */
    data class Heading(val title: String, val author: String) : ReaderSlice {
        override val blockIndex: Int = 0
    }

    data class Chapter(override val blockIndex: Int, val title: String) : ReaderSlice

    data class Paragraph(
        override val blockIndex: Int,
        val paragraphIndex: Int,
        val text: AnnotatedString,
        val inline: Map<String, InlineTextContent>,
        val chunkStart: Int,
        val totalChars: Int,
    ) : ReaderSlice

    /** 插图标记的占位行（pixiv 内嵌图暂不解地址）。 */
    data class Notice(override val blockIndex: Int, val text: String) : ReaderSlice
}

internal data class ReaderPage(val blockIndex: Int, val slices: List<ReaderSlice>)

/**
 * 分页引擎（思路照 legado 的 ReaderPaginator）：用 [TextMeasurer] 量出每段行高，
 * 再按页高把段落按行切片，塞不下就另起一页。
 *
 * @param displayLines 每段实际显示的文字（原文或译文），下标与 [paragraphIndexOfBlock] 对应。
 */
internal fun paginateNovel(
    blocks: List<NovelBlock>,
    displayLines: List<String>,
    paragraphIndexOfBlock: IntArray,
    style: ReaderStyle,
    hasExplicitAuthorIndent: Boolean,
    widthPx: Int,
    heightPx: Int,
    density: Density,
    measurer: TextMeasurer,
    bodyStyle: TextStyle,
    chapterStyle: TextStyle,
    headingTitle: String,
    headingAuthor: String,
    headingStyle: TextStyle,
    linkColor: Color,
    highlightQuery: String,
    highlightColor: Color,
    onJumpPage: (Int) -> Unit,
    onJumpUri: (String) -> Unit,
): List<ReaderPage> {
    if (blocks.isEmpty() || widthPx <= 0 || heightPx <= 0) return emptyList()
    val gapPx = with(density) { style.paragraphSpacing.dp.roundToPx() }
    val pageLimit = heightPx
    val pages = ArrayList<ReaderPage>()
    var current = ArrayList<ReaderSlice>()
    var currentHeight = 0

    fun flushPage() {
        if (current.isNotEmpty()) {
            pages += ReaderPage(current.first().blockIndex, current)
            current = ArrayList()
            currentHeight = 0
        }
    }

    fun append(slice: ReaderSlice, sliceHeight: Int) {
        val add = if (current.isEmpty()) sliceHeight else sliceHeight + gapPx
        if (current.isNotEmpty() && currentHeight + add > pageLimit) flushPage()
        currentHeight += if (current.isEmpty()) sliceHeight else sliceHeight + gapPx
        current += slice
    }

    val noticeHeightPx = with(density) { 44.dp.roundToPx() }
    val chapterExtraPx = with(density) { 12.dp.roundToPx() }

    if (headingTitle.isNotBlank()) {
        val measuredTitle = measurer.measure(
            text = headingTitle,
            style = headingStyle,
            constraints = Constraints(maxWidth = widthPx.coerceAtLeast(1)),
        )
        val authorHeightPx = with(density) { 24.dp.roundToPx() }
        val headingHeight = measuredTitle.size.height + with(density) { 26.dp.roundToPx() } + authorHeightPx
        append(ReaderSlice.Heading(headingTitle, headingAuthor), headingHeight)
    }

    blocks.forEachIndexed { index, block ->
        when (block) {
            NovelBlock.PageBreak -> if (current.isNotEmpty()) flushPage()

            is NovelBlock.Chapter -> {
                val measured = measurer.measure(
                    text = block.title,
                    style = chapterStyle,
                    constraints = Constraints(maxWidth = widthPx.coerceAtLeast(1)),
                )
                append(ReaderSlice.Chapter(index, block.title), measured.size.height + chapterExtraPx)
            }

            is NovelBlock.Image -> {
                val label = block.pixivIllustId?.let { "· 插图 PID $it ·" } ?: "· 插图 ·"
                append(ReaderSlice.Notice(index, label), noticeHeightPx)
            }

            is NovelBlock.Paragraph -> {
                val paraIndex = paragraphIndexOfBlock.getOrElse(index) { -1 }
                if (paraIndex < 0) return@forEachIndexed
                val displayed = displayLines.getOrNull(paraIndex) ?: block.text
                val indentPrefix = if (displayed == block.text) {
                    NovelBlocks.resolveIndentPrefix(block, style.indent, hasExplicitAuthorIndent)
                } else if (block.first && style.indent && !hasExplicitAuthorIndent) {
                    "\u3000\u3000"
                } else {
                    ""
                }
                val rendered = buildReaderParagraph(
                    paragraph = block,
                    overrideText = displayed,
                    indentPrefix = indentPrefix,
                    fontSizeSp = style.fontSize,
                    baseWeight = style.weight,
                    bodyStyle = bodyStyle,
                    linkColor = linkColor,
                    showRuby = style.showRuby,
                    density = density,
                    measurer = measurer,
                    onJumpPage = onJumpPage,
                    onJumpUri = onJumpUri,
                    highlightQuery = highlightQuery,
                    highlightColor = highlightColor,
                )
                if (rendered.text.isEmpty()) return@forEachIndexed
                val layout = measurer.measure(
                    text = rendered.text,
                    style = bodyStyle,
                    placeholders = rendered.placeholders,
                    constraints = Constraints(maxWidth = widthPx.coerceAtLeast(1)),
                )
                val lineHeightPx = with(density) { bodyStyle.lineHeight.toPx() }.coerceAtLeast(1f)
                var lineStart = 0
                while (lineStart < layout.lineCount) {
                    val available = pageLimit - (if (current.isEmpty()) 0 else currentHeight + gapPx)
                    if (available < lineHeightPx && current.isNotEmpty()) {
                        flushPage()
                        continue
                    }
                    val startTop = layout.getLineTop(lineStart)
                    var lineEnd = lineStart
                    while (lineEnd + 1 < layout.lineCount && layout.getLineBottom(lineEnd + 1) - startTop <= available) {
                        lineEnd++
                    }
                    val charStart = layout.getLineStart(lineStart)
                    val charEnd = layout.getLineEnd(lineEnd, visibleEnd = false).coerceAtLeast(charStart)
                    val chunk = rendered.text.subSequence(charStart, charEnd)
                    val chunkHeight = (layout.getLineBottom(lineEnd) - startTop).roundToInt().coerceAtLeast(1)
                    append(
                        ReaderSlice.Paragraph(
                            blockIndex = index,
                            paragraphIndex = paraIndex,
                            text = chunk,
                            inline = rendered.inline,
                            chunkStart = charStart,
                            totalChars = rendered.text.length.coerceAtLeast(1),
                        ),
                        chunkHeight,
                    )
                    lineStart = lineEnd + 1
                    if (lineStart < layout.lineCount) flushPage()
                }
            }
        }
    }
    flushPage()
    return pages
}
