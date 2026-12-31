package com.nexio.pixiv.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.BioLinks
import com.nexio.pixiv.data.ExternalOpen
import kotlin.math.roundToInt

/**
 * 画师简介：文字里的链接（http(s):// 或 www.）标成主题色下划线，点一下交给浏览器 / 系统 WebView。
 * 中文标点、成对括号不会吞进链接。
 */
@Composable
fun BioText(
    text: String,
    modifier: Modifier = Modifier,
    maxLines: Int = 6,
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    val context = LocalContext.current
    val segments = remember(text) { BioLinks.parse(text) }
    val linkColor = NexioTheme.colorScheme.primary
    val annotated = remember(segments, linkColor) {
        buildBioAnnotatedString(segments, context, linkColor)
    }
    NexioText(
        text = annotated,
        modifier = modifier,
        style = NexioTheme.textStyles.footnote1,
        color = NexioTheme.colorScheme.onSurfaceVariant,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = onTextLayout,
    )
}

/**
 * 可展开画师简介：折叠时在末行末尾跟主题色「更多」，点击展开；展开后末尾跟主题色「收起」。
 * 「更多 / 收起」走 Text 链接事件，不带水波纹等点击反馈。
 */
@Composable
fun ExpandableBioText(
    text: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    collapsedMaxLines: Int = 4,
    moreLabel: String = "更多",
    collapseLabel: String = "收起",
) {
    val context = LocalContext.current
    val scheme = NexioTheme.colorScheme
    val segments = remember(text) { BioLinks.parse(text) }
    val linkColor = scheme.primary
    val full = remember(segments, linkColor) {
        buildBioAnnotatedString(segments, context, linkColor)
    }
    val style = NexioTheme.textStyles.footnote1
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val currentOnToggle by rememberUpdatedState(onToggle)
    BoxWithConstraints(modifier = modifier) {
        val widthPx = with(density) { maxWidth.toPx().roundToInt().coerceAtLeast(1) }
        val cut = remember(full, expanded, widthPx, style, collapsedMaxLines, moreLabel, density, layoutDirection) {
            if (expanded) {
                -1
            } else {
                computeCollapsedCut(full, measurer, style, widthPx, collapsedMaxLines, moreLabel, density, layoutDirection)
            }
        }
        val displayed: AnnotatedString = when {
            expanded -> buildAnnotatedString {
                append(full)
                withStyle(SpanStyle(color = scheme.onSurfaceVariant)) { append("  ") }
                withLink(
                    LinkAnnotation.Clickable(
                        tag = "bio_collapse",
                        styles = TextLinkStyles(style = SpanStyle(color = scheme.primary)),
                        linkInteractionListener = { currentOnToggle() },
                    ),
                ) { append(collapseLabel) }
            }
            cut < 0 -> full
            else -> buildAnnotatedString {
                append(full.subSequence(0, cut))
                withStyle(SpanStyle(color = scheme.onSurfaceVariant)) { append("…") }
                withLink(
                    LinkAnnotation.Clickable(
                        tag = "bio_more",
                        styles = TextLinkStyles(style = SpanStyle(color = scheme.primary)),
                        linkInteractionListener = { currentOnToggle() },
                    ),
                ) { append(moreLabel) }
            }
        }
        NexioText(
            text = displayed,
            style = style,
            color = scheme.onSurfaceVariant,
            overflow = TextOverflow.Clip,
        )
    }
}

private fun buildBioAnnotatedString(
    segments: List<com.nexio.pixiv.data.BioSegment>,
    context: android.content.Context,
    linkColor: androidx.compose.ui.graphics.Color,
): AnnotatedString = buildAnnotatedString {
    segments.forEach { segment ->
        val url = segment.url
        if (url == null) {
            append(segment.text)
        } else {
            withLink(
                LinkAnnotation.Url(
                    url = url,
                    styles = TextLinkStyles(
                        style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                    ),
                    linkInteractionListener = { ExternalOpen.open(context, url) },
                ),
            ) { append(segment.text) }
        }
    }
}

/**
 * 计算折叠时保留多少字符：最后一行末尾给「…更多」留出位置，从布局可见末字符往前二分。
 * 返回 -1 表示全文本来就能放下，不需要「更多」。
 */
private fun computeCollapsedCut(
    full: AnnotatedString,
    measurer: TextMeasurer,
    style: TextStyle,
    widthPx: Int,
    maxLines: Int,
    moreLabel: String,
    density: Density,
    layoutDirection: LayoutDirection,
): Int {
    val constraints = Constraints(maxWidth = widthPx)
    val fullLayout = measurer.measure(
        text = full,
        style = style,
        overflow = TextOverflow.Ellipsis,
        maxLines = maxLines,
        constraints = constraints,
        density = density,
        layoutDirection = layoutDirection,
    )
    if (fullLayout.lineCount <= maxLines && !fullLayout.hasVisualOverflow) return -1
    val plain = full.text
    val suffix = "…$moreLabel"
    val lastLine = (maxLines - 1).coerceAtMost(fullLayout.lineCount - 1)
    var lo = 0
    var hi = fullLayout.getLineEnd(lastLine, visibleEnd = true).coerceIn(0, plain.length)
    var best = 0
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        val safeCut = safeBioCut(plain, mid)
        val candidate = plain.substring(0, safeCut).trimEnd() + suffix
        val measured = measurer.measure(
            text = AnnotatedString(candidate),
            style = style,
            constraints = constraints,
            density = density,
            layoutDirection = layoutDirection,
        )
        if (measured.lineCount <= maxLines) {
            best = safeCut
            lo = mid + 1
        } else {
            hi = mid - 1
        }
    }
    return safeBioCut(plain, best)
}

/** 不要把代理对 / 组合区截成半个字符。 */
private fun safeBioCut(text: String, cut: Int): Int {
    var index = cut.coerceIn(0, text.length)
    if (index > 0 && index < text.length && Character.isHighSurrogate(text[index - 1])) {
        index -= 1
    }
    return index
}
