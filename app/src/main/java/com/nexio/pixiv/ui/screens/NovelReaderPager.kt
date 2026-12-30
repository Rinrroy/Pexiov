package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.NovelBlock
import com.nexio.pixiv.data.NovelBlocks
import com.nexio.pixiv.data.NovelLineDisplay
import com.nexio.pixiv.data.NovelProgress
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
    // 逐行排版（两端对齐）时每行都是独立的单行 Text；不裁剪行高首尾，否则单行会退回字体自然高度。
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Proportional,
        trim = LineHeightStyle.Trim.None,
    ),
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
                    append(t(R.string.jump_section, span.page))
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

/** 双语对照原文条的左侧缩进（竖线 + 文字）。 */
internal val OriginalRuleInset = 10.dp

/** 双语成对时原文条与译文之间的间距。 */
internal val BilingualPairGap = 2.dp

/**
 * 原文条样式：左边一条细圆头竖线（色淡），给原文段落 / 章节标题加上。
 * 竖线画在 1dp 处、上下各缩进 2dp；整体左移 [OriginalRuleInset] 给文字腾位。
 */
internal fun Modifier.readerOriginalRule(color: Color): Modifier = drawBehind {
    val x = 1.dp.toPx()
    val inset = 2.dp.toPx().coerceAtMost(size.height / 2)
    drawLine(
        color = color.copy(alpha = color.alpha * 0.55f),
        start = Offset(x, inset),
        end = Offset(x, size.height - inset),
        strokeWidth = 2.dp.toPx(),
        cap = StrokeCap.Round,
    )
}.absolutePadding(left = OriginalRuleInset)

/** 分页后的一小块内容。 */
internal sealed interface ReaderSlice {
    val blockIndex: Int

    /** 首屏的书名与作者（照 Hikari 阅读器：正文最上面是大标题 + 作者）。 */
    data class Heading(
        val title: String,
        val author: String,
        /** 双语模式下的原标题（副标题对照）；非双语为 null。 */
        val originalTitle: String? = null,
        val heightPx: Int = 0,
    ) : ReaderSlice {
        override val blockIndex: Int = 0
    }

    /** 章节标题切片。[original] 为双语原文条；[paired] 为双语的译文主标题。 */
    data class Chapter(
        override val blockIndex: Int,
        val title: String,
        val heightPx: Int = 0,
        val original: Boolean = false,
        val paired: Boolean = false,
    ) : ReaderSlice

    /** 正文段落切片。[original] 为双语原文条；[paired] 为双语的译文正文。 */
    data class Paragraph(
        override val blockIndex: Int,
        val paragraphIndex: Int,
        val text: AnnotatedString,
        val inline: Map<String, InlineTextContent>,
        val chunkStart: Int,
        val totalChars: Int,
        val heightPx: Int = 0,
        val original: Boolean = false,
        val paired: Boolean = false,
        /** 当前页内紧邻上一块的实际段距 px；-1 表示用默认段距（页首或双语配对间距）。 */
        val gapBeforePx: Int = -1,
        /** 分页时预计算好的逐行排版（避免渲染期再做文本测量）。 */
        val lines: List<ReaderJustifiedLine> = emptyList(),
    ) : ReaderSlice

/** 插图标记的占位行（没有解析到图片地址时）。 */
    data class Notice(override val blockIndex: Int, val text: String, val heightPx: Int = 0) : ReaderSlice

    /** 正文内嵌插图（已解析到图片地址）。 */
    data class Image(
        override val blockIndex: Int,
        val imageId: String,
        val url: String,
        val ratio: Float,
        val heightPx: Int,
    ) : ReaderSlice

    /** 系列小说末尾的续读导航卡片。 */
    data class SeriesEnd(override val blockIndex: Int, val heightPx: Int = 0) : ReaderSlice
}

/** 一行已排好的正文：文本 + 两端对齐需要的字距（sp，0 表示自然左对齐）。 */
internal data class ReaderJustifiedLine(
    val text: AnnotatedString,
    val letterSpacingSp: Float = 0f,
)

