package com.nexio.pixiv.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import kotlin.math.max

/**
 * 卡片底部的「倒影玻璃」—— 从 MGAide 近期上新卡片（HomeAudioRecommend +
 * RecentlyAddedReflection，最初移植自 Melox）搬过来的实现：
 *
 *  1. 中心裁方 + 缩到 96px；
 *  2. 5×5 mesh 扭曲（顶点故意越界，拉出「水玻璃」鼓包）；
 *  3. 饱和度 ×1.5 + 两层 30% 黑；
 *  4. 三遍盒式模糊（等效半径 ≈ 25）糊成色雾；
 *  5. 绘制时 saveLayer + scale(1,-1) 翻转，再用 DST_IN 竖直渐变吃掉上半段。
 *
 * 信息文字（标题 / 作者 / 收藏数）直接压在卡片底部这层模糊带上。
 */

/** 封面位图边长。 */
internal const val IllustArtworkSizePx = 512

/** 倒影位图边长。 */
private const val ReflectionSizePx = 96

private const val ReflectionMeshWidth = 5
private const val ReflectionMeshHeight = 5
private const val ReflectionSaturation = 1.5f

/** 模糊半径 25 拆成 3 遍盒式模糊，每遍 8。 */
private const val ReflectionBlurRadius = 25
private const val ReflectionBlurPasses = 3

private const val ReflectionOverlayColor = 0x4D000000
private const val ReflectionDarkenColor = 0x4D000000

/**
 * 渐变遮罩色：封面 2/3 高度处全透明 → 封面底边全不透明，DST_IN 下越往下越实。
 */
private val ReflectionGradientColors = intArrayOf(
    0x00000000,
    0x4D000000,
    0xCC000000.toInt(),
    0xFF000000.toInt(),
)

/** 归一化 mesh 顶点（72 个数 = 6×6 个顶点 × (x, y)），别 clamp。 */
private val ReflectionNormalizedMesh = floatArrayOf(
    -0.2351f, -0.0967f, 0.2135f, -0.1414f, 0.9221f, -0.0908f,
    0.9221f, -0.0685f, 1.3027f, 0.0253f, 1.2351f, 0.1786f,
    -0.3768f, 0.1851f, 0.2f, 0.2f, 0.6615f, 0.3146f,
    0.9543f, 0f, 0.6969f, 0.1911f, 1f, 0.2f,
    0f, 0.4f, 0.2f, 0.4f, 0.0776f, 0.2318f,
    0.6f, 0.4f, 0.6615f, 0.3851f, 1f, 0.4f,
    0f, 0.6f, 0.1291f, 0.6f, 0.4f, 0.6f,
    0.4f, 0.4304f, 0.4264f, 0.5792f, 1.2029f, 0.8188f,
    -0.1192f, 1f, 0.6f, 0.8f, 0.4264f, 0.8104f,
    0.6f, 0.8f, 0.8f, 0.8f, 1f, 0.8f,
    0f, 1f, 0.0776f, 1.0283f, 0.4f, 1f,
    0.6f, 1f, 0.8f, 1f, 1.1868f, 1.0283f,
)

/**
 * 由封面位图造一张倒影位图。可能耗时，调用方放后台线程。
 * 只读 [source]，不会改动或回收它；中间产物在函数内回收。
 */
internal fun createIllustReflection(source: Bitmap): Bitmap {
    val small = source.centerCropAndScale(ReflectionSizePx)
    val processed = small.copy(Bitmap.Config.ARGB_8888, true)
        ?: Bitmap.createBitmap(ReflectionSizePx, ReflectionSizePx, Bitmap.Config.ARGB_8888)

    val paint = Paint(
        Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG,
    ).apply {
        colorFilter = ColorMatrixColorFilter(
            ColorMatrix().apply { setSaturation(ReflectionSaturation) },
        )
    }

    Canvas(processed).apply {
        drawBitmapMesh(
            small,
            ReflectionMeshWidth,
            ReflectionMeshHeight,
            createReflectionMesh(width = processed.width, height = processed.height),
            0,
            null,
            0,
            paint,
        )
        drawColor(ReflectionOverlayColor, PorterDuff.Mode.OVERLAY)
        drawColor(ReflectionDarkenColor)
    }

    blurInPlace(processed, radius = ReflectionBlurRadius / ReflectionBlurPasses)

    if (small !== source && small !== processed) small.recycle()
    return processed
}

private fun createReflectionMesh(width: Int, height: Int): FloatArray =
    FloatArray(ReflectionNormalizedMesh.size) { index ->
        val scale = if (index % 2 == 0) width.toFloat() else height.toFloat()
        ReflectionNormalizedMesh[index] * scale
    }

private fun Bitmap.centerCropAndScale(sizePx: Int): Bitmap {
    val cropSize = minOf(width, height)
    val cropped = Bitmap.createBitmap(
        this,
        (width - cropSize) / 2,
        (height - cropSize) / 2,
        cropSize,
        cropSize,
    )
    val scaled = Bitmap.createScaledBitmap(cropped, sizePx, sizePx, true)
    if (cropped !== this && cropped !== scaled) cropped.recycle()
    return scaled
}

/** 三遍可分离盒式模糊，半径 [radius] 每遍，边缘 clamp 取样。 */
private fun blurInPlace(bitmap: Bitmap, radius: Int) {
    if (radius <= 0) return
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return
    var pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    repeat(ReflectionBlurPasses) {
        pixels = boxBlurPass(pixels, w, h, radius, horizontal = true)
        pixels = boxBlurPass(pixels, w, h, radius, horizontal = false)
    }
    bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
}

