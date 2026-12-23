package com.nexio.pixiv.ui.morph

import androidx.activity.BackEventCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.haooz.nexioui.navigationback.LocalNexioPredictiveBackEnabled
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 一镜到底曲线（与 VibeMus / 课程表同源）。 */
private val OobeQuadraticOutEasing = androidx.compose.animation.core.Easing { f -> 1f - (1f - f) * (1f - f) }
private val OobeCubicOutEasing = androidx.compose.animation.core.Easing { f -> 1f - (1f - f) * (1f - f) * (1f - f) }
private val OobeQuartOutEasing = androidx.compose.animation.core.Easing { f ->
    val inverse = 1f - f
    1f - inverse * inverse * inverse * inverse
}
private val OobeFifthpowerOutEasing = androidx.compose.animation.core.Easing { f ->
    val inverse = 1f - f
    1f - inverse * inverse * inverse * inverse * inverse
}

/*
 * 「卡片 ⇄ 全屏」连贯形变引擎
 * （2026-11-11 从课程表 hyper_schedule 的 MorphTransition 一比一迁移）。
 *
 * 与旧实现（MorphAnimationUtils 里那条单进度 + `Modifier.clip`）的差别：
 * - 缩放/位移/裁切由三个独立进度驱动（animProgress / animTransY / scaleProgress），
 *   缩放可被预测性返回手势单独驱动、走完整行程；
 * - 裁切放进绘制阶段（[Modifier.morphClip]），不再用 `Modifier.clip` 每帧触发重测；
 * - 过渡态全程按屏幕物理圆角裁（页面像系统窗口一样圆角跟着屏幕走），只在落地那一小段
 *   收到源卡片圆角；展开到底用实测高度裁，避免窗口尺寸变化时切掉底部；
 * - 预测性返回的手势跟手（锚点锁、来向偏移、垂直阻尼）照搬课程表。
 */

/** 四角圆角（px）。分角存是为了将来支持四角不等的情形，当前四角相同。 */
data class ScreenCornerRadiiPx(
    val topLeft: Float = 0f,
    val topRight: Float = 0f,
    val bottomRight: Float = 0f,
    val bottomLeft: Float = 0f,
) {
    val maxRadius: Float get() = maxOf(topLeft, topRight, bottomRight, bottomLeft)

    fun scaled(scale: Float): ScreenCornerRadiiPx = ScreenCornerRadiiPx(
        topLeft * scale,
        topRight * scale,
        bottomRight * scale,
        bottomLeft * scale,
    )

    /** 给每个角设下限（px）：屏幕圆角读不到（返回 0）时兜底，过渡态不会变成硬直角。 */
    fun coerceAtLeast(minRadius: Float): ScreenCornerRadiiPx = ScreenCornerRadiiPx(
        maxOf(topLeft, minRadius),
        maxOf(topRight, minRadius),
        maxOf(bottomRight, minRadius),
        maxOf(bottomLeft, minRadius),
    )

    /** 每角插值：从 [startRadius] 变到该角自己的圆角。 */
    fun interpolateFrom(startRadius: Float, fraction: Float): ScreenCornerRadiiPx = ScreenCornerRadiiPx(
        startRadius + (topLeft - startRadius) * fraction,
        startRadius + (topRight - startRadius) * fraction,
        startRadius + (bottomRight - startRadius) * fraction,
        startRadius + (bottomLeft - startRadius) * fraction,
    )

    companion object {
        val Zero = ScreenCornerRadiiPx()

        fun uniform(radius: Float): ScreenCornerRadiiPx = ScreenCornerRadiiPx(radius, radius, radius, radius)
    }
}

/**
 * 裁切形状。四角相同时优先走 miuix 的 squircle 路径（[addSquircleRect]）：
 * 源卡片是 `Card(cornerRadius = 20.dp)`，画的是连续圆角而不是 RoundRect —— 同一个半径下
 * RoundRect 的角明显更圆更大，morph 层一盖上去卡片就"变圆角"了
 *（2026-11-11 用户反馈「点下去那一刻也会变大圆角」「收起后圆角对不上」）。
 * squircle 开关是全局设置，关掉时 addSquircleRect 自己回退成普通圆角矩形，与卡片同口径。
 */
internal fun ScreenCornerRadiiPx.toShape(@Suppress("UNUSED_PARAMETER") squircleEnabled: Boolean): Shape =
    FourCornerShape(this)

private data class FourCornerShape(val corners: ScreenCornerRadiiPx) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(
            RoundRect(
                rect = Rect(0f, 0f, size.width, size.height),
                topLeft = CornerRadius(corners.topLeft, corners.topLeft),
                topRight = CornerRadius(corners.topRight, corners.topRight),
                bottomRight = CornerRadius(corners.bottomRight, corners.bottomRight),
                bottomLeft = CornerRadius(corners.bottomLeft, corners.bottomLeft),
            ),
        )
}

/**
 * 预测返回滑到底时，页面缩到全屏的多少倍。
 *
 * 2026-11-14 用户口径：「推到画面到屏幕左半部分（画面的右侧边缘在中轴线上）就要停了」。
 * 按锚点模型反解：锚点在 -0.5W 时，页面右边缘落在 `-0.5W + 1.5W × s`，
 * 令它等于中轴线 0.5W ⇒ **s = 2/3**；左边缘来向对称成立（左边缘落在 1.5W × (1 - s)）。
 * 原来的 0.4 会把页面推到只剩左侧一条，比课程表远得多。
 */
private const val PREDICTIVE_BACK_SCALE = 2f / 3f

/** 预测返回缩放锚点的横向偏移（占屏宽比例），朝手指来向的反面偏。 */
private const val PREDICTIVE_ANCHOR_SHIFT = 1.0f

/** 展开时长：缩放与裁切同步 540ms，位移稍快 500ms。 */
private const val MORPH_OPEN_MILLIS = 540
private const val TRANS_OPEN_MILLIS = 500

/** 收起时长。 */
private const val MORPH_EXIT_MILLIS = 320
private const val TRANS_EXIT_MILLIS = 320

/** 手势取消回弹 / 提交时放开锚点锁的时长。 */
// 回弹时长：与媒体查看器图片退出取同一档（260ms），太短会显得"松手后猛一顿"
private const val GESTURE_SETTLE_MILLIS = 260
private const val GESTURE_RELEASE_MILLIS = 140

/**
 * 形变背景（整页冻结快照）的收缩比例。
 *
 * 照课程表最新版 `MORPH_BACKGROUND_SHRINK`：**下沉保留，只是不再缩放实时页面**——
 * 缩放的对象换成点击那一帧冻结下来的整页纹理，实时页面在形变期间干脆不画。
 */
internal const val MORPH_BACKGROUND_SHRINK = 0.9f

/** 一镜到底期间整页背景模糊半径（dp）：与 MGAide MorphPageBackdrop 的 5dp 同口径。 */
internal const val MORPH_BACKGROUND_BLUR_DP = 5f

