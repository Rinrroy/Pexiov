package com.nexio.pixiv.ui.components

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick as onSemanticsClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.dropdown.GlassDragPressScale
import com.haooz.nexioui.interaction.InteractiveHighlight
import com.haooz.nexioui.interaction.ProvideGlassPressLight
import com.haooz.nexioui.material.NexioGlassStyle
import com.haooz.nexioui.pressfeedback.DefaultSinkScale
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.GlassEnvironment
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.glass.BarFill
import com.haooz.softglass.glass.BrightLargeTone
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.applySoftGlass
import com.haooz.softglass.melt.glassTransform
import com.haooz.softglass.platform.isRenderEffectSupported
import com.haooz.softglass.shape.ContinuousCapsule
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import kotlin.math.abs
import kotlin.math.sign
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/*
 * 多选编辑底栏：直接移植 NexioSchedule「切换课表」页底栏（SwitchScheduleScreen.bottomBar）
 * 的入场动画、拖拽滑选与玻璃胶囊样式，再把 Pexiov 的多选动作（收藏 / 下载 / 取消收藏）接进来。
 *
 * - 进场 320ms FastOutSlowIn：整条胶囊从 0.6 放大到 1 并淡入；
 * - 退场 300ms FastOutSlowIn：反向缩回 0.6 并淡出；
 * - 离屏模糊：进场从 8dp 清到 0（300ms），退场从 0 糊到 12dp（300ms）；
 * - 胶囊宽按动作数 × 18% 可用宽度（上限 100%）、高 56dp，底部留白走 max(导航条 inset + 2dp, 22dp)；
 * - 玻璃材质 / 莫奈取色 / 按压高光 / 左右拖拽回弹 / 滑选命中全部同 SwitchScheduleScreen。
 */

private const val EDIT_BAR_GLASS_KEY = "PexiovEditBarGlass"

/** 每个动作固定占可用宽度的 18%，胶囊宽度按动作数累计（4 个 = 72%）。 */
private const val EditBarItemWidthFraction = 0.18f

/** 胶囊水平内边距：既是内容留白，也是滑选格子换算的左缘。 */
private val EditBarHPadding = 7.dp

/** 编辑底栏的一个动作条目（纯展示信息，点击由 [EditBarHost.onAction] 按索引实时分发）。 */
@Immutable
data class EditBarAction(
    val label: String,
    val icon: ImageVector,
    val enabled: Boolean = true,
    val busy: Boolean = false,
    val tint: Color = Color.Unspecified,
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
    /** 顶栏编辑态：全选状态 / 是否处理中 / 取消与全选回调（由当前页实时覆盖）。 */
    var allSelected by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var onCancel: () -> Unit = {}
    var onToggleAll: () -> Unit = {}
}

/** 记住一个编辑底栏宿主（挂在主界面，传给需要的分页）。 */
@Composable
fun rememberEditBarHost(): EditBarHost = remember { EditBarHost() }

/** 底栏滑动选择的单项登记：松手时要执行的动作 + 是否可用（同 SwitchScheduleScreen）。 */
private class EditBarItemEntry(val index: Int) {
    var enabled = true
    var action: (() -> Unit)? = null
}

/** 底栏滑动选择状态：按下即命中 → 逐帧改命中 → 松手执行；点按 = 滑动距离为 0 的滑选。 */
private class EditBarDragSelectState {
    private val entries = mutableMapOf<Int, EditBarItemEntry>()
    var selected by mutableStateOf<EditBarItemEntry?>(null)
        private set

    val itemCount: Int get() = entries.size
    fun register(index: Int, entry: EditBarItemEntry) {
        entries[index] = entry
    }
    fun unregister(index: Int, entry: EditBarItemEntry) {
        if (entries[index] === entry) entries.remove(index)
        if (selected === entry) selected = null
    }
    fun hitTest(index: Int): EditBarItemEntry? {
        val hit = entries[index]?.takeIf { it.enabled }
        selected = hit
        return hit
    }
    fun clear() {
        selected = null
    }
}

/**
 * 多选编辑态悬浮玻璃底栏（显隐驱动进出场）。直接复刻 NexioSchedule 切换课表底栏：
 * 入口 0.6→1 放大淡入 + 8dp→0 离屏模糊，退场反向 0.6 缩小淡出 + 0→12dp 模糊；
 * 胶囊材质 / 莫奈取色 / 按压高光 / 拖拽滑选与回弹均与课程表一致。
 *
 * ⚠️ 调用方必须**常驻**组合（显隐交给 [visible]）：退场动画跑完才移出绘制。
 */
