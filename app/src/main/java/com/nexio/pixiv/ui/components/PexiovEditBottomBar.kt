package com.nexio.pixiv.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.material.NexioGlassStyle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.glass.BarFill
import com.haooz.softglass.glass.BrightLargeTone
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.applySoftGlass
import com.haooz.softglass.shape.ContinuousCapsule
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import kotlin.math.roundToInt

/*
 * 多选编辑底栏（移植 MGAide 的 `MgEditBottomBarContainer` + `MgEditBottomBarAction`，
 * 外观入乡随俗改用本程序的 Nexio 底栏）。
 *
 * - 宿主在主界面底栏槽位（[EditBarHost] 由收藏页上报显隐与动作）：与主页底栏同层、同采样
 *   `contentBackdrop`，材质与主页底栏完全同源，也不会被列表卡片盖住；
 * - 胶囊绘制与 NexioUI `BottomBar` 同源：液态档直接用 [LiquidGlassBottomBar]（隐藏选中滑块）；
 *   其余档走同一 `NexioGlassStyle` + `BarFill` + `BrightLargeTone` + `melt` + `blur` +
 *   `applySoftGlass`，高度恒为 [BottomBarHeight]；
 * - 竖屏胶囊 84% 宽居中（与主页底栏同一宽度）；横屏套 [ScaledByDensity] 0.78，
 *   视觉高度 = 底栏横屏高度（`BottomBarHeight × 0.78`），胶囊按「项数 × 96dp 设计宽」收缩；
 * - 按压反馈为图标下沉回弹（无阴影 / 无指示胶囊），每个条目各自独立响应点击（[EditBarActionItem]）；
 * - 进出场与 MGAide 同一套参数，并与主页底栏退场（[dockFadeBlur] 反向）联动：
 *   几何 400ms [DockMotionEasing]，模糊 150ms 线性（进场延迟 100ms），
 *   退场落回自身高度下方并缩到 0.72、淡出。
 */

/** 竖屏胶囊宽度沿用主页底栏的 84%（与 [PexiovBottomBar] 同一视觉宽度）。 */
private const val EditBarPillWidthFraction = 0.84f

/** 编辑底栏的一个动作条目（纯展示信息，点击由 [EditBarHost.onAction] 按索引实时分发）。 */
@Immutable
data class EditBarAction(
    val label: String,
    val icon: ImageVector,
    val enabled: Boolean = true,
)

/**
 * 编辑底栏宿主状态：页面（如收藏页）持有并上报显隐 / 动作，主界面底栏槽位读取并绘制。
 * 用状态对象而不是回调，避免编辑态切换牵动整棵主页重组。
 *
 * ⚠️ [onAction] 刻意用普通 var 在页面每次重组时直接覆盖为最新闭包：
 * 点击时实时读取，绝不缓存旧选中集 / 旧动作（把回调塞进 `EditBarAction` 会被
 * `@Immutable` 或 `remember` 缓存成进入编辑态那一刻的陈旧状态，导致点按静默失效）。
 */
@Stable
class EditBarHost {
    var visible by mutableStateOf(false)
    var actions by mutableStateOf<List<EditBarAction>>(emptyList())
    var onAction: (Int) -> Unit = {}
}

/** 记住一个编辑底栏宿主（挂在主界面，传给需要的分页）。 */
@Composable
fun rememberEditBarHost(): EditBarHost = remember { EditBarHost() }

/** 编辑底栏条目：竖屏图标在上、文字在下；横屏图标在左、文字在右（与 Nexio 底栏页签同一摆法）。 */
@Composable
private fun EditBarActionIcon(action: EditBarAction) {
    Icon(
        imageVector = action.icon,
        contentDescription = action.label,
        tint = NexioTheme.colorScheme.onSurfaceContainer.copy(alpha = if (action.enabled) 0.8f else 0.4f),
        modifier = Modifier.size(24.dp),
    )
}

@Composable
private fun EditBarActionLabel(action: EditBarAction) {
    NexioText(
        text = action.label,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        color = NexioTheme.colorScheme.onSurfaceContainer.copy(alpha = if (action.enabled) 0.8f else 0.4f),
        maxLines = 1,
    )
}

