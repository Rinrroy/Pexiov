package com.nexio.pixiv.ui.morph

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.SubcomposeLayoutState
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.motion.LiveMirroredMorphBackdrop
import com.haooz.nexioui.motion.LocalMorphSourceExclusions
import com.haooz.nexioui.motion.MORPH_BACKGROUND_DIM
import com.haooz.nexioui.motion.MORPH_BACKGROUND_DIM_LIGHT_CARD
import com.haooz.nexioui.motion.MORPH_BACKGROUND_SHRINK
import com.haooz.nexioui.motion.MorphOverlayPage
import com.haooz.nexioui.motion.MorphSourceKey
import com.haooz.nexioui.motion.MorphTransition
import com.haooz.nexioui.motion.TransitionLayerSnapshot
import com.haooz.nexioui.motion.morphDimAlpha
import com.haooz.nexioui.motion.rememberMorphSourceExclusions
import com.haooz.nexioui.motion.rememberMorphTransition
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
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.Page
import com.nexio.pixiv.ui.RetainedViewModelStores
import com.nexio.pixiv.ui.ScopedViewModelStoreProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
 * 埋层恢复为不可见底页时的分批挂载阶段（0..3，每空闲帧放行 1/4 的相关推荐卡片；
 * `null` 或 `>= DetailRestoreFullStage` 表示正常全量挂载）。
 * 正常新开详情页恒为 `null`，零额外开销；仅恢复深层埋栈底页且被上层不透明页完全盖住时生效，
 * 避免 `premeasure` 在单帧内同步子组合 8 张完整 `IllustTile` 导致 80~120ms 尖峰。
 */
internal val LocalDetailRestoreStage = staticCompositionLocalOf<State<Int>?> { null }

/** 形变详情页里左右滑换了作品时，通知宿主调整返回目标（不再缩回打开时那张卡片）。 */
internal val LocalDetailMorphRetarget = staticCompositionLocalOf<((Illust) -> Unit)?> { null }
internal const val DetailRestoreFullStage = 4
/** 详情叠层退到下层时的默认高斯模糊半径（对齐 MorphOverlayPage 默认 12dp）。 */
private val OverlayBackdropBlurDp = 12.dp

/**
 * 埋层预恢复（`createPausedPrecomposition`）单帧时间预算（2.5ms）：
 * 在 120Hz（8.33ms/帧）设备上为正常渲染留足余量，将整页 DetailScreen 的恢复组合均摊到多个空闲帧，
 * 彻底消除回退时预挂下一层底页导致的单帧 80~120ms 尖峰。
 */
private const val PrecomposeFrameBudgetNanos = 2_500_000L

/**
 * 形变回退栈中每一层的挂载角色（对齐 Jetpack Navigation 3 `NavDisplay` 活跃窗口模型）：
 * - [ActiveMorph]：栈顶活跃页或正在退场动画中的页，持有完整 [MorphTransition] 与 [MorphOverlayPage]；
 * - [Underlay]：紧贴栈顶下方的一层预备底页，不注册 [MorphTransition] / `MorphParticipant`，
 *   仅按上层进度做背景缩放 / 模糊 / 压暗，保证预测性返回与退场零卡顿且消除多层 `DerivedSnapshotState` 风暴；
 * - [Buried]：被两层以上盖住的深层历史，完全从 Composition 卸载以释放节点、GPU 图层与快照缓冲，
 *   滚动位置与 UI 状态交由 `SaveableStateHolder`、业务数据交由宿主托管的 [RetainedViewModelStores] 保存。
 */
internal enum class MorphSlotRole {
    ActiveMorph,
    Underlay,
    Buried,
}

/**
 * 一层形变详情会话的状态条目：由 [DetailMorphHostState] 持有，生命周期独立于单次 Composition。
 */
@Stable
internal class DetailMorphEntry(
    val id: Long,
    val stateKey: String,
    sourceIds: Set<Any>,
    val page: Page.Detail,
    source: MorphSource,
) {
    /**
     * 仅保留源卡片几何信息，剥离 [MorphSource.snapshot] 引用：
     * 快照只由下方可变字段 [snapshot] 单独持有，埋层置空时即可立即释放底层的 `ImageReader` 显存缓冲。
     */
    val originalSource: MorphSource = source.copy(snapshot = null)
    val originalSourceIds: Set<Any> = sourceIds

    /** 当前返回目标：正常是打开时那张卡片；左右滑换了作品后改成全屏（返回变淡出，不缩回旧卡片）。 */
    var source: MorphSource by mutableStateOf(originalSource)
    var sourceIds: Set<Any> by mutableStateOf(sourceIds)

    /** 源卡片的单卡快照；埋入深层时释放以回收 `ImageReader` 显存缓冲。 */
    var snapshot by mutableStateOf<TransitionLayerSnapshot?>(source.snapshot)

    /** 本层是否已至少完成过一次展开落定（从 Underlay / Buried 恢复时跳过开场动画）。 */
    var settledOnce by mutableStateOf(false)

    /** 本层是否正在播放退场动画。 */
    var exiting by mutableStateOf(false)

    /** 当前挂着的形变控制器（仅 [MorphSlotRole.ActiveMorph] 期间非空）。 */
    var morph by mutableStateOf<MorphTransition?>(null)

    /** 开场自动放行闸门（等首帧挂载完毕后再起跳）。 */
    var started by mutableStateOf(false)

    /** 本层当前是否挂载在 Composition 树中。 */
    var mounted by mutableStateOf(true)

    /** 本层挂载时是否降级为轻量底页（不注册 MorphParticipant）。 */
    var demotedToUnderlay by mutableStateOf(false)

    /** 本层曾被埋层卸载过：重新恢复为 Underlay 时启用分批挂载卡片以消除 premeasure 尖峰。 */
    var restoredFromBuried by mutableStateOf(false)

    /** 本层形变控制器的返回拦截是否已就绪（用于区分升格首帧 embedded 窗口，避免快速连按漏退应用）。 */
    var backHandlerReady by mutableStateOf(false)

    /** 当前生效的返回动作（随 ActiveMorph / Underlay 切换原位更新，不触发 DetailScreen 重组）。 */
    var closeHandler: () -> Unit = {}

    /** 当前生效的就绪探针。 */
    var readyProbe: () -> Boolean = { settledOnce }

    /** 传给 DetailScreen 的稳定回调引用，避免升降级时因 lambda 实例变化导致整页重组。 */
    val stableClose: () -> Unit = { closeHandler() }
    val stableReady: () -> Boolean = { settledOnce || readyProbe() }

    /** 被点开的卡片是否与主界面底栏重叠。 */
    val dockOverlap: Boolean = BottomDockBounds.overlaps(source.rect)

    val role: MorphSlotRole
        get() = when {
            !mounted -> MorphSlotRole.Buried
            demotedToUnderlay && !exiting -> MorphSlotRole.Underlay
            else -> MorphSlotRole.ActiveMorph
        }

    /**
     * 这个形变会话是否已完全展开成不透明全屏页（内容全显、整页底色不透明、未在退出淡出），
     * 即把本层背景和叠在它下面的旧会话完全盖住。
     */
    fun coversScreenOpaque(): Boolean {
        if (exiting) return false
        val activeMorph = morph
        if (activeMorph != null) {
            // 跟手返回时 progress 仍是 1，只有 gesture / scale 在变，必须一起看，否则下层背景在拖动中整块空白。
            return activeMorph.state.value.coversScreenOpaque && activeMorph.exitFadeAlpha.value >= 0.999f
        }
        // 已落定的挂载页（Underlay 或升格首帧 SideEffect 绑定 morph 前的瞬间）仍是不透明全屏页。
        return mounted && settledOnce
    }
}