/**
 * 形变浮层的展开放行闸门。
 *
 * 整页快照要等源卡片先隐藏、上一帧画完才能回读，所以浮层先按「起点卡态」上屏、动画挂起，
 * 宿主动画宿主在快照就绪后把它翻成 true（照课程表的 detailMorphStarted）。
 */
internal val LocalMorphPageStarted = staticCompositionLocalOf { true }

/** 卡片 → 全屏形变的一帧状态。 */
data class MorphAnimState(
    val bgAlpha: Float,
    val snapshotAlpha: Float,
    val contentAlpha: Float,
    val translationX: Float,
    val translationY: Float,
    /**
     * **纵向**缩放（同时是裁切高度、圆角补偿、跟手位移的推导基准）。
     *
     * 纵向和横向各有一个比：源卡片宽高比和内容窗格宽高比通常不一样（横屏窗格 915×750，
     * 专辑卡 409×409 正方形），只按横向比缩放会让页面的屏幕高度 = vh × 横向比 比卡片矮，
     * 起始矩形就对不上卡片 —— 底部空一截（"被顶上去"）并且卡片图被切掉（"裁剪"）。
     * 竖屏层很高，vh × 横向比 远大于卡片高，永远够高，所以这个坑只在横屏暴露。
     */
    val scale: Float,
    /** **横向**缩放。与 [scale] 分开，起始矩形才能两个方向都精确等于源卡片。 */
    val scaleX: Float = scale,
    val clipBottom: Float,
    val progress: Float,
    val gesture: Float,
    /** 缩放锚点横向比例（0.5 = 屏幕正中），直接喂给 `transformOrigin`。 */
    val anchorX: Float,
    /**
     * 圆角插值进度：0 = 收到源控件尺寸（圆角 = 源控件圆角），1 = 铺满
     * （圆角 = 屏幕物理圆角）。由缩放进度推导，圆角永远跟盒子大小成比例。
     */
    val cornerProgress: Float = 0f,
)

/**
 * 裁切形状。宽度取当次回调的 `size`，不在构造时捕获：折叠屏展开/分屏/横竖切换时宽度会变，
 * 捕获旧宽度会让裁切停在旧值（右侧被裁掉）。
 */
private class MorphTransitionClipShape(
    private val screenCornerRadiusPx: ScreenCornerRadiiPx,
    private val startCornerRadiusPx: Float,
    private val squircleEnabled: Boolean,
    private val animState: State<MorphAnimState>,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val s = animState.value
        // 圆角口径（2026-11-11 用户反馈「查看更多的圆角还是不对，应该一直都是下面那种圆角」）：
        // 圆角**跟着盒子大小线性插值** —— 收到源控件尺寸时正好等于源控件圆角
        // （我的收藏是 miuix Card 的 20dp squircle，搜索「查看更多」是 12dp 普通圆角矩形），
        // 铺满时等于屏幕物理圆角。不能像以前那样一进过渡态就锁死屏幕圆角：
        // 一个 44dp 高的「查看更多」条被套上 24dp 圆角就变成胶囊了，跟源控件明显对不上。
        // 只有铺满定格（不是过渡态）才是直角，屏幕四角本来就被物理圆角吃住。
        val radiusPx = if (s.progress >= 1f && s.gesture <= 0f) {
            ScreenCornerRadiiPx.Zero
        } else {
            // 屏幕物理圆角读不到（返回 0）时，插值会一路缩到 0 → 过渡态变成硬直角
            // （用户反馈「一镜到底的开始和返回没有圆角」）；至少保住源卡片的圆角。
            screenCornerRadiusPx.interpolateFrom(startCornerRadiusPx, s.cornerProgress)
                .coerceAtLeast(startCornerRadiusPx)
        }
        // 半径补偿：半径随图层一起缩放，除以缩放比还原成「屏幕上的视觉半径」。
        // 横纵比不等时取较小的那个，圆角宁可略大也不要先被吃掉。
        val compensate = 1f / minOf(s.scale, s.scaleX).coerceAtLeast(0.05f)
        // 展开到底时按实测高度裁：clipBottom 由传入视口高推导，窗口尺寸变化后可能小于实际高度
        val bottom = if (s.progress >= 1f && s.gesture <= 0f) size.height else s.clipBottom
        val corners = radiusPx.scaled(compensate)
        // 圆角归零：直接给矩形，宿主走「无裁切」快路径
        if (corners.maxRadius < 0.5f) {
            return Outline.Rectangle(Rect(0f, 0f, size.width, minOf(bottom, size.height)))
        }
        return corners.toShape(squircleEnabled).createOutline(
            Size(size.width, bottom),
            layoutDirection,
            density,
        )
    }
}

/** 形变控制器：宿主读 [state] / [clipShape] 画页面，用 [close] 播退出形变。 */
class MorphTransition internal constructor(
    val state: State<MorphAnimState>,
    val clipShape: Shape,
    /** 是否正在播进出形变；宿主据此隐藏原生 chrome。 */
    val animating: State<Boolean>,
    private val onClose: (onBeforeFinish: (() -> Unit)?) -> Unit,
) {
    /** 播放退出形变，结束后回调 [onBeforeFinish] 再走 onBack。无卡片边界时直接返回。 */
    fun close(onBeforeFinish: (() -> Unit)? = null) = onClose(onBeforeFinish)
}

/**
 * 记住一套「卡片 ⇄ 全屏」形变。
 *
 * @param cardLeft 源卡片左边缘（形变容器局部坐标 px）
 * @param cardTop 源卡片上边缘（同上）
 * @param cardWidth 源卡片宽；为 0 表示没有可交叉的卡片，不播形变
 * @param cardHeight 源卡片高
 * @param viewportWidth 形变容器宽（px）
 * @param viewportHeight 形变容器高（px）
 * @param screenCornerRadius 屏幕物理圆角（px）。过渡态全程按它裁（视觉半径恒定），
 *   落地前最后 [CORNER_LANDING_ZONE] 段才收到 [startCornerRadiusDp]
 * @param startCornerRadiusDp 源卡片圆角（dp），形变起点/落地点用它（与 miuix Card 同口径）
 * @param slideIn 低版本降级：从右滑入/滑出，不做形变
 * @param backEnabled 本页是否接管返回（播放界面浮在上层时要让出去）
 * @param gestureEnabled 是否允许预测性返回跟手（跟应用设置里的开关联动）
 * @param interceptBack 返回被拦截时调用（编辑态等）；返回 true 表示已处理、不关闭页面
 * @param openDelayMillis 展开前延迟，等首帧快照就绪
 * @param onBackStart 开始收起时立刻回调（宿主撤下层模糊）
 * @param onBack 收起动画播完后回调（宿主真正出栈）
 */
