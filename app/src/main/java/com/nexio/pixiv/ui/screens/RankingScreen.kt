package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Icon
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.PressFeedbackType
import com.haooz.nexioui.cardexpand.CardExpand
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.softglass.shape.continuousClip
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.RankingMode
import com.nexio.pixiv.ui.RankingViewModel
import com.nexio.pixiv.ui.components.IllustCard
import com.nexio.pixiv.ui.components.TopBarDateRow
import com.nexio.pixiv.ui.components.StateCard

@Composable
fun RankingScreen(
    viewModel: RankingViewModel,
    listState: LazyListState,
    scrollBehavior: SharedScrollBehavior,
    backdrop: GlassBackdrop,
    onOpenDetail: (Illust) -> Unit,
    modifier: Modifier = Modifier,
    onDateSheetVisibilityChange: (Boolean) -> Unit = {},
) {
    val normalModes = listOf(
        RankingMode.DAILY, RankingMode.WEEKLY, RankingMode.MONTHLY, RankingMode.ORIGINAL,
    )
    val r18Modes = RankingMode.entries.filter { it.r18 }
    // R18 激活时主胶囊保持上一次的普通档位，两条胶囊视觉不打架
    var lastNormalIndex by remember { mutableIntStateOf(0) }
    val directIndex = normalModes.indexOf(viewModel.mode)
    if (directIndex >= 0) lastNormalIndex = directIndex
    val selectedIndex = if (directIndex >= 0) directIndex else lastNormalIndex

    // 榜单 / 日期切换后回到列表顶部，避免停在旧滚动位置看起来"没切换"
    androidx.compose.runtime.LaunchedEffect(viewModel.mode, viewModel.date) {
        listState.scrollToItem(0)
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .scrollEdge(listState, scrollBehavior)
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topBarContentTopPadding(scrollBehavior), bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "date-row") {
            TopBarDateRow(
                date = viewModel.date,
                backdrop = backdrop,
                onSelectDate = viewModel::selectDate,
                onSheetVisibilityChange = onDateSheetVisibilityChange,
            )
        }
        item(key = "mode-tabs") {
            SegmentedControl(
                options = normalModes.map { it.label },
                selectedIndex = selectedIndex,
                onSelect = { viewModel.selectMode(normalModes[it]) },
                backdrop = backdrop,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
            )
        }
        if (AuthManager.isLoggedIn && AppSettings.r18Enabled) {
            item(key = "r18-row") {
                var r18Expanded by remember { mutableStateOf(viewModel.mode.r18) }
                Card(
                    onClick = { r18Expanded = !r18Expanded },
                    modifier = Modifier.fillMaxWidth(),
                    pressFeedbackType = PressFeedbackType.Sink,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        NexioText(
                            text = "R-18 排行",
                            style = NexioTheme.textStyles.body2,
                            color = if (viewModel.mode.r18) NexioTheme.colorScheme.primary
                                    else NexioTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        NexioText(
                            text = if (viewModel.mode.r18) viewModel.mode.label else "已折叠",
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    CardExpand(visible = r18Expanded || viewModel.mode.r18) {
                        val r18Index = r18Modes.indexOf(viewModel.mode).coerceAtLeast(0)
                        SegmentedControl(
                            options = r18Modes.map { it.label },
                            selectedIndex = r18Index,
                            onSelect = {
                                viewModel.selectMode(r18Modes[it])
                                r18Expanded = false
                            },
                            backdrop = backdrop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }

        when {
            viewModel.isLoading && viewModel.items.isEmpty() -> {
                item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 80.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }

            viewModel.error != null && viewModel.items.isEmpty() -> {
                item(key = "error") {
                    StateCard(text = viewModel.error ?: "加载失败")
                }
            }

            else -> {
                items(viewModel.items, key = { it.id }) { illust ->
                    IllustCard(illust = illust, onClick = { onOpenDetail(illust) })
                }
            }
        }
    }
}