/** 紧跟在双语原文条后面的成对切片（中间用 [BilingualPairGap] 紧挨，而不是段距）。 */
internal fun ReaderSlice.isPairedAfter(previous: ReaderSlice?): Boolean {
    if (previous == null || previous.blockIndex != blockIndex) return false
    return when (this) {
        is ReaderSlice.Paragraph -> paired && previous is ReaderSlice.Paragraph && previous.original
        is ReaderSlice.Chapter -> paired && previous is ReaderSlice.Chapter && previous.original
        else -> false
    }
}

internal data class ReaderPage(val blockIndex: Int, val slices: List<ReaderSlice>)

// 双语对照的原文、译文各占段落进度的一半，两段长度可以不同。
private val ReaderSlice.Paragraph.extent: Int get() = if (original || paired) totalChars * 2 else totalChars
private val ReaderSlice.Paragraph.start: Int get() = if (paired) totalChars + chunkStart else chunkStart

// 滚动模式只保留页首锚点（正文块序号 + 块内进度），避免长期持有两份排版内容。
internal fun List<ReaderPage>.scrollPageStarts(): DoubleArray = DoubleArray(size) { index ->
    val slice = this[index].slices.first()
    val offset = when (slice) {
        is ReaderSlice.Heading -> -1.0
        is ReaderSlice.Paragraph -> slice.start.toDouble() / slice.extent.coerceAtLeast(1)
        is ReaderSlice.Chapter -> if (slice.paired) 0.5 else 0.0
        is ReaderSlice.SeriesEnd -> 1.0
        else -> 0.0
    }
    slice.blockIndex + offset
}

internal fun DoubleArray.readerPageAt(row: Int, offset: Int, rowHeight: Int, atEnd: Boolean): Int {
    if (isEmpty()) return 0
    if (atEnd) return size
    if (row <= 0) return 1
    val position = row - 1 + (offset.toDouble() / rowHeight.coerceAtLeast(1)).coerceIn(0.0, 1.0)
    val match = binarySearch(position)
    return (if (match >= 0) match + 1 else -match - 1).coerceIn(1, size)
}

internal fun ReaderPage.progress(lines: List<String>, lineIndexOfBlock: IntArray): NovelProgress? {
    for (slice in slices) {
        val line = lineIndexOfBlock.getOrNull(slice.blockIndex) ?: continue
        if (line !in lines.indices) continue
        when (slice) {
            is ReaderSlice.Paragraph -> return NovelProgress.capture(lines, line, slice.start, slice.extent)
            is ReaderSlice.Chapter, is ReaderSlice.Heading -> return NovelProgress.capture(lines, line, 0, 1)
            else -> continue
        }
    }
    return null
}

internal fun List<ReaderPage>.pageForBlock(block: Int, saved: NovelProgress? = null, line: String = ""): Int {
    var target: Int? = null
    forEachIndexed { index, page ->
        for (slice in page.slices) {
            if (slice.blockIndex < block) continue
            if (slice.blockIndex > block) return target ?: index
            if (saved == null) return index
            if (slice is ReaderSlice.Heading || slice is ReaderSlice.SeriesEnd) continue
            if (slice !is ReaderSlice.Paragraph) return index
            if (slice.start > saved.offsetFor(line, slice.extent)) return target ?: index
            target = index
        }
    }
    return target ?: lastIndex.coerceAtLeast(0)
}

/** 双语成对段落 / 章节的缩进：对话、短句不加首行缩进，避免原文条与译文错位。 */
internal fun pairedIndentPrefix(
    paragraph: NovelBlock.Paragraph,
    style: ReaderStyle,
    hasExplicitAuthorIndent: Boolean,
): String {
    val prose = paragraph.text.trimStart()
    if (prose.length <= 18 || prose.firstOrNull() in listOf('「', '『', '“', '‘', '«', '—', '"')) return ""
    return NovelBlocks.resolveIndentPrefix(paragraph, style.indent, hasExplicitAuthorIndent)
}

/**
 * 分页引擎（思路照 legado 的 ReaderPaginator）：用 [TextMeasurer] 量出每段行高，
 * 再按页高把段落按行切片，塞不下就另起一页。
 *
 * 双语模式（[NovelLineDisplay.paired]）下同一段会切成「原文条 + 译文」两段切片：
 * 原文用 [sourceBodyStyle]，译文用 [pairedBodyStyle]，中间只隔 [BilingualPairGap]。
 *
 * @param displayLines 每行（章节标题 / 段落）的显示形态，下标与 [lineIndexOfBlock] 对应。
 */
