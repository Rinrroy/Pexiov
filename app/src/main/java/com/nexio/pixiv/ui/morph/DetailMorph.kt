package com.nexio.pixiv.ui.morph

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toIntSize
import com.haooz.nexioui.motion.MorphSourceKey
import com.haooz.nexioui.motion.TransitionLayerSnapshot
import com.haooz.nexioui.motion.freezeSource
import com.haooz.nexioui.motion.morphSourceExclusion
import com.haooz.nexioui.motion.morphSourceExclusions
import com.haooz.nexioui.navstack.LocalPageVisible
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** 主界面（主内容层）的形变宿主层 key；页面栈层的 key 为对应路由键。 */
const val MAIN_MORPH_LAYER_KEY = "main"

/** 当前组合处在哪一层（主界面 / 某个页面栈层），用于给源卡片 key 加上作用域。 */
val LocalDetailMorphLayerKey = staticCompositionLocalOf { MAIN_MORPH_LAYER_KEY }

/** 当前组合是否处在已打开的形变详情浮层里（这时源卡片不在宿主层的背景内容里，不能录快照）。 */
val LocalInDetailOverlay = staticCompositionLocalOf { false }

/**
 * 当前宿主层是否有形变会话在进行。只在绘制期调用（读的是快照状态），
 * 形变期间背景页面不再让每张卡片各自录一层 GraphicsLayer，直接画进库的实时背景层。
 */
val LocalDetailMorphActive = staticCompositionLocalOf<() -> Boolean> { { false } }

/** 源卡片登记信息：根坐标矩形 + 自身圆角（dp），形变起点按它裁切。 */
data class MorphSource(
    val rect: Rect,
    val cornerRadiusDp: Float = 20f,
    /** 源卡片所在的宿主层：主界面 [MAIN_MORPH_LAYER_KEY] 或页面栈路由 key。 */
    val layerKey: String = MAIN_MORPH_LAYER_KEY,
    /** 源卡片是否在已经打开的形变浮层里（嵌套详情）。 */
    val inOverlay: Boolean = false,
    /** 源卡片自己的图层快照（逐卡录制，不是整页截图）。 */
    val snapshot: TransitionLayerSnapshot? = null,
)

/**
 * 主界面底栏（竖屏胶囊 / 横屏胶囊 + 搜索圆钮）在根坐标里的位置登记表。
 *
 * 底栏组件在布局时把自身实际占位写进来（见 PexiovBottomBar / PexiovLandscapeBar 的 dockBoundsKey）；
 * 卡片被点击时用源卡片矩形与它求交集，判断这张卡片是不是就压在底栏位置上：
 * - 与底栏重叠的卡片：放大时卡片会从底栏后面穿过去，底栏退场走 400ms 完整 dock 过渡（缩放 + 模糊 + 淡出）；
 * - 其余位置的卡片：底栏只做 100ms 快速淡出。
 * 只由主界面底栏写入，材质设置页等处的预览底栏不登记。
 */
object BottomDockBounds {
    private val rects = LinkedHashMap<String, Rect>()

    fun put(key: String, rect: Rect?) {
        if (rect == null || rect.isEmpty) rects.remove(key) else rects[key] = rect
    }

    fun clear(key: String) {
        rects.remove(key)
    }

    fun clearAll() {
        rects.clear()
    }

    /** 矩形是否与当前可见的任一底栏部件（胶囊或搜索圆钮）有面积重叠。 */
    fun overlaps(rect: Rect): Boolean = rects.values.any { it.overlaps(rect) }
}

/**
 * 「卡片 → 图片详情页」一镜到底的源卡片登记表。
 *
 * 各类作品卡片在点击那一刻把自身根坐标矩形放进这里；`push(Page.Detail)` 时由
 * NexioPixivApp 取走，作为形变起点（与终点）。take 即消费，避免旧位置残留到下一次
 * 没有源卡片的跳转（外链直达等）。形变期间源卡片的隐藏 / 点击续开由库的
 * `morphSourceExclusion` + `rememberMorphTransition(sourceIds = …)` 负责。
 */
object DetailHeroRegistry {
    private val bounds = HashMap<Long, MorphSource>()

    fun put(
        id: Long,
        rect: Rect,
        cornerRadiusDp: Float = 20f,
        layerKey: String = MAIN_MORPH_LAYER_KEY,
        inOverlay: Boolean = false,
        snapshot: TransitionLayerSnapshot? = null,
    ) {
        if (rect.width > 1f && rect.height > 1f && rect.left.isFinite() && rect.top.isFinite()) {
            bounds[id] = MorphSource(rect, cornerRadiusDp, layerKey, inOverlay, snapshot)
        }
    }

    fun take(id: Long): MorphSource? = bounds.remove(id)

