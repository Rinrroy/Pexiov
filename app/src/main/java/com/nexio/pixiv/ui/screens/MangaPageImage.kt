package com.nexio.pixiv.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * 阅读器内原图与嵌字结果共享缓存：竖读放大层（ZoomOverlay）与底层列表项各自组合一份 MangaPageImage 时，
 * 直接复用同一份解码结果，避免在放大动画开始的瞬间重复拉原图、重复 `toBitmap` 和重复全尺寸排字。
 * 所有位图仍是 Size.ORIGINAL 原分辨率，不做任何降采样。
 */
private object PageBitmapCache {
    private val plainByCandidate = object : LruCache<String, Bitmap>(64 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }
    private val lastCandidateByMaster = object : LruCache<String, String>(64) {}
    private val typesetByKey = object : LruCache<String, Pair<Bitmap, MangaPlan>>(64 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Pair<Bitmap, MangaPlan>): Int = value.first.allocationByteCount
    }
    // 同一 master URL 的并发加载去重锁，避免列表项与放大层同时 miss 时双路解码同一张原图。
    private val mutexes = ConcurrentHashMap<String, Mutex>()

    fun plainEntry(url: String): Pair<String, Bitmap>? {
        val candidate = lastCandidateByMaster.get(url) ?: return null
        val bmp = plainByCandidate.get(candidate) ?: return null
        return candidate to bmp
    }

    fun typeset(key: String): Pair<Bitmap, MangaPlan>? = typesetByKey.get(key)

    fun mutexFor(key: String): Mutex = mutexes.computeIfAbsent(key) { Mutex() }

    fun putPlain(masterUrl: String, candidateUrl: String, bitmap: Bitmap) {
        lastCandidateByMaster.put(masterUrl, candidateUrl)
        plainByCandidate.put(candidateUrl, bitmap)
    }

    fun putTypeset(key: String, value: Pair<Bitmap, MangaPlan>) {
        typesetByKey.put(key, value)
    }
}

/**
 * 原图和嵌字版共用阅读器的尺寸、缩放和平移。只处理当前组合的页，永不修改 Coil 原图。
 *
 * 未开嵌字时：经进程内原图缓存与互斥锁加载 Size.ORIGINAL 原图（优先已命中扩展名，失败回退其它候选），
 * 后台预热仅入 Coil 缓存不抢解码；仅当前可见页触发原图加载，邻页按需延后。所有显示图不做降采样，
 * 放大到 2.5x / 6x 仍是原图画质；原图全部失败时保持 Coil 兜底请求。
 */