@Composable
fun PexiovEditBottomBar(
    visible: Boolean,
    actions: List<EditBarAction>,
    onAction: (Int) -> Unit,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = ExitTransition.None,
        modifier = modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
        label = "PexiovEditBottomBar",
    ) {
        val transition = transition
        val appear = transition.animateFloat(
            transitionSpec = {
                if (targetState == EnterExitState.Visible) {
                    tween(durationMillis = 320, easing = FastOutSlowInEasing)
                } else {
                    tween(durationMillis = 300, easing = FastOutSlowInEasing)
                }
            },
            label = "EditBarAppear",
        ) { if (it == EnterExitState.Visible) 1f else 0f }
        val bottomBarBlur = remember { Animatable(8f) }
        LaunchedEffect(visible) {
            bottomBarBlur.animateTo(
                targetValue = if (visible) 0f else 12f,
                animationSpec = tween(
                    durationMillis = 300,
                    easing = FastOutSlowInEasing,
                ),
            )
        }
        val density = LocalDensity.current
        PexiovGlassActionBar(
            actions = actions,
            onAction = onAction,
            backdrop = backdrop,
            modifier = Modifier
                .graphicsLayer {
                    val r = bottomBarBlur.value
                    val blurRadiusPx = if (r > 0.01f) r * density.density else 0f
                    renderEffect = if (blurRadiusPx > 0f && isRenderEffectSupported()) {
                        BlurEffect(null, blurRadiusPx, blurRadiusPx, TileMode.Clamp)
                    } else null
                }
                .glassTransform {
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    val p = appear.value
                    scaleX = 0.6f + 0.4f * p
                    scaleY = 0.6f + 0.4f * p
                    alpha = p
                    clip = false
                },
        )
    }
}

/**
 * 首页多选编辑底栏 / 详情页底栏共用的玻璃胶囊操作栏：
 * 每个动作固定占 18% 可用宽度、高 56dp，材质与莫奈取色、按压高光、左右拖拽回弹和滑选命中全部一致。
 *
 * @param actions 动作条目
 * @param onAction 点击分发
 * @param onLongClick 可选的长按分发（按下不动触发，触发后松手不再执行点击）
 * @param backdrop 内容采样背板
 */
