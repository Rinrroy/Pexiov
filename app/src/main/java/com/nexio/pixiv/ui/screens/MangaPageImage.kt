package com.nexio.pixiv.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Size
import com.nexio.pixiv.data.MangaInk
import com.nexio.pixiv.data.MangaLettering
import com.nexio.pixiv.data.MangaPlan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 原图和嵌字版共用阅读器的尺寸、缩放和平移。只处理当前组合的页，永不修改 Coil 原图。 */
@Composable
internal fun MangaPageImage(
    url: String,
    description: String,
    lettering: String?,
    scale: ContentScale,
    modifier: Modifier,
    onMissed: (MangaPlan?) -> Unit,
    /** 图片就绪后报告原始宽高：多页比例不一致时，阅读器按每页自己的比例占位，不裁切。 */
    onPageSize: ((width: Int, height: Int) -> Unit)? = null,
) {
    val context = LocalContext.current
    var rendered by remember(url, lettering) { mutableStateOf<Bitmap?>(null) }
    val report by rememberUpdatedState(onMissed)
    val reportSize by rememberUpdatedState(onPageSize)
    LaunchedEffect(url, lettering) {
        if (lettering == null) return@LaunchedEffect
        try {
            val result = withContext(Dispatchers.Default) {
                val request = ImageRequest.Builder(context).data(url).size(Size.ORIGINAL).allowHardware(false).build()
                val image = context.imageLoader.execute(request) as? SuccessResult ?: return@withContext null
                typeset(image.drawable.toBitmap(), lettering)
            }
            rendered = result?.first
            report(result?.second)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            report(null)
        }
    }
    val bitmap = rendered
    if (bitmap == null) {
        AsyncImage(
            model = url,
            contentDescription = description,
            contentScale = scale,
            modifier = modifier,
            onSuccess = { state ->
                val drawable = state.result.drawable
                val w = drawable.intrinsicWidth
                val h = drawable.intrinsicHeight
                if (w > 0 && h > 0) reportSize?.invoke(w, h)
            },
        )
    } else {
        LaunchedEffect(bitmap) {
            if (bitmap.width > 0 && bitmap.height > 0) reportSize?.invoke(bitmap.width, bitmap.height)
        }
        Image(bitmap.asImageBitmap(), contentDescription = description, contentScale = scale, modifier = modifier)
    }
}

private fun typeset(source: Bitmap, lettering: String): Pair<Bitmap, MangaPlan> {
    val bubbles = MangaLettering.decode(lettering)
    val w = source.width
    val h = source.height
    require(w.toLong() * h <= 3_000_000L)
    val input = IntArray(w * h)
    source.getPixels(input, 0, w, 0, 0, w, h)
    val ink = MangaInk(input, w, h)
    val output = input.copyOf()
    val plan = ink.plan(bubbles)
    val patches = plan.placed.mapNotNull { bubble -> ink.clean(bubble, output)?.let { it to bubble } }
    val result = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    result.setPixels(output, 0, w, 0, 0, w, h)
    val canvas = Canvas(result)
    for ((patch, bubble) in patches) {
        val area = patch.bounds.run { RectF(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat()) }
        val vertical = bubble.vertical && bubble.text.any { it.code in 0x3000..0x9fff || it.code in 0xac00..0xd7af }
        val maxSize = minOf(w, h) * if (patch.bold) .052f else .039f
        drawMangaText(canvas, area, bubble.text, vertical, patch.ink, patch.bold, maxSize)
    }
    return result to plan
}
