package com.nexio.pixiv.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Search
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.Close
import com.haooz.nexioui.icon.extended.Settings
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.CollapsibleTopAppBarDefaults
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topbarmaterial.TopBarMaterialState
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.EditBarHost
import com.nexio.pixiv.ui.components.EditSelectAllIcon
import com.nexio.pixiv.ui.components.TopBarEditIconButton
import com.nexio.pixiv.ui.components.rememberPexiovWindowForm
import com.nexio.pixiv.ui.components.tabletNavRailStartPadding

/**
 * 主页顶栏：渐进模糊层包着折叠标题栏（Nexio 同款结构）。
 * 模糊层与遮罩共用同一材质 alpha（rememberTopBarMaterialState）：
 * 列表在顶部时 alpha=0，不出现模糊；滚动过阈值后材质弹簧才把它带出来。
 * 单独抽成 composable：读 alpha 的重组只发生在顶栏这一层，不波及整页。
 *
 * 页面分段控件（推荐 / 排行 / 动态的切换胶囊）是各页列表的首项，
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
    /** 「我的」页：把设置入口放到标题右侧 end action 槽位（传 null 时走搜索按钮逻辑）。 */
    onSettings: (() -> Unit)? = null,
    /** 手机横屏：右上角不再放搜索按钮（搜索改由底栏右下角圆钮承担，参考 MGAide 口径）。 */
    hideSearchAction: Boolean = false,
    /** 当前页多选编辑态：取消放左上角、全选放右上角，页面内容与顶栏其他按钮不变。 */
    editBar: EditBarHost? = null,
    ranking: RankingViewModel? = null,
    rankingPanel: RankingPanel? = null,
    onRankingPanel: (RankingPanel?) -> Unit = {},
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
        val editingHost = editBar?.takeIf { it.visible }
        val controls = ranking.takeIf { editingHost == null }
        val filterControls = controls?.takeIf { it.featured == null }
        val collapsed by remember(scrollBehavior) { derivedStateOf { scrollBehavior.state.collapsedFraction >= 0.45f } }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // 大屏横屏：标题区避让左侧栏，中轴线跟随右侧内容区
                .then(if (isTablet && windowForm.isWideUi) Modifier.then(tabletNavRailStartPadding()) else Modifier),
        ) {
            CollapsibleTopAppBar(
                title = controls?.compactTitle() ?: title,
                titleModifier = if (controls != null) Modifier.padding(horizontal = 18.dp) else Modifier,
                titleTrailing = if (filterControls != null) {
                    { Icon(NexioIcons.ChevronForward, null, Modifier.size(14.dp).rotate(90f), tint = NexioTheme.colorScheme.onSurface) }
                } else null,
                onTitleClick = if (filterControls != null && collapsed) ({ onRankingPanel(rankingFilterPanel(filterControls.featured)) }) else null,
                largeTitle = title,
                showLargeTitle = true,
                modifier = Modifier.fillMaxWidth(),
                scrollBehavior = scrollBehavior,
                materialState = topBarMaterial,
                startAction = if (editingHost != null) {
                    { backdropAlpha, shadowAlpha ->
                        TopBarEditIconButton(
                            icon = NexioIcons.Close,
                            contentDescription = t(R.string.cancel),
                            onClick = editingHost.onCancel,
                            backdrop = contentBackdrop,
                            enabled = !editingHost.busy,
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    }
                } else null,
                endAction = { backdropAlpha, shadowAlpha ->
                    // 刷新改走推荐页下拉刷新，顶栏不再放刷新按钮
                    if (editingHost != null) {
                        TopBarEditIconButton(
                            icon = EditSelectAllIcon,
                            contentDescription = t(if (editingHost.allSelected) "取消全选" else "全选"),
                            onClick = editingHost.onToggleAll,
                            backdrop = contentBackdrop,
                            enabled = !editingHost.busy,
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    } else if (onSettings != null) {
                        IconButton(
                            onClick = onSettings,
                            backdrop = contentBackdrop,
                            icon = NexioIcons.Settings,
                            contentDescription = t(R.string.settings),
                            iconSize = 26.dp,
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    } else if (showActions && !hideSearchAction) {
                        IconButton(
                            onClick = onSearch,
                            backdrop = contentBackdrop,
                            icon = NexioIcons.Basic.Search,
                            contentDescription = "搜索",
                            iconSize = 26.dp,
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    }
                },
            )
            if (filterControls != null && !collapsed) {
                RankingTitleAction(
                    viewModel = filterControls,
                    modifier = Modifier.align(Alignment.BottomEnd)
                        .padding(start = 136.dp, end = 20.dp)
                        .graphicsLayer { alpha = (1f - scrollBehavior.state.collapsedFraction * 2.5f).coerceIn(0f, 1f) },
                    onOpen = onRankingPanel,
                )
            }
        }
        if (ranking != null) {
            RankingSheets(ranking, rankingPanel, contentBackdrop) { onRankingPanel(null) }
        }
    }
}