@Composable
fun PexiovGlassActionBar(
    actions: List<EditBarAction>,
    onAction: (Int) -> Unit,
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    onLongClick: ((Int) -> Unit)? = null,
    showLabels: Boolean = true,
) {
    // 滑选状态（MorphDropdownMenu 同款单一状态）
    val dragSelect = remember { EditBarDragSelectState() }
    val currentOnLongClick by rememberUpdatedState(onLongClick)

    // 胶囊底色：莫奈取色下跟随 surfaceContainer（与首页底栏、教务导入胶囊同一套）；
    // 非莫奈保持原硬编码（亮 #FFFFFF/0.6、暗 #121212/0.54）；无材质档实色
    val containerColor = if (NexioTheme.isDynamicColor) {
        NexioTheme.colorScheme.surfaceContainer
            .copy(alpha = AppMaterialSettings.solidSurfaceAlpha(if (NexioTheme.isDark) 0.54f else 0.6f))
    } else if (!NexioTheme.isDark) {
        Color(0xFFFFFFFF).copy(alpha = AppMaterialSettings.solidSurfaceAlpha(0.6f))
    } else {
        Color(0xFF121212).copy(alpha = AppMaterialSettings.solidSurfaceAlpha(0.54f))
    }

    // 柔光玻璃：材质、档位、调色全由材质层给出；模糊走档位值，无材质档整体关。
    // effects / shape / onDrawSurface 按引用比较，lambda 每帧新建会每帧重录采样层。
    val bottomBarGlassBlur = AppMaterialSettings.glassBlurDp()
    val bottomBarGlassOn = AppMaterialSettings.glassEffectsEnabled()
    val bottomBarGlassStyle = AppMaterialSettings.chromeGlassStyle(
        base = NexioGlassStyle,
        isDark = NexioTheme.isDark,
        // 底部胶囊是「贴底 bar」类玻璃：走 BarFill + 大控件材质。
        fill = BarFill,
        tone = BrightLargeTone,
    )
    val bottomBarShapeBlock: () -> Shape = remember { { ContinuousCapsule() } }
    val bottomBarEffects: GlassEffectScope.() -> Unit =
        remember(bottomBarGlassBlur, bottomBarGlassOn, bottomBarGlassStyle) {
            {
                if (bottomBarGlassOn) {
                    blur(bottomBarGlassBlur.dp.toPx())
                    runtimeShaderEffect(
                        key = EDIT_BAR_GLASS_KEY,
                        shaderString = SOFT_GLASS_LIVE_SHADER,
                        uniformShaderName = "content",
                    ) {
                        applySoftGlass(
                            style = bottomBarGlassStyle,
                            width = size.width,
                            height = size.height,
                        )
                    }
                }
            }
        }
    val bottomBarOnDrawSurface: DrawScope.() -> Unit = remember(containerColor) {
        { drawRect(containerColor) }
    }

    // 按压高光：整条胶囊按哪亮哪。触发挂整条胶囊；下面的总手势会消费事件，
    // 但 gestureModifier 是 observeConsumed=true 的纯视觉观察者，照常跟手。
    val bottomBarScope = rememberCoroutineScope()
    val interactiveHighlight = remember(bottomBarScope) {
        InteractiveHighlight(
            animationScope = bottomBarScope,
            isDark = { GlassEnvironment.isDark },
            useGlassLight = { AppMaterialSettings.glassEffectsEnabled() },
        )
    }
    // 左右跟手推移的累计位移(px) —— 与主页底栏 LiquidBottomTabs 的 offsetAnimation 同角色
    val barDragOffset = remember { Animatable(0f) }
    val hapticFeedback = LocalHapticFeedback.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(modifier)
            // 底部间距与首页底栏 / 教务导入胶囊同一套算法
            .padding(top = 28.dp, bottom = bottomFloatingPadding()),
        contentAlignment = Alignment.Center,
    ) {
        ProvideGlassPressLight(interactiveHighlight) {
            // 外面多套的动画 Box：整条胶囊作为它的内容被整体包住
            Box(
                modifier = Modifier
                    .fillMaxWidth((EditBarItemWidthFraction * actions.size).coerceAtMost(1f))
                    .height(56.dp)
                    // 与主页底栏同一套形变：按压微放大，左右滑按栏宽归一化后
                    // EaseOut 压到 ±4dp。放在 drawBackdrop 之前 = 包住材质、高光与条目一起动。
                    .glassTransform {
                        val fraction =
                            (barDragOffset.value / size.width).coerceIn(-1f, 1f)
                        translationX = 4f.dp.toPx() * fraction.sign *
                            EaseOut.transform(abs(fraction))
                        val press = interactiveHighlight.pressProgress
                        val s = 1f + GlassDragPressScale * press
                        scaleX = s
                        scaleY = s
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = bottomBarShapeBlock,
                        effects = bottomBarEffects,
                        // 柔光自己画玻璃色与方向光；无材质档不跑 shader，必须留容器色
                        onDrawSurface = if (bottomBarGlassOn) null else bottomBarOnDrawSurface,
                        // 底栏关闭融球：不参与相邻玻璃的融合轮廓
                        melt = false,
                    )
                    // 高光画在材质之上、条目之下，且被 drawBackdrop 的 clipPath 裁进胶囊外形
                    .then(interactiveHighlight.modifier)
                    .then(interactiveHighlight.gestureModifier)
                    // 底栏唯一手势：滑动选择 + 左右跟手推移 + 松手回弹。单一状态：按下即
                    // 命中，点按 = 滑动距离为 0 的滑选，故条目上不再有自己的手势。
                    .pointerInput(bottomBarScope, currentOnLongClick != null) {
                        val touchSlop = viewConfiguration.touchSlop
                        val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                        awaitEachGesture {
                            val contentLeft = EditBarHPadding.toPx()
                            val cellWidth = (
                                (size.width - contentLeft * 2f) /
                                    dragSelect.itemCount.coerceAtLeast(1)
                                ).coerceAtLeast(1f)
                            fun hitAt(x: Float) = dragSelect.hitTest(
                                ((x - contentLeft) / cellWidth).toInt(),
                            )
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val downTime = SystemClock.uptimeMillis()
                            var lastHit = hitAt(down.position.x)
                            var lastX = down.position.x
                            var dragging = false
                            var longPressed = false
                            while (true) {
                                val event: PointerEvent? = if (
                                    currentOnLongClick != null && !dragging && !longPressed
                                ) {
                                    val remaining =
                                        longPressTimeout - (SystemClock.uptimeMillis() - downTime)
                                    if (remaining > 0) {
                                        withTimeoutOrNull(remaining) {
                                            awaitPointerEvent(PointerEventPass.Main)
                                        }
                                    } else {
                                        null
                                    }
                                } else {
                                    awaitPointerEvent(PointerEventPass.Main)
                                }
                                if (event == null) {
                                    val hit = dragSelect.selected
                                    dragSelect.clear()
                                    longPressed = true
                                    if (hit != null) currentOnLongClick?.invoke(hit.index)
                                    continue
                                }
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) {
                                    val hit = dragSelect.selected
                                    dragSelect.clear()
                                    bottomBarScope.launch {
                                        barDragOffset.animateTo(
                                            0f,
                                            spring(1f, 300f, 0.5f),
                                        )
                                    }
                                    if (!longPressed) hit?.action?.invoke()
                                    break
                                }
                                if (!longPressed && !dragging && abs(
                                        change.position.x - down.position.x,
                                    ) > touchSlop
                                ) {
                                    dragging = true
                                }
                                if (!longPressed && dragging) {
                                    val target = barDragOffset.value +
                                        change.position.x - lastX
                                    bottomBarScope.launch {
                                        barDragOffset.snapTo(target)
                                    }
                                }
                                lastX = change.position.x
                                if (!longPressed) {
                                    val hit = hitAt(change.position.x)
                                    if (hit != null && hit !== lastHit) {
                                        hapticFeedback.performHapticFeedback(
                                            HapticFeedbackType.TextHandleMove,
                                        )
                                    }
                                    lastHit = hit
                                }
                                change.consume()
                            }
                        }
                    }
                    .padding(horizontal = EditBarHPadding, vertical = 3.5.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    actions.forEachIndexed { index, action ->
                        EditBarActionItem(
                            action = action,
                            index = index,
                            state = dragSelect,
                            onAction = onAction,
                            showLabels = showLabels,
                        )
                    }
                }
            }
        }
    }
}

