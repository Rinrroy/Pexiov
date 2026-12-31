package com.nexio.pixiv.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Search
import com.haooz.nexioui.icon.extended.Close
import com.haooz.nexioui.icon.extended.Settings
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.CollapsibleTopAppBarDefaults
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topbarmaterial.TopBarMaterialState
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.EditBarHost
import com.nexio.pixiv.ui.components.EditSelectAllIcon
import com.nexio.pixiv.ui.components.TopBarEditIconButton
import com.nexio.pixiv.ui.components.rememberPexiovWindowForm
import com.nexio.pixiv.ui.components.tabletNavRailStartPadding
import com.nexio.pixiv.ui.screens.rankingTitleAlpha

/**
 * 主页顶栏：渐进模糊层包着折叠标题栏（Nexio 同款结构）。
 * 模糊层与遮罩共用同一材质 alpha（rememberTopBarMaterialState）：
 * 列表在顶部时 alpha=0，不出现模糊；滚动过阈值后材质弹簧才把它带出来。
 * 单独抽成 composable：读 alpha 的重组只发生在顶栏这一层，不波及整页。
 *
 * 各页主分段随首项滚出屏幕，排行和动态的二级胶囊由 PinnedHomeFilters 吸附在顶栏下方。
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
    /** 点击顶栏整条区域：当前页滚回顶部（标题自身 onTitleClick 与左右按钮优先响应）。 */
    onScrollToTop: () -> Unit,
    showActions: Boolean,
    rankingActive: Boolean,
    /** 「我的」页：把设置入口放到标题右侧 end action 槽位（传 null 时走搜索按钮逻辑）。 */
    onSettings: (() -> Unit)? = null,
    /** 手机横屏：右上角不再放搜索按钮（搜索改由底栏右下角圆钮承担，参考 MGAide 口径）。 */
    hideSearchAction: Boolean = false,
    /** 当前页多选编辑态：取消放左上角、全选放右上角，页面内容与顶栏其他按钮不变。 */
    editBar: EditBarHost? = null,
) {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val windowForm = rememberPexiovWindowForm()
    val blurHeight = statusBar + CollapsibleTopAppBarDefaults.CollapsedHeight + 30.dp
    ProgressiveBlurTopBar(
        backdrop = contentBackdrop,
        height = blurHeight,
        tintIntensity = 0.8f,
        resampleKey = resampleEpoch,
        sampleTrack = sampleTrack,
    ) {
        val editingHost = editBar?.takeIf { it.visible }
        val fadeForRanking = rankingActive && editingHost == null
        val density = LocalDensity.current
        val replaced by remember(fadeForRanking, scrollBehavior, density) {
            derivedStateOf { fadeForRanking && density.rankingTitleAlpha(scrollBehavior.edge.scrolledPx) == 0f }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // 大屏横屏：标题区避让左侧栏，中轴线跟随右侧内容区
                .then(if (isTablet && windowForm.isWideUi) Modifier.tabletNavRailStartPadding() else Modifier),
        ) {
            CollapsibleTopAppBar(
                title = if (replaced) "" else title,
                largeTitle = title,
                showLargeTitle = true,
                modifier = Modifier.fillMaxWidth().graphicsLayer {
                    if (fadeForRanking) alpha = rankingTitleAlpha(scrollBehavior.edge.scrolledPx)
                },
                scrollBehavior = scrollBehavior,
                materialState = topBarMaterial,
                barClickEnabled = AppSettings.topBarScrollToTop,
                onBarClick = onScrollToTop,
                onBarClickLabel = t(R.string.back_top),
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
                            contentDescription = t(if (editingHost.allSelected) R.string.deselect_all else R.string.select_all),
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
                    } else if (showActions && !hideSearchAction && !replaced) {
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
        }
    }
}
