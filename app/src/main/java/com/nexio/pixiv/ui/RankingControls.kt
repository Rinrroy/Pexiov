package com.nexio.pixiv.ui

import com.nexio.pixiv.R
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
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
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.RankingMode
import com.nexio.pixiv.ui.components.RankingDateSheet
import com.nexio.pixiv.ui.components.RankingPeriodDialog
import com.nexio.pixiv.ui.components.latestRankingDay
import com.nexio.pixiv.ui.components.periodDays
import com.nexio.pixiv.ui.components.rankingDateOrNull
import com.nexio.pixiv.ui.components.rankingIssueLabel
import kotlin.math.roundToInt

internal enum class RankingPanel { DATE, FILTER }

internal fun rankingFilterPanel(featured: FeaturedRanking?): RankingPanel =
    if (featured == null) RankingPanel.DATE else RankingPanel.FILTER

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
            }
        }
    }
}

internal fun rankingSegmentIndex(mode: RankingMode, featured: FeaturedRanking?, menuOpen: Boolean = false): Int {
    val index = MainRankingNormalModes.indexOf(mode)
    return if (menuOpen || featured != null || index < 0) MainRankingNormalModes.size else index
}

internal fun RankingMode.shortLabel(): String = when (this) {
    RankingMode.DAILY, RankingMode.DAILY_R18 -> t("日榜")
    RankingMode.WEEKLY, RankingMode.WEEKLY_R18 -> t("周榜")
    RankingMode.MONTHLY -> t("月榜")
    else -> t(label)
}

internal fun RankingViewModel.compactTitle(): String {
    val board = featured
    if (board != null) return "${t(board.label)} · ${t(board.options[featuredFilter])}"
    val prefix = if (mode.r18) "R-18 " else ""
    val latest = rankingDateOrNull(latestDate) ?: latestRankingDay()
    return "$prefix${mode.shortLabel()} · ${rankingIssueLabel(mode, date, latest)}"
}

@Composable
internal fun RankingTitleAction(viewModel: RankingViewModel, modifier: Modifier, onOpen: (RankingPanel) -> Unit) {
    val filtering = viewModel.featured != null
    val tint = NexioTheme.colorScheme.onSurface.copy(alpha = 0.75f)
    val latest = rankingDateOrNull(viewModel.latestDate) ?: latestRankingDay()
    val issue = rankingIssueLabel(viewModel.mode, viewModel.date, latest)
    val label = when {
        filtering -> viewModel.compactTitle()
        viewModel.mode.r18 -> "${viewModel.mode.shortLabel()} · $issue"
        else -> issue
    }
    Row(
        modifier.continuousClip(10.dp)
            .heightIn(min = 36.dp)
            .clickable(role = Role.Button) { onOpen(rankingFilterPanel(viewModel.featured)) }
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
    val board = viewModel.featured
    val adult = AuthManager.isLoggedIn && AppSettings.r18Enabled
    LaunchedEffect(adult, board, viewModel.mode) {
        if (!adult && board == null && viewModel.mode.r18) viewModel.selectMode(RankingMode.DAILY)
    }
    val latest = remember(viewModel.latestDate) { rankingDateOrNull(viewModel.latestDate) ?: latestRankingDay() }
    val extraFilters: @Composable () -> Unit = {
        if (adult) {
            val modes = RankingMode.entries.filter { it.r18 }
            Box(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                RankingChoices(modes.map { it.shortLabel() }, modes.indexOf(viewModel.mode), 4, t(R.string.r_18_ranking)) {
                    viewModel.selectMode(modes[it])
                    close()
                }
            }
        }
    }
    if (viewModel.mode.periodDays > 0) {
        RankingPeriodDialog(
            show = panel == RankingPanel.DATE,
            mode = viewModel.mode,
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
                RankingChoices(board.options.map { t(it) }, viewModel.featuredFilter, 3) {
                    viewModel.selectFeatureFilter(it)
                    close()
                }
            }
        }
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
