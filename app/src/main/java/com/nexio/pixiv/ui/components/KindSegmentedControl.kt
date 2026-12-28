package com.nexio.pixiv.ui.components

import com.nexio.pixiv.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.surface.Surface
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.nexio.pixiv.data.I18n.t

private val KindSegmentHeight = 36.dp

/** 喜欢和动态页共用，三类作品等宽排列；也可传入自定义选项列表复用同样样式。 */
@Composable
internal fun KindSegmentedControl(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    options: List<String>? = null,
) {
    val labels = options ?: listOf(t(R.string.illustration), t(R.string.manga), t(R.string.novel))
    val hapticFeedback = LocalHapticFeedback.current
    Row(
        modifier = modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val selected = selectedIndex == index
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .height(KindSegmentHeight)
                    .clip(ContinuousRoundedRectangle(20.dp))
                    .selectable(selected = selected, role = Role.Tab) {
                        if (!selected) {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.VirtualKey)
                            onSelect(index)
                        }
                    },
                color = if (selected) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.surfaceVariant,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(KindSegmentHeight)
                        .padding(horizontal = 4.dp)
                        .clip(ContinuousCapsule()),
                    contentAlignment = Alignment.Center,
                ) {
                    NexioText(
                        text = label,
                        fontSize = 14.sp,
                        color = if (selected) NexioTheme.colorScheme.onPrimary else NexioTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
