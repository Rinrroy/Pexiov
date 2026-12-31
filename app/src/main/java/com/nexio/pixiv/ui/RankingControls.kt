package com.nexio.pixiv.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.dropdown.MorphDropdownMenu
import com.haooz.nexioui.dropdown.MorphDropdownMenuItem
import com.haooz.nexioui.dropdown.MorphDropdownShadowPadding
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Filter
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.NovelRankingMode
import com.nexio.pixiv.data.RankingMode
import com.nexio.pixiv.ui.components.FollowedOnlyFilterRow
import com.nexio.pixiv.ui.components.RankingDateSheet
import com.nexio.pixiv.ui.components.RankingPeriodDialog
import com.nexio.pixiv.ui.components.latestRankingDay
import com.nexio.pixiv.ui.components.periodDays
import com.nexio.pixiv.ui.components.rankingDateOrNull
import com.nexio.pixiv.ui.components.rankingIssueLabel
import kotlin.math.roundToInt

internal enum class RankingPanel { DATE, FILTER }

/** 主分段：日 / 周 / 月 / 类型切换（第四格「小说」或「插画」）/ 特色折叠菜单（第五格）。 */
internal const val RankingKindSlot = 3
internal const val RankingMenuSlot = 4

internal fun rankingFilterPanel(kind: RankingKind, featured: FeaturedRanking?): RankingPanel =
    if (kind == RankingKind.ILLUST && featured != null) RankingPanel.FILTER else RankingPanel.DATE

/** 小说榜「特色」菜单里的额外榜单（非 R-18）：原创 / 新人 / AI 生成 / 男性向 / 女性向。 */
internal val NovelExtraRankingModes = listOf(
    NovelRankingMode.ORIGINAL,
    NovelRankingMode.ROOKIE,
    NovelRankingMode.AI,
    NovelRankingMode.MALE,
    NovelRankingMode.FEMALE,
)

internal val NovelR18RankingModes = NovelRankingMode.entries.filter { it.r18 }

/** 菜单只临时占用第五段。列表与筛选条件等选定具体榜单后再更新。 */
internal class FeaturedMenuState {
    var expanded by mutableStateOf(false)
    var anchor by mutableStateOf(Offset.Zero)
}

@Composable
internal fun FeaturedMenu(state: FeaturedMenuState, viewModel: RankingViewModel, backdrop: GlassBackdrop) {
    val fraction = remember { Animatable(0f) }
    val visible by remember(state) { derivedStateOf { state.expanded || fraction.value > 0f } }
    if (!visible) return
    Box(Modifier.fillMaxSize()) {
        if (state.expanded) {
            Box(
                Modifier.matchParentSize().clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { state.expanded = false },
            )
        }
        // 在主页弹层宿主中定位，避开列表裁剪和玻璃自身采样。横屏不足时向上让出底边。
        Box(
            Modifier.layout { measurable, constraints ->
                val menu = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                val shadow = MorphDropdownShadowPadding.roundToPx()
                val gap = 4.dp.roundToPx()
                layout(constraints.maxWidth, constraints.maxHeight) {
                    val anchor = state.anchor
                    val left = anchor.x.roundToInt() - menu.width + shadow
                    val top = anchor.y.roundToInt() - shadow + gap
                    menu.place(left.coerceAtLeast(-shadow), top.coerceIn(0, constraints.maxHeight - menu.height))
                }
            },
        ) {
            MorphDropdownMenu(
                show = state.expanded,
                backdrop = backdrop,
                fraction = fraction,
                onDismiss = { state.expanded = false },
                materialAlpha = 0f,
            ) {
                if (viewModel.kind == RankingKind.NOVEL) {
                    NovelExtraRankingModes.forEach { mode ->
                        MorphDropdownMenuItem(
                            text = mode.menuLabel(),
                            selected = viewModel.novelMode == mode,
                            onClick = {
                                viewModel.selectNovelMode(mode)
                                state.expanded = false
                            },
                        )
                    }
                    if (AuthManager.isLoggedIn && AppSettings.r18Enabled) {
                        NovelR18RankingModes.forEach { mode ->
                            MorphDropdownMenuItem(
                                text = mode.menuLabel(),
                                selected = viewModel.novelMode == mode,
                                onClick = {
                                    viewModel.selectNovelMode(mode)
                                    state.expanded = false
                                },
                            )
                        }
                    }
                } else {
                    FeaturedRanking.entries.forEach { board ->
                        MorphDropdownMenuItem(
                            text = t(board.label),
                            selected = viewModel.featured == board,
                            onClick = {
                                viewModel.selectFeatured(board)
                                state.expanded = false
                            },
                        )
                    }
                    MorphDropdownMenuItem(
                        text = t(R.string.original),
                        selected = viewModel.featured == null && viewModel.mode == RankingMode.ORIGINAL,
                        onClick = {
                            viewModel.selectMode(RankingMode.ORIGINAL)
                            state.expanded = false
                        },
                    )
                }
            }
        }
    }
}

