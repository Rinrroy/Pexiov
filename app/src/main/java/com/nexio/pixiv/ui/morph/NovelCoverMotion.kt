package com.nexio.pixiv.ui.morph

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import com.haooz.nexioui.motion.ExitPassthrough
import com.haooz.nexioui.navigationback.LocalNexioPredictiveBackEnabled
import com.haooz.nexioui.navigationback.rememberNavigationBack
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.navstack.NavTransitionConfig
import com.haooz.nexioui.navstack.skipDrawWhen
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.melt.GlassMeltGroup
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.nexio.pixiv.ui.Page
import com.nexio.pixiv.ui.PageViewModelScope
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private const val NovelEnterMillis = 540
private const val NovelExitMillis = 380

internal val NovelCardRadius = 12.dp
internal val RelatedNovelRadius = 14.dp
internal val NovelHeroRadius = 18.dp

internal fun novelCoverRadius(progress: Float, from: Dp = NovelCardRadius) = lerp(from, NovelHeroRadius, progress)

internal fun novelCoverBounds(start: Rect, target: Rect?, progress: Float): Rect =
    if (target == null) start else lerp(start, target, progress)

// 只在主界面 / 各页面栈层提供。保留已解码的封面，过渡不依赖详情图的网络请求。
// [layerKey] 记录源卡片所在的宿主层（主界面或页面栈路由 key），打开时由该层的会话接管。
internal class NovelCoverSource(
    val radius: Dp = NovelCardRadius,
    val layerKey: String = MAIN_MORPH_LAYER_KEY,
) {
    private var coordinates: LayoutCoordinates? = null
    var bitmap: ImageBitmap? = null
    var hidden by mutableStateOf(false)
    var lastBounds by mutableStateOf<Rect?>(null)
        private set
    val attached get() = coordinates?.isAttached == true

    fun update(value: LayoutCoordinates?) {
        coordinates = value
        // 只跟踪正在形变的卡片。列表回收后保留最后一帧，避免飞回点击时的旧位置。
        if (hidden && value != null) bounds()?.let { lastBounds = it }
    }

    fun bounds() = coordinates?.takeIf { it.isAttached }?.coverRect()?.takeUnless { it.isEmpty }

    fun hideAt(start: Rect?) {
        lastBounds = start
        hidden = start != null
    }
}

internal val LocalNovelCoverClick =
    staticCompositionLocalOf<((NovelCoverSource, () -> Unit) -> Unit)?> { null }
internal val LocalNovelCoverMotion = staticCompositionLocalOf<NovelCoverMotion?> { null }

// 只在卡片同步触发 onClick 时提供来源，避免其他入口复用上次的封面。
internal class NovelCoverLauncher {
    var pending: NovelCoverSource? = null
        private set

    val open: (NovelCoverSource, () -> Unit) -> Unit = { source, click ->
        pending = source
        try {
            click()
        } finally {
            pending = null
        }
    }
}

internal class NovelCoverPlayback {
    private val position = Animatable(0f)
    val progress get() = position.value
    var closing by mutableStateOf(false)
        private set

    fun close() {
        closing = true
    }

    fun reopen() {
        closing = false
    }

    suspend fun seek(value: Float) {
        if (!closing) position.snapTo(value.coerceIn(0f, 1f))
    }

    suspend fun play() {
        if (closing) {
            val duration = (NovelExitMillis * progress).roundToInt()
            position.animateTo(0f, tween(duration, easing = FastOutSlowInEasing))
        } else {
            val duration = (NovelEnterMillis * (1f - progress)).roundToInt()
            position.animateTo(1f, tween(duration, easing = NavTransitionConfig.Default.enterEasing))
        }
    }
}