@Composable
fun rememberMorphTransition(
    cardLeft: Float,
    cardTop: Float,
    cardWidth: Float,
    cardHeight: Float,
    viewportWidth: Float,
    viewportHeight: Float,
    screenCornerRadius: Float,
    startCornerRadiusDp: Float = 20f,
    /** 源控件是不是连续圆角（miuix Card 的 squircle）；普通 `RoundedCornerShape` 传 false。 */
    startCornerSquircle: Boolean = true,
    slideIn: Boolean = false,
    backEnabled: Boolean = true,
    gestureEnabled: Boolean = true,
    /**
     * 本层（形变容器）在**窗口**里的 X 原点。
     *
     * `BackEventCompat.touchX` 是窗口坐标，而 [viewportWidth] / `gestureOriginX` 全是本层
     * 局部坐标 —— 左侧栏展开时本层原点不在 0（主壳 start = 左栏宽），不换算的话行程凭空多出
     * 一个左栏宽：手势启程就阻尼饱和（画面瞬缩到极限、闪到最左），往反方向拉时行程变小
     * （画面反而往回长），拉过窗格边缘后行程又变大（又推回去）。2026-11-15 用户反馈
     * 「通过一镜到底进入子页面后且左侧栏展开时，右侧的预测性返回手势会错乱」。
     */
    containerWindowX: Float = 0f,
    interceptBack: () -> Boolean = { false },
    openDelayMillis: Long = 12L,
    /** 展开闸门：false 时浮层停在上屏的「起点卡态」，等整页快照就绪再由宿主放行。 */
    morphStarted: Boolean = true,
    onBackStart: () -> Unit,
    onBack: () -> Unit,
): MorphTransition {
    val density = LocalDensity.current
    val hasCardBounds = !slideIn && cardWidth > 0f && cardHeight > 0f && viewportWidth > 0f

    val animProgress = remember { Animatable(0f) }
    val animTransY = remember { Animatable(0f) }
    val scaleProgress = remember { Animatable(0f) }
    // 手势进度：>0 表示预测性返回进行中
    val gestureBackProgress = remember { Animatable(0f) }
    // 手势起点的缩放位置：打开动画没播完就滑返回时从当前位置接着缩，避免先放大再缩
    var gestureScaleBase by remember { mutableFloatStateOf(1f) }
    // 锚点锁中心权重：1 = 位移强制 0。用 Animatable 而不是布尔，否则松手瞬间会闪到顶部
    val centerLock = remember { Animatable(0f) }
    var isGestureActive by remember { mutableStateOf(false) }
    // 回弹动画进行中。没有这个闸门时，「手势收尾自愈」的 snapshotFlow 会在回弹的每一帧
    // 再调一次 settleBack()，把 tween 从当前值重新起步 → 用户看到的「一顿一顿回去」
    var gestureSettling by remember { mutableStateOf(false) }
    // 本次关闭是否由手势提交触发：位移要走「屏幕中心 → 卡片中心」的直线
    var closeFromGesture by remember { mutableStateOf(false) }
    // 手势来向（BackEventCompat.EDGE_LEFT / EDGE_RIGHT / EDGE_NONE）
    var gestureEdge by remember { mutableIntStateOf(BackEventCompat.EDGE_NONE) }
    val animatingState = remember { mutableStateOf(false) }
    // 垂直跟手基准：progress 只归一化水平方向，纵向靠 touchY 差值
    var gestureBaseTouchY by remember { mutableFloatStateOf(Float.NaN) }
    var lastTouchY by remember { mutableFloatStateOf(Float.NaN) }
    // 水平行程起点：系统返回手势起于屏幕边缘，所以行程 = |当前触点 − 该侧边缘|（媒体查看器口径）
    var gestureOriginX by remember { mutableFloatStateOf(0f) }
    /**
     * 手势启程那一帧的平台进度。
     *
     * 平台的第一帧 progress 往往已经跳掉一截（几十毫秒的采样延迟），而触点行程还是 0。
     * 行程不可用时若直接拿 progress 当行程比，启程就会「瞬缩一截再跟手」
     *（2026-11-15 用户反馈「手势启程的时候画面就会闪现到最左侧」）。
     * 所以第一帧只登记不驱动，之后的无坐标回退也相对它归一化。
     */
    var gestureBaseProgress by remember { mutableFloatStateOf(0f) }
    /**
     * 「跟手行程比 ÷ 平台进度」的校准系数。
     *
     * 手指一抬，平台就把 touchX 抹成 0，只继续发「进度衰减」事件（这段衰减就是系统那条
     * 返回指示条的回收动画）。不校准的话，兜底路径会走「progress × 屏宽 → 阻尼」，
     * 而阻尼在 42% 屏宽就饱和了，这段衰减**完全传导不到缩放上**：
     * 逐帧量测过，页面会在极限位冻住约 190ms，等 onBackCancelled 到了才由我们自己的
     * tween 补完 —— 用户看到的就是「松手顿一下，才平滑走完后半程」。
     * 按校准系数等比换算后，页面会跟着系统回弹一起退回，空档消失。
     */
    var gestureProgressScale by remember { mutableFloatStateOf(Float.NaN) }

    val startCornerRadiusPx = startCornerRadiusDp * density.density
    val screenRadii = remember(screenCornerRadius) { ScreenCornerRadiiPx.uniform(screenCornerRadius) }
    // 只有源控件本身是连续圆角（miuix Card）才用 squircle 裁，否则落地那一帧会对不上
    val squircleEnabled = false

    val currentOnBackStart by rememberUpdatedState(onBackStart)
    val currentOnBack by rememberUpdatedState(onBack)
    val currentInterceptBack by rememberUpdatedState(interceptBack)
    // 本层窗口原点是实测值（首帧可能还没有），手势逐帧读最新值
    val currentContainerWindowX by rememberUpdatedState(containerWindowX)

    val scope = rememberCoroutineScope()

    /**
     * 手势取消 / 被拦截：回弹到「完整打开态」，并把锚点锁平滑放开。
     *
     * 三个进度都要拉回 1：以前只处理 scaleProgress，一旦展开动画在播到一半时被打断
     * （手势/重组抢走协程），页面就停在「半开的卡片」——缩放宽了、裁切高度和位移还停在
     * 半路，四周露出原位卡片（2026-11-11 用户反馈「专辑速听两个详情页还有搜索页的，
     * 底部能看到原本的卡片」）。
     */
    fun settleBack() {
        // 已经在回弹 / 正在收起：不要再起一条新的 tween（2026-11-14 用户反馈
        // 「中途断掉预测性返回，画面归位一顿一顿」根因之一）
        if (gestureSettling || animatingState.value) return
        isGestureActive = false
        gestureSettling = true
        scope.launch {
            try {
                // 起手不能再做 snapTo 冻结：那五次写入每个都要过一次 Animatable 的互斥锁，
                // 会把动画起点往后推一两帧 —— 正是"松手先停一下"的观感。
                // 残余手势写入已经由 driveGesture 的 gestureSettling 早退挡在门外，不需要它。
                coroutineScope {
                    // 曲线用 LinearOutSlowIn：`FastOutSlowInEasing` 的导数在 0 处为 0，
                    // 起步两三帧几乎不动（用户说的"顿一下"），之后才平滑走完后半程。
                    // LinearOutSlowIn 一上来就是可见速度、再平滑收尾，松手处无停顿。
                    launch { scaleProgress.animateTo(1f, tween(GESTURE_SETTLE_MILLIS, easing = LinearOutSlowInEasing)) }
                    launch { animProgress.animateTo(1f, tween(GESTURE_SETTLE_MILLIS, easing = LinearOutSlowInEasing)) }
                    launch { animTransY.animateTo(1f, tween(GESTURE_SETTLE_MILLIS, easing = LinearOutSlowInEasing)) }
                    launch { gestureBackProgress.animateTo(0f, tween(GESTURE_SETTLE_MILLIS, easing = LinearOutSlowInEasing)) }
                    launch { centerLock.animateTo(0f, tween(GESTURE_SETTLE_MILLIS, easing = LinearOutSlowInEasing)) }
                }
            } finally {
                // 回弹被新手势的 snapTo 抢走时 animateTo 会抛 CancellationException，
                // 闸门必须无条件放开，否则之后再也回弹不了
                gestureSettling = false
            }
        }
    }

    /** 播放退出形变；[onBeforeFinish] 在动画播完、[onBack] 之前调用。 */
    fun playClose(onBeforeFinish: (() -> Unit)?) {
        // 既没卡片几何、也不走滑入降级：没有可播的形变，直接回去
        if (!hasCardBounds && !slideIn) {
            onBeforeFinish?.invoke()
            currentOnBackStart()
            currentOnBack()
            return
        }
        if (animatingState.value) return
        animatingState.value = true
        isGestureActive = false
        closeFromGesture = gestureBackProgress.value > 0f
        currentOnBackStart()
        scope.launch {
            coroutineScope {
                if (hasCardBounds) {
                    // 缩放中心从屏幕中心平滑过渡回卡片锚点，形变位移随之接管
                    launch { gestureBackProgress.animateTo(0f, tween(GESTURE_RELEASE_MILLIS)) }
                    launch { centerLock.animateTo(0f, tween(GESTURE_RELEASE_MILLIS)) }
                    launch { scaleProgress.animateTo(0f, tween(MORPH_EXIT_MILLIS, easing = OobeCubicOutEasing)) }
                    launch { animProgress.animateTo(0f, tween(MORPH_EXIT_MILLIS, easing = OobeCubicOutEasing)) }
                    launch { animTransY.animateTo(0f, tween(TRANS_EXIT_MILLIS, easing = OobeQuadraticOutEasing)) }
                } else {
                    // 滑入降级：只走位移
                    launch { animProgress.animateTo(0f, tween(250, easing = FastOutSlowInEasing)) }
                }
            }
            onBeforeFinish?.invoke()
            currentOnBack()
        }
    }

    /**
     * 单帧手势驱动：水平行程驱动缩放进度，缩放锚点由来向决定。
     *
     * 跟手规则**与媒体查看器图片退出的预测性返回完全一致**（2026-11-14 用户口径
     * 「你要不看看我们的媒体查看器的图片退出时的预测性返回，其实那个做得挺好的」）：
     * 1. 行程取手指真实位移（起点是屏幕边缘，不是首帧触点 —— 首帧往往已经滑进去几十像素，
     *    拿它当原点会让整段行程少一截，"推不到极限"就是这么来的）；
     * 2. 位移经 [dampedTravelRatio] 阻尼：前 18% 屏宽 1:1 跟手，之后指数衰减，
     *    **永远推不过 42% 屏宽** —— 这就是"极限值限制推出的距离"；
     * 3. 触点坐标不可用（某些机型 touchX 恒为 0 / 只有首帧有值）时，**逐帧**退回归一化
     *    progress 折算出同样的行程量，而不是像以前那样一旦基准是 0 就整段不动。
     */
    suspend fun driveGesture(e: BackEventCompat) {
        // gestureSettling：松手后平台可能还会补几帧事件，绝不能再写缩放，
        // 否则回弹起点被拽回手势位置 —— 表现为"松手先顿一下"
        if (animatingState.value || gestureSettling) return
        if (!hasCardBounds && !slideIn) return
        // 触点窗口坐标 → 本层局部坐标：左侧栏展开时本层原点不在 0，直接拿窗口坐标算行程
        // 会凭空多出一个左栏宽（见 [containerWindowX]）。夹在 [0, viewportWidth] 内，
        // 手指滑出窗格之后行程不再反向增长。
        val localTouchX = if (e.touchX > 0f && viewportWidth > 0f) {
            (e.touchX - currentContainerWindowX).coerceIn(0f, viewportWidth)
        } else {
            Float.NaN
        }
        if (!isGestureActive) {
            // 第一帧记下当前缩放位置，并把锚点在第一帧就压满（手势全程锚点固定屏幕正中）
            gestureScaleBase = scaleProgress.value
            closeFromGesture = false
            centerLock.snapTo(1f)
            gestureEdge = e.swipeEdge
            gestureOriginX = when (e.swipeEdge) {
                BackEventCompat.EDGE_LEFT -> 0f
                BackEventCompat.EDGE_RIGHT -> viewportWidth
                // 非边缘来源（桌面 ESC 等）：没有"边缘"可算，退回用首帧触点
                else -> if (!localTouchX.isNaN()) localTouchX else 0f
            }
            gestureBaseTouchY = if (e.touchY > 0f) e.touchY else Float.NaN
            gestureProgressScale = Float.NaN
            gestureBaseProgress = e.progress.coerceIn(0f, 1f)
        }
        isGestureActive = true
        lastTouchY = if (e.touchY > 0f) e.touchY else Float.NaN
        // 直接 snapshot 写入，不再 scope.launch 一帧一个协程：
        // Animatable 内部是 MutatorMutex，后到的 snapTo 会**取消**正在跑的回弹 animateTo，
        // 于是松手/取消瞬间画面被抢回手势位置再继续 —— 就是「一顿一顿」的来源
        gestureBackProgress.snapTo(e.progress)

        val cardRatio = if (viewportWidth > 0f) (cardWidth / viewportWidth).coerceIn(0f, 0.9f) else 0f
        // 行程按「划到底缩到全屏的 PREDICTIVE_BACK_SCALE 倍」反解
        val targetSp = (PREDICTIVE_BACK_SCALE - cardRatio) / (1f - cardRatio)
        // 手指真实位移；< 2px 视为坐标不可用（和媒体查看器同一道判据）
        val touchTravel = if (!localTouchX.isNaN()) {
            abs(localTouchX - gestureOriginX)
        } else {
            Float.NaN
        }
        // 阻尼到极限：推得越远越沉，最大只到 42% 屏宽的等效行程
        val touchRatio = if (!touchTravel.isNaN() && touchTravel > 2f) {
            dampedTravelRatio(touchTravel, viewportWidth)
        } else {
            Float.NaN
        }
        val progress = e.progress.coerceIn(0f, 1f)
        val travelRatio = if (!touchRatio.isNaN()) {
            // 有手指坐标：顺便校准「行程比 / 进度」，供松手后的衰减事件等比换算
            if (progress > 0.05f && touchRatio > 0.05f) {
                gestureProgressScale = touchRatio / progress
            }
            touchRatio
        } else if (!gestureProgressScale.isNaN()) {
            // 手指已抬起（touchX 被抹成 0）：把平台这段「进度衰减」按校准系数等比
            // 换算成行程 —— 页面于是跟着系统回弹一起退回，而不是卡在极限位等我们的 tween
            (progress * gestureProgressScale).coerceIn(0f, 1f)
        } else {
            // 没有行程也没有校准：用**相对启程那一帧**的进度归一化，别拿绝对进度当行程比
            // （否则启程那一帧 progress 已经跳掉一截，画面会瞬缩，见 gestureBaseProgress）
            val denom = (1f - gestureBaseProgress).coerceAtLeast(0.05f)
            ((progress - gestureBaseProgress) / denom).coerceIn(0f, 1f)
        }
        val from = gestureScaleBase
        scaleProgress.snapTo(from + (targetSp - from) * travelRatio)
    }

    if (backEnabled) {
        if (gestureEnabled) {
            // 与媒体查看器图片退出**同一个 API、同一套事件**：androidx.activity 的
            // PredictiveBackHandler 直接拿 BackEventCompat（progress + 触点 + 来向），
            // 中间不再经过 miuix-nav 的事件桥 —— 那条链路在我们这儿可能根本没把
            // 逐帧进度送到，页面自然一格都不缩（2026-11-14 用户反馈「还是没用」）。
            PredictiveBackHandler(enabled = true) { backEvents ->
                try {
                    if (animatingState.value) {
                        // 正在播收起动画：只把事件抽干，不再驱动
                        backEvents.collect { }
                    } else {
                        backEvents.collect { e -> driveGesture(e) }
                        isGestureActive = false
                        // 事件流正常结束 = 提交
                        if (!animatingState.value) {
                            if (currentInterceptBack()) settleBack() else playClose(null)
                        }
                    }
                } catch (_: CancellationException) {
                    // 中途取消：回弹到完整打开态
                    settleBack()
                }
            }
        } else {
            // 跟手关闭时退回旧分发：行为与移植前完全一致
            BackHandler(enabled = true) {
                if (currentInterceptBack()) return@BackHandler
                playClose(null)
            }
        }
    }

    LaunchedEffect(morphStarted) {
        if (!morphStarted) return@LaunchedEffect
        closeFromGesture = false
        if (slideIn) {
            if (openDelayMillis > 0) delay(openDelayMillis)
            animProgress.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
            return@LaunchedEffect
        }
        if (!hasCardBounds) return@LaunchedEffect
        if (openDelayMillis > 0) delay(openDelayMillis)
        if (animatingState.value) return@LaunchedEffect
        launch { scaleProgress.animateTo(1f, tween(MORPH_OPEN_MILLIS, easing = OobeQuartOutEasing)) }
        launch { animProgress.animateTo(1f, tween(MORPH_OPEN_MILLIS, easing = OobeQuartOutEasing)) }
        launch { animTransY.animateTo(1f, tween(TRANS_OPEN_MILLIS, easing = OobeFifthpowerOutEasing)) }
    }

    // 展开必须落地（2026-11-11 用户反馈「专辑速听两个详情页还有搜索页的，打开后底部还能
    // 看到原本的卡片」）：展开由上面三个 Animatable 驱动，只要这条协程被重组重建/别的
    // animateTo 抢走，进度就会停在半路，页面永远是「半开的卡片」、四周露着原位卡片。
    // 这里过完动画时长后直接把三个进度推到终点 —— 动画正常时是幂等空操作，被打断时补满，
    // 保证打开后一定铺满整屏。手势进行中/正在收起时不动。
    LaunchedEffect(morphStarted) {
        if (!morphStarted) return@LaunchedEffect
        if (!hasCardBounds && !slideIn) return@LaunchedEffect
        delay(if (slideIn) 340L else MORPH_OPEN_MILLIS.toLong() + 360L)
        // 回弹（gestureSettling）期间也必须让路：这里的 snapTo 会取消正在跑的回弹 tween，
        // 页面会在回弹半路被硬拽到全屏（2026-11-14 用户反馈「一顿一顿回去」的另一条来源）
        if (animatingState.value || isGestureActive || gestureSettling) return@LaunchedEffect
        if (animProgress.value < 1f) animProgress.snapTo(1f)
        if (scaleProgress.value < 1f) scaleProgress.snapTo(1f)
        if (animTransY.value < 1f) animTransY.snapTo(1f)
    }

    // 手势收尾自愈：返回手势已经结束（isGestureActive 归位）但进度没回零/缩放没回满时，
    // 页面会永久停在「缩小 + 偏移」——这正是用户截图里的样子（页面缩在角落、四周露原位卡片）。
    // 这里只盯「手势已结束、进度还留着」这一种，进行中的手势不动。
    LaunchedEffect(Unit) {
        snapshotFlow { Triple(isGestureActive, gestureBackProgress.value, gestureSettling) }
            .collect { (active, progress, settling) ->
                // 正在回弹（settling）时绝不能再触发一次：每帧重启 tween 就是「一顿一顿」
                if (!active && !settling && progress > 0.01f && !animatingState.value) settleBack()
            }
    }

    // ⚠ 几何值是普通 Float：直接捕获进 derivedStateOf 会冻结在首次组合的值上
    val cardLeftState = rememberUpdatedState(cardLeft)
    val cardTopState = rememberUpdatedState(cardTop)
    val cardWidthState = rememberUpdatedState(cardWidth)
    val cardHeightState = rememberUpdatedState(cardHeight)
    val viewportWidthState = rememberUpdatedState(viewportWidth)
    val viewportHeightState = rememberUpdatedState(viewportHeight)

    val animState = remember {
        // 跟手位移的冻结值：松手后 touchY 不再更新，靠它按权重衰减，避免瞬移
        var lastFollowYRaw = 0f
        derivedStateOf {
            val cardLeft = cardLeftState.value
            val cardTop = cardTopState.value
            val cardWidth = cardWidthState.value
            val cardHeight = cardHeightState.value
            val vw = viewportWidthState.value
            val vh = viewportHeightState.value
            val p = animProgress.value

            if (slideIn) {
                // 低版本降级：从右滑入，无缩放、无快照
                MorphAnimState(
                    bgAlpha = (p * 0.5f).coerceIn(0f, 0.5f),
                    snapshotAlpha = 0f,
                    contentAlpha = 1f,
                    translationX = (1f - p) * vw,
                    translationY = 0f,
                    scale = 1f,
                    clipBottom = vh,
                    progress = 1f,
                    gesture = 0f,
                    anchorX = 0.5f,
                )
            } else if (!(cardWidth > 0f && cardHeight > 0f && vw > 0f)) {
                MorphAnimState(
                    bgAlpha = 0f,
                    snapshotAlpha = 0f,
                    contentAlpha = 1f,
                    translationX = 0f,
                    translationY = 0f,
                    scale = 1f,
                    clipBottom = vh,
                    progress = 1f,
                    gesture = 0f,
                    anchorX = 0.5f,
                )
            } else {
                val ty = animTransY.value
                val bgAlpha = (p * 0.5f).coerceIn(0f, 0.5f)
                val contAlpha = ((p - 0.1f) / 0.5f).coerceIn(0f, 1f)
                // 快照垫在详情内容下面：内容还没完全盖住之前一直保持不透明。
                // 以前快照 1/3 进度就淡完、内容要到 0.6 才盖满，中间会透出页面底色（浅色主题
                // 就是一大片灰），返回时最明显（用户反馈「返回时背景是灰色的」）。
                val snapAlpha = if (contAlpha >= 1f) 0f else 1f
                val cardRatio = cardWidth / vw
                /**
                 * 纵向起始比：卡片高 / 视口高。
                 *
                 * 横向比之外再取纵向比的最大值 —— 横屏内容窗格很矮（915×750），一张 409×409 的
                 * 方形卡片按横向比 0.447 缩，盒子的屏幕高只有 750×0.447 = 335 < 卡片高 409，
                 * 于是「起始矩形」比卡片矮 74px：底部空一截（用户反馈的"被顶上去一点"）、
                 * 卡片图被切掉底部（"裁剪"）。竖屏窗格很高（1080×2400），ratioY 恒小于横向比，
                 * 取 max 后与改造前完全一致，竖屏行为逐像素不变。
                 */
                val cardRatioY = maxOf(cardRatio, cardHeight / vh)
                val scale = (cardRatioY + (1f - cardRatioY) * scaleProgress.value).coerceAtLeast(0.05f)
                // 横向仍用宽度比：盒子的屏幕宽 = 插值宽度本身就精确（多出来的只是纵向空间，
                // 由裁切高度吃掉），横向不裁不溢出
                val scaleX = (cardRatio + (1f - cardRatio) * scaleProgress.value).coerceAtLeast(0.05f)
                val gesture = gestureBackProgress.value
                val centerLockWeight = 1f - centerLock.value

                // 横向：让「可见矩形左边缘」落在插值位置上（缩放绕中心，所以要补掉缩放缩进）。
                // 等宽高比时与旧公式 (cardLeft + cardWidth/2 - vw/2)(1-p) 逐像素等价。
                val normalX = cardLeft * (1f - p) - vw / 2f * (1f - scaleX)
                // 预测返回期间（含松手回弹）不做平移：横向位移全部来自「固定锚点 + 缩放」。
                //
                // ⚠ 以前这里乘的是 `(1 - gesture)`：手势前段 gesture 还小，normalX 几乎全额生效，
                // 与锚点偏移叠加成「双重左移」，启程就甩到最左侧；随后 gesture 增大、这一项收回，
                // 画面又一路往右长 —— 用户看到的就是「往左拉画面反而靠近右侧，拉得更远又推得更远」
                // （2026-11-15 反馈，逐帧量过右边界：588 → 1002 单调右扩）。
                // 手势提交关闭时 gesture 从 1 衰减到 0，这一项从 0 平滑接回 normalX，不会跳。
                val translationX = if (isGestureActive || gestureSettling) {
                    0f
                } else {
                    normalX * (1f - gesture)
                }

                // 可见区域中心 Y 沿曲线插值，不依赖 p 与 ty 的时间差
                val cardCenterY = cardTop + cardHeight / 2f
                val vhCenterY = vh / 2f
                val targetCenterY = cardCenterY + (vhCenterY - cardCenterY) * ty
                val normalY = targetCenterY - vh / 2f * (1f - scale) -
                    (cardHeight + (vh - cardHeight) * p) / 2f
                val startScale = (cardRatioY + (1f - cardRatioY) * gestureScaleBase).coerceAtLeast(0.05f)
                val normalYStart = targetCenterY - vh / 2f * (1f - startScale) -
                    (cardHeight + (vh - cardHeight) * p) / 2f
                val lockedY = normalYStart * (1f - gesture)

                // 垂直跟手：阻尼 0.65×手势进度，按 1/(1+|o|/6.5·range) 衰减防露白
                val rawY = if (lastTouchY.isNaN() || gestureBaseTouchY.isNaN()) 0f else lastTouchY - gestureBaseTouchY
                if (rawY != 0f) lastFollowYRaw = rawY
                val followRange = vh * 0.25f
                val damping = 0.65f * gesture
                val followY = lastFollowYRaw * damping / (1f + abs(lastFollowYRaw) / (followRange * 6.5f))

                // 回弹期间继续沿用手势态公式：它们都以 gesture → 0 连续收敛，收敛完成时
                // 两套公式的值本来就相等，所以切换那一帧没有跳变（2026-11-14 用户反馈
                // 「中途断掉预测性返回，画面一顿一顿回去」—— 换了公式会各跳一百多像素）
                val gestureHold = isGestureActive || gestureSettling

                val translationY = when {
                    gestureHold -> followY
                    closeFromGesture -> (cardTop - vh / 2f * (1f - cardRatioY)) * (1f - p) + followY * p
                    else -> normalY * (1f - gesture) * centerLockWeight + lockedY * centerLock.value + followY * gesture
                }

                val anchorShift = when (gestureEdge) {
                    BackEventCompat.EDGE_LEFT -> PREDICTIVE_ANCHOR_SHIFT
                    BackEventCompat.EDGE_RIGHT -> -PREDICTIVE_ANCHOR_SHIFT
                    else -> 0f
                }
                val anchorX = when {
                    // 钳在手势锚点上直到缩放宽回 1：缩放为 1 时锚点位置在视觉上无意义，
                    // 所以最后一帧换回 0.5 不会被看出来，中途也不会跳
                    gestureHold -> 0.5f + anchorShift
                    closeFromGesture -> 0.5f + anchorShift * p
                    else -> 0.5f + anchorShift * gesture
                }

                // 手势推进期裁切跟随「当前展开高度 × 缩放」；松手/取消期按 gesture 平滑衔接
                val morphClip = cardHeight + (vh - cardHeight) * p
                val predictiveClip = morphClip * scale
                val rawClipBottom = if (gestureHold) predictiveClip else predictiveClip * gesture + morphClip * (1f - gesture)
                val clipBottom = rawClipBottom / scale

                MorphAnimState(
                    bgAlpha = bgAlpha,
                    snapshotAlpha = snapAlpha,
                    contentAlpha = contAlpha,
                    translationX = translationX,
                    translationY = translationY,
                    scale = scale,
                    scaleX = scaleX,
                    clipBottom = clipBottom,
                    progress = p,
                    gesture = gesture,
                    anchorX = anchorX,
                    // 圆角跟缩放同源：0 = 源控件尺寸（源控件圆角），1 = 铺满（屏幕物理圆角）。
                    // 用缩放进度而不是 p，预测返回跟手（p 恒为 1、只有缩放在变）也能对上。
                    //
                    // 2026-12-19 用户「动态页的预测性返回……圆角没有自适应，我的页的小组件都没有」：
                    // 以前直接用 scaleProgress。但进度与实际缩放量是仿射关系
                    // `scale = cardRatio + (1 − cardRatio) × sp`，全宽卡（动态卡 cardRatio≈0.93）
                    // 推到预测极限时反解出的 sp 是负数（≈ −3.8），coerceIn(0,1) 后恒为 0 ——
                    // 手势一起步圆角就跳到源卡片圆角、之后不再变化（视觉上四角突然变尖）；
                    // 半宽小部件（cardRatio≈0.46）的 sp 落在 0.38 > 0，看起来就正常。
                    // 这就是「动态页有、我的页没有」的根因。
                    //
                    // 预测返回**跟手期间**盒子只缩到 PREDICTIVE_BACK_SCALE（2/3），并没有缩回
                    // 源卡尺寸，所以圆角不该往源卡圆角过渡：此时 cornerProgress 恒为 1（保持屏幕
                    // 物理圆角，经 ClipShape 里的 1/scale 补偿后视觉上随盒子等比缩小，像一张缩小的
                    // 整页）。真正提交关闭（closeFromGesture，往源卡收）或普通开关动画时，才按
                    // scaleProgress 从屏幕圆角过渡到源卡圆角 —— 那一段 sp 在 [0,1] 内，公式本就正确。
                    cornerProgress = if (gestureHold) 1f else scaleProgress.value.coerceIn(0f, 1f),
                )
            }
        }
    }

    val clipShape = remember(screenRadii, startCornerRadiusPx, squircleEnabled) {
        MorphTransitionClipShape(screenRadii, startCornerRadiusPx, squircleEnabled, animState)
    }

    return MorphTransition(
        state = animState,
        clipShape = clipShape,
        animating = animatingState,
        onClose = { playClose(it) },
    )
}