/** 插画主分段的选中下标：日/周/月占前 3 格，原创 / R-18 / 特色榜都高亮末尾的「特色」段。 */
internal fun rankingSegmentIndex(mode: RankingMode, featured: FeaturedRanking?, menuOpen: Boolean = false): Int {
    val index = MainRankingNormalModes.indexOf(mode)
    return if (menuOpen || featured != null || index < 0) RankingMenuSlot else index
}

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
    else -> t(label)
}

/** 小说主分段的选中下标：日/周/月占前 3 格，原创 / 新人 / AI / 男性向 / 女性向 / R-18 都高亮末尾的「特色」段。 */
internal fun novelRankingSegmentIndex(mode: NovelRankingMode, menuOpen: Boolean = false): Int {
    val index = MainNovelRankingModes.indexOf(mode)
    return if (menuOpen || index < 0) RankingMenuSlot else index
}

/** 小说榜在「特色」菜单里的文案：R-18 榜带前缀，其余用榜单短名。 */
internal fun NovelRankingMode.menuLabel(): String = if (r18) "R-18 ${shortLabel()}" else shortLabel()

/** 小说榜「特色」折叠段收起时显示的文案：主分段三个榜显示「特色」，其余显示自己的短名（R-18 只写 R-18）。 */
internal fun NovelRankingMode.slotLabel(): String = when {
    this in MainNovelRankingModes -> t(R.string.local_ui_0092)
    r18 -> "R-18"
    else -> shortLabel()
}

internal fun RankingViewModel.compactTitle(): String {
    if (kind == RankingKind.NOVEL) {
        val latest = rankingDateOrNull(novelLatestDate) ?: latestRankingDay()
        val mode = if (novelMode.r18) "R-18 ${novelMode.shortLabel()}" else novelMode.shortLabel()
        return "${t(R.string.novel)} · $mode · ${rankingIssueLabel(novelMode.periodDays, novelDate, latest)}"
    }
    val board = featured
    if (board != null) return "${t(board.label)} · ${t(board.options[featuredFilter])}"
    val prefix = if (mode.r18) "R-18 " else ""
    val latest = rankingDateOrNull(latestDate) ?: latestRankingDay()
    return "$prefix${mode.shortLabel()} · ${rankingIssueLabel(mode, date, latest)}"
}

