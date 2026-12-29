package com.nexio.pixiv.ui.components

import androidx.compose.animation.core.Easing
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * 底栏 / 编辑底栏收放动画（对齐 MGAide 的 `SearchModeEasing` + `dockFadeBlur` + 编辑底栏容器）。
 *
 * 同一组参数驱动两侧交替：
 * - 原底栏淡出：缩小到 [DockExitScale]（0.72）+ 模糊到 [DockBlurRadiusPx]（50px）+ 淡出；
 * - 编辑底栏进场：从下方升起 + 同一模糊半径从糊到清；
 * - 几何 400ms 近临界阻尼缓动、模糊 150ms 线性（进场延迟 100ms，等落位再清糊）。
 */

/** 退场时的模糊半径上限（px），与 MGAide 搜索 dock 同值。 */
const val DockBlurRadiusPx = 50f

/** 退场时缩到的比例（1 → 0.72）。 */
const val DockExitScale = 0.72f

/** 模糊光晕扩边：用 drawWithCache 手动录带光晕的图层，模糊扩散不会被节点边界裁掉。 */
private val DockBlurHalo = 56.dp

/** 底栏离屏模糊层的最小可见 alpha：低于该阈值直接剪枝，不再绘制模糊层（issue #67）。 */
internal const val DockBlurMinAlpha = 0.05f

internal fun dockEffectiveAlpha(progress: Float): Float = (1f - progress).coerceIn(0f, 1f)

/** alpha 低于 [DockBlurMinAlpha] 时底栏几乎不可见，不再提交离屏模糊绘制（issue #67）。 */
internal fun dockShouldDrawLayer(
    progress: Float,
    blurPx: Float,
    scale: Float,
): Boolean = dockEffectiveAlpha(progress) >= DockBlurMinAlpha

/**
 * 把 1 秒的弹簧运动压进 400ms 的近临界阻尼解析解（阻尼 0.98），
 * 起步快、末尾极轻收敛，无回弹过冲 —— 人话：底栏收放「高级感」的来源。
 * 移植自 MGAide `SearchModeEasing`，两边必须保持同一公式。
 */
val DockMotionEasing: Easing = run {
    val omega = 2.0 * PI / 0.75
    val stiffness = omega * omega
    val damping = 0.98 * 2.0 * omega
    val decay = -damping / 2.0
    // ⚠️ 阻尼 0.98 是欠阻尼：4·stiffness - damping² 为正，取负号后再开方；
    // 漏掉取负会得到 NaN，动画第一帧就抛 "AnimationVector cannot contain a NaN"。
    val frequency = sqrt(4.0 * stiffness - damping * damping) / 2.0
    val sineCoefficient = decay / frequency
    Easing { fraction ->
        (
            1.0 + exp(decay * fraction) *
                (-cos(frequency * fraction) + sineCoefficient * sin(frequency * fraction))
            ).toFloat()
    }
}

/**
 * 退场效果（底栏 / 编辑底栏共用）：模糊 + 缩放 + 淡出，全部在一个节点内完成。
 *
 * 关键约束：只能有一层离屏层，否则模糊向外扩散的部分会被内层节点边界裁掉。
 * 做法同 MGAide：`drawWithCache` 里录一层带 [DockBlurHalo] 光晕的 GraphicsLayer，
 * alpha / 缩放 / 模糊都作用在这一层上，再画回原位，布局尺寸不变。
 *
 * @param progress 退场进度（0 = 完全在场，1 = 完全收起）；常态下直接 drawContent，不录层
 * @param blurPx 当前模糊半径（px）
 * @param scale 当前缩放
 * @param originY 缩放锚点纵向比例（底栏贴底，用 1f）
 * @param originX 缩放锚点横向比例（默认居中；整屏宽的定位层里只有一枚胶囊时按实际中线算）
 * @param freezeContent 形变会话期间为 true：冻结单帧静态层，让位过渡只变换该静态层（issue #67）
 */
fun Modifier.dockFadeBlur(
    progress: () -> Float,
    blurPx: () -> Float,
    scale: () -> Float,
    originY: Float = 1f,
    originX: (nodeWidth: Int) -> Float = { 0.5f },
    freezeContent: () -> Boolean = { false },
): Modifier = this.drawWithCache {
    val halo = DockBlurHalo.toPx().toInt().coerceAtLeast(0)
    val nodeW = size.width.toInt()
    val nodeH = size.height.toInt()
    val layerSize = IntSize(nodeW + halo * 2, nodeH + halo * 2)
    val layer = obtainGraphicsLayer()
    var frozenLayer: GraphicsLayer? = null
    onDrawWithContent {
        val p = progress()
        val blur = blurPx()
        val sc = scale()
        val freezing = freezeContent()
        if (!freezing) {
            frozenLayer = null
        }
        if (!dockShouldDrawLayer(p, blur, sc)) {
            return@onDrawWithContent
        }
        if (!freezing && p <= 0.001f && blur <= 0.5f && sc >= 0.999f) {
            drawContent()
            return@onDrawWithContent
        }
        val target: GraphicsLayer = if (freezing) {
            frozenLayer ?: obtainGraphicsLayer().also { fresh ->
                fresh.record(density = this@drawWithCache, size = layerSize) {
                    translate(halo.toFloat(), halo.toFloat()) { this@record.drawContent() }
                }
                frozenLayer = fresh
            }
        } else {
            layer.record(density = this@drawWithCache, size = layerSize) {
                translate(halo.toFloat(), halo.toFloat()) { this@record.drawContent() }
            }
            layer
        }
        target.alpha = dockEffectiveAlpha(p)
        // 模糊降到阈值以下时必须清回 null，否则 GraphicsLayer 会一直保留上一帧的模糊半径。
        target.renderEffect = if (blur > 0.5f) BlurEffect(blur, blur, TileMode.Decal) else null
        // 用 GraphicsLayer 自带的 pivotOffset，不手算 translation（缩放锚点语义才和 graphicsLayer 一致）
        target.pivotOffset = Offset(
            halo + nodeW * originX(nodeW).coerceIn(0f, 1f),
            halo + nodeH * originY.coerceIn(0f, 1f),
        )
        target.scaleX = sc
        target.scaleY = sc
        translate(-halo.toFloat(), -halo.toFloat()) { drawLayer(target) }
    }
}
