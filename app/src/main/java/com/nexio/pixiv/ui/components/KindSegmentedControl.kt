package com.nexio.pixiv.ui.components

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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.surface.Surface
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.ContinuousCapsule
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.WorkKind

internal val KindSegmentHeight = 36.dp

/** 默认分类顺序：插画 · 漫画 · 小说。 */
internal val DefaultKindOrder = listOf(WorkKind.ILLUSTRATION, WorkKind.MANGA, WorkKind.NOVEL)

/**
 * 喜欢和动态页共用，三类作品等宽排列；也可传入自定义选项列表复用同样样式。
 *
 * @param selectedIndex 当前选中的分类（[WorkKind] 值或自定义选项下标）
 * @param order 显示顺序（[WorkKind] 值列表）；[onSelect] 回调也传分类值
 * @param options 自定义文字选项；非空时 [onSelect] 回传选项下标
 */
@Composable
internal fun KindSegmentedControl(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    order: List<Int> = DefaultKindOrder,
    options: List<String>? = null,
    glassBackdrop: GlassBackdrop? = null,
) {
    val labels = options ?: order.map { kind ->
        when (kind) {
            WorkKind.MANGA -> t(R.string.manga)
            WorkKind.NOVEL -> t(R.string.novel)
            else -> t(R.string.illustration)
        }
    }
    val values = options?.indices?.toList() ?: order
    val hapticFeedback = LocalHapticFeedback.current
    Row(
        modifier = modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        labels.forEachIndexed { position, label ->
            val value = values[position]
            val selected = selectedIndex == value
            val pill = Modifier.weight(1f)
                .height(KindSegmentHeight)
                .then(if (glassBackdrop != null) Modifier.capsuleGlassShadow() else Modifier)
                .clip(ContinuousCapsule)
                .selectable(selected = selected, role = Role.Tab) {
                    if (!selected) {
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.VirtualKey)
                        onSelect(value)
                    }
                }
            val content: @Composable () -> Unit = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(KindSegmentHeight)
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    NexioText(
                        text = label,
                        fontSize = 14.sp,
                        color = if (selected) NexioTheme.colorScheme.onPrimary else NexioTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (glassBackdrop != null) {
                GlassCapsule(backdrop = glassBackdrop, modifier = pill, tinted = selected, content = content)
            } else {
                Surface(
                    modifier = pill,
                    color = if (selected) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.surfaceVariant,
                ) { content() }
            }
        }
    }
}
