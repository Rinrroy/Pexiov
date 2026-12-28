package com.nexio.pixiv.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.daterangecalendar.CalendarMode
import com.haooz.nexioui.daterangecalendar.CalendarStrings
import com.haooz.nexioui.daterangecalendar.DateRangeCalendar
import com.haooz.nexioui.numberpicker.NumberPicker
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.RankingMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import kotlinx.datetime.number

private val dateFormat = DateTimeFormatter.BASIC_ISO_DATE
private val monthDay = DateTimeFormatter.ofPattern("M/d")
private val tokyoZone: ZoneId = ZoneId.of("Asia/Tokyo")
private val rankingPublishTime: LocalTime = LocalTime.NOON

/**
 * pixiv 每天东京时间中午后发布截至前一天的排行。
 * 因此中午前最新一期是前天，中午后最新一期是昨天；接口返回的 date 优先于此兜底值。
 */
internal fun latestRankingDay(now: ZonedDateTime = ZonedDateTime.now(tokyoZone)): LocalDate =
    if (now.toLocalTime().isBefore(rankingPublishTime)) {
        now.toLocalDate().minusDays(2)
    } else {
        now.toLocalDate().minusDays(1)
    }

internal fun rankingDateOrNull(date: String?): LocalDate? =
    date?.let { runCatching { LocalDate.parse(it, dateFormat) }.getOrNull() }

internal fun rankingDateLabel(date: String?): String =
    rankingDateOrNull(date)?.format(monthDay) ?: t(R.string.latest_issue)

internal fun rankingDateKey(date: LocalDate, latest: LocalDate): String? =
    date.takeIf { it.isBefore(latest) }?.format(dateFormat)

/** 周榜为截止日前 7 天滚动，月榜为截止日前 30 天滚动；其余榜单按天一期。 */
internal val RankingMode.periodDays: Int
    get() = when (this) {
        RankingMode.WEEKLY, RankingMode.WEEKLY_R18 -> 7
        RankingMode.MONTHLY -> 30
        else -> 0
    }

/** 顶栏上的期号：日榜显示日期，周/月榜显示统计区间。 */
internal fun rankingIssueLabel(mode: RankingMode, date: String?, latest: LocalDate): String {
    val days = mode.periodDays
    val end = rankingDateOrNull(date) ?: latest
    if (days == 0) return if (date == null) t(R.string.latest_issue) else end.format(monthDay)
    val start = end.minusDays((days - 1).toLong())
    return "${start.format(monthDay)} – ${end.format(monthDay)}"
}

/** 日榜：日期选择器。已去掉底部的上一期/下一期与回到最新一期按钮，并标注今日。 */
@Composable
internal fun RankingDateSheet(
    show: Boolean,
    date: String?,
    latest: LocalDate,
    backdrop: GlassBackdrop,
    onSelectDate: (String?) -> Unit,
    close: () -> Unit,
    extraFilters: @Composable () -> Unit,
) {
    val today = LocalDate.now(tokyoZone)
        val current = rankingDateOrNull(date)?.coerceAtMost(latest) ?: latest
        fun select(day: LocalDate) {
            onSelectDate(rankingDateKey(day.coerceAtMost(latest), latest))
            close()
        }
        val locale = I18n.locale
        val primary = NexioTheme.colorScheme.primary
        OverlayDialog(
            show = show,
            title = t(R.string.select_ranking_date),
            liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
            onDismissRequest = close,
        ) {
            // 月份可能跨六周；横屏高度不足时整张日历可滚动。
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                val startDate = kotlinx.datetime.LocalDate(current.year, current.monthValue, current.dayOfMonth)
                val todayDate = kotlinx.datetime.LocalDate(today.year, today.monthValue, today.dayOfMonth)
                DateRangeCalendar(
                    selectedStart = startDate,
                    selectedEnd = startDate,
                    onRangeSelected = { start, _ -> select(LocalDate.of(start.year, start.month.number, start.day)) },
                    strings = CalendarStrings(
                        weekdayLabels = DayOfWeek.values().map { it.getDisplayName(TextStyle.SHORT, locale) },
                        previousMonthContentDescription = t(R.string.local_ui_0009),
                        nextMonthContentDescription = t(R.string.local_ui_0012),
                    ),
                    mode = CalendarMode.Single,
                    yearRange = 2007..latest.year,
                    initialMonth = startDate,
                    showHeader = true,
                    today = todayDate,
                    todayContent = primary,
                )
                extraFilters()
            }
        }
    }

/** 周榜/月榜：OverlayDialog 内用 NumberPicker 选择期数（每个选项即 pixiv 对应截止日往前滚动的统计区间）。 */
@Composable
internal fun RankingPeriodDialog(
    show: Boolean,
    mode: RankingMode,
    date: String?,
    latest: LocalDate,
    backdrop: GlassBackdrop,
    onSelectDate: (String?) -> Unit,
    close: () -> Unit,
    extraFilters: @Composable () -> Unit,
) {
    val days = mode.periodDays
    val selected = rankingDateOrNull(date)?.coerceAtMost(latest) ?: latest
    val periods = remember(latest, days) {
        val earliest = LocalDate.of(2007, 9, 13)
        buildList {
            var end = latest
            while (end >= earliest) {
                add(end.minusDays((days - 1).toLong()) to end)
                end = end.minusDays(days.toLong())
            }
        }
    }
    var pendingIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(show, selected, periods) {
        if (show) {
            val index = periods.indexOfFirst { it.second == selected }
            pendingIndex = if (index >= 0) index else 0
        }
    }
    OverlayDialog(
        show = show,
        title = t(R.string.select_ranking_period),
        liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
        onDismissRequest = close,
    ) {
        val primary = NexioTheme.colorScheme.primary
        Column(Modifier.fillMaxWidth()) {
            NumberPicker(
                value = pendingIndex,
                onValueChange = { pendingIndex = it },
                range = 0..periods.lastIndex,
                label = { index ->
                    val (start, end) = periods[index]
                    "${start.format(monthDay)} – ${end.format(monthDay)}"
                },
                itemColor = { index -> primary.takeIf { periods[index].second == latest } },
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FlatTextButton(
                    text = t(R.string.latest_issue),
                    onClick = {
                        onSelectDate(null)
                        close()
                    },
                    modifier = Modifier.weight(1f),
                )
                FlatTextButton(
                    text = t(R.string.confirm),
                    onClick = {
                        onSelectDate(rankingDateKey(periods[pendingIndex].second, latest))
                        close()
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
            extraFilters()
        }
    }
}