/**
 * 根据当前栈状态纯函数式收敛挂载窗口：
 * - 正在退场的层始终保持 [MorphSlotRole.ActiveMorph]；
 * - 栈顶非退场层在上方无退场层时立刻升格为 [MorphSlotRole.ActiveMorph]，上方有退场层时保持现有角色避免动效中换位；
 * - 紧邻栈顶下方的非退场层（`prevActive`）：
 *   - 尚未挂载时仅在 [allowMountUnderlay] 为 true（空闲帧或紧迫退场）时以 [MorphSlotRole.Underlay] 恢复；
 *   - 已挂载且 [idleSettleReady] 为 true（栈顶已落定且空闲）时降级为 [MorphSlotRole.Underlay]，注销 `MorphParticipant`；
 * - 更深层的历史（`index < prevActive`）：在 [idleSettleReady] 为 true 时彻底卸载（释放布局树、图层与快照位图）。
 */
internal fun reconcileMorphWindow(
    entries: List<DetailMorphEntry>,
    idleSettleReady: Boolean,
    allowMountUnderlay: Boolean,
) {
    if (entries.isEmpty()) return
    val topActiveIndex = entries.indexOfLast { !it.exiting }
    val prevActiveIndex = if (topActiveIndex > 0) {
        (topActiveIndex - 1 downTo 0).firstOrNull { !entries[it].exiting } ?: -1
    } else {
        -1
    }
    val hasExitingAboveTop = entries.indices.any { it > topActiveIndex && entries[it].exiting }

    for (index in entries.indices) {
        val entry = entries[index]
        when {
            entry.exiting -> {
                entry.mounted = true
                entry.demotedToUnderlay = false
            }
            index == topActiveIndex -> {
                entry.mounted = true
                if (!hasExitingAboveTop) {
                    entry.demotedToUnderlay = false
                }
            }
            index == prevActiveIndex -> {
                if (!entry.mounted) {
                    if (allowMountUnderlay) {
                        entry.demotedToUnderlay = true
                        entry.mounted = true
                    }
                } else if (idleSettleReady && !entry.demotedToUnderlay) {
                    entry.demotedToUnderlay = true
                    entry.morph = null
                }
            }
            else -> {
                if (idleSettleReady && entry.mounted) {
                    entry.mounted = false
                    entry.demotedToUnderlay = true
                    entry.restoredFromBuried = true
                    entry.backHandlerReady = false
                    entry.morph = null
                    entry.snapshot = null
                }
            }
        }
    }
}

/**
 * 一层（主界面或某个页面栈层）的详情形变宿主状态。
 *
 * 维护完整的逻辑形变返回栈 [entries]，但仅在 Composition 树中挂载至多 2 层活跃窗口
 * （栈顶 + 紧邻其下的预备底页，外加正在退场的层）；更深层自动卸载并由 `SaveableStateHolder`
 * 与 [viewModelStores] 保存状态，实现深层无限嵌套下的 O(1) CPU、GPU 与内存占用。
 */