private fun boxBlurPass(
    src: IntArray,
    w: Int,
    h: Int,
    radius: Int,
    horizontal: Boolean,
): IntArray {
    val dst = IntArray(src.size)
    if (src.isEmpty()) return dst
    val div = radius * 2 + 1
    val lines = if (horizontal) h else w
    val len = if (horizontal) w else h
    if (len <= 0) return dst
    val lineStride = if (horizontal) 1 else w
    val lineStartStep = if (horizontal) w else 1

    for (line in 0 until lines) {
        val base = line * lineStartStep
        var a = 0
        var r = 0
        var g = 0
        var b = 0
        for (k in -radius..radius) {
            val p = src[base + k.coerceIn(0, len - 1) * lineStride]
            a += (p ushr 24) and 0xFF
            r += (p ushr 16) and 0xFF
            g += (p ushr 8) and 0xFF
            b += p and 0xFF
        }
        for (x in 0 until len) {
            dst[base + x * lineStride] =
                ((a / div) shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
            val out = src[base + (x - radius).coerceIn(0, len - 1) * lineStride]
            val inc = src[base + (x + radius + 1).coerceIn(0, len - 1) * lineStride]
            a += ((inc ushr 24) and 0xFF) - ((out ushr 24) and 0xFF)
            r += ((inc ushr 16) and 0xFF) - ((out ushr 16) and 0xFF)
            g += ((inc ushr 8) and 0xFF) - ((out ushr 8) and 0xFF)
            b += (inc and 0xFF) - (out and 0xFF)
        }
    }
    return dst
}

private class CropPlacement(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
) {
    fun toRectF(): RectF = RectF(
        left.toInt().toFloat(),
        top.toInt().toFloat(),
        (left + width).toInt().toFloat(),
        (top + height).toInt().toFloat(),
    )
}

/** cover 语义居中裁切铺满目标区域。 */
private fun cropPlacement(
    sourceWidth: Int,
    sourceHeight: Int,
    destinationWidth: Float,
    destinationHeight: Float,
    verticalOffset: Float = 0f,
): CropPlacement {
    val scale = max(
        destinationWidth / sourceWidth.coerceAtLeast(1),
        destinationHeight / sourceHeight.coerceAtLeast(1),
    )
    val scaledWidth = sourceWidth * scale
    val scaledHeight = sourceHeight * scale
    return CropPlacement(
        left = (destinationWidth - scaledWidth) / 2f,
        top = (destinationHeight - scaledHeight) / 2f + verticalOffset,
        width = scaledWidth,
        height = scaledHeight,
    )
}

/** 翻转枢轴在「卡片下半段」正中。 */
private fun reflectionPivotY(cardHeight: Float, clearArtworkHeight: Float): Float {
    val reflectionTop = clearArtworkHeight / 2f
    return (cardHeight - reflectionTop) / 2f + reflectionTop
}

/**
 * 把「清晰封面 + 倒影」画进 [modifier] 区域。
 * 区域尺寸 = 卡宽 × 卡高；[clearArtworkHeight] 传 [Dp.Unspecified] 时取区域宽，
 * 即封面是顶部的正方形、下方信息区落在倒影带里（MGAide 近期上新同款）。
 */
@Composable
internal fun IllustReflectionArtwork(
    clearArtwork: Bitmap,
    reflectedArtwork: Bitmap,
    clearArtworkHeight: Dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val clearHeight = if (clearArtworkHeight == Dp.Unspecified) {
            size.width
        } else {
            clearArtworkHeight.toPx()
        }
        val reflectionTop = clearHeight / 2f
        drawIntoCanvas { composeCanvas ->
            val nativeCanvas = composeCanvas.nativeCanvas
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

            // 1) 清晰封面：只在顶部那块正方形里
            nativeCanvas.drawBitmap(
                clearArtwork,
                null,
                cropPlacement(
                    sourceWidth = clearArtwork.width,
                    sourceHeight = clearArtwork.height,
                    destinationWidth = size.width,
                    destinationHeight = clearHeight,
                ).toRectF(),
                bitmapPaint,
            )

            // 2) 倒影：单独开一层，画完用渐变遮罩吃掉上半段
            val layerSave = nativeCanvas.saveLayer(
                0f,
                reflectionTop,
                size.width,
                size.height,
                Paint(Paint.ANTI_ALIAS_FLAG),
            )
            val transformSave = nativeCanvas.save()
            nativeCanvas.scale(
                1f,
                -1f,
                size.width / 2f,
                reflectionPivotY(
                    cardHeight = size.height,
                    clearArtworkHeight = clearHeight,
                ),
            )
            nativeCanvas.drawBitmap(
                reflectedArtwork,
                null,
                cropPlacement(
                    sourceWidth = reflectedArtwork.width,
                    sourceHeight = reflectedArtwork.height,
                    destinationWidth = size.width,
                    destinationHeight = size.height - reflectionTop,
                    verticalOffset = reflectionTop / 2f,
                ).toRectF(),
                bitmapPaint,
            )
            nativeCanvas.restoreToCount(transformSave)

            // 3) DST_IN 遮罩：封面 2/3 高度起，越往下越实
            val gradientMaskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f,
                    clearHeight * 2f / 3f,
                    0f,
                    clearHeight,
                    ReflectionGradientColors,
                    null,
                    Shader.TileMode.CLAMP,
                )
                xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
            }
            nativeCanvas.drawRect(0f, 0f, size.width, size.height, gradientMaskPaint)
            nativeCanvas.restoreToCount(layerSave)
        }
    }
}
