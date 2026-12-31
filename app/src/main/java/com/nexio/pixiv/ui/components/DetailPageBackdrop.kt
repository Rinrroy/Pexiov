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
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
 * 采样层录制判据（[rememberDocumentMustRecord]）：只在顶栏高度、折叠位移、内容滚动、过滚动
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
    /** 悬浮回顶按钮在底部浮层之上的额外留白；底部有固定输入 / 编辑面板的页面应调大。 */
    backToTopBottomPadding: Dp = 76.dp,
    overlay: @Composable BoxScope.(scrollBehavior: SharedScrollBehavior, backdrop: GlassBackdrop) -> Unit,
) {
    val contentBackdrop = rememberLayerBackdrop()
    val scrollBehavior = com.haooz.nexioui.topappbar.rememberSharedScrollBehavior()
    val noneTier = AppMaterialSettings.isNoneTier()
    val mustRecord = rememberDocumentMustRecord(scrollBehavior, extraMustRecord)
    // 全页唯一顶栏材质实例：顶栏按钮、headerOverlay 分段控件、页内搜索框都读它，同帧显隐。
    val topBarMaterial = rememberTopBarMaterialState(scrollBehavior)
    // 页面级回顶控制器：内容层经 scrollEdge 接线的滚动容器自动登记，顶栏点击时触发。
    val scrollToTop = remember { ScrollToTopController() }
    val topDoubleTapAreaHeight = rememberTopDoubleTapAreaHeight()

    // 二级页自己的弹层采样层：根部的 LocalOverlayDialogBackdrop 指向主页采样层，
    // 不覆盖的话搜索筛选 / 弹窗会去采被盖住的主页旧帧，玻璃出现残影、错位与透出。
    CompositionLocalProvider(
        LocalOverlayDialogBackdrop provides contentBackdrop,
        LocalTopBarMaterial provides topBarMaterial,
        LocalScrollToTopController provides scrollToTop,
    ) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .topAreaDoubleTapToTop(scrollToTop, topDoubleTapAreaHeight),
        ) {
            // Box 最后测量 matchParentSize 子项，让顶栏先写入 currentHeightPx。
            // 内容仍然最先绘制，首次录制时可直接使用正确的展开高度。
            Box(
                modifier = if (noneTier) {
                    Modifier.matchParentSize()
                } else {
                    Modifier.matchParentSize().layerBackdrop(contentBackdrop, recordKey = recordKey, mustRecord = mustRecord)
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
                val topInset = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
                val showTopBar = overlayTopBar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            // 没有折叠顶栏的页面（如搜索页）：头部直接顶到状态栏，不参与折叠
                            if (showTopBar) {
                                Modifier
                                    .padding(top = topInset + CollapsibleTopAppBarDefaults.CollapsedHeight)
                                    .collapsibleTopInset(scrollBehavior)
                            } else {
                                Modifier.padding(top = topInset)
                            },
                        ),
                ) {
                    headerOverlay(scrollBehavior, contentBackdrop)
                }
            }
            overlay(scrollBehavior, contentBackdrop)
            BackToTopButton(
                controller = scrollToTop,
                backdrop = contentBackdrop,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = bottomFloatingPadding() + backToTopBottomPadding),
            )
        }
    }
}

/**
 * 二级页采样层的录制判据（移植自 Nexio `DocumentPageScaffold.docMustRecord`）：
 * 顶栏实测高度、折叠位移、滚动位移、过滚动或 [extraMustRecord] 任一变化才重录；闭包自带上一帧比较，
 * 绘制期求值不触发重组。
 */
@Composable
fun rememberDocumentMustRecord(
    scrollBehavior: SharedScrollBehavior,
    extraMustRecord: (() -> Boolean)? = null,
): () -> Boolean {
    val latestExtra = rememberUpdatedState(extraMustRecord)
    return remember(scrollBehavior) {
        var lastBarHeight = Float.NaN
        var lastHeightOffset = Float.NaN
        var lastScrolled = Float.NaN
        var lastOverScroll = Float.NaN
        {
            val edge = scrollBehavior.edge
            val barHeight = scrollBehavior.currentHeightPx
            val heightOffset = scrollBehavior.state.heightOffset
            val scrolled = edge.scrolledPx
            val overScroll = edge.overScrollPx
            val moved = barHeight != lastBarHeight ||
                heightOffset != lastHeightOffset ||
                scrolled != lastScrolled ||
                overScroll != lastOverScroll
            lastBarHeight = barHeight
            lastHeightOffset = heightOffset
            lastScrolled = scrolled
            lastOverScroll = overScroll
            // 始终求值，保持补录判据内部的上一帧状态同步，避免滚动结束时多补录一帧。
            val extra = latestExtra.value?.invoke() == true
            moved || extra
        }
    }
}

/** 顶部糊带基准高度（不含系统栏 inset，Nexio `DocumentPageScaffold` 同款）。 */
private val PageBlurBaseHeight: Dp = 72.dp

/** 存在头部组件（搜索框、分段控件等）时，顶部糊带的额外高度（Nexio `DocumentPageScaffold` 同款）。 */
val HeaderComponentBlurExtra: Dp = 72.dp

/**
 * 渐进模糊顶栏高度（与 Nexio `DocumentPageScaffold` 同口径）：
 * - 有固定头部组件（搜索框、分段控件）：基准 72dp + 额外 72dp + 顶部 inset；
 * - 普通二级页：折叠高 + 30dp + 顶部 inset（与主界面顶栏同一可视高度，COUI 分支由库再收 8dp）；
 *   无 inset（虚拟屏）交给库默认。
 * 顶部 inset 取 systemBars 顶边，全屏为状态栏、分屏/自由窗口为窗口顶部 inset。
 */
@Composable
fun documentTopBarBlurHeight(headerOverlay: Boolean = false): Dp {
    val topInset = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    return when {
        headerOverlay -> PageBlurBaseHeight + HeaderComponentBlurExtra + topInset
        topInset > 0.dp -> CollapsibleTopAppBarDefaults.CollapsedHeight + 30.dp + topInset
        else -> Dp.Unspecified
    }
}
