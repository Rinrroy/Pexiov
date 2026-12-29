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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.motion.LiveMirroredMorphBackdrop
import com.haooz.nexioui.motion.LocalMorphSourceExclusions
import com.haooz.nexioui.motion.MORPH_BACKGROUND_DIM
import com.haooz.nexioui.motion.MORPH_BACKGROUND_DIM_LIGHT_CARD
import com.haooz.nexioui.motion.MORPH_BACKGROUND_SHRINK
import com.haooz.nexioui.motion.MorphOverlayPage
import com.haooz.nexioui.motion.MorphSourceKey
import com.haooz.nexioui.motion.ParallelMorphCoordinator
import com.haooz.nexioui.motion.ParallelMorphSession
import com.haooz.nexioui.motion.TransitionLayerSnapshot
import com.haooz.nexioui.motion.morphDimAlpha
import com.haooz.nexioui.motion.rememberMorphSourceExclusions
import com.haooz.nexioui.motion.rememberMorphTransition
import com.haooz.nexioui.motion.rememberParallelMorphCoordinator
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.navstack.skipDrawWhen
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.window.ScreenCornerRadiiPx
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.LocalGlassInTransit
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.haooz.softglass.melt.GlassMeltGroup
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.ui.Page
import com.nexio.pixiv.ui.PageViewModelScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** 形变进入后多久还没跨过 0.1 进度就判定为「卡住」（毫秒）。 */
private const val MorphStallTimeoutMs = 1000L

/**
 * 浅色主题下形变期间背景压暗上限。
 *
 * 库默认 MORPH_BACKGROUND_DIM_LIGHT_CARD = 0.32：点小卡片（多列瀑布流）进入详情时，卡片只占半屏宽，
 * 周围大片背景被压暗 24%~32% 再被白色详情页盖住，视觉上就是「背景猛地变灰又变白」。
 * 这里压低到 0.12，保留一点点聚焦感，不再明显发灰（深色主题不经过 lightMax，不受影响）。
 */
private const val MorphBackdropDimLightMax = 0.12f

/**
 * 这个形变会话是否已完全展开成不透明全屏页（内容全显、整页底色不透明、未在退出淡出），
 * 即把本层背景和叠在它下面的旧会话完全盖住。
 *
 * 只读形变状态：进度由 1 略降（返回手势 / 退出动画起手）或末段淡出透明度下降时立刻变回 false，
 * 让被盖住的层重新绘制。
 */
private fun ParallelMorphSession<*>.coversScreenOpaque(): Boolean {
    val morph = morph ?: return false
    // 跟手返回时 progress 仍是 1，只有 gesture / scale 在变，必须一起看，否则下层背景在拖动中整块空白。
    return morph.state.value.coversScreenOpaque && morph.exitFadeAlpha.value >= 0.999f
}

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

    /** 收起本层最上层仍在显示的详情浮层（跑退场动画），回到本层背景页面（例如搜索页）。 */
    fun closeTop(): Boolean {
        val session = coordinator.sessions.lastOrNull { !it.exiting } ?: return false
        val morph = session.morph ?: return false
        morph.close()
        return true
    }
}

/** overlayBackdrop 的录制分辨率比例（采样层不需要满分辨率，玻璃采样时本就模糊）。 */
private const val OverlayBackdropRecordScale = 0.5f

private val LocalDetailMorphHosts = staticCompositionLocalOf<MutableMap<String, DetailMorphHostState>> { mutableMapOf() }

