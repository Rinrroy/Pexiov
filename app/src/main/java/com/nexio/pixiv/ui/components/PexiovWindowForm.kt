package com.nexio.pixiv.ui.components

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.window.isTabletWidth

/**
 * 窗口形态判定（口径与 MGAide 的 HomeNavigation.kt 对齐）。
 *
 * Pexiov 原先用 NexioUI 的 [isTabletWidth]（只看 `screenWidthDp >= 600`，不看方向）判断平板：
 * 手机横屏时宽度必然 ≥ 600dp，会被误判成平板 —— 于是冒出平板侧栏、底栏消失、内容左侧避让。
 * 手机横屏应该是一套独立布局（见 [PexiovLandscapeBar]），平板才走侧栏。
 *
 * 两个判据都读 [LocalWindowInfo.containerSize]（当前窗口实际像素，旋转 / 分屏 / 小窗时随父级重排刷新），
 * 而不是 `Configuration.orientation` —— Manifest 声明了 `configChanges="orientation|screenSize|…"`，
 * Activity 不重建，基于 Configuration 的判据在旋转后不保证重发（MGAide 踩过的同一个坑）。
 */
@Immutable
data class PexiovWindowForm(
    /** 窗口短边 ≥ 600dp：竖屏平板 / 横屏平板都算。 */
    val isWideUi: Boolean,
    /** 窗口宽 > 高，且短边 < 600dp：手机（含小折叠外屏）横屏。 */
    val isPhoneLandscape: Boolean,
    /** 窗口宽 ≥ 600dp（NexioUI isTabletWidth 的原口径，保留给需要「宽窗口」语义的调用点）。 */
    val isWideWindow: Boolean,
)

@Composable
fun rememberPexiovWindowForm(): PexiovWindowForm {
    val containerSize = LocalWindowInfo.current.containerSize
    val density = LocalDensity.current
    val widthDp = with(density) { containerSize.width.toDp() }
    val heightDp = with(density) { containerSize.height.toDp() }
    val shortSide = minOf(widthDp, heightDp)
    val isWideUi = shortSide >= 600.dp
    val isPhoneLandscape = containerSize.width > 0 && containerSize.height > 0 && widthDp > heightDp && shortSide < 600.dp
    return remember(widthDp, heightDp) {
        PexiovWindowForm(
            isWideUi = isWideUi,
            isPhoneLandscape = isPhoneLandscape,
            isWideWindow = widthDp >= 600.dp,
        )
    }
}

/** 实时手机横屏判据（非 @Composable 版本，供非组合上下文使用）。 */
@Composable
fun rememberIsPhoneLandscape(): Boolean = rememberPexiovWindowForm().isPhoneLandscape

/** 实时宽窗口判据：窗口宽 ≥ 600dp。 */
@Composable
fun rememberIsWideWindow(): Boolean = rememberPexiovWindowForm().isWideWindow

/**
 * 横屏紧凑内容时的底部留白：手机横屏的导航胶囊与搜索圆钮都贴在底边，
 * 列表最后一项只要让出「胶囊高度 + 导航条 + 间距」即可，比竖屏底栏留白略大一点。
 */
@Composable
fun landscapeContentBottomPadding(): Dp {
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    return LandscapeBarHeight + LandscapeBarBottomGap + navBar + 12.dp
}

/** 供页面按「当前是否手机横屏」取不同列数时使用：手机横屏至少给 [min] 列，否则沿用用户设置。 */
fun landscapeColumns(userColumns: Int, min: Int, max: Int = 5): Int =
    userColumns.coerceAtLeast(min).coerceAtMost(max)