/** 编辑底栏的单个动作条目：直接复刻 SwitchScheduleScreen.BottomBarItem 的按压与排版样式。 */
@Composable
private fun RowScope.EditBarActionItem(
    action: EditBarAction,
    index: Int,
    state: EditBarDragSelectState,
    onAction: (Int) -> Unit,
    showLabels: Boolean,
) {
    val entry = remember(index) { EditBarItemEntry(index) }
    DisposableEffect(state, entry, index) {
        state.register(index, entry)
        onDispose { state.unregister(index, entry) }
    }
    // 每次重组刷新，拿不到最新 onClick / enabled 的话会执行旧闭包
    SideEffect {
        entry.action = { onAction(index) }
        entry.enabled = action.enabled
    }
    // 命中即按压：点按与滑选是同一条路径，pressAlpha 的弹簧负责进出过渡
    val isPressed = state.selected === entry
    val pressAlpha by animateFloatAsState(
        targetValue = if (isPressed) 1f else 0f,
        animationSpec = tween(150),
        label = "pressAlpha",
    )
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) DefaultSinkScale else 1f,
        animationSpec = tween(150),
        label = "pressScale",
    )
    val pressTint = if (NexioTheme.isDark) Color.White else Color.Black
    val pressTintAlpha = if (NexioTheme.isDark) 0.1f else 0.06f
    val layoutDirection = LocalLayoutDirection.current
    Column(
        modifier = Modifier
            // 条目自己不挂手势（见 EditBarDragSelectState）：点按与滑选统一由胶囊上的
            // 总手势处理，这里只补无障碍语义。semantics onClick 不产生手势、不抢事件。
            .semantics {
                role = Role.Button
                onSemanticsClick(label = action.label) {
                    if (action.enabled) onAction(index)
                    true
                }
            }
            .drawWithContent {
                if (pressAlpha > 0f) {
                    val extraWidth = 3.dp.toPx()
                    val overlayWidth = size.width + extraWidth * 2
                    val overlayHeight = size.height
                    val capsule = ContinuousCapsule()
                    val outline = capsule.createOutline(
                        Size(overlayWidth, overlayHeight),
                        layoutDirection,
                        this,
                    )
                    val path = Path().apply {
                        when (outline) {
                            is Outline.Generic -> addPath(outline.path)
                            is Outline.Rounded -> addRoundRect(outline.roundRect)
                            is Outline.Rectangle -> addRect(outline.rect)
                        }
                    }
                    val centerX = size.width / 2f + extraWidth
                    val centerY = size.height / 2f
                    path.transform(
                        androidx.compose.ui.graphics.Matrix().apply {
                            translate(-extraWidth, 0f)
                            translate(centerX, centerY)
                            scale(pressScale, pressScale, 0f)
                            translate(-centerX, -centerY)
                        },
                    )
                    drawPath(
                        path = path,
                        color = pressTint.copy(alpha = pressTintAlpha * pressAlpha),
                    )
                }
                drawContent()
            }
            .clip(ContinuousCapsule())
            .fillMaxHeight()
            .weight(1f),
        verticalArrangement = if (showLabels) {
            Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
        } else {
            Arrangement.Center
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val defaultContent = if (action.enabled) {
            NexioTheme.colorScheme.onSurface
        } else {
            NexioTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        }
        val iconTint = if (action.tint != Color.Unspecified) action.tint else defaultContent
        if (action.busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                size = 22.dp,
            )
        } else {
            Icon(
                imageVector = action.icon,
                contentDescription = action.label,
                tint = iconTint,
                modifier = Modifier.size(24.dp),
            )
        }
        if (showLabels) {
            NexioText(
                text = action.label,
                fontSize = 11.sp,
                color = defaultContent,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
}
