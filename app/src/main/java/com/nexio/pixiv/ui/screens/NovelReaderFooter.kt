package com.nexio.pixiv.ui.screens

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.haooz.nexioui.text.NexioText
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import java.util.Date
import kotlin.math.roundToInt

internal val ReaderFooterBottom = 28.dp
internal val ReaderFooterGap = 8.dp

internal data class ReaderBattery(val percent: Int, val charging: Boolean) {
    val low get() = !charging && percent <= 20
}

internal fun readerBattery(level: Int, scale: Int, status: Int): ReaderBattery? {
    if (level < 0 || scale <= 0) return null
    return ReaderBattery(
        percent = (100f * level / scale).roundToInt().coerceIn(0, 100),
        charging = status == BatteryManager.BATTERY_STATUS_CHARGING,
    )
}

private fun Intent.batteryReading() = readerBattery(
    getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
    getIntExtra(BatteryManager.EXTRA_SCALE, -1),
    getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN),
)

internal data class ReaderFooterStatus(val time: String, val battery: ReaderBattery?)

/** 整页共享一份时间和电量状态，避免每页各注册一个广播接收器。 */
@Composable
internal fun rememberReaderFooterStatus(): ReaderFooterStatus {
    val context = LocalContext.current
    fun timeNow() = DateFormat.getTimeFormat(context).format(Date())
    var time by remember(context) { mutableStateOf(timeNow()) }
    var battery by remember(context) { mutableStateOf<ReaderBattery?>(null) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_BATTERY_CHANGED) {
                    battery = intent.batteryReading()
                } else {
                    time = timeNow()
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        val sticky = ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        battery = sticky?.batteryReading()
        onDispose { context.unregisterReceiver(receiver) }
    }
    return ReaderFooterStatus(time, battery)
}

@Composable
internal fun NovelReaderFooter(
    page: Int,
    total: Int,
    palette: ReaderPalette,
    horizontalPad: Dp,
    rowHeight: Dp,
    status: ReaderFooterStatus,
    modifier: Modifier = Modifier,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            modifier = modifier.fillMaxWidth()
                .background(palette.background)
                .padding(horizontal = horizontalPad)
                .padding(top = ReaderFooterGap, bottom = ReaderFooterBottom)
                .height(rowHeight),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NexioText(
                text = if (total > 0) "${page.coerceIn(1, total)} / $total" else "",
                color = palette.subtle,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            NexioText(text = status.time, color = palette.subtle, fontSize = 12.sp, lineHeight = 16.sp, maxLines = 1)
            status.battery?.let { ReaderBatteryIcon(it, palette) }
        }
    }
}

@Composable
private fun ReaderBatteryIcon(battery: ReaderBattery, palette: ReaderPalette) {
    val tint = when {
        battery.charging -> if (palette.dark) Color(0xFF57D392) else Color(0xFF208455)
        battery.low -> if (palette.dark) Color(0xFFFF8076) else Color(0xFFC53E34)
        else -> palette.subtle
    }
    val label = t(if (battery.charging) R.string.reader_charging else R.string.reader_battery, battery.percent)
    Canvas(Modifier.size(23.dp, 12.dp).semantics { contentDescription = label }) {
        val stroke = 1.2.dp.toPx()
        val body = size.width - 2.5.dp.toPx()
        drawRoundRect(
            tint,
            Offset(stroke / 2, stroke / 2),
            Size(body - stroke, size.height - stroke),
            CornerRadius(2.6.dp.toPx()),
            Stroke(stroke),
        )
        drawRoundRect(
            tint,
            Offset(body + 0.8.dp.toPx(), size.height * 0.32f),
            Size(1.7.dp.toPx(), size.height * 0.36f),
            CornerRadius(1.dp.toPx()),
        )
        val inset = 2.2.dp.toPx()
        val fill = (body - inset * 2) * battery.percent / 100f
        drawRoundRect(tint, Offset(inset, inset), Size(fill, size.height - inset * 2), CornerRadius(1.dp.toPx()))
        if (battery.charging) {
            val x = body / 2
            val bolt = Path().apply {
                moveTo(x + 1.dp.toPx(), 0f)
                lineTo(x - 3.dp.toPx(), size.height * 0.57f)
                lineTo(x, size.height * 0.57f)
                lineTo(x - 1.dp.toPx(), size.height)
                lineTo(x + 3.dp.toPx(), size.height * 0.43f)
                lineTo(x, size.height * 0.43f)
                close()
            }
            drawPath(bolt, palette.background, style = Stroke(2.dp.toPx(), join = StrokeJoin.Round))
            drawPath(bolt, tint)
        }
    }
}