internal fun paginateNovel(
    blocks: List<NovelBlock>,
    displayLines: List<NovelLineDisplay>,
    lineIndexOfBlock: IntArray,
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
    headingOriginalTitle: String? = null,
    imageUrls: Map<String, String> = emptyMap(),
    imageRatios: Map<String, Float> = emptyMap(),
    hasSeriesEnd: Boolean = false,
    sourceBodyStyle: TextStyle = bodyStyle,
    sourceChapterStyle: TextStyle = chapterStyle,
    pairedBodyStyle: TextStyle = bodyStyle,
): List<ReaderPage> {
    if (blocks.isEmpty() || widthPx <= 0 || heightPx <= 0) return emptyList()
    val gapPx = with(density) { (style.fontSize * style.paragraphSpacing).sp.roundToPx() }
    val pairGapPx = with(density) { BilingualPairGap.roundToPx() }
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

    fun append(slice: ReaderSlice, sliceHeight: Int, gap: Int = gapPx) {
        val add = if (current.isEmpty()) sliceHeight else sliceHeight + gap
        if (current.isNotEmpty() && currentHeight + add > pageLimit) flushPage()
        currentHeight += if (current.isEmpty()) sliceHeight else sliceHeight + gap
        current += slice
    }

    val noticeHeightPx = with(density) { 44.dp.roundToPx() }
    val chapterExtraPx = with(density) { 12.dp.roundToPx() }
    val minImageHeightPx = with(density) { 96.dp.roundToPx() }
    val contentMaxWidth = widthPx.coerceAtLeast(1)
    val insetPx = with(density) { OriginalRuleInset.roundToPx() }

    if (headingTitle.isNotBlank()) {
        val measuredTitle = measurer.measure(
            text = headingTitle,
            style = headingStyle,
            constraints = Constraints(maxWidth = contentMaxWidth),
        )
        val originalHeight = if (headingOriginalTitle != null) {
            measurer.measure(
                text = headingOriginalTitle,
                style = sourceChapterStyle,
                constraints = Constraints(maxWidth = (contentMaxWidth - insetPx).coerceAtLeast(1)),
            ).size.height + with(density) { 8.dp.roundToPx() }
        } else {
            0
        }
        // 与渲染对齐：作者行（13sp）+ 上间距 6dp + 底部留白 4dp ≈ 26dp。
        val authorHeightPx = with(density) { 26.dp.roundToPx() }
        val headingHeight = originalHeight + measuredTitle.size.height + authorHeightPx
        append(
            ReaderSlice.Heading(
                title = headingTitle,
                author = headingAuthor,
                originalTitle = headingOriginalTitle,
                heightPx = headingHeight,
            ),
            headingHeight,
        )
    }

    /** 把一段已排版文字按页高切片追加；[firstGapPx] 用于双语译文紧贴原文条。 */
    fun appendChunks(
        blockIndex: Int,
        lineIndex: Int,
        rendered: RenderedParagraph,
        textStyle: TextStyle,
        original: Boolean,
        paired: Boolean,
        firstGapPx: Int,
    ) {
        if (rendered.text.isEmpty()) return
        // 原文条与双语译文都带 OriginalRuleInset 的左缩进，量宽必须减掉缩进，
        // 否则按整宽排出的行数到了窄一圈的框里会多折行，页面底部就被裁掉。
        val measureWidth = if (original || paired) {
            (contentMaxWidth - insetPx).coerceAtLeast(1)
        } else {
            contentMaxWidth
        }
        val layout = measurer.measure(
            text = rendered.text,
            style = textStyle,
            placeholders = rendered.placeholders,
            constraints = Constraints(maxWidth = measureWidth),
        )
        var lineStart = 0
        var chunkIndex = 0
        while (lineStart < layout.lineCount) {
            val desiredGap = if (chunkIndex == 0) firstGapPx else gapPx
            val startTop = layout.getLineTop(lineStart)
            val firstLineHeight = (layout.getLineBottom(lineStart) - startTop).roundToInt().coerceAtLeast(1)
            var gap = 0
            var available = pageLimit
            if (current.isNotEmpty()) {
                val spaceLeft = pageLimit - currentHeight
                // 段距不能把最后一行挤到下一页留下大片空白：剩余空间够放一行时，把段距压缩到放得下为止。
                gap = if (paired) {
                    desiredGap
                } else {
                    minOf(desiredGap, (spaceLeft - firstLineHeight).coerceAtLeast(0))
                }
                available = spaceLeft - gap
                if (available < firstLineHeight) {
                    flushPage()
                    continue
                }
            }
            var lineEnd = lineStart
            while (lineEnd + 1 < layout.lineCount && layout.getLineBottom(lineEnd + 1) - startTop <= available) {
                lineEnd++
            }
            val charStart = layout.getLineStart(lineStart)
            val charEnd = layout.getLineEnd(lineEnd, visibleEnd = false).coerceAtLeast(charStart)
            val chunk = rendered.text.subSequence(charStart, charEnd)
            val chunkHeight = (layout.getLineBottom(lineEnd) - startTop).roundToInt().coerceAtLeast(1)
            val gapBefore = if (current.isNotEmpty() && !paired) gap else -1
            val lines = buildList(lineEnd - lineStart + 1) {
                for (line in lineStart..lineEnd) {
                    val lineStartChar = layout.getLineStart(line)
                    val lineEndChar = layout.getLineEnd(line, visibleEnd = true).coerceAtLeast(lineStartChar)
                    val lineText = rendered.text.subSequence(lineStartChar, lineEndChar)
                    val justify = line < layout.lineCount - 1 && lineText.text.length > 1
                    val extraPx = if (justify) {
                        measureWidth - (layout.getLineRight(line) - layout.getLineLeft(line)) - 0.5f
                    } else {
                        0f
                    }
                    val letterSpacingSp = if (extraPx > 0.5f) {
                        with(density) { (extraPx / lineText.text.length).toSp() }.value
                    } else {
                        0f
                    }
                    add(ReaderJustifiedLine(lineText, letterSpacingSp))
                }
            }
            append(
                ReaderSlice.Paragraph(
                    blockIndex = blockIndex,
                    paragraphIndex = lineIndex,
                    text = chunk,
                    inline = rendered.inline,
                    chunkStart = charStart,
                    totalChars = rendered.text.length.coerceAtLeast(1),
                    heightPx = chunkHeight,
                    original = original,
                    paired = paired,
                    gapBeforePx = gapBefore,
                    lines = lines,
                ),
                chunkHeight,
                gap,
            )
            chunkIndex++
            lineStart = lineEnd + 1
            if (lineStart < layout.lineCount) flushPage()
        }
    }

    blocks.forEachIndexed { index, block ->
        when (block) {
            NovelBlock.PageBreak -> if (current.isNotEmpty()) flushPage()

            is NovelBlock.Chapter -> {
                val display = displayLines.getOrNull(lineIndexOfBlock.getOrElse(index) { -1 })
                    ?: NovelLineDisplay(block.title, block.title, paired = false)
                if (display.paired) {
                    val sourceLayout = measurer.measure(
                        text = display.source,
                        style = sourceChapterStyle,
                        constraints = Constraints(maxWidth = (contentMaxWidth - insetPx).coerceAtLeast(1)),
                    )
                    val sourceHeight = sourceLayout.size.height + chapterExtraPx
                    append(
                        ReaderSlice.Chapter(index, display.source, sourceHeight, original = true),
                        sourceHeight,
                    )
                    val translatedLayout = measurer.measure(
                        text = display.text,
                        style = chapterStyle,
                        constraints = Constraints(maxWidth = (contentMaxWidth - insetPx).coerceAtLeast(1)),
                    )
                    val translatedHeight = translatedLayout.size.height + chapterExtraPx
                    append(
                        ReaderSlice.Chapter(index, display.text, translatedHeight, paired = true),
                        translatedHeight,
                        pairGapPx,
                    )
                } else {
                    val measured = measurer.measure(
                        text = display.text,
                        style = chapterStyle,
                        constraints = Constraints(maxWidth = contentMaxWidth),
                    )
                    val height = measured.size.height + chapterExtraPx
                    append(ReaderSlice.Chapter(index, display.text, height), height)
                }
            }

            is NovelBlock.Image -> {
                val key = block.imageId
                val fallbackKey = block.pixivIllustId?.let { listOf(it, "$it-1") }.orEmpty()
                val url = imageUrls[key] ?: fallbackKey.firstNotNullOfOrNull { imageUrls[it] }
                if (url != null) {
                    val ratioKey = if (imageRatios.containsKey(key)) key else fallbackKey.firstOrNull { imageRatios.containsKey(it) }
                    val ratio = ratioKey?.let { imageRatios[it] }?.takeIf { it.isFinite() && it > 0f }
                    val rawHeight = if (ratio != null) (widthPx / ratio).roundToInt() else (widthPx * 0.72f).roundToInt()
                    val maxHeight = (pageLimit * 0.8f).roundToInt().coerceAtLeast(minImageHeightPx)
                    val height = rawHeight.coerceIn(minImageHeightPx.coerceAtMost(maxHeight), maxHeight)
                    append(
                        ReaderSlice.Image(index, imageId = key, url = url, ratio = ratio ?: 0f, heightPx = height),
                        height,
                    )
                } else {
                    val label = block.pixivIllustId?.let { t(R.string.image_pid, it) } ?: t(R.string.inline_image)
                    append(ReaderSlice.Notice(index, label, noticeHeightPx), noticeHeightPx)
                }
            }

            is NovelBlock.Paragraph -> {
                val lineIndex = lineIndexOfBlock.getOrElse(index) { -1 }
                if (lineIndex < 0) return@forEachIndexed
                val display = displayLines.getOrNull(lineIndex)
                    ?: NovelLineDisplay(block.text, block.text, paired = false)
                if (display.paired) {
                    val indent = pairedIndentPrefix(block, style, hasExplicitAuthorIndent)
                    val sourceRendered = buildReaderParagraph(
                        paragraph = block,
                        overrideText = display.source,
                        indentPrefix = indent,
                        fontSizeSp = (style.fontSize - 2).coerceAtLeast(11),
                        baseWeight = style.weight,
                        bodyStyle = sourceBodyStyle,
                        linkColor = linkColor,
                        showRuby = style.showRuby,
                        density = density,
                        measurer = measurer,
                        onJumpPage = onJumpPage,
                        onJumpUri = onJumpUri,
                        highlightQuery = highlightQuery,
                        highlightColor = highlightColor,
                    )
                    appendChunks(
                        blockIndex = index,
                        lineIndex = lineIndex,
                        rendered = sourceRendered,
                        textStyle = sourceBodyStyle,
                        original = true,
                        paired = false,
                        firstGapPx = gapPx,
                    )
                    val translatedRendered = buildReaderParagraph(
                        paragraph = block,
                        overrideText = display.text,
                        indentPrefix = indent,
                        fontSizeSp = style.fontSize,
                        baseWeight = style.weight,
                        bodyStyle = pairedBodyStyle,
                        linkColor = linkColor,
                        showRuby = false,
                        density = density,
                        measurer = measurer,
                        onJumpPage = onJumpPage,
                        onJumpUri = onJumpUri,
                        highlightQuery = highlightQuery,
                        highlightColor = highlightColor,
                    )
                    appendChunks(
                        blockIndex = index,
                        lineIndex = lineIndex,
                        rendered = translatedRendered,
                        textStyle = pairedBodyStyle,
                        original = false,
                        paired = true,
                        firstGapPx = pairGapPx,
                    )
                } else {
                    val displayed = display.text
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
                    appendChunks(
                        blockIndex = index,
                        lineIndex = lineIndex,
                        rendered = rendered,
                        textStyle = bodyStyle,
                        original = false,
                        paired = false,
                        firstGapPx = gapPx,
                    )
                }
            }
        }
    }
    if (hasSeriesEnd) {
        val fullHeight = with(density) { 238.dp.roundToPx() }
        val height = fullHeight.coerceAtMost((pageLimit * 0.92f).roundToInt().coerceAtLeast(1))
        append(ReaderSlice.SeriesEnd(blocks.lastIndex.coerceAtLeast(0), height), height)
    }
    flushPage()
    return pages
}
