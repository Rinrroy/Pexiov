package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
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
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n

/**
 * 「展开简介 / 收起」切换（详情页信息卡、标签词条卡共用）：
 * 浅主色底的小胶囊、主色字，整块可点范围抬到 40dp 高。
 */
@Composable
fun ExpandToggle(
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    expandLabel: String = I18n.t(R.string.expand_description),
    collapseLabel: String = I18n.t(R.string.collapse),
) {
    val scheme = NexioTheme.colorScheme
    Box(
        modifier = modifier
            .heightIn(min = 40.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(scheme.primary.copy(alpha = 0.10f))
                .clickable(role = Role.Button, onClick = onToggle)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            NexioText(
                text = if (expanded) collapseLabel else expandLabel,
                style = NexioTheme.textStyles.footnote1,
                color = scheme.primary,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}
