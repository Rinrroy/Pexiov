package com.nexio.pixiv.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Search
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.CollapsibleTopAppBarDefaults
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topbarmaterial.TopBarMaterialState
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.rememberPexiovWindowForm
import com.nexio.pixiv.ui.components.tabletNavRailStartPadding

/**
 * 主页顶栏：渐进模糊层包着折叠标题栏（Nexio 同款结构）。
 * 模糊层与遮罩共用同一材质 alpha（rememberTopBarMaterialState）：
 * 列表在顶部时 alpha=0，不出现模糊；滚动过阈值后材质弹簧才把它带出来。
 * 单独抽成 composable：读 alpha 的重组只发生在顶栏这一层，不波及整页。
 *
 * 页面分段控件（推荐 / 排行 / 动态 / 星标的切换胶囊）是各页列表的首项，
 * 不在顶栏里：随列表一起滚动、滚出屏幕上缘，顶栏只负责标题和搜索钮。
 */
@Composable
internal fun MainTopBar(
    title: String,
    isTablet: Boolean,
    scrollBehavior: SharedScrollBehavior,
    topBarMaterial: TopBarMaterialState,
    contentBackdrop: GlassBackdrop,
    resampleEpoch: Int,
    /** 采样轨道（侧栏展开 / 形变进度）：morph 过程中糊层逐帧重绘，跟手重采样。 */
    sampleTrack: () -> Float,
    onSearch: () -> Unit,
    showActions: Boolean,
    /** 手机横屏：右上角不再放搜索按钮（搜索改由底栏右下角圆钮承担，参考 MGAide 口径）。 */
    hideSearchAction: Boolean = false,
) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // 实时窗口形态：手机横屏不算平板，标题区不让位侧栏（PexiovNavigationRail.kt 的避让判据同源）
    val windowForm = rememberPexiovWindowForm()
    // 糊带盖住「折叠标题栏」再加 8dp 淡出段。
    val topBarHeight = statusBar + CollapsibleTopAppBarDefaults.CollapsedHeight + 8.dp
    // COUI 样式的渐变模糊高度固定 96dp：糊带太矮（只剩 52dp 标题栏）时顶部模糊会弱到看不见，
    // 按「顶栏 + 一行分段」的高度兜底，模糊才和以前带分段时一致；多出来的高度在渐变末尾只剩很弱的过渡，
    // 不会糊住列表正文。真渐进模糊样式下按顶栏实际高度即可。
    val blurHeight = if (com.nexio.pixiv.ui.glass.AppMaterialSettings.progressiveBlurUseFake()) {
        statusBar + CollapsibleTopAppBarDefaults.CollapsedHeight + MainHeaderMetrics.SingleRowHeight + 8.dp
    } else {
        topBarHeight
    }
    ProgressiveBlurTopBar(
        backdrop = contentBackdrop,
        height = blurHeight,
        tintIntensity = 0.2f,
        // 顶栏折叠/展开过程中采样内容在变，按滚动状态补录，模糊才不会停在旧帧
        resampleKey = resampleEpoch,
        // 侧栏形态变化时内容横移：在 draw 阶段跟手重采样
        sampleTrack = sampleTrack,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 大屏横屏：标题区避让左侧栏，中轴线跟随右侧内容区
                .then(if (isTablet && windowForm.isWideUi) Modifier.then(tabletNavRailStartPadding()) else Modifier),
        ) {
            CollapsibleTopAppBar(
                title = title,
                largeTitle = title,
                modifier = Modifier.fillMaxWidth(),
                scrollBehavior = scrollBehavior,
                materialState = topBarMaterial,
                endAction = { backdropAlpha, shadowAlpha ->
                    // 刷新改走推荐页下拉刷新，顶栏不再放刷新按钮
                    if (showActions && !hideSearchAction) {
                        IconButton(
                            onClick = onSearch,
                            backdrop = contentBackdrop,
                            icon = NexioIcons.Basic.Search,
                            contentDescription = t(R.string.search),
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    }
                },
            )
        }
    }
}