    fun clear() {
        bounds.clear()
    }
}

/**
 * 形变期间把源控件本体原位隐藏（对齐库的形变源排除：排除期间跳过该节点绘制，保留布局）。
 * 源标识带上当前宿主层作用域，避免不同页面里同 id 的卡片互相影响。
 */
@Composable
fun Modifier.hiddenWhileMorphSource(illustId: Long): Modifier =
    if (illustId > 0L) morphSourceExclusion(illustId, LocalDetailMorphLayerKey.current) else this

@Composable
fun Modifier.hiddenWhileMorphSource(vararg illustIds: Long): Modifier {
    val layerKey = LocalDetailMorphLayerKey.current
    val keys = illustIds.filter { it > 0L }
    if (keys.isEmpty()) return this
    return morphSourceExclusions(keys.mapTo(HashSet(keys.size)) { MorphSourceKey(it, layerKey) })
}

/**
 * 保留布局坐标，预热或点击时才计算根坐标矩形，避免每帧沿祖先逐层换算。
 * 卡片用 [morphSourceBounds] 挂到可点击节点上，点击时调用 [register] 登记。
 */
@Stable
class MorphSourceBounds(
    private val cornerRadiusDp: Float = 20f,
    private val layerKey: String = MAIN_MORPH_LAYER_KEY,
    private val inOverlay: Boolean = false,
    val layer: GraphicsLayer,
    private val scope: CoroutineScope? = null,
) {
    internal val isInOverlay: Boolean get() = inOverlay

    /** 源卡片自己的图层快照：卡片每次绘制都录进 [layer]，形变时直接贴这张单卡快照。 */
    var snapshot: TransitionLayerSnapshot = TransitionLayerSnapshot(layer)
        private set

    /** 最近一次把内容录进 [layer] 的时间（nanoTime）；0 = 还没录过。 */
    private var lastRecordNanos = 0L

    /** 滚动期间直绘、图层还没跟上当前内容：注册形变源时需等下一帧补录再冻结。 */
    @Volatile
    internal var directDirty = false
        private set

    /**
     * 页面可见性。由独立的重组作用域写入、只在绘制期读取：
     * 不放进卡片组合期消费 LocalPageVisible，避免 morph 落定 / 翻页离屏翻转时整屏卡片重组。
     */
    private var pageVisible by mutableStateOf(true)

    internal val pageVisibleSnapshot: Boolean get() = pageVisible

    internal fun updatePageVisible(value: Boolean) {
        pageVisible = value
    }

    internal fun markDirectDraw() {
        if (!directDirty) directDirty = true
    }

    /** 内容版本：每次重录 +1；与 [frozenVersion] 不同说明 frozen 位图已过期。 */
    @Volatile
    internal var recordVersion = 0L
        private set

    /** [snapshot] 的 frozen 位图对应的内容版本；-1 表示还没冻结过。 */
    @Volatile
    internal var frozenVersion = -1L
        private set

    /** 这个内容版本已经尝试过预热：被淘汰后不立刻反复重冻，等内容再变才重新参与。 */
    private var attemptedVersion = -1L

    /** 已被点击登记（或登记过）：不再参与预热与淘汰，快照归形变会话使用。 */
    @Volatile
    internal var pinned = false
        private set

    /** 形变期间背景卡走过直绘旁路；若内容未变，退出形变首次补录可保留既有预热位图，免掉 4 次 ImageReader。 */
    private var bypassedDuringMorph = false
    private var lastContentKey: Any? = null
    private var hasContentKey = false
    private var contentDirtyAfterBypass = false

    private var coordinates: LayoutCoordinates? = null
    private var prewarmRect: Rect? = null

    /** 窗口尺寸（px）：判断源卡片是否真的在当前屏内（横页切换里离屏页面也保持组合），并按视口面积换算预热预算。 */
    private var screenWidth = 0
    private var screenHeight = 0

    internal val viewportPixels: Long get() = screenWidth.toLong() * screenHeight

    internal fun update(value: LayoutCoordinates?) {
        coordinates = value
        prewarmRect = null
    }

    internal fun updateScreenSize(width: Int, height: Int) {
        screenWidth = width
        screenHeight = height
    }

    /** 源卡片当前是否落在屏幕可视范围内。 */
    internal fun isOnScreen(): Boolean {
        val current = coordinates?.takeIf { it.isAttached } ?: return false
        val r = prewarmRect ?: current.boundsInRoot().also { prewarmRect = it }
        if (r.width <= 1f || r.height <= 1f || screenWidth <= 0 || screenHeight <= 0) return false
        return r.right > 0f && r.left < screenWidth && r.bottom > 0f && r.top < screenHeight
    }

    /** 记录卡片可见业务指纹变化（封面/主色/星标/选中/深浅色）；变化后不能复用形变前的预热位图。 */
    internal fun syncContentKey(key: Any?) {
        if (!hasContentKey) {
            hasContentKey = true
            lastContentKey = key
            return
        }
        if (lastContentKey != key) {
            lastContentKey = key
            contentDirtyAfterBypass = true
        }
    }

    /** 形变期间背景卡直接绘制，不各自录层；标记一下以便退出后首次正常绘制复用预热位图。 */
    internal fun markMorphBypass() {
        bypassedDuringMorph = true
    }

    /** 形变结束、页面重新可见后释放点击固定，恢复预热与快照失效检查。 */
    internal fun unpinAfterMorph() {
        pinned = false
    }

    /** 每次把内容录进 [layer] 后调用：记录内容版本与安静起点。 */
    internal fun onRecorded(recordedSize: IntSize = layer.size) {
        directDirty = false
        if (pinned) return
        val canPreserve = bypassedDuringMorph &&
            !contentDirtyAfterBypass &&
            snapshot.frozen != null &&
            frozenVersion == recordVersion &&
            snapshot.frozen?.let { it.width == recordedSize.width && it.height == recordedSize.height } == true
        bypassedDuringMorph = false
        contentDirtyAfterBypass = false
        if (canPreserve) return
        recordVersion++
        lastRecordNanos = System.nanoTime()
    }

    /** 内容已经连续安静 [quietNanos] 没重绘（图片已加载、颜色过渡结束），可以安全冻结。 */
    internal fun quietFor(nowNanos: Long, quietNanos: Long): Boolean =
        !pinned && lastRecordNanos != 0L && nowNanos - lastRecordNanos >= quietNanos

    /** 还没冻过，或内容变过需要重冻；同一内容版本只尝试一次。 */
    internal fun needsPrewarm(): Boolean =
        !pinned && (snapshot.frozen == null || frozenVersion != recordVersion) &&
            attemptedVersion != recordVersion

    /** 在调用线程（主线程）把当前内容光栅化成 frozen 位图。 */
    internal suspend fun prewarm() {
        if (pinned || !needsPrewarm()) return
        val version = recordVersion
        attemptedVersion = version
        // 旧快照过期（内容变过）：换一个新的快照对象，旧位图随之释放
        if (snapshot.frozen != null) snapshot = TransitionLayerSnapshot(layer)
        snapshot.freezeSource()
        if (snapshot.frozen != null) frozenVersion = version
    }

    /** 源卡片离开可视区：丢掉预热位图并允许以后再预热（只给未固定的卡片用）。 */
    internal fun dropPrewarm() {
        if (pinned) return
        if (snapshot.frozen != null) snapshot = TransitionLayerSnapshot(layer)
        frozenVersion = -1L
        attemptedVersion = -1L
    }

    /**
     * 点击那一刻把当前矩形与单卡快照登记给 [DetailHeroRegistry]。
     * 顺手把图层光栅化成 frozen 位图：源卡片被隐藏后活图层重放会变空白（形变页只剩底色白），
     * 官方形变也是先 `freezeSource()` 再开（见 gallery 的 MorphPhone）。
     * 之前已经空闲预热过（frozen 已就绪）时直接复用，点击后不用再等冻结。
     */
    fun register(illustId: Long) {
        val current = coordinates?.takeIf { it.isAttached }?.boundsInRoot() ?: return
        pinned = true
        // 预热位图可能已过期（内容在预热之后又变过，比如卡片图片刚加载完/信息栏颜色过渡结束）：
        // 过期就不能拿来当形变源，否则一镜到底会先贴出旧图再跳新图（闪一下）。
        // 滚动期间直绘没有重录图层：等下一帧节点补录（滚动已停）后再冻结，避免抓到滚动前的旧画面。
        val dirty = directDirty
        if (snapshot.frozen == null || frozenVersion != recordVersion || dirty) {
            if (snapshot.frozen != null) snapshot = TransitionLayerSnapshot(layer)
            scope?.launch {
                if (dirty) withFrameNanos { }
                snapshot.freezeSource()
            }
        }
        DetailHeroRegistry.put(illustId, current, cornerRadiusDp, layerKey, inOverlay, snapshot)
    }
}

