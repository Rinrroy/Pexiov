package com.nexio.pixiv.ui.morph

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.haooz.nexioui.motion.MorphSourceKey
import com.haooz.nexioui.motion.TransitionLayerSnapshot
import com.haooz.nexioui.motion.freezeSource
import com.haooz.nexioui.motion.morphSourceExclusions
import kotlinx.coroutines.CoroutineScope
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
 * 「卡片 → 图片详情页」一镜到底的源卡片登记表。
 *
 * 各类作品卡片在点击那一刻把自身根坐标矩形放进这里；`push(Page.Detail)` 时由
 * NexioPixivApp 取走，作为形变起点（与终点）。take 即消费，避免旧位置残留到下一次
 * 没有源卡片的跳转（外链直达等）。形变期间源卡片的隐藏 / 点击续开由库的
 * `morphSourceExclusion` + `rememberMorphTransition(sourceIds = …)` 负责。
 */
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
fun Modifier.hiddenWhileMorphSource(vararg illustIds: Long): Modifier {
    val layerKey = LocalDetailMorphLayerKey.current
    val keys = illustIds.filter { it > 0L }
    if (keys.isEmpty()) return this
    return morphSourceExclusions(keys.mapTo(HashSet(keys.size)) { MorphSourceKey(it, layerKey) })
}

/**
 * 源卡片当前根坐标矩形（不触发重组：只写普通字段，每次布局/滚动更新）。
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
    val snapshot = TransitionLayerSnapshot(layer)

    var rect: Rect? = null
        private set

    fun update(newRect: Rect) {
        rect = newRect
    }

    /**
     * 点击那一刻把当前矩形与单卡快照登记给 [DetailHeroRegistry]。
     * 顺手把图层光栅化成 frozen 位图：源卡片被隐藏后活图层重放会变空白（形变页只剩底色白），
     * 官方形变也是先 `freezeSource()` 再开（见 gallery 的 MorphPhone）。
     */
    fun register(illustId: Long) {
        val current = rect ?: return
        scope?.launch { snapshot.freezeSource() }
        DetailHeroRegistry.put(illustId, current, cornerRadiusDp, layerKey, inOverlay, snapshot)
    }
}

@Composable
fun rememberMorphSourceBounds(cornerRadiusDp: Float = 20f): MorphSourceBounds {
    val layerKey = LocalDetailMorphLayerKey.current
    val inOverlay = LocalInDetailOverlay.current
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    return remember(cornerRadiusDp, layerKey, inOverlay, layer, scope) {
        MorphSourceBounds(cornerRadiusDp, layerKey, inOverlay, layer, scope)
    }
}

/**
 * 源卡片自身修饰符：持续写根坐标矩形，并把卡片内容录进自己的图层后重放
 * （对齐 NexioSchedule 的 `CampusSource.entryModifier()`：形变取的是单张宿主卡片
 * 快照，不是整页截图；源卡片被排除绘制期间图层保留最后一帧）。
 */
@Composable
fun Modifier.morphSourceBounds(holder: MorphSourceBounds): Modifier {
    // 快照状态只在绘制期由这个 lambda 读取，组合期只取引用
    val morphActive = LocalDetailMorphActive.current
    return onGloballyPositioned { holder.update(it.boundsInRoot()) }
        .drawWithContent {
            // 形变期间背景内容整体录进库的实时背景层，背景卡片再各录一层是重复开销：
            // 直接画；浮层内的嵌套源卡片仍需自己的单卡快照，照常录。
            if (!holder.isInOverlay && morphActive()) {
                drawContent()
            } else {
                holder.layer.record { this@drawWithContent.drawContent() }
                drawLayer(holder.layer)
            }
        }
}