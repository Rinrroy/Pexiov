package com.nexio.pixiv.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.dropdown.DropdownDefaults
import com.haooz.nexioui.dropdown.DropdownEntry
import com.haooz.nexioui.dropdown.DropdownItem
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.overlaydialog.LocalOverlayDialogBackdrop
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.NovelRankingMode
import com.nexio.pixiv.data.RankingMode
import com.nexio.pixiv.ui.components.KindSegmentHeight
import com.nexio.pixiv.ui.components.KindSegmentedControl
import com.nexio.pixiv.ui.components.RankingDateSheet
import com.nexio.pixiv.ui.components.RankingPeriodDialog
import com.nexio.pixiv.ui.components.followedOnlySummary
import com.nexio.pixiv.ui.components.latestRankingDay
import com.nexio.pixiv.ui.components.periodDays
import com.nexio.pixiv.ui.components.rankingDateOrNull
import com.nexio.pixiv.ui.components.rankingIssueLabel

internal class RankingControlsState {
    var menuOpen by mutableStateOf(false)
    var dateOpen by mutableStateOf(false)
}

internal val NovelExtraRankingModes = listOf(
    NovelRankingMode.ORIGINAL,
    NovelRankingMode.ROOKIE,
    NovelRankingMode.AI,
    NovelRankingMode.MALE,
    NovelRankingMode.FEMALE,
)

internal val NovelR18RankingModes = NovelRankingMode.entries.filter { it.r18 }

internal fun RankingMode.shortLabel(): String = when (this) {
    RankingMode.DAILY, RankingMode.DAILY_R18 -> t(R.string.legacy_daily_ranking)
    RankingMode.WEEKLY, RankingMode.WEEKLY_R18 -> t(R.string.legacy_weekly_ranking)
    RankingMode.MONTHLY -> t(R.string.legacy_monthly_ranking)
    else -> t(label)
}

internal fun NovelRankingMode.shortLabel(): String = when (this) {
    NovelRankingMode.DAILY, NovelRankingMode.DAILY_R18 -> t(R.string.legacy_daily_ranking)
    NovelRankingMode.WEEKLY, NovelRankingMode.WEEKLY_R18 -> t(R.string.legacy_weekly_ranking)
    NovelRankingMode.MONTHLY -> t(R.string.legacy_monthly_ranking)
    NovelRankingMode.ORIGINAL -> t(R.string.ranking_original_novel)
    NovelRankingMode.ROOKIE -> t(R.string.ranking_rookie)
    else -> t(label)
}

private fun NovelRankingMode.menuLabel() = if (r18) "R-18 ${shortLabel()}" else shortLabel()

private fun RankingMode.menuLabel() = when {
    this == RankingMode.ORIGINAL -> t(R.string.ranking_original_combined)
    r18 -> "R-18 ${shortLabel()}"
    else -> shortLabel()
}

internal val RankingViewModel.overall: Boolean
    get() = when (kind) {
        RankingKind.NOVEL -> novelMode in MainNovelRankingModes
        else -> featured == null && mode in MainRankingNormalModes
    }

private fun RankingViewModel.boardLabel(): String = when {
    overall -> t(R.string.ranking_overall)
    kind == RankingKind.NOVEL -> novelMode.menuLabel()
    else -> featured?.let { t(it.label) } ?: mode.menuLabel()
}

private fun RankingViewModel.adultBoardsEnabled() = AuthManager.isLoggedIn && when (kind) {
    RankingKind.ILLUST -> ContentFilter.r18Wanted()
    RankingKind.NOVEL -> AppSettings.r18Enabled
    RankingKind.MANGA -> false
}

/** 综合榜与专题分组。跨类型的原创合榜、按画师排名的榜单单独列出。 */
private fun RankingViewModel.boardEntries(): List<DropdownEntry> = buildList {
    fun topic(board: FeaturedRanking) = DropdownItem(
        text = t(board.label),
        selected = featured == board,
        onClick = { selectFeatured(board) },
    )
    fun imageBoard(value: RankingMode) = DropdownItem(
        text = value.menuLabel(),
        selected = featured == null && mode == value,
        onClick = { selectMode(value) },
    )
    fun novelBoard(value: NovelRankingMode) = DropdownItem(
        text = value.menuLabel(),
        selected = novelMode == value,
        onClick = { selectNovelMode(value) },
    )
    val main = DropdownItem(text = t(R.string.ranking_overall), selected = overall, onClick = ::selectOverall)
    if (kind == RankingKind.NOVEL) {
        add(DropdownEntry(listOf(main)))
        add(DropdownEntry(NovelExtraRankingModes.map(::novelBoard)))
        if (adultBoardsEnabled()) add(DropdownEntry(NovelR18RankingModes.map(::novelBoard)))
    } else {
        add(DropdownEntry(listOf(main) + kind.topics.map(::topic)))
        add(
            DropdownEntry(
                buildList {
                    add(imageBoard(RankingMode.ORIGINAL))
                    if (kind == RankingKind.ILLUST) add(topic(FeaturedRanking.CONSISTENT))
                },
            ),
        )
        if (adultBoardsEnabled()) add(DropdownEntry(RankingMode.entries.filter { it.r18 }.map(::imageBoard)))
    }
    val followed = DropdownItem(
        text = t(R.string.followed_only_filter),
        summary = followedOnlySummary(),
        enabled = AuthManager.isLoggedIn,
        selected = AuthManager.isLoggedIn && AppSettings.followedOnly,
        onClick = { AppSettings.updateFollowedOnly(!AppSettings.followedOnly) },
    )
    add(DropdownEntry(listOf(followed)))
}

