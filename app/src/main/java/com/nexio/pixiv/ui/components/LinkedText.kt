package com.nexio.pixiv.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.BioLinks
import com.nexio.pixiv.data.ExternalOpen

/**
 * 可长按选字复制、链接可点的正文。
 *
 * 复用 [BioLinks] 的链接切分（中文标点/成对括号不吞进链接），链接交给系统浏览器打开。
 */
@Composable
fun LinkedSelectableText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = NexioTheme.textStyles.body2,
    color: Color = NexioTheme.colorScheme.onSurface,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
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
    SelectionContainer(modifier) {
        NexioText(
            text = annotated,
            style = style,
            color = color,
            maxLines = maxLines,
            overflow = overflow,
        )
    }
}

/** 加载中的骨架块：轻微呼吸的圆角条，替代空白等待。 */
@Composable
private fun rememberSkeletonAlpha(): Float {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeleton-alpha",
    )
    return alpha
}

@Composable
fun SkeletonBlock(
    modifier: Modifier = Modifier,
    width: Dp? = null,
    height: Dp = 14.dp,
) {
    val alpha = rememberSkeletonAlpha()
    val color = NexioTheme.colorScheme.onSurface.copy(alpha = 0.10f * alpha)
    Box(
        modifier
            .then(if (width != null) Modifier.width(width) else Modifier.fillMaxWidth())
            .height(height)
            .clip(RoundedCornerShape(6.dp))
            .background(color),
    )
}

/** 多行骨架：用于简介 / 追更列表加载中。 */
@Composable
fun SkeletonParagraph(
    lines: Int,
    modifier: Modifier = Modifier,
    lineHeight: Dp = 14.dp,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (index in 0 until lines) {
            val fraction = when {
                lines == 1 -> 1f
                index == lines - 1 -> 0.62f
                index == 0 -> 0.88f
                else -> 1f
            }
            SkeletonBlock(
                modifier = Modifier.fillMaxWidth(fraction),
                height = lineHeight,
            )
        }
    }
}
