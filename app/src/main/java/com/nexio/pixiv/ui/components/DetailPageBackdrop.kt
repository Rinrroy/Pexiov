package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.overlaydialog.LocalOverlayDialogBackdrop
import com.haooz.nexioui.scrolledge.LocalScrollEdgeState
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBarDefaults
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topbarmaterial.LocalTopBarMaterial
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.nexio.pixiv.ui.glass.AppMaterialSettings

/**
 * 二级页采样层（与 Nexio `DocumentPageScaffold` 同构）。
 *
 * 页面底色就是主题 surface，没有壁纸也没有动效背景；采样层**只包页面内容**一份：
 * - 顶栏 / 圆钮 / 下拉 / 弹窗等玻璃控件一律画在采样层之外，采这层内容，才不会采到自己；
 * - 页内卡片走 NexioUI 实色 Card（与 Nexio 无壁纸时一致），不再自绘透明玻璃；
 * - 无材质档不挂采样层。
 *
 * 采样层录制判据（[rememberDocumentMustRecord]）与上游一致：只在折叠位移、内容滚动、过滚动
 * 或调用方 [recordKey] 变化时重录一帧，静止时不录，转场与预测性返回手势期间不会被整屏 blit 拖慢。
 *
 * @param recordKey 采样层结构指纹；变化时补录一帧（列表增删、弹层开关等）。
 * @param extraMustRecord 额外的补录判据，绘制期求值；可读取高频 State（翻页、图片加载等），
 *   不会把订阅范围扩大到组合阶段。
 * @param content 页面内容；收到 [SharedScrollBehavior] 与 [GlassBackdrop]，列表须用
 *   `scrollEdge(state, scrollBehavior)` 接入，顶栏材质与渐进模糊才由它驱动。
 *   **层内控件不得采这层**（会把录制层画进它自己 → RenderNode 无限递归闪退），
 *   页内的分段控件 / 搜索框等玻璃 chrome 一律放 [headerOverlay]。
 * @param headerOverlay 标题下方的固定头部（Nexio `DocumentPageScaffold.headerOverlay` 同款）：
 *   画在采样层之外、顶栏之下，随滚动折叠，采内容层。
 * @param headerBlur 固定头部下的渐进模糊带（Nexio `DocumentPageScaffold` 的 `ProgressiveBlurTopBar` 槽位）：
 *   画在内容采样层之上、[headerOverlay] 控件之下，只糊下方内容、不盖头部控件。
 * @param overlay 顶栏等浮层，画在内容之上，采同一层内容。
 */
