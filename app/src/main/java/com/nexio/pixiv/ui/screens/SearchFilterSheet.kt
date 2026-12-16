package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.smalltitle.SmallTitle

/** 收藏数档位：值与标签一一对应，0 表示不限。 */
private val BookmarkFilters = listOf(
    0 to "不限",
    500 to "500+",
    1000 to "1000+",
    5000 to "5000+",
    10000 to "1万+",
    50000 to "5万+",
)

/** 浏览量档位。 */
private val ViewFilters = listOf(
    0 to "不限",
    1000 to "1000+",
    5000 to "5000+",
    10000 to "1万+",
    100000 to "10万+",
)

/** 筛选弹层内容：选项区限高内部滚动，按钮固定在下方（玻璃弹层内只放 Nexio 控件）。 */
@Composable
internal fun FilterSheetBody(
    pendingBookmarks: Int,
    pendingViews: Int,
    onBookmarks: (Int) -> Unit,
    onViews: (Int) -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit,
    scrollState: ScrollState,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 40.dp, bottom = 40.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 选项区最多占 240dp，多了内部滚动；按钮永远在它下面
                .heightIn(max = 240.dp)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SmallTitle(text = "最低收藏数")
            FilterChipRows(
                options = BookmarkFilters,
                selected = pendingBookmarks,
                onSelect = onBookmarks,
            )
            Spacer(Modifier.size(4.dp))
            SmallTitle(text = "最低浏览量")
            FilterChipRows(
                options = ViewFilters,
                selected = pendingViews,
                onSelect = onViews,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 28.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlatTextButton(
                text = "重置",
                onClick = onReset,
                modifier = Modifier.weight(1f),
            )
            FlatTextButton(
                text = "应用",
                onClick = onApply,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