@Composable
internal fun RankingTitleAction(viewModel: RankingViewModel, modifier: Modifier, onOpen: (RankingPanel) -> Unit) {
    val novel = viewModel.kind == RankingKind.NOVEL
    val filtering = !novel && viewModel.featured != null
    val tint = NexioTheme.colorScheme.onSurface.copy(alpha = 0.75f)
    val label = when {
        filtering -> viewModel.compactTitle()
        novel -> {
            val latest = rankingDateOrNull(viewModel.novelLatestDate) ?: latestRankingDay()
            val issue = rankingIssueLabel(viewModel.novelMode.periodDays, viewModel.novelDate, latest)
            if (viewModel.novelMode in MainNovelRankingModes) issue else "${viewModel.novelMode.menuLabel()} · $issue"
        }
        else -> {
            val latest = rankingDateOrNull(viewModel.latestDate) ?: latestRankingDay()
            val issue = rankingIssueLabel(viewModel.mode, viewModel.date, latest)
            if (viewModel.mode.r18) "${viewModel.mode.shortLabel()} · $issue" else issue
        }
    }
    Row(
        modifier.continuousClip(10.dp)
            .heightIn(min = 36.dp)
            .clickable(role = Role.Button) { onOpen(rankingFilterPanel(viewModel.kind, viewModel.featured)) }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(if (filtering) NexioIcons.Filter else PexiovIcons.Calendar, null, Modifier.size(18.dp), tint = tint)
        NexioText(
            label,
            modifier = Modifier.weight(1f, fill = false),
            style = NexioTheme.textStyles.body2,
            color = tint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun RankingSheets(viewModel: RankingViewModel, panel: RankingPanel?, backdrop: GlassBackdrop, close: () -> Unit) {
    if (viewModel.kind == RankingKind.NOVEL) {
        NovelRankingSheets(viewModel, panel, backdrop, close)
        return
    }
    val board = viewModel.featured
    val adult = AuthManager.isLoggedIn && com.nexio.pixiv.data.ContentFilter.r18Wanted()
    LaunchedEffect(adult, board, viewModel.mode) {
        if (!adult && board == null && viewModel.mode.r18) viewModel.selectMode(RankingMode.DAILY)
    }
    val latest = remember(viewModel.latestDate) { rankingDateOrNull(viewModel.latestDate) ?: latestRankingDay() }
    val extraFilters: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (adult) {
                val modes = RankingMode.entries.filter { it.r18 }
                Box(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                    RankingChoices(modes.map { it.shortLabel() }, modes.indexOf(viewModel.mode), 4, t(R.string.r_18_ranking)) {
                        viewModel.selectMode(modes[it])
                        close()
                    }
                }
            }
            FollowedOnlyFilterRow(Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
        }
    }
    if (viewModel.mode.periodDays > 0) {
        RankingPeriodDialog(
            show = panel == RankingPanel.DATE,
            days = viewModel.mode.periodDays,
            date = viewModel.date,
            latest = latest,
            backdrop = backdrop,
            onSelectDate = viewModel::selectDate,
            close = close,
            extraFilters = extraFilters,
        )
    } else {
        RankingDateSheet(
            show = panel == RankingPanel.DATE,
            date = viewModel.date,
            latest = latest,
            backdrop = backdrop,
            onSelectDate = viewModel::selectDate,
            close = close,
            extraFilters = extraFilters,
        )
    }
    if (board != null) {
        BlurBottomSheet(
            show = panel == RankingPanel.FILTER,
            title = t(board.label),
            onDismissRequest = close,
            liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
        ) {
            Column(Modifier.navigationBarsPadding().padding(start = 22.dp, end = 22.dp, top = 80.dp, bottom = 40.dp)) {
                FollowedOnlyFilterRow(Modifier.padding(bottom = 14.dp))
                RankingChoices(board.options.map { t(it) }, viewModel.featuredFilter, 3) {
                    viewModel.selectFeatureFilter(it)
                    close()
                }
            }
        }
    }
}

/** 小说榜的日期 / 期数弹层：其余榜单（新人 / AI / 男性向 / 女性向 / R-18）都在分段末尾的折叠菜单里。 */
@Composable
private fun NovelRankingSheets(
    viewModel: RankingViewModel,
    panel: RankingPanel?,
    backdrop: GlassBackdrop,
    close: () -> Unit,
) {
    val adult = AuthManager.isLoggedIn && AppSettings.r18Enabled
    LaunchedEffect(adult, viewModel.novelMode) {
        if (!adult && viewModel.novelMode.r18) viewModel.selectNovelMode(NovelRankingMode.DAILY)
    }
    val latest = remember(viewModel.novelLatestDate) {
        rankingDateOrNull(viewModel.novelLatestDate) ?: latestRankingDay()
    }
    val extraFilters: @Composable () -> Unit = {
        FollowedOnlyFilterRow(Modifier.padding(horizontal = 20.dp, vertical = 10.dp))
    }
    if (viewModel.novelMode.periodDays > 0) {
        RankingPeriodDialog(
            show = panel == RankingPanel.DATE,
            days = viewModel.novelMode.periodDays,
            date = viewModel.novelDate,
            latest = latest,
            backdrop = backdrop,
            onSelectDate = viewModel::selectNovelDate,
            close = close,
            extraFilters = extraFilters,
        )
    } else {
        RankingDateSheet(
            show = panel == RankingPanel.DATE,
            date = viewModel.novelDate,
            latest = latest,
            backdrop = backdrop,
            onSelectDate = viewModel::selectNovelDate,
            close = close,
            extraFilters = extraFilters,
        )
    }
}

@Composable
private fun RankingChoices(labels: List<String>, selected: Int?, columns: Int, title: String? = null, onPick: (Int) -> Unit) {
    val colors = NexioTheme.colorScheme
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) NexioText(title, style = NexioTheme.textStyles.footnote1, color = colors.onSurfaceVariant)
        labels.indices.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { index ->
                    val active = selected == index
                    Row(
                        Modifier.weight(1f).heightIn(min = 48.dp).continuousClip(16.dp)
                            .background(if (active) colors.primary else colors.surfaceVariant)
                            .selectable(selected = active, role = Role.RadioButton) { onPick(index) }
                            .padding(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        NexioText(
                            labels[index],
                            style = NexioTheme.textStyles.body2,
                            textAlign = TextAlign.Center,
                            color = if (active) colors.onPrimary else colors.onSurface,
                        )
                    }
                }
            }
        }
    }
}
