package com.nexio.pixiv.ui.morph

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.motion.LiveMirroredMorphBackdrop
import com.haooz.nexioui.motion.LocalMorphSourceExclusions
import com.haooz.nexioui.motion.MORPH_BACKGROUND_DIM_LIGHT_CARD
import com.haooz.nexioui.motion.MorphOverlayPage
import com.haooz.nexioui.motion.MorphSourceKey
import com.haooz.nexioui.motion.ParallelMorphCoordinator
import com.haooz.nexioui.motion.ParallelMorphSession
import com.haooz.nexioui.motion.TransitionLayerSnapshot
import com.haooz.nexioui.motion.morphDimAlpha
import com.haooz.nexioui.motion.rememberMorphSourceExclusions
import com.haooz.nexioui.motion.rememberMorphTransition
import com.haooz.nexioui.motion.rememberParallelMorphCoordinator
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.window.ScreenCornerRadiiPx
import com.haooz.softglass.melt.GlassMeltGroup
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.ui.Page
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** 形变进入后多久还没跨过 0.1 进度就判定为「卡住」（毫秒）。 */
private const val MorphStallTimeoutMs = 1000L

/** 一次详情页形变会话的业务数据：目标页、源卡片信息与源卡片自己的图层快照。 */
@Stable
class DetailMorphPayload(
    val page: Page.Detail,
    val source: MorphSource,
    /** 源卡片自身录制的单卡快照（不是整页截图，对齐 NexioSchedule 的 CampusSource.card）。 */
    val snapshot: TransitionLayerSnapshot?,
    /** 被点开的卡片是否与主界面底栏重叠（是：底栏 400ms 完整退场；否：100ms 快速淡出）。 */
    val dockOverlap: Boolean = false,
)

/**
 * 一层（主界面或某个页面栈层）的详情形变宿主状态。
 *
 * 按库规范（§11.2.1）：形变详情页是叠加在本层内容之上的库形变浮层，不是页面栈路由；
 * 同一层的多个并行会话（详情里再点开详情）由库的 [ParallelMorphCoordinator] 管理，
 * 背景缩放 / 模糊 / 压暗直接取协调器的聚合值。
 */
@Stable
class DetailMorphHostState internal constructor(
    val layerKey: String,
    internal val coordinator: ParallelMorphCoordinator<DetailMorphPayload>,
) {
    /**
     * 打开一个形变详情浮层。
     * 详情里的「相关推荐 / 作者的其他作品」再点进一层时，上一层详情还开着（source.inOverlay）：
     * 照 coordinator 的并行会话直接叠一个新形变层（返回时回到上一层），不再因为
     * hasBlockingSession 吞掉点击；主页 / 列表连点仍按原样挡住。同一作品重复点击（双击）也忽略。
     */
    fun open(page: Page.Detail, source: MorphSource): Boolean {
        if (coordinator.sessions.any { !it.exiting && it.payload.page.illust.id == page.illust.id }) return false
        if (!source.inOverlay && coordinator.hasBlockingSession) return false
        coordinator.open(
            sourceIds = setOf(MorphSourceKey(page.illust.id, layerKey)),
            payload = DetailMorphPayload(
                page = page,
                source = source,
                snapshot = source.snapshot,
                dockOverlap = BottomDockBounds.overlaps(source.rect),
            ),
        )
        return true
    }

    /** 强制清空本层全部会话（页面栈被外部重置 / 该层出栈时调用）。 */
    fun clear() {
        coordinator.sessions.toList().forEach { coordinator.onExitFinished(it) }
    }
}

private val LocalDetailMorphHosts = staticCompositionLocalOf<MutableMap<String, DetailMorphHostState>> { mutableMapOf() }

/** 取（或创建）某层的形变宿主状态。 */
@Composable
fun rememberDetailMorphHost(layerKey: String): DetailMorphHostState {
    val hosts = LocalDetailMorphHosts.current
    val coordinator = rememberParallelMorphCoordinator<DetailMorphPayload>()
    return remember(layerKey, coordinator) {
        hosts.getOrPut(layerKey) { DetailMorphHostState(layerKey, coordinator) }
    }
}

/**
 * 在 App 根部提供形变宿主表与形变源排除集合（§11.2.2：源卡与浮层共享同一个
 * `LocalMorphSourceExclusions`），供 `push(Page.Detail)` 找到源卡片所在层的宿主。
 */