// 退场即让出交互权。各会话独立播放，背景只跟随展开程度最高的一层。
internal class NovelCoverSessions {
    private val layers = mutableStateListOf<NovelCoverMotion>()
    val items: List<NovelCoverMotion> get() = layers
    val active get() = layers.lastOrNull { !it.playback.closing }
    val covered get() = active?.progress == 1f
    val progress get() = layers.maxOfOrNull { it.progress } ?: 0f

    fun open(page: Page.Novel, source: NovelCoverSource) {
        if (active != null) return
        val existing = layers.lastOrNull { it.source === source && it.page.novel.id == page.novel.id }
        if (existing == null) {
            layers.add(NovelCoverMotion(page, source))
        } else {
            // 保留同一份封面、滚动位置和 ViewModel，按当前进度续开并置顶。
            existing.playback.reopen()
            if (layers.last() !== existing) {
                layers.remove(existing)
                layers.add(existing)
            }
        }
    }

    fun finish(motion: NovelCoverMotion) {
        if (motion.playback.closing && motion.progress == 0f) layers.remove(motion)
    }

    fun clear() = layers.clear()
}

internal class NovelCoverMotion(val page: Page.Novel, val source: NovelCoverSource) {
    val children = NovelCoverSessions()
    val playback = NovelCoverPlayback()
    val progress get() = playback.progress
    val start = source.bounds()
    val bitmap = source.bitmap
    val canMove get() = start != null && bitmap != null
    var target by mutableStateOf<Rect?>(null)
}

internal val LocalRelatedNovelSessions = staticCompositionLocalOf<NovelCoverSessions?> { null }

// 每页保留自己的横排位置和子会话。退场中的子页仍绘制，交互权立即回到上一页。
@Composable
internal fun NovelDetailLayer(
    page: Page.Novel,
    back: () -> Unit,
    isTop: Boolean,
    content: @Composable (Page.Novel, () -> Unit) -> Unit,
) {
    val sessions = LocalNovelCoverMotion.current?.children ?: remember(page) { NovelCoverSessions() }
    val covered by remember(sessions) { derivedStateOf { sessions.covered } }
    val visible = LocalPageVisible.current
    Box(Modifier.fillMaxSize()) {
        DetailMorphBackdrop(sessions, { sessions.covered }) {
            Box(Modifier.fillMaxSize().skipDrawWhen(paused = { covered })) {
                CompositionLocalProvider(
                    LocalRelatedNovelSessions provides sessions,
                    LocalPageVisible provides (visible && !covered),
                ) {
                    content(page, back)
                }
            }
        }
        NovelCoverStack(sessions, isTop, content)
    }
}

@Composable
internal fun NovelCoverStack(
    sessions: NovelCoverSessions,
    isTop: Boolean,
    content: @Composable (Page.Novel, () -> Unit) -> Unit,
) {
    sessions.items.forEach { motion ->
        key(motion) {
            NovelCoverHost(
                motion = motion,
                isTop = isTop && sessions.active === motion,
                onClosed = { sessions.finish(motion) },
                content = content,
            )
        }
    }
}

