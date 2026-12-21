package com.nexio.pixiv.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.data.I18n

/**
 * 「展开 / 收起」切换：蓝字保持原样，整块可点范围抬到 40dp 高，
 * 不用瞄准文字本身（详情页信息卡、标签词条卡共用）。
 */
@Composable
fun ExpandToggle(
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onToggle)
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        NexioText(
            text = I18n.t(if (expanded) "收起" else "展开"),
            style = NexioTheme.textStyles.footnote1,
            color = NexioTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium,
        )
    }
}
