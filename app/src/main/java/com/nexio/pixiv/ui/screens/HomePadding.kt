package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.topappbar.SharedScrollBehavior

/** 与 NexioUI topBarContentTopPadding 相同，列表测量时才读取逐帧变化的高度。 */
@Composable
internal fun homePadding(
    behavior: SharedScrollBehavior,
    horizontal: Dp = 0.dp,
    bottom: Dp = 0.dp,
): PaddingValues {
    val density = LocalDensity.current
    val bars = WindowInsets.systemBars.asPaddingValues()
    return remember(behavior, density, bars, horizontal, bottom) {
        object : PaddingValues {
            override fun calculateLeftPadding(layoutDirection: LayoutDirection) = horizontal
            override fun calculateRightPadding(layoutDirection: LayoutDirection) = horizontal
            override fun calculateBottomPadding() = bottom
            override fun calculateTopPadding() =
                bars.calculateTopPadding() + with(density) { behavior.currentHeightPx.toDp() } + 8.dp
        }
    }
}