/**
 * 多选编辑态悬浮玻璃底栏（[visible] 驱动进出场）。挂在主界面底栏槽位，与主页底栏共用
 * `contentBackdrop` 采样层，材质与层级都和主页底栏一致；按压反馈为图标下沉回弹：
 * - 液态档：复用 [LiquidGlassBottomBar]（隐藏选中滑块），条目仍由 [EditBarActionItem] 各自点击；
 * - 其余档：NexioUI `BottomBar` 同款玻璃胶囊绘制（`melt` + `applySoftGlass`）。
 *
 * ⚠️ 调用方必须**常驻**组合（显隐交给 [visible]）：退场动画跑完才移出绘制，
 * 写成 `if (visible) PexiovEditBottomBar(...)` 会让退场动画来不及播。
 *
 * @param visible 是否显示编辑底栏
 * @param actions 动作条目（由 [EditBarHost] 上报）
 * @param onAction 点击分发（由 [EditBarHost.onAction] 提供，实时读取最新闭包）
 * @param backdrop 主界面内容采样背板（与主页底栏同一个 `contentBackdrop`）
 * @param modifier 外层定位（调用方 align 到底部居中即可；底部导航条避让与下沿间隙已含在内部）
 */
@Composable
fun PexiovEditBottomBar(
    visible: Boolean,
    actions: List<EditBarAction>,
    onAction: (Int) -> Unit,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
) {
    val transition = updateTransition(targetState = visible, label = "editBottomBar")
    // 几何进度（位移 + 缩放 + 淡出）：400ms 弹簧曲线；0 = 完全显示，1 = 完全退场。
    val exit by transition.animateFloat(
        transitionSpec = { tween(durationMillis = 400, easing = DockMotionEasing) },
        label = "editBottomBarGeometry",
    ) { shown -> if (shown) 0f else 1f }
    // 模糊浓度：退场立即起糊；进场延迟 100ms 再从糊到清（等底栏先落位）。
    val blur by transition.animateFloat(
        transitionSpec = {
            tween(
                durationMillis = 150,
                delayMillis = if (targetState) 100 else 0,
                easing = LinearEasing,
            )
        },
        label = "editBottomBarBlur",
    ) { shown -> if (shown) 0f else 1f }
    // 退场跑完才移出绘制，避免动画中途内容消失
    if (exit >= 0.999f || actions.isEmpty()) return

    val landscape = rememberIsPhoneLandscape()
    val gap = if (landscape) LandscapeBarBottomGap else BottomBarBottomGap
    val navBar = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val density = LocalDensity.current
    // 上升 / 下降行程：自身视觉高度 + 下沿间隙 + 导航条，从完全在屏幕外升到位。
    val visualHeight = if (landscape) BottomBarHeight * LandscapeContentScale else BottomBarHeight
    val risePx = with(density) { (visualHeight + gap + navBar).toPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            // ⚠️ 位移用 layout 阶段 offset，不叠在离屏层里；模糊 / 缩放 / 淡出交给 dockFadeBlur
            // （与主页底栏退场同一套实现，带光晕不裁边）
            .offset { IntOffset(0, (risePx * exit).roundToInt()) }
            .dockFadeBlur(
                progress = { exit },
                blurPx = { DockBlurRadiusPx * blur },
                scale = { 1f - (1f - DockExitScale) * exit },
                originY = 1f,
            )
            .padding(bottom = navBar + gap),
        contentAlignment = Alignment.Center,
    ) {
        if (landscape) {
            // 横屏：与横屏底栏同款 ScaledByDensity(0.78)，胶囊定宽 = 项数 × 横屏页签宽，
            // 位置也和横屏导航胶囊一致——贴左下角（同 LandscapeBarHorizontalPadding）
            Box(
                modifier = Modifier.fillMaxWidth().padding(start = LandscapeBarHorizontalPadding),
                contentAlignment = Alignment.BottomStart,
            ) {
                ScaledByDensity(scale = LandscapeContentScale) {
                    EditBarPill(
                        backdrop = backdrop,
                        actions = actions,
                        onAction = onAction,
                        landscape = true,
                        modifier = Modifier
                            .width(LandscapeTabWidth * actions.size)
                            .height(BottomBarHeight),
                    )
                }
            }
        } else {
            // 竖屏：沿用主页底栏 84% 宽度居中，各条目均分
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                EditBarPill(
                    backdrop = backdrop,
                    actions = actions,
                    onAction = onAction,
                    landscape = false,
                    modifier = Modifier
                        .width(maxWidth * EditBarPillWidthFraction)
                        .height(BottomBarHeight),
                )
            }
        }
    }
}

