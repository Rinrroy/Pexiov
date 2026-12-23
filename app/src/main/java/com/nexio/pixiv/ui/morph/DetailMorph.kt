package com.nexio.pixiv.ui.morph

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned

/** 源卡片登记信息：窗口矩形 + 自身圆角（dp），形变起点按它裁切。 */
data class MorphSource(
    val rect: Rect,
    val cornerRadiusDp: Float = 20f,
)

/**
 * 「卡片 → 图片详情页」一镜到底的源卡片登记表。
 *
 * 各类作品卡片（IllustTile / IllustCard / 列表行……）在点击那一刻把自身在窗口中的矩形
 * 放进这里；详情页打开时由 NexioPixivApp 取走，作为形变起点（与终点）。
 * 只存一次：take 即消费，避免旧位图残留到下一次没有源卡片的跳转（外链直达等）。
 */
object DetailHeroRegistry {
    private val bounds = HashMap<Long, MorphSource>()

    /**
     * 一镜到底进行中应「原位不显示本体」的源作品 id（与 VibeMus `mineMorphWidgetId` 同口径）：
     * 快照就绪（session.started）后置值，收起形变落位（onCloseSettled，浮层开始 160ms 淡出）时清空。
     * 源卡片读到它就把自己 alpha 0 占位 —— 画面里只留形变快照/浮层，没有源卡本体重影。
     */
    var hiddenSourceId: Long? by mutableStateOf(null)
        private set

    fun put(id: Long, rect: Rect, cornerRadiusDp: Float = 20f) {
        if (rect.width > 1f && rect.height > 1f && rect.left.isFinite() && rect.top.isFinite()) {
            bounds[id] = MorphSource(rect, cornerRadiusDp)
        }
    }

    fun take(id: Long): MorphSource? = bounds.remove(id)

    fun hideSource(id: Long) {
        hiddenSourceId = id
    }

    fun showSource() {
        hiddenSourceId = null
    }

    fun clear() {
        bounds.clear()
        hiddenSourceId = null
    }
}

/**
 * 形变期间把源控件本体原位隐藏（alpha 0 占位，保留布局不跳动；与 VibeMus `MineHiddenWhileMorphing` 同口径）。
 * 只在隐藏时挂 alpha 层，平时零开销；恢复（closeSettled）后浮层在重新现身的源卡上淡出。
 */
@Composable
fun Modifier.hiddenWhileMorphSource(vararg illustIds: Long): Modifier {
    val hidden = DetailHeroRegistry.hiddenSourceId?.let { it in illustIds } == true
    return if (hidden) alpha(0f) else this
}

/**
 * 源卡片当前窗口矩形（不触发重组：只写普通字段，每次布局/滚动更新）。
 * 卡片用 [morphSourceBounds] 挂到可点击节点上，点击时调用 [register] 登记。
 */
@Stable
class MorphSourceBounds(
    private val cornerRadiusDp: Float = 20f,
) {
    var rect: Rect? = null
        private set

    fun update(newRect: Rect) {
        rect = newRect
    }

    /** 点击那一刻把当前矩形登记给 [DetailHeroRegistry]。 */
    fun register(illustId: Long) {
        rect?.let { DetailHeroRegistry.put(illustId, it, cornerRadiusDp) }
    }
}

@Composable
fun rememberMorphSourceBounds(cornerRadiusDp: Float = 20f): MorphSourceBounds =
    remember(cornerRadiusDp) { MorphSourceBounds(cornerRadiusDp) }

/** 把节点的窗口矩形持续写进 [holder]。 */
fun Modifier.morphSourceBounds(holder: MorphSourceBounds): Modifier =
    onGloballyPositioned { holder.update(it.boundsInWindow()) }

/**
 * 单个详情页的一镜到底会话（页面栈条目一份）。
 *
 * @param key 对应 `Page.Detail.key`（详情页在栈中的路由键）
 * @param bounds 源卡片的窗口矩形（形变起点 / 返回落点）
 * @param snapshot 点击时从列表层裁下来的源卡片位图；二级页入口拿不到时为 null
 */
@Stable
class DetailMorphSession(
    val key: String,
    val illustId: Long,
    val bounds: Rect,
    /** 源卡片圆角（dp）：展开 / 收回起止帧按它裁切。 */
    val cornerRadiusDp: Float = 20f,
) {
    var snapshot by mutableStateOf<Bitmap?>(null)
    /** 展开放行闸门：快照裁好（或确定没有快照）后置 true，启动展开动画。 */
    var started by mutableStateOf(false)
    /** 已进入关闭（含收尾淡出）：此后不再让背景重新变亮/变暗。 */
    var closing by mutableStateOf(false)
    /** 收起形变已落位（浮层开始 160ms 淡出）：源控件本体重新现身与其交叉过渡。 */
    var closeSettled by mutableStateOf(false)
}