@Stable
class DetailMorphHostState internal constructor(
    val layerKey: String,
    internal var scope: CoroutineScope,
) {
    internal val entries = mutableStateListOf<DetailMorphEntry>()
    internal val viewModelStores = RetainedViewModelStores()

    private var nextId = 1L

    /** 永久出栈时由宿主绑定的状态清理回调（释放 SaveableStateHolder 与 movableSlot）。 */
    internal var onEntryDisposed: ((DetailMorphEntry) -> Unit)? = null

    val hasSessions: Boolean get() = entries.isNotEmpty()

    val hasBlockingSession: Boolean get() = entries.any { !it.exiting }

    /**
     * 打开一个形变详情浮层。
     * 详情里的「相关推荐 / 作者的其他作品」再点进一层时，上一层详情还开着（source.inOverlay）：
     * 直接在逻辑栈顶压入新层；主页 / 列表连点仍按原样挡住。同一作品重复点击（双击）也忽略。
     */
    fun open(page: Page.Detail, source: MorphSource): Boolean {
        if (entries.any { !it.exiting && it.page.illust.id == page.illust.id }) return false
        if (!source.inOverlay && hasBlockingSession) return false

        val sourceIds = setOf<Any>(MorphSourceKey(page.illust.id, layerKey))
        // 若同一张卡片刚起手退场又被立刻点开，原地续播而不新建层（对齐 ParallelMorphCoordinator.open）。
        val reopenable = entries.lastOrNull { entry ->
            entry.exiting && entry.morph?.canReopen == true && entry.sourceIds.any { it in sourceIds }
        }
        if (reopenable != null) {
            reopenable.exiting = false
            reopenable.morph?.reopen()
            if (entries.lastOrNull() !== reopenable) {
                entries.remove(reopenable)
                entries.add(reopenable)
            }
            return true
        }

        val id = nextId++
        val entry = DetailMorphEntry(
            id = id,
            stateKey = "morph-$layerKey-$id",
            sourceIds = sourceIds,
            page = page,
            source = source,
        )
        entries.add(entry)
        scope.launch {
            withFrameNanos { }
            entry.started = true
        }
        return true
    }

    internal fun onExitStart(entry: DetailMorphEntry) {
        entry.exiting = true
    }

    internal fun onExitFinished(entry: DetailMorphEntry) {
        if (!entries.remove(entry)) return
        disposeEntryResources(entry)
    }

    /** 立即关闭指定条目：有活形变控制器则走退场动画，尚未挂载则直接出栈。 */
    internal fun closeEntry(entry: DetailMorphEntry): Boolean {
        val morph = entry.morph
        if (morph != null) {
            morph.close()
            return true
        }
        if (entry in entries) {
            onExitFinished(entry)
            return true
        }
        return false
    }

    /** 强制清空本层全部会话（页面栈被外部重置 / 该层出栈时调用）。 */
    fun clear() {
        val snapshot = entries.toList()
        entries.clear()
        snapshot.forEach { disposeEntryResources(it) }
        viewModelStores.clearAll()
    }

    /** 收起本层最上层仍在显示的详情浮层（跑退场动画），回到本层背景页面（例如搜索页）。 */
    fun closeTop(): Boolean {
        val entry = entries.lastOrNull { !it.exiting } ?: return false
        return closeEntry(entry)
    }

    /** 仅对挂着活 [MorphTransition] 的顶层会话聚合背景缩放（活跃参与者恒为 1~2，O(1)）。 */
    internal fun backdropScale(): Float {
        var scale = 1f
        for (i in entries.indices) {
            val morph = entries[i].morph ?: continue
            val value = morph.backgroundScale.value
            if (value < scale) scale = value
        }
        return scale
    }

    internal fun backdropBlur(): Float {
        var blur = 0f
        for (i in entries.indices) {
            val morph = entries[i].morph ?: continue
            val value = morph.backgroundBlur.value
            if (value > blur) blur = value
        }
        return blur
    }

    internal fun backdropDim(): Float {
        var dim = 0f
        for (i in entries.indices) {
            val morph = entries[i].morph ?: continue
            val value = morph.state.value.bgAlpha
            if (value > dim) dim = value
        }
        return dim
    }

    /** 主页底栏退场/回弹进度：深度 ≥2 时恒为 1（底栏隐藏），深度 1 时跟随该层形变进度。 */
    internal fun dockProgress(): Float {
        var nonExitingCount = 0
        var maxProgress = 0f
        for (i in entries.indices) {
            val entry = entries[i]
            if (!entry.exiting) nonExitingCount++
            if (nonExitingCount >= 2) return 1f
            val p = entry.morph?.state?.value?.progress ?: if (!entry.exiting && entry.settledOnce) 1f else 0f
            if (p > maxProgress) maxProgress = p
        }
        return maxProgress.coerceAtMost(1f)
    }

    internal fun trimBuriedViewModels() {
        val pinned = HashSet<String>(4)
        for (i in entries.indices) {
            val entry = entries[i]
            if (entry.mounted) pinned.add(entry.stateKey)
        }
        viewModelStores.trimBuried(pinned)
    }

    private fun disposeEntryResources(entry: DetailMorphEntry) {
        entry.morph = null
        entry.snapshot = null
        viewModelStores.remove(entry.stateKey)
        onEntryDisposed?.invoke(entry)
    }
}

/** overlayBackdrop 的录制分辨率比例（采样层不需要满分辨率，玻璃采样时本就模糊）。 */
private const val OverlayBackdropRecordScale = 0.5f

private val LocalDetailMorphHosts = staticCompositionLocalOf<MutableMap<String, DetailMorphHostState>> { mutableMapOf() }

