package com.nexio.pixiv.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ComposeShader
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import kotlin.math.max
import kotlin.math.round

/*
 * 卡片底部的「倒影玻璃」—— 从 MGAide 近期上新卡片（HomeAudioRecommend +
 * RecentlyAddedReflection，最初移植自 Melox）搬过来的实现：
 *
 *  1. 中心裁方 + 缩到 96px；
 *  2. 5×5 mesh 扭曲（顶点故意越界，拉出「水玻璃」鼓包）；
 *  3. 饱和度 ×1.5 + 两层 30% 黑；
 *  4. 三遍盒式模糊（等效半径 ≈ 25）糊成色雾；
 *  5. 绘制时 用 BitmapShader 翻转，再用 DST_IN 竖直渐变从封面 2/3 高度
 *     柔化淡入到封面底边，接缝处不硬切。
 */

/** 封面位图边长。 */
internal const val IllustArtworkSizePx = 512

/** 倒影位图边长。 */
internal const val ReflectionSizePx = 96

private const val ReflectionMeshWidth = 5
private const val ReflectionMeshHeight = 5
private const val ReflectionSaturation = 1.5f

/** 模糊半径 25 拆成 3 遍盒式模糊，每遍 8。 */
private const val ReflectionBlurRadius = 25
private const val ReflectionBlurPasses = 3

private const val ReflectionOverlayColor = 0x4D000000
private const val ReflectionDarkenColor = 0x4D000000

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
 * 由已裁方缩到 [ReflectionSizePx] 的小图造倒影。
 * 同一张小图同时可用于取主色，避免对 512px 位图扫两遍。
 */
internal fun createIllustReflectionFromSmall(small: Bitmap): Bitmap {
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

    return processed
}

private fun createReflectionMesh(width: Int, height: Int): FloatArray =
    FloatArray(ReflectionNormalizedMesh.size) { index ->
        val scale = if (index % 2 == 0) width.toFloat() else height.toFloat()
        ReflectionNormalizedMesh[index] * scale
    }

/** 中心裁成正方形再缩到 [sizePx]。直接缩放源矩形，避免构造中间大图。 */
internal fun Bitmap.centerCropAndScale(sizePx: Int): Bitmap {
    val cropSize = minOf(width, height)
    val left = (width - cropSize) / 2
    val top = (height - cropSize) / 2
    val result = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    Canvas(result).drawBitmap(
        this,
        Rect(left, top, left + cropSize, top + cropSize),
        Rect(0, 0, sizePx, sizePx),
        Paint(Paint.FILTER_BITMAP_FLAG),
    )
    return result
}

/** 每次只需两个数组，六次扫描交替读写，最后结果仍在 pixels。 */
internal fun blurInPlace(bitmap: Bitmap, radius: Int) {
    if (radius <= 0) return
    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    val temp = IntArray(pixels.size)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    repeat(ReflectionBlurPasses) {
        boxBlurPass(pixels, temp, w, h, radius, horizontal = true)
        boxBlurPass(temp, pixels, w, h, radius, horizontal = false)
    }
    bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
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
): CropPlacement {
    val scale = max(
        destinationWidth / sourceWidth.coerceAtLeast(1),
        destinationHeight / sourceHeight.coerceAtLeast(1),
    )
    val scaledWidth = sourceWidth * scale
    val scaledHeight = sourceHeight * scale
    return CropPlacement(
        left = (destinationWidth - scaledWidth) / 2f,
        top = (destinationHeight - scaledHeight) / 2f,
        width = scaledWidth,
        height = scaledHeight,
    )
}

/**
 * 把「完整封面 + 倒影」画进 [modifier] 区域（MGAide `RecentlyAddedReflectionArtwork` 口径）。
 *
 * [bandHeight] 是卡片底部信息区的高度：封面占上方完整显示（按自身比例，不裁切）；
 * 倒影从封面 2/3 高度处开始柔化淡入（DST_IN 0 → 全不透明），到封面底边接上后
 * 保持不透明覆盖整条信息带 —— 自下而上均匀过渡，没有硬切线。
 */
@Composable
internal fun IllustReflectionArtwork(
    clearArtwork: Bitmap,
    reflectedArtwork: Bitmap,
    bandHeight: Dp,
    modifier: Modifier = Modifier,
) {
    // drawWithCache：画布尺寸 / 位图不变时，Paint、渐变遮罩、目标矩形都只建一次；
    // 避免每次重绘都 new Paint / LinearGradient / ComposeShader（滚动与淡入时省掉大量分配）
    Spacer(
        modifier = modifier.drawWithCache {
            val band = bandHeight.toPx().coerceAtMost((size.height - 1f).coerceAtLeast(0f))
            val clearHeight = (size.height - band).coerceAtLeast(1f)
            // 对齐到整数像素：saveLayer / 绘制边界落在半像素上会留一条 1px 暗线
            val fadeStart = round(clearHeight * 2f / 3f)
            val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val clearRect = cropPlacement(
                sourceWidth = clearArtwork.width,
                sourceHeight = clearArtwork.height,
                destinationWidth = size.width,
                destinationHeight = clearHeight,
            ).toRectF()
            val placement = cropPlacement(
                sourceWidth = reflectedArtwork.width,
                sourceHeight = reflectedArtwork.height,
                destinationWidth = size.width,
                destinationHeight = size.height - fadeStart,
            )
            val dstTop = fadeStart + placement.top
            // 直接在目标区域混合倒影与遮罩，避免为每个卡片分配整幅离屏层。
            val reflection = BitmapShader(reflectedArtwork, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                setLocalMatrix(
                    Matrix().apply {
                        setScale(placement.width / reflectedArtwork.width, -placement.height / reflectedArtwork.height)
                        postTranslate(placement.left, fadeStart + size.height - dstTop)
                    },
                )
                setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
            }
            // DST_IN 遮罩（MGAide 四段渐变色）：fadeStart 全透明 → clearHeight 全不透明，CLAMP 让信息带保持不透明
            val reflectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                val mask = LinearGradient(
                    0f,
                    fadeStart,
                    0f,
                    clearHeight,
                    intArrayOf(
                        0x00000000,
                        0x4D000000,
                        0xCC000000.toInt(),
                        0xFF000000.toInt(),
                    ),
                    null,
                    Shader.TileMode.CLAMP,
                )
                shader = ComposeShader(reflection, mask, PorterDuff.Mode.DST_IN)
            }
            onDrawBehind {
                drawIntoCanvas { composeCanvas ->
                    val nativeCanvas = composeCanvas.nativeCanvas
                    // 1) 封面：上方区域按自身比例完整显示
                    nativeCanvas.drawBitmap(clearArtwork, null, clearRect, bitmapPaint)

                    nativeCanvas.drawRect(0f, fadeStart, size.width, size.height, reflectionPaint)
                }
            }
        },
    )
}
