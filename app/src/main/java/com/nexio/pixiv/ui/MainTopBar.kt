package com.nexio.pixiv.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Search
import com.haooz.nexioui.icon.extended.Close
import com.haooz.nexioui.icon.extended.SelectAll
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.CollapsibleTopAppBarDefaults
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topbarmaterial.LocalTopBarMaterial
import com.haooz.nexioui.topbarmaterial.TopBarMaterialState
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.ui.components.rememberPexiovWindowForm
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
    /** 手机横屏：右上角不再放搜索按钮（搜索改由底栏右下角圆钮承担，参考 MGAide 口径）。 */
    hideSearchAction: Boolean = false,
    /**
     * 标题栏下方固定内容（主界面 4 个分段控件）。
     * 画在标题栏组件内、内容采样层之外，直接采 [contentBackdrop]，与顶栏按钮 / 底栏 / 侧栏同源。
     */
    headerContent: (@Composable (backdrop: GlassBackdrop) -> Unit)? = null,
    /** 标题栏下方内容区总高（含上下间距）；[headerContent] 为 null 时传 0。 */
    headerHeight: Dp = 0.dp,
    /** 多选模式：右上角搜索换成全选、左上角加退出选择，标题显示已选数量 / 处理进度。 */
    bulkSelecting: Boolean = false,
    bulkTitle: String? = null,
    bulkBusy: Boolean = false,
    onBulkExit: () -> Unit = {},
    onBulkSelectAll: () -> Unit = {},
) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    // 实时窗口形态：手机横屏不算平板，标题区不让位侧栏（PexiovNavigationRail.kt 的避让判据同源）
    val windowForm = rememberPexiovWindowForm()
    // 多选态隐藏标题栏下方的分段区（与小米相册一致：只留已选数量 / 退出 / 全选）
    val showHeader = headerContent != null && !bulkSelecting
    val effectiveHeaderHeight = if (showHeader) headerHeight else 0.dp
    // 糊带盖住「折叠标题栏 + 标题栏下方分段控件区」再加 8dp 淡出段；
    // 展开的大标题多出来的高度不糊（那时内容还在标题栏下方，后面只有页底色）。
    val topBarHeight = statusBar + CollapsibleTopAppBarDefaults.CollapsedHeight + effectiveHeaderHeight + 8.dp
    ProgressiveBlurTopBar(
        backdrop = contentBackdrop,
        height = topBarHeight,
        tintIntensity = 0.2f,
        // 顶栏折叠/展开过程中采样内容在变，按滚动状态补录，模糊才不会停在旧帧
        resampleKey = resampleEpoch,
        // 侧栏形态变化时内容横移：在 draw 阶段跟手重采样
        sampleTrack = sampleTrack,
    ) {
        val barTitle = if (bulkSelecting && bulkTitle != null) bulkTitle else title
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // 大屏横屏：标题区与下方分段区一起避让左侧栏，中轴线跟随右侧内容区
                .then(if (isTablet && windowForm.isWideUi) Modifier.then(tabletNavRailStartPadding()) else Modifier),
        ) {
            CollapsibleTopAppBar(
                title = barTitle,
                largeTitle = barTitle,
                modifier = Modifier.fillMaxWidth(),
                scrollBehavior = scrollBehavior,
                materialState = topBarMaterial,
                startAction = if (!bulkSelecting) {
                    null
                } else {
                    { backdropAlpha, shadowAlpha ->
                        IconButton(
                            onClick = onBulkExit,
                            backdrop = contentBackdrop,
                            icon = NexioIcons.Close,
                            contentDescription = I18n.t("退出选择"),
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    }
                },
                endAction = { backdropAlpha, shadowAlpha ->
                    // 刷新改走推荐页下拉刷新，顶栏不再放刷新按钮
                    if (bulkSelecting) {
                        IconButton(
                            onClick = onBulkSelectAll,
                            backdrop = contentBackdrop,
                            icon = NexioIcons.SelectAll,
                            contentDescription = I18n.t("全选"),
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                            enabled = !bulkBusy,
                        )
                    } else if (showActions && !hideSearchAction) {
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
            if (showHeader && headerContent != null) {
                // CollapsibleTopAppBar 展开时自身已占满「折叠高度 + 大标题区高度」，
                // 分段区按 Column 顺序直接排在它后面，不能再叠 collapsibleTopInset（会重复加一遍展开量）。
                CompositionLocalProvider(LocalTopBarMaterial provides topBarMaterial) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .padding(
                                top = MainHeaderMetrics.TopPadding,
                                bottom = MainHeaderMetrics.BottomGap,
                            ),
                    ) {
                        headerContent(contentBackdrop)
                    }
                }
            }
        }
    }
}
