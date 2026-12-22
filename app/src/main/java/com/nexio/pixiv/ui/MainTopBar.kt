package com.nexio.pixiv.ui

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
    /** 采样轨道（侧栏展开/形变进度）：morph 过程中糊层逐帧重绘，跟手重采样。 */
    sampleTrack: () -> Float,
    onSearch: () -> Unit,
    showActions: Boolean,
    /**
     * 紧凑顶栏（推荐 / 动态）：不展开大标题，始终 52dp 小标题。
     * 分段切换贴在顶栏下方 8dp 的位置，滚动时不随折叠滑动，一直留在顶部。
     */
    compactBar: Boolean = false,
) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // 糊带只盖顶栏本身再加 8dp 淡出段：分段胶囊就贴在顶栏下方 8dp，
    // 带子再高就会把胶囊一起糊进去，看上去像顶栏里多了一层发虚的切换重影。
    // 折叠页折叠后、紧凑页始终，顶栏都是 52dp（CollapsedHeight）。
    val topBarHeight = statusBar + CollapsibleTopAppBarDefaults.CollapsedHeight + 8.dp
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
        // 侧栏形态变化时内容横移：在 draw 阶段跟手重采样
        sampleTrack = sampleTrack,
    ) {
        CollapsibleTopAppBar(
            title = title,
            largeTitle = title,
            // false → 高度锁在 52dp 折叠态、小标题常显，大标题不再随滚动收起
            showLargeTitle = !compactBar,
            // 大屏横屏：标题区避让左侧栏，中轴线跟随右侧内容区（展开/收缩/折叠上顶自动过渡）
            modifier = if (isTablet) {
                Modifier.fillMaxWidth().then(tabletNavRailStartPadding())
            } else {
                Modifier
            },
            scrollBehavior = scrollBehavior,
            materialState = topBarMaterial,
            endAction = { backdropAlpha, shadowAlpha ->
                // 刷新改走推荐页下拉刷新，顶栏不再放刷新按钮
                if (showActions) {
                    IconButton(
                        onClick = onSearch,
                        backdrop = contentBackdrop,
                        icon = NexioIcons.Basic.Search,
                        contentDescription = "搜索",
                        backdropAlpha = backdropAlpha,
                        shadowAlpha = shadowAlpha,
                    )
                }
            },
        )
    }
}
