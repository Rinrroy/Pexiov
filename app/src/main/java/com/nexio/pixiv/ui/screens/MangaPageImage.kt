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
import androidx.compose.ui.graphics.FilterQuality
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
import com.nexio.pixiv.data.PixivOriginal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 原图和嵌字版共用阅读器的尺寸、缩放和平移。只处理当前组合的页，永不修改 Coil 原图。
 *
 * 未开嵌字时：底层先铺 [url]（1200px master 图，秒显不黑屏），后台按 [originalUrls] 候选顺序
 * 拉取原图（jpg → png → gif，原图 URL 则直接拉），成功后以原图覆盖显示 —— 点开看图看到的就是原图，
 * 放大到 2.5x / 6x 也不会糊。原图全部失败时保留底层 master 图，不会留白。
 */
@Composable
internal fun MangaPageImage(
    url: String,
    description: String,
    lettering: String?,
    scale: ContentScale,
    modifier: Modifier,
    onMissed: (MangaPlan?) -> Unit,
    /** 原图候选地址（按尝试顺序）；为空时退化为原逻辑只用 [url]。 */
    originalUrls: List<String> = emptyList(),
    /** 图片就绪后报告原始宽高：多页比例不一致时，阅读器按每页自己的比例占位，不裁切。 */
    onPageSize: ((width: Int, height: Int) -> Unit)? = null,
) {
    val context = LocalContext.current
    val candidates = remember(url, originalUrls) {
        (if (originalUrls.isNotEmpty()) originalUrls else PixivOriginal.candidates(url, -1)).filter { it.isNotBlank() }
    }

    // 嵌字路径：拉原图（软件位图）后在后台排字合成。
    var rendered by remember(url, lettering) { mutableStateOf<Bitmap?>(null) }
    val report by rememberUpdatedState(onMissed)
    val reportSize by rememberUpdatedState(onPageSize)
    LaunchedEffect(url, lettering, candidates) {
        if (lettering == null) return@LaunchedEffect
        rendered = null
        try {
            val result = withContext(Dispatchers.Default) {
                var out: Pair<Bitmap, MangaPlan>? = null
                for (candidate in candidates) {
                    val image = runCatching {
                        context.imageLoader.execute(
                            ImageRequest.Builder(context)
                                .data(candidate)
                                .size(Size.ORIGINAL)
                                .memoryCacheKey(candidate)
                                .allowHardware(false)
                                .build(),
                        ) as? SuccessResult
                    }.getOrNull()
                    val src = image?.drawable?.toBitmap()
                    if (src != null && src.width > 0 && src.height > 0) {
                        out = runCatching { typeset(src, lettering) }.getOrNull()
                        if (out != null) break
                    }
                }
                out
            }
            rendered = result?.first
            report(result?.second)
            reportSize?.let { cb -> result?.first?.let { cb(it.width, it.height) } }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            report(null)
        }
    }

    // 未嵌字路径：先铺 master 图，原图拉成功后盖在上面。
    var original by remember(url) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(url, candidates) {
        original = null
        if (candidates.isEmpty()) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            for (candidate in candidates) {
                val res = runCatching {
                    context.imageLoader.execute(
                        ImageRequest.Builder(context)
                            .data(candidate)
                            .size(Size.ORIGINAL)
                            .memoryCacheKey(candidate)
                            .build(),
                    ) as? SuccessResult
                }.getOrNull() ?: continue
                val bmp = res.drawable.toBitmap()
                if (bmp.width > 0 && bmp.height > 0) return@withContext bmp
            }
            null
        }
        if (loaded != null) {
            original = loaded
            reportSize?.invoke(loaded.width, loaded.height)
        }
    }

    val typesetBitmap = if (lettering != null) rendered else null
    val plainOriginal = if (lettering == null) original else null
    val bitmap = typesetBitmap ?: plainOriginal
    if (bitmap == null) {
        AsyncImage(
            model = url,
            contentDescription = description,
            contentScale = scale,
            modifier = modifier,
            onSuccess = { state ->
                if (plainOriginal == null) {
                    val drawable = state.result.drawable
                    val w = drawable.intrinsicWidth
                    val h = drawable.intrinsicHeight
                    if (w > 0 && h > 0) reportSize?.invoke(w, h)
                }
            },
        )
    } else {
        LaunchedEffect(bitmap) {
            if (bitmap.width > 0 && bitmap.height > 0) reportSize?.invoke(bitmap.width, bitmap.height)
        }
        Image(
            bitmap.asImageBitmap(),
            contentDescription = description,
            contentScale = scale,
            modifier = modifier,
            filterQuality = FilterQuality.Medium,
        )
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