/** 取（或创建）某层的形变宿主状态。 */
@Composable
fun rememberDetailMorphHost(layerKey: String): DetailMorphHostState {
    val hosts = LocalDetailMorphHosts.current
    val scope = rememberCoroutineScope()
    val host = remember(layerKey) {
        // 路由层因埋层卸载后重新挂载时沿用原宿主（保留其详情栈与 ViewModel 仓），
        // 只在下方把新组合的协程作用域刷新到宿主上，避免旧 scope 取消导致新开形变卡在起点。
        hosts[layerKey] ?: DetailMorphHostState(layerKey, scope).also { hosts[layerKey] = it }
    }
    SideEffect {
        host.scope = scope
        if (hosts[layerKey] !== host) hosts[layerKey] = host
    }
    return host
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
    morphHost: DetailMorphHostState? = null,
    content: @Composable () -> Unit,
) {
    val isDark = NexioTheme.isDark
    val blurPx = with(LocalDensity.current) { OverlayBackdropBlurDp.toPx() }
    LiveMirroredMorphBackdrop(
        shrink = {
            minOf(morphHost?.backdropScale() ?: 1f, 1f - (1f - MORPH_BACKGROUND_SHRINK) * (novelSessions?.progress ?: 0f))
        },
        blurRadiusPx = { maxOf(morphHost?.backdropBlur() ?: 0f, novelSessions?.progress ?: 0f) * blurPx },
        backgroundColor = NexioTheme.colorScheme.surface,
        dimAlpha = {
            maxOf(morphHost?.backdropDim() ?: 0f, MORPH_BACKGROUND_DIM * (novelSessions?.progress ?: 0f))
                .morphDimAlpha(isDark, MorphBackdropDimLightMax)
        },
        dimColor = if (isDark) Color(0xFF2C2C2C) else Color.Black,
        covered = covered,
        content = content,
    )
}