/** 按当前形变状态裁剪页面内容 —— 必须在绘制阶段做，否则每帧重测。 */
fun Modifier.morphClip(morph: MorphTransition): Modifier = drawWithContent {
    val outline = morph.clipShape.createOutline(size, LayoutDirection.Ltr, this)
    when (outline) {
        is Outline.Rectangle -> {
            val r = outline.rect
            if (r.left <= 0f && r.top <= 0f && r.right >= size.width && r.bottom >= size.height) {
                drawContent()
            } else {
                clipRect(r.left, r.top, r.right, r.bottom) { this@drawWithContent.drawContent() }
            }
        }
        is Outline.Rounded -> clipPath(Path().apply { addRoundRect(outline.roundRect) }) {
            this@drawWithContent.drawContent()
        }
        is Outline.Generic -> clipPath(outline.path) { this@drawWithContent.drawContent() }
    }
}

/** 收回形变结束后浮层淡出的时长：短到不拖沓、长到能看出是交叉过渡。 */
private const val MORPH_CLOSE_FADE_MILLIS = 160

/**
 * 通用「小部件卡片 → 二级页」形变外壳：听歌记录 / 我的收藏 / 名片 / 打赏 共用这一份。
 *
 * 结构（照课程表）：半透明底幕 → `graphicsLayer(scale/translate/origin) + morphClip` 的中景 →
 * 快照层（前 1/3 段淡出）+ 内容层（淡入）。
 */