@Composable
fun DetailPageBackdrop(
    modifier: Modifier = Modifier,
    recordKey: Any? = null,
    extraMustRecord: (() -> Boolean)? = null,
    content: @Composable BoxScope.(scrollBehavior: SharedScrollBehavior, backdrop: GlassBackdrop) -> Unit,
    headerOverlay: (@Composable ColumnScope.(scrollBehavior: SharedScrollBehavior, backdrop: GlassBackdrop) -> Unit)? = null,
    headerBlur: (@Composable BoxScope.(scrollBehavior: SharedScrollBehavior, backdrop: GlassBackdrop) -> Unit)? = null,
    /** overlay 槽是否渲染折叠顶栏；false 时 headerOverlay 直接顶到状态栏、不随滚动折叠。 */
    overlayTopBar: Boolean = true,
    /** 内容采样层录制分辨率比例（只有玻璃控件采样它，1 以下省采样层绘制面积；上屏内容不受影响）。 */
    contentBackdropScale: Float = 1f,
    overlay: @Composable BoxScope.(scrollBehavior: SharedScrollBehavior, backdrop: GlassBackdrop) -> Unit,
) {
    val contentBackdrop = rememberLayerBackdrop(recordScale = contentBackdropScale)
    val scrollBehavior = com.haooz.nexioui.topappbar.rememberSharedScrollBehavior()
    val noneTier = AppMaterialSettings.isNoneTier()
    val mustRecord = rememberDocumentMustRecord(scrollBehavior, extraMustRecord)
    // 全页唯一顶栏材质实例：顶栏按钮、headerOverlay 分段控件、页内搜索框都读它，同帧显隐。
    val topBarMaterial = rememberTopBarMaterialState(scrollBehavior)

    // 二级页自己的弹层采样层：根部的 LocalOverlayDialogBackdrop 指向主页采样层，
    // 不覆盖的话搜索筛选 / 弹窗会去采被盖住的主页旧帧，玻璃出现残影、错位与透出。
    CompositionLocalProvider(
        LocalOverlayDialogBackdrop provides contentBackdrop,
        LocalTopBarMaterial provides topBarMaterial,
    ) {
        Box(modifier = modifier.fillMaxSize()) {
            // 采样层在页底色之前（与主页/Nexio 同款）：layerBackdrop 只录它内层的内容，
            // 页底色必须包在录制层里，否则顶栏 / 玻璃控件采到的透明处发黑。
            Box(
                modifier = if (noneTier) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.fillMaxSize().layerBackdrop(contentBackdrop, recordKey = recordKey, mustRecord = mustRecord)
                },
            ) {
                Box(modifier = Modifier.fillMaxSize().background(NexioTheme.colorScheme.surface)) {
                    CompositionLocalProvider(LocalScrollEdgeState provides scrollBehavior.edge) {
                        content(scrollBehavior, contentBackdrop)
                    }
                }
            }
            // 头部渐进模糊带：在内容采样层之上、headerOverlay 控件之下（DocumentPageScaffold 同款）
            if (headerBlur != null) {
                headerBlur(scrollBehavior, contentBackdrop)
            }
            // 固定头部：层外，顶栏之下，随滚动折叠（PageHeaderContent 同款）
            if (headerOverlay != null) {
                val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                val showTopBar = overlayTopBar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            // 没有折叠顶栏的页面（如搜索页）：头部直接顶到状态栏，不参与折叠
                            if (showTopBar) {
                                Modifier
                                    .padding(top = statusBar + CollapsibleTopAppBarDefaults.CollapsedHeight)
                                    .collapsibleTopInset(scrollBehavior)
                            } else {
                                Modifier.padding(top = statusBar)
                            },
                        ),
                ) {
                    headerOverlay(scrollBehavior, contentBackdrop)
                }
            }
            overlay(scrollBehavior, contentBackdrop)
        }
    }
}

/**
 * 二级页采样层的录制判据（移植自 Nexio `DocumentPageScaffold.docMustRecord`）：
 * 折叠位移、滚动位移、过滚动或 [extraMustRecord] 任一变化才重录；闭包自带上一帧比较，
 * 绘制期求值不触发重组。
 */
@Composable
fun rememberDocumentMustRecord(
    scrollBehavior: SharedScrollBehavior,
    extraMustRecord: (() -> Boolean)? = null,
): () -> Boolean {
    val latestKey = rememberUpdatedState(scrollBehavior)
    val latestExtra = rememberUpdatedState(extraMustRecord)
    return remember(scrollBehavior) {
        var lastHeightOffset = Float.NaN
        var lastScrolled = Float.NaN
        var lastOverScroll = Float.NaN
        {
            val edge = latestKey.value.edge
            val heightOffset = latestKey.value.state.heightOffset
            val scrolled = edge.scrolledPx
            val overScroll = edge.overScrollPx
            val moved = heightOffset != lastHeightOffset ||
                scrolled != lastScrolled ||
                overScroll != lastOverScroll
            lastHeightOffset = heightOffset
            lastScrolled = scrolled
            lastOverScroll = overScroll
            // 始终求值，保持补录判据内部的上一帧状态同步，避免滚动结束时多补录一帧。
            val extra = latestExtra.value?.invoke() == true
            moved || extra
        }
    }
}

/**
 * 渐进模糊顶栏高度（与 Nexio `DocumentPageScaffold` 同口径）：
 * 有状态栏 = 折叠高 + 12dp + 状态栏；无状态栏（虚拟屏）交给库默认。
 */
@Composable
fun documentTopBarBlurHeight(): Dp {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return if (statusBar > 0.dp) {
        CollapsibleTopAppBarDefaults.CollapsedHeight + 12.dp + statusBar
    } else {
        Dp.Unspecified
    }
}
