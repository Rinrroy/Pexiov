package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topbarmaterial.LocalTopBarMaterial
import com.nexio.pixiv.R
import com.nexio.pixiv.data.FeedbackKind
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.RoadmapRecord
import com.nexio.pixiv.ui.FeedbackRoadmapViewModel
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.FeedbackKindLabel
import com.nexio.pixiv.ui.components.FeedbackReplyBlock
import com.nexio.pixiv.ui.components.FeedbackStageBar
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.stateItem
import kotlinx.coroutines.flow.distinctUntilChanged

/** 开发进度：公开的功能 / 修复条目，每条一张带五段进度条的卡。 */
@Composable
internal fun FeedbackRoadmapScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val vm: FeedbackRoadmapViewModel = viewModel(key = "feedback-roadmap") { FeedbackRoadmapViewModel() }
    val density = LocalDensity.current
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    // 排序：待发版钉在最上 → 进行中 / 已排期等 → 已发版 → 暂不采纳 / 重复
    val visible = remember(vm.records, vm.filter) {
        val filtered = vm.filter?.let { kind -> vm.records.filter { it.kind == kind } } ?: vm.records
        filtered.sortedWith(
            compareBy<RoadmapRecord> { roadmapRank(it.status) }.thenByDescending { it.updatedAt },
        )
    }

    LaunchedEffect(vm.filter) {
        listState.scrollToItem(0)
    }
    // 滑到底自动追加下一页
    LaunchedEffect(listState) {
        snapshotFlow { listState.canScrollForward to vm.records.size }
            .distinctUntilChanged()
            .collect { (canScroll, _) ->
                if (vm.records.isNotEmpty() && !canScroll && vm.error == null) vm.loadMore()
            }
    }

    NexioSubPage(
        title = t(R.string.development_progress),
        onBack = onBack,
        modifier = modifier,
        recordKey = listOf(vm.loading, vm.error, vm.filter, vm.records.size, vm.hasMore, headerHeightPx),
        headerOverlay = { _, backdrop ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { headerHeightPx = it.height },
            ) {
                SegmentedControl(
                    options = listOf(t(R.string.all), t(R.string.new_features), t(R.string.bug_fixes)),
                    selectedIndex = when (vm.filter) {
                        null -> 0
                        FeedbackKind.Feature -> 1
                        FeedbackKind.Bug -> 2
                    },
                    selectOnPress = true,
                    onSelect = { index ->
                        vm.selectFilter(
                            when (index) {
                                0 -> null
                                1 -> FeedbackKind.Feature
                                else -> FeedbackKind.Bug
                            },
                        )
                    },
                    backdrop = backdrop,
                    surfaceAlpha = LocalTopBarMaterial.current?.alpha?.invoke() ?: 1f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        },
    ) { behavior, _, _ ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .scrollEdge(listState, behavior)
                .collapsibleTopInset(behavior)
                .nestedScroll(behavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = subPageTopPadding(hasSmallTitle = false, extra = with(density) { headerHeightPx.toDp() }),
                bottom = SubPageBottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                visible.isEmpty() -> stateItem(listState) {
                    when {
                        vm.loading || vm.loadingMore -> LoadingNote()
                        vm.error != null -> LoadFailure(vm.error.orEmpty(), onRetry = vm::loadFirst)
                        else -> EmptyState(if (vm.filter == null) t(R.string.local_ui_0056) else t(R.string.local_ui_0087))
                    }
                }

                else -> {
                    items(visible, key = { it.id }) { record ->
                        RoadmapCard(record)
                    }
                    if (vm.loadingMore) {
                        item(key = "more") {
                            LoadingMoreNote()
                        }
                    } else if (vm.error != null) {
                        item(key = "retry-more") { RetryNote(onRetry = vm::loadMore) }
                    }
                }
            }
        }
    }
}

/** 0 = 还没发出去，1 = 已发，2 = 已关闭（与服务端状态对应）。 */
private fun roadmapRank(status: String): Int = when (status) {
    "pending_release" -> 0
    "released" -> 2
    "rejected", "duplicate" -> 3
    else -> 1
}

@Composable
private fun RoadmapCard(record: RoadmapRecord) {
    val theme = NexioTheme.colorScheme
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FeedbackKindLabel(kind = record.kind)
            Spacer(Modifier.weight(1f))
            val day = remember(record.updatedAt) { feedbackFormatDay(record.updatedAt) }
            val meta = remember(record.version, day) {
                buildString {
                    if (record.version.isNotBlank()) append("${t(R.string.version)} ${record.version}")
                    if (day.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(day)
                    }
                }
            }
            if (meta.isNotBlank()) {
                NexioText(
                    text = meta,
                    style = NexioTheme.textStyles.body2,
                    color = theme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        NexioText(
            text = record.title,
            style = NexioTheme.textStyles.body1,
            fontWeight = FontWeight.Medium,
            color = theme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (record.summary.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            NexioText(
                text = record.summary,
                style = NexioTheme.textStyles.body2,
                color = theme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (record.statusNote.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            FeedbackReplyBlock(reply = record.statusNote)
        }
        Spacer(Modifier.height(14.dp))
        FeedbackStageBar(status = record.status, kind = record.kind)
    }
}
