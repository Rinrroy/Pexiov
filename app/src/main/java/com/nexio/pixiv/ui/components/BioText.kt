package com.nexio.pixiv.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.BioLinks
import com.nexio.pixiv.data.ExternalOpen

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
        buildAnnotatedString {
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