@Composable
internal fun MangaPageImage(
    url: String,
    description: String,
    lettering: String?,
    scale: ContentScale,
    modifier: Modifier,
    onMissed: (MangaPlan?) -> Unit,
    /** 原图候选地址（按尝试顺序）；为空时按 [PixivOriginal.candidates] 从 master 地址推导。 */
    originalUrls: List<String> = emptyList(),
    /** 是否为当前阅读页（lambda 在协程内读取，避免翻页状态变化触发列表项重组）：只有当前页拉原图 / 排字。 */
    isActive: () -> Boolean = { true },
    /** 图片就绪后报告原始宽高：多页比例不一致时，阅读器按每页自己的比例占位，不裁切。 */
    onPageSize: ((width: Int, height: Int) -> Unit)? = null,
) {
    val context = LocalContext.current
    val candidates = remember(url, originalUrls) {
        (if (originalUrls.isNotEmpty()) originalUrls else PixivOriginal.candidates(url, -1)).filter { it.isNotBlank() }
    }

    // 嵌字路径：拉原图（软件位图）后在后台排字合成。
    val typesetKey = if (lettering != null) "$url|$lettering" else null
    var rendered by remember(url, lettering) { mutableStateOf<Bitmap?>(typesetKey?.let { PageBitmapCache.typeset(it)?.first }) }
    val report by rememberUpdatedState(onMissed)
    val reportSize by rememberUpdatedState(onPageSize)
    LaunchedEffect(url, lettering, candidates) {
        if (lettering == null || typesetKey == null) return@LaunchedEffect
        PageBitmapCache.typeset(typesetKey)?.let { hit ->
            rendered = hit.first
            report(hit.second)
            reportSize?.let { cb -> cb(hit.first.width, hit.first.height) }
            return@LaunchedEffect
        }
        try {
            // 等这一页成为当前页再拉原图排字：预组合邻页只画 master，成为当前页时协程唤醒、不触发重组。
            snapshotFlow { isActive() }.first { it }
            // Mutex 跨挂起安全：列表项与放大层同时 miss 时后到的挂起等待，拿到锁后直接命中缓存不再排第二遍。
            val result = PageBitmapCache.mutexFor("ts:$typesetKey").withLock {
                PageBitmapCache.typeset(typesetKey) ?: withContext(Dispatchers.Default) {
                    PageBitmapCache.typeset(typesetKey)?.let { hit ->
                        return@withContext hit
                    }
                    var out: Pair<Bitmap, MangaPlan>? = null
                    for (candidate in candidates) {
                        // 阻塞式 Coil execute + toBitmap 放 IO；像素排字 typeset 留 Default，互不挤占。
                        val src = withContext(Dispatchers.IO) {
                            val image = runCatching {
                                context.imageLoader.execute(
                                    ImageRequest.Builder(context)
                                        .data(candidate)
                                        .size(Size.ORIGINAL)
                                        .allowHardware(false)
                                        .crossfade(false)
                                        .build(),
                                ) as? SuccessResult
                            }.getOrNull()
                            if (image != null) PixivOriginal.recordHit(candidate)
                            image?.drawable?.toBitmap()
                        }
                        if (src != null && src.width > 0 && src.height > 0) {
                            out = runCatching { typeset(src, lettering) }.getOrNull()
                            if (out != null) break
                        }
                    }
                    out?.let { PageBitmapCache.putTypeset(typesetKey, it) }
                    out
                }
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

    // 未嵌字路径：原图就绪前先显示 master 图，原图就绪后替换显示（同一缩放与 FilterQuality）。
    var original by remember(url) { mutableStateOf<Bitmap?>(PageBitmapCache.plainEntry(url)?.second) }
    LaunchedEffect(url, lettering, candidates) {
        // 字译开启时只走上面的排字原图路径，避免同一原图被两把锁重复解码两份软件位图。
        if (lettering != null || original != null || candidates.isEmpty()) return@LaunchedEffect
        PageBitmapCache.plainEntry(url)?.let { (_, hit) ->
            original = hit
            return@LaunchedEffect
        }
        snapshotFlow { isActive() }.first { it }
        val loaded = PageBitmapCache.mutexFor("orig:$url").withLock {
            PageBitmapCache.plainEntry(url)
                ?: withContext(Dispatchers.IO) {
                    for (candidate in candidates) {
                        val res = runCatching {
                            context.imageLoader.execute(
                                ImageRequest.Builder(context)
                                    .data(candidate)
                                    .size(Size.ORIGINAL)
                                    .allowHardware(false)
                                    .crossfade(false)
                                    .build(),
                            ) as? SuccessResult
                        }.getOrNull() ?: continue
                        val bmp = res.drawable.toBitmap()
                        if (bmp.width > 0 && bmp.height > 0) {
                            PixivOriginal.recordHit(candidate)
                            return@withContext (candidate to bmp)
                        }
                    }
                    null
                }
        }
        if (loaded != null) {
            val (candidate, bmp) = loaded
            PageBitmapCache.putPlain(url, candidate, bmp)
            original = bmp
            reportSize?.invoke(bmp.width, bmp.height)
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
            remember(bitmap) { bitmap.asImageBitmap() },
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
