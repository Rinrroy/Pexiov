package com.nexio.pixiv.ui

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.window.ScreenCornerRadiiPx

/** 全应用统一的屏幕圆角兜底值（与 NexioSchedule 同口径）。 */
private val FallbackScreenCornerRadiusDp = 20.dp

/**
 * 屏幕圆角统一入口：API 31+ 读真实物理圆角，读不到（0）时四角统一按 20dp 兜底。
 * 键里带上当前 Display 与屏幕尺寸，窗口挪到别的屏后会重新读取。
 */
@Composable
fun rememberScreenCornerRadiiPx(): ScreenCornerRadiiPx {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val displayId = LocalView.current.display?.displayId
    val measured = remember(displayId, config.screenWidthDp, config.screenHeightDp) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

                @SuppressLint("WrongConstant")
                val radius = wm.currentWindowMetrics.windowInsets.getRoundedCorner(0)?.radius?.toFloat() ?: 0f
                radius
            } catch (_: Exception) {
                0f
            }
        } else {
            0f
        }
    }
    val density = LocalDensity.current
    val fallback = remember(density) {
        ScreenCornerRadiiPx.uniform(with(density) { FallbackScreenCornerRadiusDp.toPx() })
    }
    return remember(measured, fallback) {
        if (measured > 0f) ScreenCornerRadiiPx.uniform(measured) else fallback
    }
}
