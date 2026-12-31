package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.ContinuousCapsule

/** 多页作品的「nP」文案；单页或未知页数返回 null，不占角标。 */
internal fun pageCountBadgeLabel(pageCount: Int): String? = pageCount.takeIf { it > 1 }?.let { "${it}P" }

/**
 * 缩略图统一的页数角标：半透明黑底白字，多页显示、单页隐藏。
 *
 * 只负责角标外观，位置由调用方通过 [modifier] 决定；紧凑缩略图传 [compact] 缩小字号与内边距。
 * 调用方需把角标放在缩略图自己的容器内，避开收藏心、排行和多选勾选。
 */
@Composable
internal fun PageCountBadge(pageCount: Int, modifier: Modifier = Modifier, compact: Boolean = false) {
    val label = pageCountBadgeLabel(pageCount) ?: return
    val badgeModifier = modifier
        .background(Color.Black.copy(alpha = if (compact) 0.56f else 0.52f), ContinuousCapsule)
        .padding(horizontal = if (compact) 5.dp else 7.dp, vertical = if (compact) 1.dp else 2.dp)
    if (compact) {
        NexioText(
            text = label,
            modifier = badgeModifier,
            color = Color.White,
            fontSize = 10.sp,
            lineHeight = 13.sp,
            maxLines = 1,
        )
    } else {
        NexioText(
            text = label,
            modifier = badgeModifier,
            color = Color.White,
            style = NexioTheme.textStyles.footnote2,
            maxLines = 1,
        )
    }
}
