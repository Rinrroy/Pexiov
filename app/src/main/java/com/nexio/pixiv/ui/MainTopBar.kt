package com.nexio.pixiv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Search
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topbarmaterial.TopBarMaterialState
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.ui.components.tabletNavRailStartPadding

/**
 * 主页顶栏：渐进模糊层包着折叠标题栏（Nexio 同款结构）。
 * 模糊层与遮罩共用同一材质 alpha（rememberTopBarMaterialState）：
 * 列表在顶部时 alpha=0，不出现模糊；滚动过阈值后材质弹簧才把它带出来。
 * 单独抽成 composable：读 alpha 的重组只发生在顶栏这一层，不波及整页。
 */
@Composable
internal fun MainTopBar(
    title: String,
    isTablet: Boolean,
    scrollBehavior: SharedScrollBehavior,
    topBarMaterial: TopBarMaterialState,
    contentBackdrop: GlassBackdrop,
    resampleEpoch: Int,
    onSearch: () -> Unit,
    onRefresh: () -> Unit,
    showActions: Boolean,
) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topBarHeight = if (statusBar > 0.dp) 120.dp + statusBar else 160.dp
    // 真机走 RenderEffect 分支，模糊层透明度只认 blurAlpha（maskAlpha 只管渐变遮罩）。
    val blurAlpha = topBarMaterial.alpha()
    ProgressiveBlurTopBar(
        backdrop = contentBackdrop,
        height = topBarHeight,
        tintIntensity = 0.2f,
        blurAlpha = blurAlpha,
        maskAlpha = { blurAlpha },
        // 顶栏折叠/展开过程中采样内容在变，按滚动状态补录，模糊才不会停在旧帧
        resampleKey = resampleEpoch,
    ) {
        CollapsibleTopAppBar(
            title = title,
            largeTitle = title,
            // 大屏横屏：标题区避让左侧栏，中轴线跟随右侧内容区（展开/收缩/折叠上顶自动过渡）
            modifier = if (isTablet) {
                Modifier.fillMaxWidth().then(tabletNavRailStartPadding())
            } else {
                Modifier
            },
            scrollBehavior = scrollBehavior,
            materialState = topBarMaterial,
            endAction = { backdropAlpha, shadowAlpha ->
                if (showActions) {
                    androidx.compose.foundation.layout.Row(
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(20.dp),
                    ) {
                        IconButton(
                            onClick = onSearch,
                            backdrop = contentBackdrop,
                            icon = NexioIcons.Basic.Search,
                            contentDescription = "搜索",
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                        IconButton(
                            onClick = onRefresh,
                            backdrop = contentBackdrop,
                            icon = NexioIcons.Refresh,
                            contentDescription = "刷新",
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    }
                }
            },
        )
    }
}