@Composable
private fun NovelCoverHost(
    motion: NovelCoverMotion,
    isTop: Boolean,
    onClosed: () -> Unit,
    content: @Composable (Page.Novel, () -> Unit) -> Unit,
) {
    val playback = motion.playback
    val back = rememberNavigationBack()
    val predictive = LocalNexioPredictiveBackEnabled.current
    val scope = rememberCoroutineScope()
    val moving by remember(playback) { derivedStateOf { playback.progress < 1f } }
    DisposableEffect(motion) {
        motion.source.hideAt(motion.start.takeIf { motion.canMove })
        onDispose { motion.source.hidden = false }
    }

    val handlesBack = isTop && motion.children.active == null
    // 按钮和系统返回只切换播放方向。归位后才释放页面及 ViewModel。
    back.handler(
        enabled = handlesBack,
        onBackCompleted = playback::close,
        onBackCancelled = {
            scope.launch { if (!playback.closing) playback.play() }
        },
    )
    LaunchedEffect(playback, playback.closing) {
        val closing = playback.closing
        playback.play()
        if (closing && playback.closing) onClosed()
    }
    LaunchedEffect(back, playback, predictive, handlesBack) {
        if (!predictive || !handlesBack) return@LaunchedEffect
        var base: Float? = null
        snapshotFlow { back.backProgressSmoothed() }.collect { gesture ->
            if (gesture == null) {
                base = null
            } else if (gesture > 0f) {
                // 结束时的零值不能打断取消手势后的回弹。
                val from = base ?: playback.progress.also { base = it }
                playback.seek(from * (1f - gesture))
            }
        }
    }

    // 整棵详情子树（包括滚动容器和空白处的触摸屏障）一起移出命中测试。
    // 封面独立绘制，不参与命中，返回期间仍能根据列表的实时位置归位。
    ExitPassthrough(
        active = { playback.closing },
        modifier = Modifier.fillMaxSize()
            .graphicsLayer { alpha = ((motion.progress - 0.18f) / 0.82f).coerceIn(0f, 1f) },
        live = true,
    ) {
        Box(Modifier.fillMaxSize().blockNovelTouches().background(NexioTheme.colorScheme.surface)) {
            GlassMeltGroup(modifier = Modifier.fillMaxSize()) {
                CompositionLocalProvider(
                    LocalNovelCoverMotion provides motion,
                    LocalPageVisible provides isTop,
                ) {
                    PageViewModelScope(motion.page.key) {
                        NovelDetailLayer(motion.page, playback::close, isTop, content)
                    }
                }
            }
        }
    }
    if (moving) NovelCoverOverlay(motion)
}

private fun Modifier.blockNovelTouches() = pointerInput(Unit) {
    awaitPointerEventScope { while (true) awaitPointerEvent() }
}

// 同时映射两角，计入卡片按下时的缩放，且不裁掉滚动容器外的部分。
internal fun LayoutCoordinates.coverRect() =
    Rect(localToRoot(Offset.Zero), localToRoot(Offset(size.width.toFloat(), size.height.toFloat())))

@Composable
internal fun Modifier.novelCoverTarget(motion: NovelCoverMotion?): Modifier {
    if (motion == null || !motion.canMove) return this
    DisposableEffect(motion) {
        onDispose { motion.target = null }
    }
    return onGloballyPositioned {
        val rect = it.coverRect()
        // 穿透层会把内容移到屏幕左侧，退出和续开的交接帧不能用它覆盖真实终点。
        if (!motion.playback.closing && rect.right > 0f) {
            motion.target = rect.takeIf { bounds -> bounds.bottom > 0f }
        }
    }.graphicsLayer {
        alpha = if (motion.progress < 1f && motion.target != null) 0f else 1f
    }
}

@Composable
private fun NovelCoverOverlay(motion: NovelCoverMotion) {
    val start = motion.start ?: return
    val bitmap = motion.bitmap ?: return
    // 顶部封面滚出屏幕后返回时只淡出，避免从屏外拉回一张书封。
    Box(Modifier.fillMaxSize()) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .layout { measurable, _ ->
                    val current = motion.source.lastBounds ?: start
                    val rect = novelCoverBounds(current, motion.target, motion.progress)
                    val child = measurable.measure(Constraints.fixed(rect.width.roundToInt(), rect.height.roundToInt()))
                    layout(child.width, child.height) {
                        child.place(rect.left.roundToInt(), rect.top.roundToInt())
                    }
                }
                .graphicsLayer {
                    val p = motion.progress
                    shape = ContinuousRoundedRectangle(novelCoverRadius(p, motion.source.radius))
                    clip = true
                    shadowElevation = 22.dp.toPx() * p
                    alpha = when {
                        !motion.source.attached -> p
                        motion.target == null -> 1f - p
                        else -> 1f
                    }
                },
        )
    }
}
