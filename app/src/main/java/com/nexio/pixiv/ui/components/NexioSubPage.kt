package com.nexio.pixiv.ui.components

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.navstack.LocalContentFrozen
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.nexioui.topbarmaterial.LocalTopBarMaterial
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.LocalGlassInTransit
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t

/**
 * 二级页统一骨架：DetailPageBackdrop + 渐进模糊顶栏 + 折叠标题栏。
 *
 * 与画师主页、详情页同构：内容录进采样层，玻璃控件画在采样层外采它，
 * 顶栏材质与模糊由 [SharedScrollBehavior] 驱动。新页面一律套这一层，别自绘顶栏。
 *
 * @param content 页面内容：拿 [SharedScrollBehavior] 接 `scrollEdge` / `collapsibleTopInset`，
 *   拿 [GlassBackdrop] 给页内玻璃控件 / 下拉弹层采样；整页只有这一份顶层采样源，页内不要再新建。
 *   第三参数是顶栏重录指纹。
 * @param endAction 顶栏右侧的玻璃控件，采传入的 [GlassBackdrop]。
 */
@Composable
fun NexioSubPage(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    recordKey: Any? = null,
    endAction: (@Composable BoxScope.(backdrop: GlassBackdrop, backdropAlpha: Float, shadowAlpha: Float) -> Unit)? = null,
    headerOverlay: (@Composable ColumnScope.(SharedScrollBehavior, GlassBackdrop) -> Unit)? = null,
    /** 悬浮回顶按钮在底部浮层之上的额外留白；底部有固定输入 / 编辑面板的页面应调大。 */
    backToTopBottomPadding: Dp = 76.dp,
    /** 底部浮层（例如提交按钮）：画在采样层之外，同样拿得到页面的 [GlassBackdrop]。 */
    bottomOverlay: (@Composable BoxScope.(scrollBehavior: SharedScrollBehavior, backdrop: GlassBackdrop) -> Unit)? = null,
    content: @Composable (scrollBehavior: SharedScrollBehavior, backdrop: GlassBackdrop, resample: Int) -> Unit,
) {
    val inTransit = LocalContentFrozen.current
    val epoch = remember { mutableIntStateOf(0) }
    // 首次显示、转场落定和从下一级返回时，内容层和顶栏用同一份新坐标补采一次。
    // 平移过程中保持原采样，避免跟随动画逐帧重建模糊层。
    if (!inTransit && LocalPageVisible.current) {
        ResampleOnChange(epoch)
    }
    CompositionLocalProvider(LocalGlassInTransit provides inTransit) {
        val resampleEpoch = epoch.intValue
        DetailPageBackdrop(
            modifier = modifier,
            recordKey = recordKey to resampleEpoch,
            backToTopBottomPadding = backToTopBottomPadding,
            headerOverlay = headerOverlay,
            // 顶栏与渐进模糊放在固定头部槽位：头部有额外控件时糊带按标准加高，且始终压在玻璃控件之下。
            headerBlur = { sb, backdrop ->
                val material = checkNotNull(LocalTopBarMaterial.current)
                val scrollToTop = LocalScrollToTopController.current
                ProgressiveBlurTopBar(
                    backdrop = backdrop,
                    height = documentTopBarBlurHeight(headerOverlay = headerOverlay != null),
                    tintIntensity = 0.8f,
                    resampleKey = resampleEpoch,
                    sampleTrack = {
                        backdrop.contentVersion + sb.state.heightOffset + sb.edge.scrolledPx + sb.edge.overScrollPx
                    },
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    CollapsibleTopAppBar(
                        title = title,
                        largeTitle = title,
                        showLargeTitle = true,
                        titleModifier = Modifier.padding(horizontal = 56.dp),
                        scrollBehavior = sb,
                        materialState = material,
                        onBarClick = { scrollToTop?.scrollToTop() },
                        onBarClickLabel = t(R.string.back_top),
                        startAction = { backdropAlpha, shadowAlpha ->
                            IconButton(
                                onClick = onBack,
                                backdrop = backdrop,
                                icon = NexioIcons.ChevronBackward,
                                contentDescription = t(R.string.back),
                                performHapticFeedback = false,
                                iconSize = 25.dp,
                                iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
                                backdropAlpha = backdropAlpha,
                                shadowAlpha = shadowAlpha,
                            )
                        },
                        endAction = if (endAction == null) {
                            null
                        } else {
                            { backdropAlpha, shadowAlpha ->
                                endAction(backdrop, backdropAlpha, shadowAlpha)
                            }
                        },
                    )
                }
            },
            content = { sb, pageBackdrop ->
                content(sb, pageBackdrop, resampleEpoch)
            },
            overlay = { sb, backdrop ->
                bottomOverlay?.invoke(this, sb, backdrop)
            },
        )
    }
}