@Composable
fun rememberMorphSourceBounds(cornerRadiusDp: Float = 20f): MorphSourceBounds {
    val layerKey = LocalDetailMorphLayerKey.current
    val inOverlay = LocalInDetailOverlay.current
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val windowSize = LocalWindowInfo.current.containerSize
    val bounds = remember(cornerRadiusDp, layerKey, inOverlay, layer, scope) {
        MorphSourceBounds(cornerRadiusDp, layerKey, inOverlay, layer, scope)
    }
    bounds.updateScreenSize(windowSize.width, windowSize.height)
    return bounds
}

/**
 * 形变源卡片的组合期副作用（独立重组作用域）：
 * 订阅页面可见性、同步内容指纹并驱动空闲预热。可见性翻转只重组这一小块，
 * 不带动整张卡片 / 整页卡片重组。
 */
@Composable
private fun MorphSourcePageBinding(
    holder: MorphSourceBounds,
    scrollState: ScrollableState?,
    prewarmReady: Deferred<Unit>?,
    contentKey: Any?,
) {
    val morphActive = LocalDetailMorphActive.current
    // 卡片所在页面被完全盖住（或被页面栈藏起来）时 LocalPageVisible 为 false。
    val pageVisible = LocalPageVisible.current
    SideEffect {
        holder.updatePageVisible(pageVisible)
        holder.syncContentKey(contentKey)
        // 从详情返回、页面重新可见后释放 pinned，让下一次点击仍能校验内容指纹并继续预热。
        if (pageVisible && holder.pinned) holder.unpinAfterMorph()
    }
    // 空闲预热：卡片内容稳定后提前把单卡图层冻结成位图，点击时不用在主线程临时光栅化。
    LaunchedEffect(holder, pageVisible, scrollState, prewarmReady) {
        if (!pageVisible) {
            // 被同层形变详情页临时盖住时保留已预热位图，返回瀑布流后不必立刻重跑 4 次 ImageReader 冻结；
            // 只有真正离开可视层（页面栈压栈覆盖 / 浮层内嵌套卡被盖住）时才释放位图腾内存。
            if (holder.isInOverlay || !morphActive()) {
                MorphSnapshotPrewarm.detach(holder)
                holder.dropPrewarm()
            }
            return@LaunchedEffect
        }
        if (prewarmReady != null && !prewarmReady.isCompleted) {
            MorphSnapshotPrewarm.detach(holder)
            holder.dropPrewarm()
            prewarmReady.await()
        }
        while (true) {
            // 已经冻好且内容没再变化时降低轮询频率，稳定页面不再每 60ms 唤醒一轮所有卡片。
            delay(
                if (holder.needsPrewarm()) MorphSnapshotPrewarm.PollMillis else MorphSnapshotPrewarm.IdlePollMillis,
            )
            if (holder.pinned) break
            // 瀑布流拖动和惯性滚动期间暂停轮询，停稳后由 tick 按实际最后重绘时间校验静默窗口。
            if (scrollState != null && scrollState.isScrollInProgress) {
                snapshotFlow { scrollState.isScrollInProgress }.first { !it }
                continue
            }
            // 形变浮层里的嵌套源卡片照常预热；只有正在形变的本层背景卡片跳过。
            if (!holder.isInOverlay && morphActive()) continue
            MorphSnapshotPrewarm.tick(holder)
        }
    }
}