@Composable
fun ProvideDetailMorphHosts(
    hosts: MutableMap<String, DetailMorphHostState>,
    content: @Composable () -> Unit,
) {
    val exclusions = rememberMorphSourceExclusions()
    CompositionLocalProvider(
        LocalMorphSourceExclusions provides exclusions,
        LocalDetailMorphHosts provides hosts,
        content = content,
    )
}

/**
 * 某层的形变宿主：包裹本层内容并提供实时镜像背景（库原重载 + 协调器聚合回调）
 * 与形变浮层。
 *
 * @param isTopLayer 本层当前是否页面栈顶（不在栈顶时本层浮层的返回手势让给上层页面）
 * @param onForwardBack 下层的形变浮层收到返回但上层还有页面时，转发为页面栈出栈
 */
@Composable
fun DetailMorphLayerHost(
    host: DetailMorphHostState,
    isTopLayer: () -> Boolean,
    onForwardBack: () -> Unit,
    screenCornerRadius: ScreenCornerRadiiPx,
    detailContent: @Composable (Page.Detail, () -> Unit, () -> Boolean) -> Unit,
    /** 形变浮层迟迟没有推进（进度卡在 0）时的兜底：会话被强制收掉，页面改走普通页面栈打开。 */
    onMorphStalled: (Page.Detail) -> Unit = {},
    /** 形变浮层之上的宿主级浮层：主界面底栏槽位（让位 / 返回动画要画在扩张或缩回的详情卡片之上，不被卡片盖住）。 */
    overlay: @Composable BoxScope.() -> Unit = {},
    content: @Composable () -> Unit,
) {
    val layerKey = host.layerKey
    val density = LocalDensity.current
    val isDark = NexioTheme.isDark
    val surface = NexioTheme.colorScheme.surface
    val dimColor = if (isDark) Color(0xFF2C2C2C) else Color.Black
    val blurPx = with(density) { 12.dp.toPx() }
    val coordinator = host.coordinator
    val sessions = coordinator.sessions
    // 稳定引用：避免宿主每次重组都换新 lambda，让 staticCompositionLocal 波及整层内容
    val localMorphActive = remember(coordinator) { { coordinator.hasSessions } }
    Box(Modifier.fillMaxSize()) {
        // 本层实时内容：形变中按协调器聚合进度缩放 + 整屏模糊 + 全屏压暗（空闲时直绘不录层）
        LiveMirroredMorphBackdrop(
            shrink = { coordinator.backdropScale() },
            blurRadiusPx = { coordinator.backdropBlur() * blurPx },
            backgroundColor = surface,
            dimAlpha = { coordinator.backdropDim().morphDimAlpha(isDark, MORPH_BACKGROUND_DIM_LIGHT_CARD) },
            dimColor = dimColor,
        ) {
            // 本层背景内容单独一个融球注册表（与 NexioNavStack 每路由页分组的做法一致）：
            // 形变浮层、弹层与本层背景各自隔离，互不把被盖住的隐藏玻璃当成融球邻居
            GlassMeltGroup(modifier = Modifier.fillMaxSize()) {
                CompositionLocalProvider(
                    LocalDetailMorphLayerKey provides layerKey,
                    LocalInDetailOverlay provides false,
                    // 形变进行中：背景卡片不再自录图层，直接画进实时背景层
                    LocalDetailMorphActive provides localMorphActive,
                ) {
                    content()
                }
            }
        }

        // 形变详情浮层（多个会话按协调器顺序叠放，并行时自动模糊/压暗下层）
        sessions.forEach { session ->
            key(session.id) {
                // 每个形变浮层各自一个融球注册表（对齐 NexioSchedule 的 CampusMorphSessionHost）：
                // 浮层里的玻璃只和同页控件融球，不会穿透到下层被盖住的背景页面
                GlassMeltGroup(modifier = Modifier.fillMaxSize()) {
                    DetailMorphSessionOverlay(
                        session = session,
                        host = host,
                        isTopLayer = isTopLayer,
                        onForwardBack = onForwardBack,
                        screenCornerRadius = screenCornerRadius,
                        detailContent = detailContent,
                        onMorphStalled = onMorphStalled,
                    )
                }
            }
        }
        // 宿主级浮层画在所有形变会话之上（主界面底栏让位 / 浮回动画）
        overlay()
    }
}