internal val RankingBoardHeight = 40.dp
private val FilterGap = 4.dp

internal val RankingViewModel.controlsHeight
    get() = if (overall || featured != null) RankingBoardHeight + FilterGap + KindSegmentHeight else RankingBoardHeight

@Composable
internal fun RankingControls(viewModel: RankingViewModel, state: RankingControlsState, backdrop: GlassBackdrop? = null) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FilterGap)) {
        BoardRow(viewModel, state)
        val board = viewModel.featured
        when {
            board != null -> KindSegmentedControl(
                selectedIndex = viewModel.featuredFilter,
                onSelect = viewModel::selectFeatureFilter,
                options = board.options.map { t(it) },
                glassBackdrop = backdrop,
            )
            viewModel.overall && viewModel.kind == RankingKind.NOVEL -> KindSegmentedControl(
                selectedIndex = MainNovelRankingModes.indexOf(viewModel.novelMode),
                onSelect = { viewModel.selectNovelMode(MainNovelRankingModes[it]) },
                options = MainNovelRankingModes.map { it.shortLabel() },
                glassBackdrop = backdrop,
            )
            viewModel.overall -> KindSegmentedControl(
                selectedIndex = MainRankingNormalModes.indexOf(viewModel.mode),
                onSelect = { viewModel.selectMode(MainRankingNormalModes[it]) },
                options = MainRankingNormalModes.map { it.shortLabel() },
                glassBackdrop = backdrop,
            )
        }
    }
}

@Composable
private fun BoardRow(vm: RankingViewModel, state: RankingControlsState) {
    val tint = NexioTheme.colorScheme.onSurface
    Box(Modifier.fillMaxWidth().height(RankingBoardHeight).padding(horizontal = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(
                Modifier.weight(1f, fill = false).height(RankingBoardHeight).continuousClip(16.dp)
                    .clickable(role = Role.DropdownList) { state.menuOpen = true }
                    .padding(start = 6.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                NexioText(
                    vm.boardLabel(),
                    modifier = Modifier.weight(1f, fill = false),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = tint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(NexioIcons.ChevronForward, null, Modifier.size(14.dp).rotate(if (state.menuOpen) -90f else 90f), tint = tint)
            }
            if (vm.featured == null) {
                Row(
                    Modifier.height(RankingBoardHeight).continuousClip(16.dp)
                        .clickable(role = Role.Button) { state.dateOpen = true }
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(PexiovIcons.Calendar, null, Modifier.size(16.dp), tint = tint.copy(alpha = 0.72f))
                    NexioText(vm.issueLabel(), fontSize = 13.sp, color = tint.copy(alpha = 0.72f), maxLines = 1)
                }
            }
        }
        Box(Modifier.align(Alignment.BottomStart)) {
            BoardMenu(vm.boardEntries(), state)
        }
    }
}

// 当前固定版本的 NexioUI 仅在底层弹层暴露 alignEnd，使用同一套菜单绘制和返回手势。
@Suppress("INVISIBLE_REFERENCE")
@Composable
private fun BoardMenu(entries: List<DropdownEntry>, state: RankingControlsState) {
    val haptic = LocalHapticFeedback.current
    com.haooz.nexioui.dropdown.DropdownPopupLayout(
        show = state.menuOpen,
        maxHeight = 440.dp,
        liquidGlassBackdrop = LocalOverlayDialogBackdrop.current,
        onDismissRequest = { state.menuOpen = false },
        onDismissFinished = {},
        onFractionProgress = null,
        collapseSize = null,
        collapseExtra = DpSize.Zero,
        collapseContent = null,
        dragSelectState = null,
        alignEnd = false,
        alignBelow = true,
        anchorOffsetX = 6.dp,
        anchorOffsetY = (-3).dp,
    ) {
        com.haooz.nexioui.dropdown.DropdownEntriesColumn {
            com.haooz.nexioui.dropdown.DropdownEntriesPopupContent(entries, DropdownDefaults.dropdownColors()) { item ->
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                state.menuOpen = false
                item.onClick?.invoke()
            }
        }
    }
}

private val RankingViewModel.days get() = if (kind == RankingKind.NOVEL) novelMode.periodDays else mode.periodDays
private val RankingViewModel.issue get() = if (kind == RankingKind.NOVEL) novelDate else date
private val RankingViewModel.latest get() = rankingDateOrNull(if (kind == RankingKind.NOVEL) novelLatestDate else latestDate)
    ?: latestRankingDay()

private fun RankingViewModel.issueLabel() = rankingIssueLabel(days, issue, latest)

@Composable
internal fun RankingDatePicker(vm: RankingViewModel, state: RankingControlsState, backdrop: GlassBackdrop) {
    if (vm.featured != null) return
    val adult = vm.adultBoardsEnabled()
    val novel = vm.kind == RankingKind.NOVEL
    LaunchedEffect(adult, vm.kind, vm.mode, vm.novelMode) {
        if (!adult && (if (novel) vm.novelMode.r18 else vm.mode.r18)) vm.selectOverall()
    }
    val select: (String?) -> Unit = if (novel) vm::selectNovelDate else vm::selectDate
    val close = { state.dateOpen = false }
    if (vm.days > 0) {
        RankingPeriodDialog(state.dateOpen, vm.days, vm.issue, vm.latest, backdrop, select, close)
    } else {
        RankingDateSheet(state.dateOpen, vm.issue, vm.latest, backdrop, select, close)
    }
}