/**
 * 某层的形变宿主：包裹本层内容并提供实时镜像背景与活跃窗口形变浮层。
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
     * 不被卡片盖住）。
     */
    overlay: @Composable BoxScope.(overlayBackdrop: GlassBackdrop, morphActive: Boolean) -> Unit = { _, _ -> },
    /** [overlay] 里的玻璃件是否采样 overlayBackdrop；没有玻璃浮层的宿主（页面栈各层）保持 false，形变中不额外录层。 */
    recordOverlayBackdrop: Boolean = false,
    /** 绘制期补录判据的附加条件：overlayBackdrop 只在「浮层上的玻璃真的在画」时才需要录。 */
    overlayRecordWhile: () -> Boolean = { true },
    /**
     * 本层的小说封面形变浮层槽位：画在背景与本层详情形变浮层之上、[overlay]（底栏）之下，
     * 与详情形变同层，底栏才能盖在扩张 / 缩回的页面上做让位与浮回。
     */
    novelOverlay: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val layerKey = host.layerKey
    val layerPageVisible = LocalPageVisible.current
    val entries = host.entries
    val saveableStateHolder = rememberSaveableStateHolder()
    val latestDetailContent = rememberUpdatedState(detailContent)
    val subcomposeState = remember(host) { SubcomposeLayoutState() }
    val lastConstraints = remember(host) { arrayOfNulls<Constraints>(1) }
    val precomposedSlots = remember(host) { HashMap<Long, SubcomposeLayoutState.PrecomposedSlotHandle>() }
    val activePaused = remember(host) { HashMap<Long, SubcomposeLayoutState.PausedPrecomposition>() }

    DisposableEffect(host, saveableStateHolder) {
        val cleanup: (DetailMorphEntry) -> Unit = { removed ->
            activePaused.remove(removed.id)?.cancel()
            precomposedSlots.remove(removed.id)?.dispose()
            saveableStateHolder.removeState(removed.stateKey)
        }
        host.onEntryDisposed = cleanup
        onDispose {
            activePaused.values.toList().forEach { it.cancel() }
            activePaused.clear()
            precomposedSlots.values.toList().forEach { it.dispose() }
            precomposedSlots.clear()
            if (host.onEntryDisposed === cleanup) host.onEntryDisposed = null
        }
    }

    fun isCurrentTopOrPrev(entryId: Long): Boolean {
        val topIdx = entries.indexOfLast { !it.exiting }
        val prevIdx = if (topIdx > 0) (topIdx - 1 downTo 0).firstOrNull { !entries[it].exiting } ?: -1 else -1
        return entries.getOrNull(topIdx)?.id == entryId || entries.getOrNull(prevIdx)?.id == entryId
    }

    fun pruneStalePrecomposed() {
        val pausedIter = activePaused.entries.iterator()
        while (pausedIter.hasNext()) {
            val (id, paused) = pausedIter.next()
            val entry = entries.firstOrNull { it.id == id }
            if (entry == null || entry.mounted || !isCurrentTopOrPrev(id)) {
                paused.cancel()
                pausedIter.remove()
            }
        }
        val slotIter = precomposedSlots.entries.iterator()
        while (slotIter.hasNext()) {
            val (id, handle) = slotIter.next()
            val entry = entries.firstOrNull { it.id == id }
            // entry.mounted == true 时该槽位正等待 SubcomposeLayout 下一次测量原位接管，不可提前 dispose。
            if (entry == null || !isCurrentTopOrPrev(id)) {
                handle.dispose()
                slotIter.remove()
            }
        }
    }

    fun finishPausedForMount(entryId: Long) {
        activePaused.remove(entryId)?.let { paused ->
            while (!paused.isComplete) paused.resume { false }
            precomposedSlots[entryId] = paused.apply()
        }
    }

    // 活跃窗口即时不变量协程（永不挂起等帧）：
    // - 栈顶未挂载（例如退场期间用户直接关掉了底页）或需从 Underlay 升格时首帧立即处理；
    // - 紧迫返回（上层正在退场或不再不透明）时立即补完已有预组合并挂载下一层底页，不被空闲延迟阻塞。
    LaunchedEffect(host) {
        snapshotFlow {
            val topIndex = entries.indexOfLast { !it.exiting }
            val top = entries.getOrNull(topIndex)
            val prevIndex = if (topIndex > 0) (topIndex - 1 downTo 0).firstOrNull { !entries[it].exiting } ?: -1 else -1
            val prev = entries.getOrNull(prevIndex)
            val hasExiting = entries.any { it.exiting }
            val topOpaque = top?.coversScreenOpaque() == true
            val needMountTop = top != null && !top.mounted
            val needPromoteTop = top != null && !hasExiting && top.demotedToUnderlay
            val urgentPrevId = if (prev != null && !prev.mounted && (hasExiting || !topOpaque)) prev.id else -1L
            ImmediateWindowAction(
                topId = top?.id ?: -1L,
                needMountTop = needMountTop,
                needPromoteTop = needPromoteTop,
                urgentPrevId = urgentPrevId,
            )
        }.collect { action ->
            if (action.needMountTop || action.needPromoteTop) {
                if (action.topId >= 0L) finishPausedForMount(action.topId)
                reconcileMorphWindow(
                    entries = entries,
                    idleSettleReady = false,
                    allowMountUnderlay = false,
                )
            }
            if (action.urgentPrevId >= 0L) {
                finishPausedForMount(action.urgentPrevId)
                reconcileMorphWindow(
                    entries = entries,
                    idleSettleReady = false,
                    allowMountUnderlay = true,
                )
            }
            pruneStalePrecomposed()
        }
    }

    // 空闲维护与分帧预恢复协程（collectLatest：一旦有新压栈或退场立刻取消旧的延迟/预组合任务）：
    // - 栈顶落定后延迟 2 帧再卸载更深埋层并将次顶层降级为轻量 Underlay，避免动画途中触发 onForgotten；
    // - 栈顶退场结束后使用 Jetpack Compose 官方 `SubcomposeLayoutState.createPausedPrecomposition`
    //   按 2.5ms/帧时间预算分帧预组合下一层底页，彻底消除同步重挂造成的单帧长卡顿。
    LaunchedEffect(host) {
        snapshotFlow {
            val topIndex = entries.indexOfLast { !it.exiting }
            val top = entries.getOrNull(topIndex)
            val prevIndex = if (topIndex > 0) (topIndex - 1 downTo 0).firstOrNull { !entries[it].exiting } ?: -1 else -1
            val prev = entries.getOrNull(prevIndex)
            val hasExiting = entries.any { it.exiting }
            val topOpaque = top?.coversScreenOpaque() == true
            val hasBuriedMounted = entries.indices.any { idx ->
                idx < prevIndex && !entries[idx].exiting && entries[idx].mounted
            }
            val needsDemotePrev = prev != null && prev.mounted && !prev.demotedToUnderlay
            val needsMountPrev = prev != null && !prev.mounted
            when {
                hasExiting || !topOpaque -> IdleWindowTask.None
                hasBuriedMounted || needsDemotePrev -> IdleWindowTask.Settle(top?.id ?: -1L)
                needsMountPrev -> IdleWindowTask.Precompose(prev.id)
                else -> IdleWindowTask.None
            }
        }.collectLatest { task ->
            when (task) {
                IdleWindowTask.None -> pruneStalePrecomposed()
                is IdleWindowTask.Settle -> {
                    // 等两帧动画完全静默后再卸载深层 / 降级次顶，不抢动画帧预算。
                    withFrameNanos { }
                    withFrameNanos { }
                    val stillIdle = entries.none { it.exiting } &&
                        entries.lastOrNull { !it.exiting }?.coversScreenOpaque() == true
                    if (stillIdle) {
                        reconcileMorphWindow(
                            entries = entries,
                            idleSettleReady = true,
                            allowMountUnderlay = false,
                        )
                        pruneStalePrecomposed()
                        host.trimBuriedViewModels()
                    }
                }
                is IdleWindowTask.Precompose -> {
                    // 等 3 帧让刚结束的退场与升格完全稳住，再用 PausableComposition 分帧预热下一层底页。
                    repeat(3) { withFrameNanos { } }
                    val target = entries.firstOrNull { it.id == task.prevId } ?: return@collectLatest
                    val curTopIndex = entries.indexOfLast { !it.exiting }
                    val curPrevIndex = if (curTopIndex > 0) {
                        (curTopIndex - 1 downTo 0).firstOrNull { !entries[it].exiting } ?: -1
                    } else {
                        -1
                    }
                    if (entries.getOrNull(curPrevIndex) !== target || target.mounted || entries.any { it.exiting }) {
                        return@collectLatest
                    }
                    target.demotedToUnderlay = true
                    if (lastConstraints[0] == null) {
                        target.mounted = true
                        return@collectLatest
                    }
                    try {
                        val paused = activePaused.getOrPut(target.id) {
                            subcomposeState.createPausedPrecomposition(target.id) {
                                DetailMorphEntrySlot(
                                    entry = target,
                                    host = host,
                                    saveableStateHolder = saveableStateHolder,
                                    latestDetailContent = latestDetailContent,
                                    isTopLayer = isTopLayer,
                                    onForwardBack = onForwardBack,
                                    screenCornerRadius = screenCornerRadius,
                                    onMorphStalled = onMorphStalled,
                                )
                            }
                        }
                        while (!paused.isComplete) {
                            if (target.mounted || !isCurrentTopOrPrev(target.id)) {
                                return@collectLatest
                            }
                            withFrameNanos { frameNanos ->
                                val deadline = frameNanos + PrecomposeFrameBudgetNanos
                                paused.resume { System.nanoTime() >= deadline }
                            }
                        }
                        if (target.mounted || !isCurrentTopOrPrev(target.id)) {
                            return@collectLatest
                        }
                        activePaused.remove(target.id)
                        val handle = paused.apply()
                        precomposedSlots[target.id] = handle
                        // 将 premeasure 与 apply 错开到下一帧，避免单帧同时承担提交 + 首次网格测量。
                        withFrameNanos { }
                        val latestTopIdx = entries.indexOfLast { !it.exiting }
                        val latestPrevIdx = if (latestTopIdx > 0) {
                            (latestTopIdx - 1 downTo 0).firstOrNull { !entries[it].exiting } ?: -1
                        } else {
                            -1
                        }
                        if (entries.getOrNull(latestPrevIdx) === target && !target.mounted && entries.none { it.exiting }) {
                            val c = lastConstraints[0]
                            if (c != null && handle.placeablesCount > 0) {
                                handle.premeasure(0, c)
                            }
                            target.demotedToUnderlay = true
                            target.mounted = true
                        }
                    } finally {
                        pruneStalePrecomposed()
                    }
                }
            }
        }
    }

    // 稳定引用：避免宿主每次重组都换新 lambda，让 staticCompositionLocal 波及整层内容
    val localMorphActive = remember(host) { { host.hasSessions } }
    // 本层背景（主界面 / 路由页）是否被某个已落定的不透明形变页完全盖住。
    // 深度 >= 2 时必然存在已落定全屏详情底页遮挡背景，背景始终保持跳过绘制。
    val backgroundCovered = remember(host, novelSessions) {
        derivedStateOf {
            novelSessions?.covered == true ||
                entries.count { !it.exiting } >= 2 ||
                entries.any { it.coversScreenOpaque() }
        }
    }
    val overlayBackdrop = rememberLayerBackdrop(recordScale = OverlayBackdropRecordScale)
    val overlayMustRecord: () -> Boolean = remember(host, overlayRecordWhile, novelSessions) {
        {
            if (!overlayRecordWhile()) {
                false
            } else {
                val top = entries.lastOrNull()
                val morphRecording = top != null && (top.exiting || !top.coversScreenOpaque())
                // 小说封面正在展开 / 收回时（进度 0..1）底栏压在形变页面上，采样层也得跟着录。
                val novelProgress = novelSessions?.progress ?: 0f
                morphRecording || (novelProgress > 0f && novelProgress < 1f)
            }
        }
    }
    // 兜底返回拦截：正常情况下由栈顶 ActiveMorph 的 NavigationBack 接管（含预测性返回）；
    // 仅在升降级首帧（约 1 帧 embedded 过渡窗口）短暂兜底，避免快速连按返回穿透到 Activity。
    val needsFallbackBack by remember(host, isTopLayer) {
        derivedStateOf {
            isTopLayer() && entries.isNotEmpty() && entries.none { it.backHandlerReady }
        }
    }
    BackHandler(enabled = needsFallbackBack) {
        host.closeTop()
    }

    val layerBody: @Composable () -> Unit = {
        DetailMorphBackdrop(novelSessions, { backgroundCovered.value }, host) {
            Box(Modifier.fillMaxSize().skipDrawWhen(paused = { backgroundCovered.value })) {
                GlassMeltGroup(modifier = Modifier.fillMaxSize()) {
                    CompositionLocalProvider(
                        LocalDetailMorphLayerKey provides layerKey,
                        LocalInDetailOverlay provides false,
                        LocalDetailMorphActive provides localMorphActive,
                        LocalPageVisible provides (layerPageVisible && !backgroundCovered.value),
                    ) {
                        content()
                    }
                }
            }
        }

        // 小说封面形变浮层：画在本层内容之上、本层详情形变浮层与底栏之下，
        // 从小说详情再打开的详情浮层仍能自然盖在它上面，底栏也压在它的展开 / 收回动画之上。
        novelOverlay()

        // 只挂载活跃窗口（mounted == true）的条目（常规稳态仅 2 层：Underlay + ActiveMorph）；
        // 经 SubcomposeLayout 托管后，分帧预组合好的槽位在此直接被原位接管，零重复组合。
        if (entries.isNotEmpty()) {
            SubcomposeLayout(state = subcomposeState, modifier = Modifier.fillMaxSize()) { constraints ->
                lastConstraints[0] = constraints
                val placeables = ArrayList<Placeable>(4)
                for (i in entries.indices) {
                    val entry = entries[i]
                    if (!entry.mounted) continue
                    // 槽位被 SubcomposeLayout 正式接管后从暂存表移除，交由布局树管理其生命周期。
                    precomposedSlots.remove(entry.id)
                    val measurables = subcompose(entry.id) {
                        DetailMorphEntrySlot(
                            entry = entry,
                            host = host,
                            saveableStateHolder = saveableStateHolder,
                            latestDetailContent = latestDetailContent,
                            isTopLayer = isTopLayer,
                            onForwardBack = onForwardBack,
                            screenCornerRadius = screenCornerRadius,
                            onMorphStalled = onMorphStalled,
                        )
                    }
                    for (m in measurables) {
                        placeables.add(m.measure(constraints))
                    }
                }
                layout(constraints.maxWidth, constraints.maxHeight) {
                    for (p in placeables) {
                        p.placeRelative(0, 0)
                    }
                }
            }
        }
    }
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
        // novelSessions.items 只随会话增删变化，不会每帧重组；底栏在小说形变期间改采形变采样层。
        overlay(overlayBackdrop, host.hasSessions || novelSessions?.items?.isNotEmpty() == true)
    }
}