@Composable
private fun DetailMorphSessionOverlay(
    session: ParallelMorphSession<DetailMorphPayload>,
    host: DetailMorphHostState,
    isTopLayer: () -> Boolean,
    onForwardBack: () -> Unit,
    screenCornerRadius: ScreenCornerRadiiPx,
    detailContent: @Composable (Page.Detail, () -> Unit, () -> Boolean) -> Unit,
    onMorphStalled: (Page.Detail) -> Unit,
) {
    val payload = session.payload
    val source = payload.source
    val coordinator = host.coordinator
    val localMorphActive = remember(coordinator) { { coordinator.hasSessions } }
    val windowSize = LocalWindowInfo.current.containerSize
    // 快照光栅化要一帧：等 frozen 就绪再放行展开，最多等 120ms（失败也能照常动）
    var freezeTimedOut by remember(session.id) { mutableStateOf(false) }
    LaunchedEffect(session.id) {
        delay(120)
        freezeTimedOut = true
    }
    val transition = rememberMorphTransition(
        cardLeft = source.rect.left,
        cardTop = source.rect.top,
        cardWidth = source.rect.width,
        cardHeight = source.rect.height,
        screenWidth = windowSize.width.toFloat(),
        screenHeight = windowSize.height.toFloat(),
        screenCornerRadius = screenCornerRadius,
        startCornerRadiusDp = source.cornerRadiusDp,
        onBackStart = { coordinator.onExitStart(session) },
        onBack = { coordinator.onExitFinished(session) },
        // 本层不是栈顶（详情上又压了普通页面）时，返回事件转发为页面栈出栈（§13.3 宿主返回拦截）
        interceptBack = {
            if (!isTopLayer()) {
                onForwardBack()
                true
            } else {
                false
            }
        },
        predictiveBackEnabled = { !AppSettings.disablePredictiveBack && isTopLayer() },
        autoStart = true,
        autoStartSignal = {
            session.started && (freezeTimedOut || payload.snapshot?.frozen != null)
        },
        sourceIds = session.sourceIds,
    )
    // 形变包装每帧新建实例、内部 state 稳定；交给协调器时按 state 判等写入
    SideEffect { session.attachMorph(transition) }
    // 只把「打开动画是否落定」这个布尔值暴露给详情页，进度每帧变化不会唤醒或重组内容。
    val settled = remember(transition) {
        derivedStateOf { !transition.animating.value && transition.state.value.progress >= 1f }
    }
    // 进入动画进度 < 0.1 时详情内容整体完全透明（MorphOverlayPage 的 contentAlpha 从 0.1 起才淡入），
    // 不必在点击后的第一帧就组合 / 布局 / 首次绘制整页详情（实测那会让首帧耗时多 ~100ms）。
    // 延迟到进度过 0.1 再组合详情内容：首帧只画卡片快照放大，点击响应立刻可见，内容仍按原曲线淡入。
    var composeDetail by remember(session.id) { mutableStateOf(false) }
    LaunchedEffect(session.id) {
        val reached = withTimeoutOrNull(MorphStallTimeoutMs) {
            snapshotFlow { transition.state.value.progress }.first { it >= 0.1f }
            true
        } == true
        composeDetail = true
        if (!reached) {
            // 形变迟迟没有推进（进度停在 0：卡片几何异常 / 自动放行信号没来等）：
            // 不把用户卡在「一张冻在屏幕上、点不开的缩略图」上——强制收掉这个会话，
            // 交回页面栈按普通转场打开详情。
            coordinator.onExitFinished(session)
            onMorphStalled(payload.page)
        }
    }

    MorphOverlayPage(
        morph = transition,
        modifier = Modifier.fillMaxSize(),
        snapshot = payload.snapshot,
        sourceShape = ContinuousRoundedRectangle(source.cornerRadiusDp.dp),
        backgroundColor = NexioTheme.colorScheme.surface,
        dimLightMax = MORPH_BACKGROUND_DIM_LIGHT_CARD,
    ) {
        CompositionLocalProvider(
            LocalDetailMorphLayerKey provides host.layerKey,
            LocalInDetailOverlay provides true,
            LocalDetailMorphActive provides localMorphActive,
        ) {
            Box(Modifier.fillMaxSize()) {
                if (composeDetail) {
                    detailContent(
                        payload.page,
                        { transition.close() },
                        { settled.value },
                    )
                }
            }
        }
    }
}