/**
 * 源卡片自身修饰符：保存布局坐标，并把卡片内容录进自己的图层后重放
 * （对齐 NexioSchedule 的 `CampusSource.entryModifier()`：形变取的是单张宿主卡片
 * 快照，不是整页截图；源卡片被排除绘制期间图层保留最后一帧）。
 */
@Composable
fun Modifier.morphSourceBounds(
    holder: MorphSourceBounds,
    scrollState: ScrollableState? = null,
    prewarmReady: Deferred<Unit>? = null,
    contentKey: Any? = null,
): Modifier {
    // 快照状态只在绘制期由这个 lambda 读取，组合期只取引用
    val morphActive = LocalDetailMorphActive.current
    MorphSourcePageBinding(holder, scrollState, prewarmReady, contentKey)
    DisposableEffect(holder) {
        onDispose {
            MorphSnapshotPrewarm.detach(holder)
            holder.dropPrewarm()
            holder.update(null)
        }
    }
    return onGloballyPositioned { holder.update(it) }
        .drawWithContent {
            // 在绘制期订阅可见性：页面重新露出时让本节点重绘并重录源图层。
            holder.pageVisibleSnapshot
            // 形变期间背景内容整体录进库的实时背景层，背景卡片再各录一层是重复开销：
            // 直接画；浮层内的嵌套源卡片仍需自己的单卡快照，照常录。
            if (!holder.isInOverlay && morphActive()) {
                holder.markMorphBypass()
                drawContent()
            } else if (!holder.pageVisibleSnapshot || scrollState?.isScrollInProgress == true) {
                // 滚动中直接绘制，不把每张卡每帧录进离屏 GraphicsLayer；停稳后状态读取失效会重绘并补录图层。
                holder.markDirectDraw()
                drawContent()
            } else {
                holder.layer.record { this@drawWithContent.drawContent() }
                holder.onRecorded(size.toIntSize())
                drawLayer(holder.layer)
            }
        }
}