/**
 * 编辑底栏的玻璃胶囊本体：材质与 [PexiovBottomBar] 同源，条目各自可点（[EditBarActionItem]）。
 * - 液态档：直接复用 [LiquidGlassBottomBar]（隐藏选中滑块）；
 * - 其余档：NexioUI `BottomBar` 同款胶囊绘制（`melt` + `applySoftGlass`），
 *   胶囊本身不做按压缩放 / 玻璃高光，按压反馈只由条目自身的图标下沉回弹承担。
 */
@Composable
private fun EditBarPill(
    backdrop: GlassBackdrop,
    actions: List<EditBarAction>,
    onAction: (Int) -> Unit,
    landscape: Boolean,
    modifier: Modifier,
) {
    if (AppMaterialSettings.isLiquidTier()) {
        LiquidGlassBottomBar(
            selectedTabIndex = { 0 },
            onTabSelected = {},
            backdrop = backdrop,
            tabsCount = actions.size,
            modifier = modifier,
            barHeight = BottomBarHeight,
            sliderHeight = BottomBarHeight - 8.dp,
            showSlider = false,
        ) {
            actions.forEachIndexed { index, action ->
                EditBarActionItem(
                    action = action,
                    index = index,
                    onAction = onAction,
                    landscape = landscape,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        return
    }
    val isLight = !NexioTheme.isDark
    val glassOn = AppMaterialSettings.glassEffectsEnabled()
    val glassBlur = AppMaterialSettings.glassBlurDp()
    val staticStyle = remember(isLight) {
        AppMaterialSettings.chromeGlassStyle(
            base = NexioGlassStyle,
            isDark = !isLight,
            fill = BarFill,
            tone = BrightLargeTone,
        )
    }
    val effects: GlassEffectScope.() -> Unit = remember(glassBlur, glassOn, staticStyle) {
        {
            if (glassOn) {
                blur(glassBlur.dp.toPx(), TileMode.Mirror)
                padding = 0f
                runtimeShaderEffect(
                    key = "PexiovEditBarGlass",
                    shaderString = SOFT_GLASS_LIVE_SHADER,
                    uniformShaderName = "content",
                ) {
                    applySoftGlass(style = staticStyle, width = size.width, height = size.height)
                }
            }
        }
    }
    val capsuleColor = if (isLight) {
        Color(0xFFFAFAFA).copy(alpha = AppMaterialSettings.solidSurfaceAlpha(0.5f))
    } else {
        Color(0xFF242424).copy(alpha = AppMaterialSettings.solidSurfaceAlpha(0.6f))
    }
    val surface: DrawScope.() -> Unit = remember(capsuleColor) { { drawRect(capsuleColor) } }
    val capsuleShape: () -> Shape = remember { { ContinuousCapsule() } }
    Box(
        modifier = modifier.drawBackdrop(
            backdrop = backdrop,
            shape = capsuleShape,
            effects = effects,
            onDrawSurface = if (glassOn) null else surface,
            // 与 NexioUI BottomBar 一致：底栏控件参与玻璃融球
            melt = glassOn,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            actions.forEachIndexed { index, action ->
                EditBarActionItem(
                    action = action,
                    index = index,
                    onAction = onAction,
                    landscape = landscape,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * 编辑底栏的单个动作条目：独立 `clickable` 响应点按（每项自己的 [MutableInteractionSource]），
 * 按压反馈为图标下沉回弹（不做任何阴影 / 指示胶囊）。
 */
@Composable
private fun EditBarActionItem(
    action: EditBarAction,
    index: Int,
    onAction: (Int) -> Unit,
    landscape: Boolean,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && action.enabled) 0.84f else 1f,
        animationSpec = spring(dampingRatio = 0.42f, stiffness = 680f),
        label = "editBarActionPress",
    )
    Box(
        modifier = modifier
            .fillMaxHeight()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = action.enabled,
                role = Role.Button,
                onClick = { onAction(index) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        val pressGraphics = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationY = (1f - scale) * 10.dp.toPx()
        }
        if (landscape) {
            Row(
                modifier = pressGraphics,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                EditBarActionIcon(action)
                EditBarActionLabel(action)
            }
        } else {
            Column(
                modifier = pressGraphics,
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                EditBarActionIcon(action)
                EditBarActionLabel(action)
            }
        }
    }
}