private data class ImmediateWindowAction(
    val topId: Long,
    val needMountTop: Boolean,
    val needPromoteTop: Boolean,
    val urgentPrevId: Long,
)

private sealed interface IdleWindowTask {
    data object None : IdleWindowTask
    data class Settle(val topId: Long) : IdleWindowTask
    data class Precompose(val prevId: Long) : IdleWindowTask
}

@Composable
private fun DetailMorphEntrySlot(
    entry: DetailMorphEntry,
    host: DetailMorphHostState,
    saveableStateHolder: SaveableStateHolder,
    latestDetailContent: State<@Composable (Page.Detail, () -> Unit, () -> Boolean) -> Unit>,
    isTopLayer: () -> Boolean,
    onForwardBack: () -> Unit,
    screenCornerRadius: ScreenCornerRadiiPx,
    onMorphStalled: (Page.Detail) -> Unit,
) {
    val entries = host.entries
    val covered = remember(entry, host) {
        derivedStateOf {
            val index = entries.indexOf(entry)
            index >= 0 && (index + 1 until entries.size).any { entries[it].coversScreenOpaque() }
        }
    }
    // 仅从深层埋栈恢复且被上层完全盖住时启用 4 帧分批放行；一旦露出（!covered）在同帧内同步全量放行，
    // 消除快速连退时的 1 帧灰块闪烁，同时保持 LocalDetailRestoreStage 实例在升降级间恒定不触发静态局部重组。
    val restoreStage = remember(entry.id) {
        mutableIntStateOf(if (entry.restoredFromBuried) 0 else DetailRestoreFullStage)
    }
    val effectiveRestoreStage = remember(entry.id, covered, restoreStage) {
        derivedStateOf {
            if (!covered.value) DetailRestoreFullStage else restoreStage.intValue
        }
    }
    LaunchedEffect(entry.id, restoreStage) {
        if (restoreStage.intValue >= DetailRestoreFullStage) return@LaunchedEffect
        snapshotFlow { covered.value }.collectLatest { isCovered ->
            if (!isCovered) {
                restoreStage.intValue = DetailRestoreFullStage
                entry.restoredFromBuried = false
            } else {
                while (restoreStage.intValue < DetailRestoreFullStage) {
                    withFrameNanos { }
                    restoreStage.intValue++
                }
                entry.restoredFromBuried = false
            }
        }
    }

    // 在 ActiveMorph 与 Underlay 之间升降级时原位迁移整棵 DetailScreen 子树，
    // 零重组、零重建列表、零闪烁；条目埋层离开槽位时自动触发 SaveableState 保存并释放节点。
    val bodySlot = remember(entry.id) {
        movableContentOf {
            saveableStateHolder.SaveableStateProvider(entry.stateKey) {
                ScopedViewModelStoreProvider(host.viewModelStores, entry.stateKey) {
                    latestDetailContent.value(
                        entry.page,
                        entry.stableClose,
                        entry.stableReady,
                    )
                }
            }
        }
    }
    GlassMeltGroup(modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalDetailRestoreStage provides effectiveRestoreStage) {
            if (entry.demotedToUnderlay && !entry.exiting) {
                DetailMorphUnderlay(
                    entry = entry,
                    host = host,
                    covered = covered,
                    bodySlot = bodySlot,
                )
            } else {
                DetailMorphSessionOverlay(
                    entry = entry,
                    host = host,
                    covered = covered,
                    isTopLayer = isTopLayer,
                    onForwardBack = onForwardBack,
                    screenCornerRadius = screenCornerRadius,
                    bodySlot = bodySlot,
                    onMorphStalled = onMorphStalled,
                )
            }
        }
    }
}

