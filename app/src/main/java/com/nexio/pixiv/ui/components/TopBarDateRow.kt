package com.nexio.pixiv.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.button.FlatIconButton
import com.haooz.nexioui.daterangecalendar.CalendarMode
import com.haooz.nexioui.daterangecalendar.DateRangeCalendar
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.datetime.number

/**
 * 顶栏日期切换行：‹ 日期 ›，点日期弹出库内日历（单日模式）选任意一天。
 * 日榜数据滞后约两天，可选上限 = 今天(东京) - 2。
 */
@Composable
fun TopBarDateRow(
    date: String?,
    backdrop: GlassBackdrop,
    onSelectDate: (String?) -> Unit,
    modifier: Modifier = Modifier,
    onSheetVisibilityChange: (Boolean) -> Unit = {},
) {
    val zone = remember { ZoneId.of("Asia/Tokyo") }
    val latest = remember { LocalDate.now(zone).minusDays(2) }
    val current = remember(date) {
        if (date == null) latest else runCatching {
            LocalDate.parse(date, DateTimeFormatter.BASIC_ISO_DATE)
        }.getOrDefault(latest)
    }
    var showCalendar by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(showCalendar) { onSheetVisibilityChange(showCalendar) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose { onSheetVisibilityChange(false) }
    }
    val label = if (date == null) {
        t(R.string.latest_issue)
    } else {
        current.format(DateTimeFormatter.ofPattern(t(R.string.month_day_pattern), I18n.locale))
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        FlatIconButton(
            onClick = {
                val prev = current.minusDays(1)
                onSelectDate(prev.format(DateTimeFormatter.BASIC_ISO_DATE))
            },
        ) {
            Icon(
                imageVector = NexioIcons.ChevronBackward,
                contentDescription = t(R.string.previous_day),
                tint = NexioTheme.colorScheme.onSurfaceVariant,
            )
        }
        NexioText(
            text = label,
            style = NexioTheme.textStyles.body2,
            modifier = Modifier
                .padding(horizontal = 12.dp)
                .clickable { showCalendar = true },
        )
        FlatIconButton(
            onClick = {
                val next = current.plusDays(1)
                if (!next.isAfter(latest)) {
                    onSelectDate(
                        if (next == latest) null
                        else next.format(DateTimeFormatter.BASIC_ISO_DATE),
                    )
                }
            },
            enabled = date != null,
        ) {
            Icon(
                imageVector = NexioIcons.ChevronForward,
                contentDescription = t(R.string.next_day),
                tint = if (date != null) {
                    NexioTheme.colorScheme.onSurfaceVariant
                } else {
                    NexioTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                },
            )
        }
    }

    BlurBottomSheet(
        show = showCalendar,
        title = "",
        onDismissRequest = { showCalendar = false },
        liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = androidx.compose.ui.Modifier
                .fillMaxWidth()
                // 占屏高 50%：日历露全、不铺满，底部还能留出按钮的位置；
                // 手机横屏（参考 MGAide）屏高只有 360~430dp，50% 只剩两百 dp 出头，放宽到 88%
                .height(
                    androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp *
                        if (rememberIsPhoneLandscape()) 0.88f else 0.50f,
                ),
        ) {
            val kCurrent = remember(current) {
                kotlinx.datetime.LocalDate(current.year, current.monthValue, current.dayOfMonth)
            }
            val kLatest = remember(latest) {
                kotlinx.datetime.LocalDate(latest.year, latest.monthValue, latest.dayOfMonth)
            }
            DateRangeCalendar(
                selectedStart = kCurrent,
                selectedEnd = kCurrent,
                onRangeSelected = { start, _ ->
                    val picked = if (start > kLatest) kLatest else start
                    val javaPicked = LocalDate.of(picked.year, picked.month.number, picked.day)
                    onSelectDate(
                        if (javaPicked == latest) null
                        else javaPicked.format(DateTimeFormatter.BASIC_ISO_DATE),
                    )
                    showCalendar = false
                },
                modifier = androidx.compose.ui.Modifier.weight(1f),
                mode = CalendarMode.Single,
                yearRange = 2007..kLatest.year,
                initialMonth = kCurrent,
                showHeader = true,
            )
            // 回最新一期放最下方，留出底部间距保证在屏内
            com.haooz.nexioui.button.FlatTextButton(
                text = t(R.string.back_latest_issue),
                onClick = {
                    onSelectDate(null)
                    showCalendar = false
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 10.dp, bottom = 56.dp),
            )
        }
    }
}
