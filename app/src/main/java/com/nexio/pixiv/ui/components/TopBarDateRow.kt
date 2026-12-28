package com.nexio.pixiv.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.daterangecalendar.CalendarMode
import com.haooz.nexioui.daterangecalendar.CalendarStrings
import com.haooz.nexioui.daterangecalendar.DateRangeCalendar
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import kotlinx.datetime.number

private val dateFormat = DateTimeFormatter.BASIC_ISO_DATE
private val monthDay = DateTimeFormatter.ofPattern("M/d")

internal fun rankingDateLabel(date: String?): String =
    date?.let { runCatching { LocalDate.parse(it, dateFormat).format(monthDay) }.getOrNull() } ?: t(R.string.latest_issue)

internal fun rankingDateKey(date: LocalDate, latest: LocalDate): String? =
    date.takeIf { it.isBefore(latest) }?.format(dateFormat)

/** 日榜滞后约两天。保留前后一天和回到最新的快捷操作。 */
@Composable
internal fun RankingDateSheet(
    show: Boolean,
    date: String?,
    backdrop: GlassBackdrop,
    onSelectDate: (String?) -> Unit,
    close: () -> Unit,
    extraFilters: @Composable () -> Unit,
) {
    BlurBottomSheet(
        show = show,
        title = "",
        onDismissRequest = close,
        liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
    ) {
        val latest = LocalDate.now(ZoneId.of("Asia/Tokyo")).minusDays(2)
        val current = date?.let { runCatching { LocalDate.parse(it, dateFormat) }.getOrNull() }?.coerceAtMost(latest) ?: latest
        fun select(day: LocalDate) {
            onSelectDate(rankingDateKey(day, latest))
            close()
        }
        val locale = I18n.locale
        // 月份可能跨六周，按实际高度排版。横屏空间不足时整张日历可滚动。
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 44.dp)) {
            val startDate = kotlinx.datetime.LocalDate(current.year, current.monthValue, current.dayOfMonth)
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
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                FlatIconButton(onClick = { select(current.minusDays(1)) }, enabled = current > LocalDate.of(2007, 1, 1)) {
                    Icon(NexioIcons.ChevronBackward, t(R.string.previous_day))
                }
                FlatTextButton(text = t(R.string.back_latest_issue), onClick = { select(latest) })
                FlatIconButton(onClick = { select(current.plusDays(1)) }, enabled = current < latest) {
                    Icon(NexioIcons.ChevronForward, t(R.string.next_day))
                }
            }
            extraFilters()
        }
    }
}