/**
 * 紧贴栈顶下方的轻量预备底页：不调用 `rememberMorphTransition`、不向全局
 * `MorphSourceExclusions.participants` 注册参与者，彻底消除多层套娃时的
 * `DerivedSnapshotState` 递归风暴与 `order` 冲突；借助 [LiveMirroredMorphBackdrop]
 * 将底页录进单层平铺 GraphicsLayer 后再做缩放 / 模糊 / 压暗，避免对 300+ 节点子树逐帧触发
 * `RectManager.insertOrUpdateTransformedNodeSubhierarchy`。
 */
@Composable
private fun DetailMorphUnderlay(
    entry: DetailMorphEntry,
    host: DetailMorphHostState,
    covered: State<Boolean>,
    bodySlot: @Composable () -> Unit,
) {
    val entries = host.entries
    val layerPageVisible = LocalPageVisible.current
    val localMorphActive = remember(host) { { host.hasSessions } }
    val isDark = NexioTheme.isDark
    val blurMaxPx = with(LocalDensity.current) { OverlayBackdropBlurDp.toPx() }
    val dimColor = if (isDark) Color(0xFF2C2C2C) else Color.Black

    SideEffect {
        entry.closeHandler = { host.closeEntry(entry) }
        entry.readyProbe = { true }
    }

    LiveMirroredMorphBackdrop(
        shrink = {
            val index = entries.indexOf(entry)
            var scale = 1f
            if (index >= 0) {
                for (i in index + 1 until entries.size) {
                    val upper = entries[i].morph ?: continue
                    val s = upper.backgroundScale.value
                    if (s < scale) scale = s
                }
            }
            scale
        },
        blurRadiusPx = {
            val index = entries.indexOf(entry)
            var blur = 0f
            if (index >= 0) {
                for (i in index + 1 until entries.size) {
                    val upper = entries[i].morph ?: continue
                    val b = upper.backgroundBlur.value
                    if (b > blur) blur = b
                }
            }
            blur * blurMaxPx
        },
        backgroundColor = NexioTheme.colorScheme.surface,
        dimAlpha = {
            val index = entries.indexOf(entry)
            var dim = 0f
            if (index >= 0) {
                for (i in index + 1 until entries.size) {
                    val upper = entries[i].morph ?: continue
                    val d = upper.state.value.bgAlpha
                    if (d > dim) dim = d
                }
            }
            dim.morphDimAlpha(isDark, MORPH_BACKGROUND_DIM_LIGHT_CARD)
        },
        dimColor = dimColor,
        covered = { covered.value },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .skipDrawWhen(paused = { covered.value })
                .background(NexioTheme.colorScheme.surface),
        ) {
            CompositionLocalProvider(
                LocalDetailMorphLayerKey provides host.layerKey,
                LocalInDetailOverlay provides true,
                LocalDetailMorphActive provides localMorphActive,
                LocalPageVisible provides (layerPageVisible && !covered.value),
                LocalGlassInTransit provides true,
            ) {
                bodySlot()
            }
        }
    }
}