@Composable
internal fun MorphPageShell(
    cardBounds: Rect,
    cardSnapshot: android.graphics.Bitmap?,
    screenWidth: Float,
    screenHeight: Float,
    screenCornerRadius: Float,
    scrimColor: Color,
    pageBackground: Color,
    onBackStart: () -> Unit,
    onBack: () -> Unit,
    useMorphAnimation: Boolean = true,
    contentWindowOffsetX: Float = 0f,
    interceptBack: () -> Boolean = { false },
    backEnabled: Boolean = true,
    gestureEnabled: Boolean = true,
    /** 源控件的圆角（dp）与形状口径：必须与那个控件实际画的一致，否则形变每一帧都对不上。 */
    sourceCornerRadiusDp: Float = 20f,
    sourceCornerSquircle: Boolean = true,
    /**
     * 收回形变播完、浮层开始淡出的那一刻回调（2026-12-23 用户「复位时浮层直接硬切盖住不自然，
     * 过渡层渐变淡出处理」）：调用方在这里让源卡重新显示，浮层再在它上面淡出，
     * 两者交叉过渡，不再是「浮层一帧消失、源卡一帧出现」的硬切。
     */
    onCloseSettled: () -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable (state: State<MorphAnimState>, canvasSize: IntSize, onPageBack: () -> Unit) -> Unit,
) {
    // 收尾淡出：形变回到源卡位置后，浮层整体 alpha 1 → 0，再真正移除
    val currentOnBack by rememberUpdatedState(onBack)
    val currentOnCloseSettled by rememberUpdatedState(onCloseSettled)
    var closeFading by remember { mutableStateOf(false) }
    val closeFadeAlpha = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(closeFading) {
        if (!closeFading) return@LaunchedEffect
        currentOnCloseSettled()
        closeFadeAlpha.animateTo(
            0f,
            androidx.compose.animation.core.tween(MORPH_CLOSE_FADE_MILLIS, easing = androidx.compose.animation.core.LinearEasing),
        )
        currentOnBack()
    }
    // 浮层实测尺寸优先：部分 20:9 机型 Configuration 高度与 edge-to-edge 真实高度有差，
    // 用配置值算终止裁切会在底部留一条缝（露出背后底栏）
    var realCanvasSize by remember { mutableStateOf(IntSize.Zero) }
    /**
     * 浮层自身在**窗口**里的位置。
     *
     * 卡片 bounds 上报的是窗口坐标，而形变几何全部在**本层局部坐标**里算 —— 必须减掉本层原点。
     * 旧口径只减 X（`contentWindowOffsetX`，还是主内容盒缓存下来的值），Y 直接当成 0：
     * 竖屏时原点恰好是 (0, 0) 所以看不出问题；横屏内容窗格原点既不是 0 也不保证稳定
     *（左栏展开 → X = 左栏宽；状态栏补偿/系统栏换向 → 可能还有 Y），于是整段形变的
     * 起止矩形被整体平移：横屏"右侧少一块"（横向差一个左栏宽）、"被顶上去一点 + 裁剪"
     *（纵向差那一截把页面顶出窗格上沿）。现在两个轴都由本层实测原点换算。
     */
    var containerOrigin by remember { mutableStateOf<Offset?>(null) }
    val currentBounds by rememberUpdatedState(cardBounds)
    val currentOffsetX by rememberUpdatedState(contentWindowOffsetX)
    val currentScreenWidth by rememberUpdatedState(screenWidth)
    val currentScreenHeight by rememberUpdatedState(screenHeight)

    val real = realCanvasSize.takeIf { it.width > 0 && it.height > 0 }
    val vw = real?.width?.toFloat() ?: currentScreenWidth
    val vh = real?.height?.toFloat() ?: currentScreenHeight
    val bounds = currentBounds
    // 窗口坐标 → 本层局部坐标（两轴都换算）。首帧还没测到原点时退回旧口径：
    // X 用调用方给的 contentWindowOffsetX、Y 当 0，与改造前逐像素一致。
    val origin = containerOrigin
    val cardLeft = if (origin != null) bounds.left - origin.x else bounds.left - currentOffsetX
    val cardTop = if (origin != null) bounds.top - origin.y else bounds.top
    /**
     * 几何是否已就绪（本层原点已实测）。
     *
     * ⚠ 首帧 [containerOrigin] 还是 null，只能退回「bounds.left - contentWindowOffsetX」的旧口径。
     * 大屏横屏时主内容盒与形变浮层在窗口里的 X 并不完全相同（首页内容区自己还有内缩），
     * 这一帧的卡片矩形会偏左一截 —— 慢放能看到「点下去先往左飞一下、再回原位展开」
     * （2026-11-14 用户反馈，横屏大屏）。所以几何没就绪的那一帧干脆不画中景，
     * 等下一帧量到原点再按正确矩形起手：展开动画本身还有 12ms 的起始延迟，观感不受影响。
     */
    val geometryReady = origin != null || !useMorphAnimation
    val morphStarted = LocalMorphPageStarted.current
    // 本工程没有 navigationevent 分发者：预测性返回直接交给 androidx.activity 的 PredictiveBackHandler
    val navigationEventAvailable = true

    val morph = rememberMorphTransition(
        // 卡片 bounds 已在上面换算到本层局部坐标（两轴都减了实测原点）
        cardLeft = cardLeft,
        cardTop = cardTop,
        cardWidth = bounds.width,
        cardHeight = bounds.height,
        viewportWidth = vw,
        viewportHeight = vh,
        screenCornerRadius = screenCornerRadius,
        startCornerRadiusDp = sourceCornerRadiusDp,
        startCornerSquircle = sourceCornerSquircle,
        slideIn = !useMorphAnimation,
        backEnabled = backEnabled,
        // 对齐应用设置「关闭预测性返回」：关掉时退回普通 BackHandler，直接播收起动画，不跟手
        gestureEnabled = gestureEnabled && useMorphAnimation && navigationEventAvailable &&
            LocalNexioPredictiveBackEnabled.current,
        // 预测性返回的触点 x 是窗口坐标，行程要换算到本层局部坐标（左侧栏展开时原点不为 0）
        containerWindowX = origin?.x ?: 0f,
        interceptBack = interceptBack,
        morphStarted = morphStarted,
        onBackStart = onBackStart,
        // 不直接移除：先进入收尾淡出（见 closeFading）
        onBack = { closeFading = true },
    )

    // 卡片快照还没裁回来（打开后前 2~3 帧）时整层不画：这一帧中景只有 pageBackground 白底、
    // 没有卡片画面，画出来就是「放大前闪一下白」（MGAide 同款固有闪白，2026-12-22 用户要求消除）。
    // geometryReady 守卫只挡了首帧；这里把「有快照可画」也作为放行条件。
    // slideIn 降级 / 快照裁切失败（started 后仍为 null）时不挡，否则永远不画。
    val snapshotPending = useMorphAnimation && cardSnapshot == null && !morphStarted
    val snapshotBitmap = remember(cardSnapshot) { cardSnapshot?.asImageBitmap() }
    // 形变状态只在绘制 / 布局 lambda 里读：以前在组合期读 state.value，动画每一帧都会
    // 重组整个 MorphPageShell（连带整页详情内容），一镜到底的卡顿主要来自这里。
    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { realCanvasSize = it }
            // 本层实时窗口原点（见 containerOrigin 注释）：卡片 bounds 是窗口坐标，
            // 换算到本层局部坐标两个轴都要减它；状态栏补偿/左栏宽度动画都会让它变。
            .onGloballyPositioned { coordinates ->
                val winOrigin = coordinates.positionInWindow()
                if (winOrigin != containerOrigin) containerOrigin = winOrigin
            }
            .graphicsLayer { alpha = if (snapshotPending) 0f else closeFadeAlpha.value }
            .drawBehind { drawRect(scrimColor, alpha = morph.state.value.bgAlpha) }
            .pointerInput(Unit) { },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val s = morph.state.value
                    // 原点还没量到时先整层透明（见 geometryReady）：这一帧的卡片矩形是旧口径，
                    // 画出来就是"往左跳一下"
                    alpha = if (geometryReady) 1f else 0f
                    clip = false
                    transformOrigin = TransformOrigin(s.anchorX, 0.5f)
                    // 横纵分开缩放：盒子在任意进度都精确等于「卡片矩形 → 窗格矩形」的插值矩形，
                    // 不会因为窗格宽高比和卡片宽高比不同而在起始/落地时少一截（见 scale 注释）
                    scaleX = s.scaleX
                    scaleY = s.scale
                    translationX = s.translationX
                    translationY = s.translationY
                }
                .morphClip(morph)
                .drawBehind { drawRect(pageBackground) },
        ) {
            if (snapshotBitmap != null) {
                // 快照要正好铺满**可见裁切区**（不是整个盒子）：竖屏盒子比可见区高得多
                // （1080×2400 的窗格里 409×409 的卡片，盒子高 1066、可见只到 480），
                // 铺满盒子会把卡片图纵向拉长再切掉上半截。横向本来就是插值宽度，
                // 纵向按 clipBottom/vh 的占比取，正好落在裁切区上。
                // 直接在绘制阶段画位图：不再用 fillMaxHeight 每帧触发重新布局。
                Spacer(
                    modifier = Modifier.fillMaxSize().drawBehind {
                        val s = morph.state.value
                        if (s.snapshotAlpha <= 0f) return@drawBehind
                        val height = ((s.clipBottom / vh).coerceIn(0.05f, 1f) * size.height)
                            .toInt().coerceAtLeast(1)
                        drawImage(
                            image = snapshotBitmap,
                            dstSize = IntSize(size.width.toInt().coerceAtLeast(1), height),
                            alpha = s.snapshotAlpha,
                            filterQuality = FilterQuality.Low,
                        )
                    },
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = morph.state.value.contentAlpha },
            ) {
                content(morph.state, realCanvasSize, { morph.close() })
            }
        }
    }
}