/** 取（或创建）某层的形变宿主状态。 */
@Composable
fun rememberDetailMorphHost(layerKey: String): DetailMorphHostState {
    val hosts = LocalDetailMorphHosts.current
    val coordinator = rememberParallelMorphCoordinator<DetailMorphPayload>()
    return remember(layerKey, coordinator) {
        // 路由层重新压栈时组合会重建，rememberCoroutineScope 创建的协调器也是新的；
        // 若沿用表里旧宿主，它的 coordinator 绑着已取消的旧 scope，session.started 永远不会置位，
        // 形变会卡在起点并在 1 秒兜底后退回普通页面栈转场（表现为从搜索页进详情没有连贯动画）。
        val existing = hosts[layerKey]
        if (existing != null && existing.coordinator === coordinator) {
            existing
        } else {
            DetailMorphHostState(layerKey, coordinator).also { hosts[layerKey] = it }
        }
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

/** 主页和小说详情的下一层共用相同的背景缩放、模糊与暗幕。 */
@Composable
internal fun DetailMorphBackdrop(
    novelSessions: NovelCoverSessions?,
    covered: () -> Boolean,
    coordinator: ParallelMorphCoordinator<DetailMorphPayload>? = null,
    content: @Composable () -> Unit,
) {
    val isDark = NexioTheme.isDark
    val blurPx = with(LocalDensity.current) { 12.dp.toPx() }
    LiveMirroredMorphBackdrop(
        shrink = {
            minOf(coordinator?.backdropScale() ?: 1f, 1f - (1f - MORPH_BACKGROUND_SHRINK) * (novelSessions?.progress ?: 0f))
        },
        blurRadiusPx = { maxOf(coordinator?.backdropBlur() ?: 0f, novelSessions?.progress ?: 0f) * blurPx },
        backgroundColor = NexioTheme.colorScheme.surface,
        dimAlpha = {
            maxOf(coordinator?.backdropDim() ?: 0f, MORPH_BACKGROUND_DIM * (novelSessions?.progress ?: 0f))
                .morphDimAlpha(isDark, MorphBackdropDimLightMax)
        },
        dimColor = if (isDark) Color(0xFF2C2C2C) else Color.Black,
        covered = covered,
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
internal fun DetailMorphLayerHost(
    host: DetailMorphHostState,
    novelSessions: NovelCoverSessions? = null,
    isTopLayer: () -> Boolean,
    onForwardBack: () -> Unit,
    screenCornerRadius: ScreenCornerRadiiPx,
    detailContent: @Composable (Page.Detail, () -> Unit, () -> Boolean) -> Unit,
    /** 形变浮层迟迟没有推进（进度卡在 0）时的兜底：会话被强制收掉，页面改走普通页面栈打开。 */
    onMorphStalled: (Page.Detail) -> Unit = {},
    /**
     * 形变浮层之上的宿主级浮层：只给主界面底栏槽位用（让位 / 返回动画要画在扩张或缩回的详情卡片之上，
     * 不被卡片盖住）。顶栏等其他层级不搬进来，留在 Scaffold 原槽位，避免层级错乱。
     *
     * @param overlayBackdrop 形变动画期间逐帧记录「本层实时内容 + 形变浮层」的采样层：
     *   画在浮层之上的玻璃件在 [morphActive] 为 true 时改采样它，玻璃材质才不会因主内容采样层停更而退成实色
     * @param morphActive 本层当前是否有形变会话（进入 / 详情展开 / 退场中）
     */
    overlay: @Composable BoxScope.(overlayBackdrop: GlassBackdrop, morphActive: Boolean) -> Unit = { _, _ -> },
    /** [overlay] 里的玻璃件是否采样 overlayBackdrop；没有玻璃浮层的宿主（页面栈各层）保持 false，形变中不额外录层。 */
    recordOverlayBackdrop: Boolean = false,
    /**
     * 绘制期补录判据的附加条件：overlayBackdrop 只在「浮层上的玻璃真的在画」时才需要录。
     * 主界面传入 `{ !morphDockHidden }`：底栏让位完成后不再录，省掉动画后半程的整屏录层。
     */
    overlayRecordWhile: () -> Boolean = { true },
    content: @Composable () -> Unit,
) {
    val layerKey = host.layerKey
    val layerPageVisible = LocalPageVisible.current
    val coordinator = host.coordinator
    val sessions = coordinator.sessions
    // 稳定引用：避免宿主每次重组都换新 lambda，让 staticCompositionLocal 波及整层内容
    val localMorphActive = remember(coordinator) { { coordinator.hasSessions } }
    // 本层背景（主界面 / 路由页）是否被某个已落定的不透明形变页完全盖住。
    // 被盖住时跳过背景绘制、停掉实时背景录制与页内动效，露出来时自动恢复。
    val backgroundCovered = remember(coordinator, novelSessions) {
        derivedStateOf { novelSessions?.covered == true || coordinator.sessions.any { it.coversScreenOpaque() } }
    }
    // 形变浮层之上的玻璃件（主界面底栏）在形变期间采样 overlayBackdrop：
    // 形变中主内容整体被录进 LiveMirroredMorphBackdrop 的快照层，主内容采样层 contentBackdrop
    // 平时不再刷新，浮层上的玻璃采样它就会退成实色（丢材质）；这里把「实时背景 + 形变浮层」一起录进
    // overlayBackdrop 供浮层上的玻璃采样。只在形变动画（进入 / 退场）进行中逐帧录，空闲时直接画内容、不多录层。
    // 半分辨率录制（recordScale = 0.5）：浮层上的玻璃在形变期间本身处于模糊 / 淡出中，采样半分辨率底图观感无差，
    // 整屏录层的填充量降到 1/4，显著降低动画期间 GPU 负担。
    val overlayBackdrop = rememberLayerBackdrop(recordScale = OverlayBackdropRecordScale)
    val morphAnimating: () -> Boolean = remember(coordinator) {
        {
            val list = coordinator.sessions
            var active = false
            for (i in list.indices) {
                val session = list[i]
                if (session.exiting) {
                    active = true
                    break
                }
                val morph = session.morph
                if (morph == null || morph.animating.value) {
                    active = true
                    break
                }
            }
            active
        }
    }
    val overlayMustRecord: () -> Boolean = remember(morphAnimating, overlayRecordWhile) {
        { morphAnimating() && overlayRecordWhile() }
    }
    val layerBody: @Composable () -> Unit = {
        // 本层实时内容：形变中按协调器聚合进度缩放 + 整屏模糊 + 全屏压暗（空闲时直绘不录层）
        DetailMorphBackdrop(novelSessions, { backgroundCovered.value }, coordinator) {
            // 被上层不透明详情页盖住时整层背景不再绘制（与 NexioNavStack 被盖住的栈层同款）。
            Box(Modifier.fillMaxSize().skipDrawWhen(paused = { backgroundCovered.value })) {
                // 本层背景内容单独一个融球注册表（与 NexioNavStack 每路由页分组的做法一致）：
                // 形变浮层、弹层与本层背景各自隔离，互不把被盖住的隐藏玻璃当成融球邻居
                GlassMeltGroup(modifier = Modifier.fillMaxSize()) {
                    CompositionLocalProvider(
                        LocalDetailMorphLayerKey provides layerKey,
                        LocalInDetailOverlay provides false,
                        // 形变进行中：背景卡片不再自录图层，直接画进实时背景层
                        LocalDetailMorphActive provides localMorphActive,
                        LocalPageVisible provides (layerPageVisible && !backgroundCovered.value),
                    ) {
                        content()
                    }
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
    }
    // 形变浮层最后绘制，处在背景内容层之上：顶栏、弹层与侧栏都在背景内容层里，由浮层统一盖住。
    // 只有宿主级 overlay（主界面底栏槽位）画在浮层之上，让位 / 浮回动画看得见。
    Box(Modifier.fillMaxSize()) {
        if (recordOverlayBackdrop) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(overlayBackdrop, mustRecord = overlayMustRecord),
            ) {
                layerBody()
            }
        } else {
            layerBody()
        }
        // 宿主级浮层画在所有形变会话之上（主界面底栏让位 / 浮回动画）
        overlay(overlayBackdrop, coordinator.hasSessions)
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
    val layerPageVisible = LocalPageVisible.current
    val localMorphActive = remember(coordinator) { { coordinator.hasSessions } }
    // 上层有已落定的不透明形变页时本层被完全盖住：停止绘制并暂停页内自持动效（动图等）；
    // 上层开始返回 / 退出（进度降到 1 以下）就立刻恢复绘制。会话排序里靠后的在上层。
    val covered = remember(session, coordinator) {
        derivedStateOf {
            val list = coordinator.sessions
            val index = list.indexOf(session)
            index >= 0 && (index + 1 until list.size).any { list[it].coversScreenOpaque() }
        }
    }
    val windowSize = LocalWindowInfo.current.containerSize
    // 快照光栅化要一帧：等 frozen 就绪再放行展开，最多等 120ms（失败也能照常动）
    var freezeTimedOut by remember(session.id) { mutableStateOf(false) }
    LaunchedEffect(session.id) {
        delay(120)
        // 快照已冻结就不必再翻状态，避免在展开动画中段无故重组一次浮层。
        if (payload.snapshot?.frozen == null) freezeTimedOut = true
    }
    // 详情内容在动画起步前就组合出来（此时进度还是 0、contentAlpha=0，画面上还是卡片快照，完全不可见）。
    // 缩放开场用的 OobeQuartOut 前 100ms 就冲到 ~50% 进度，若在这时组合/布局整页详情会直接掉一两帧、
    // 放大看起来就是「跳一下」。把这份开销挪到动画开始之前；等详情首帧布局完成（onGloballyPositioned）
    // 再放行 autoStart，动画第一帧起就只有缩放开销，帧间隔均匀。
    var composeDetail by remember(session.id) { mutableStateOf(false) }
    var detailLaidOut by remember(session.id) { mutableStateOf(false) }
    LaunchedEffect(session.id) { composeDetail = true }
    LaunchedEffect(composeDetail) {
        if (!composeDetail) return@LaunchedEffect
        withFrameNanos { }
        detailLaidOut = true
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
            session.started && detailLaidOut &&
                (freezeTimedOut || payload.snapshot?.frozen != null)
        },
        sourceIds = session.sourceIds,
    )
    // 形变包装每帧新建实例、内部 state 稳定；交给协调器时按 state 判等写入
    SideEffect { session.attachMorph(transition) }
    // 只把「打开动画是否落定」这个布尔值暴露给详情页，进度每帧变化不会唤醒或重组内容。
    val settled = remember(transition) {
        derivedStateOf { !transition.animating.value && transition.state.value.progress >= 1f }
    }
    // 看门狗：动画迟迟没有推进（进度停在 0：卡片几何异常 / 自动放行信号没来等）时强制收掉这个会话，
    // 不把用户卡在「一张冻在屏幕上、点不开的缩略图」上——交回页面栈按普通转场打开详情。
    LaunchedEffect(session.id) {
        val reached = withTimeoutOrNull(MorphStallTimeoutMs) {
            snapshotFlow { transition.state.value.progress }.first { it >= 0.1f }
            true
        } == true
        if (!reached) {
            coordinator.onExitFinished(session)
            onMorphStalled(payload.page)
        }
    }

    MorphOverlayPage(
        morph = transition,
        modifier = Modifier.fillMaxSize().skipDrawWhen(paused = { covered.value }),
        snapshot = payload.snapshot,
        sourceShape = ContinuousRoundedRectangle(source.cornerRadiusDp.dp),
        backgroundColor = NexioTheme.colorScheme.surface,
        dimLightMax = MORPH_BACKGROUND_DIM_LIGHT_CARD,
    ) {
        // 展开动画落定前消费浮层内全部触摸：内容此时按整屏布局、只是随形变缩小裁剪，
        // 点击源卡片位置会命中尚未展开完成的详情控件（主图 / 顶栏等），甚至漏到下层源卡再开一层。
        Box(
            Modifier.fillMaxSize().morphEnterShield {
                !settled.value && !transition.animating.value
            },
        ) {
            CompositionLocalProvider(
                LocalDetailMorphLayerKey provides host.layerKey,
                LocalInDetailOverlay provides true,
                LocalDetailMorphActive provides localMorphActive,
                LocalPageVisible provides (layerPageVisible && !covered.value),
                // 形变浮层整树一起缩放/平移：同树采样层相对坐标不变时跳过窗口坐标失效重采样，
                // 模糊与折射参数不变；与采样层不同步移动时 delta 改变，仍照常精确重采。
                LocalGlassInTransit provides true,
            ) {
                Box(Modifier.fillMaxSize()) {
                    if (composeDetail) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .onGloballyPositioned { if (!detailLaidOut) detailLaidOut = true },
                        ) {
                            // 每个形变会话自己的 ViewModel 仓：退场后随会话一起清掉，
                            // 不再挂到 Activity 上常驻（被盖住 / 已退出的详情数据不留在内存里）。
                            PageViewModelScope(layerKey = "morph-${host.layerKey}-${session.id}") {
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
        }
    }
}

/**
 * 形变展开期间吞掉指针事件：事件期读取 [active]，落定后不消费，把触摸正常交还内容。
 * 用 Initial 阶段先于子控件消费，避免详情页可点击区域在缩放错位状态下被点到。
 */
private fun Modifier.morphEnterShield(active: () -> Boolean): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (active()) event.changes.forEach { it.consume() }
        }
    }
}