@Composable
private fun DetailMorphSessionOverlay(
    entry: DetailMorphEntry,
    host: DetailMorphHostState,
    covered: State<Boolean>,
    isTopLayer: () -> Boolean,
    onForwardBack: () -> Unit,
    screenCornerRadius: ScreenCornerRadiiPx,
    bodySlot: @Composable () -> Unit,
    onMorphStalled: (Page.Detail) -> Unit,
) {
    val source = entry.source
    val entries = host.entries
    val layerPageVisible = LocalPageVisible.current
    val localMorphActive = remember(host) { { host.hasSessions } }
    // 从 Underlay 升格回栈顶的已落定页：首帧以 embedded=true 初始化全部 Animatable 为 1f，
    // 紧接着在 LaunchedEffect 翻回 embedded=false 恢复返回键与预测性返回，不重播开场动画。
    val startOpen = remember(entry.id) { entry.settledOnce }
    var initialEmbedded by remember(entry.id) { mutableStateOf(startOpen) }
    LaunchedEffect(entry.id) {
        if (initialEmbedded) initialEmbedded = false
    }

    val windowSize = LocalWindowInfo.current.containerSize
    // 左右滑到别的作品后再返回：没有那张卡片的形变源，改成整屏目标（淡出返回），避免缩回原来那张卡。
    val retarget: (Illust) -> Unit = remember(entry.id, windowSize) {
        { work ->
            if (!entry.exiting) {
                if (work.id == entry.page.illust.id) {
                    entry.source = entry.originalSource
                    entry.sourceIds = entry.originalSourceIds
                } else {
                    // 目标矩形放在屏幕右侧外：退场变成与页面栈返回一致的「整页向右滑出」，
                    // 不再缩回打开时那张卡片，也不是没有动画地凭空消失。
                    val width = windowSize.width.toFloat()
                    val height = windowSize.height.toFloat()
                    entry.source = MorphSource(Rect(width, 0f, width * 2f, height), 0f, host.layerKey, false, null)
                    entry.sourceIds = emptySet()
                    entry.snapshot = null
                }
            }
        }
    }
    var freezeTimedOut by remember(entry.id) { mutableStateOf(false) }
    LaunchedEffect(entry.id) {
        if (startOpen) return@LaunchedEffect
        val snapshot = entry.snapshot ?: return@LaunchedEffect
        if (snapshot.frozen != null) return@LaunchedEffect
        delay(120)
        if (snapshot.frozen == null) freezeTimedOut = true
    }
    var composeDetail by remember(entry.id) { mutableStateOf(startOpen) }
    var detailLaidOut by remember(entry.id) { mutableStateOf(startOpen) }
    LaunchedEffect(entry.id) {
        if (!composeDetail) composeDetail = true
    }
    LaunchedEffect(composeDetail) {
        if (!composeDetail || detailLaidOut) return@LaunchedEffect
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
        onBackStart = { host.onExitStart(entry) },
        onBack = { host.onExitFinished(entry) },
        // 本层不是栈顶（详情上又压了普通页面）时，返回事件转发为页面栈出栈（§13.3 宿主返回拦截）
        interceptBack = {
            if (!isTopLayer()) {
                onForwardBack()
                true
            } else {
                false
            }
        },
        embedded = initialEmbedded,
        autoStart = !startOpen,
        autoStartSignal = if (startOpen) {
            null
        } else {
            {
                entry.started && detailLaidOut &&
                    (entry.snapshot == null || freezeTimedOut || entry.snapshot?.frozen != null)
            }
        },
        predictiveBackEnabled = { !AppSettings.disablePredictiveBack && isTopLayer() },
        sourceIds = entry.sourceIds,
        // 返回目标直接从 entry.source 读：左右滑换作品后立刻生效，不必等重组才更新几何。
        sourceBounds = { entry.source.rect },
    )
    // 只把「打开动画是否落定」这个布尔值暴露给详情页，进度每帧变化不会唤醒或重组内容。
    val settled = remember(transition) {
        derivedStateOf { startOpen || (!transition.animating.value && transition.state.value.progress >= 1f) }
    }
    SideEffect {
        if (entry.morph !== transition) entry.morph = transition
        entry.backHandlerReady = !initialEmbedded
        entry.closeHandler = { transition.close() }
        entry.readyProbe = { settled.value }
    }
    DisposableEffect(entry.id) {
        onDispose {
            entry.backHandlerReady = false
            if (entry.morph === transition) entry.morph = null
        }
    }
    LaunchedEffect(entry.id, transition) {
        if (!entry.settledOnce) {
            snapshotFlow { settled.value }.first { it }
            entry.settledOnce = true
        }
    }
    // 看门狗：动画迟迟没有推进时强制收掉这个会话，交回页面栈按普通转场打开详情。
    LaunchedEffect(entry.id) {
        if (startOpen) return@LaunchedEffect
        val reached = withTimeoutOrNull(MorphStallTimeoutMs) {
            snapshotFlow { entry.exiting || transition.state.value.progress >= 0.1f }.first { it }
            true
        } == true
        if (!reached && !entry.exiting && entry in entries) {
            host.onExitFinished(entry)
            onMorphStalled(entry.page)
        }
    }

    MorphOverlayPage(
        morph = transition,
        modifier = Modifier.fillMaxSize().skipDrawWhen(paused = { covered.value }),
        snapshot = entry.snapshot,
        sourceShape = remember(source.cornerRadiusDp) { ContinuousRoundedRectangle(source.cornerRadiusDp.dp) },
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
                LocalDetailMorphRetarget provides retarget,
                LocalPageVisible provides (layerPageVisible && !covered.value),
                LocalGlassInTransit provides true,
            ) {
                Box(Modifier.fillMaxSize()) {
                    if (composeDetail) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .onGloballyPositioned { if (!detailLaidOut) detailLaidOut = true },
                        ) {
                            bodySlot()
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