// ── 阻尼行程（从原 ViewerFlight.kt 迁入）────────────────────────────────
// 一镜到底的预测性返回复用媒体查看器那套手感：自由区内 1:1 跟手，
// 之后按指数衰减无限逼近上限，表现为「到极限位置推不动」。

/** 跟手区占参考长度的比例（此区间内 1:1 跟随，不阻尼） */
private const val DAMP_FREE_START = 0.18f

/** 位移上限占参考长度的比例（阻尼后无限逼近此值） */
private const val DAMP_MAX_RATIO = 0.42f

/** 衰减尺度：越小越早进入"拖不动"状态 */
private const val DAMP_DECAY_SCALE = 0.55f

internal fun dampedDragOffset(raw: Float, height: Float): Float {
    if (height <= 0f || raw <= 0f) return 0f
    val free = height * DAMP_FREE_START
    if (raw <= free) return raw
    val over = raw - free
    val extraMax = height * (DAMP_MAX_RATIO - DAMP_FREE_START)
    val decayed = extraMax * (1f - kotlin.math.exp(-over / (extraMax * DAMP_DECAY_SCALE)))
    return free + decayed
}

/** 把手指原始位移换算成「已走完多少行程」（0..1，永远到不了 1）。 */
internal fun dampedTravelRatio(raw: Float, reference: Float): Float {
    if (reference <= 0f || raw <= 0f) return 0f
    val damped = dampedDragOffset(raw, reference)
    return (damped / (reference * DAMP_MAX_RATIO)).coerceIn(0f, 1f)
}
