package com.nexio.pixiv.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.core.graphics.withClip
import androidx.core.net.toUri
import com.haooz.softglass.shape.addContinuousRoundRect
import com.nexio.pixiv.MainActivity
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppHttp
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.PixivOriginal
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.PrefsKeys
import com.nexio.pixiv.data.RankingMode
import com.nexio.pixiv.data.executeCancellable
import com.nexio.pixiv.ui.components.dominantCardColor
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request

/**
 * 标准安卓桌面（非小米 miuiWidget）小组件的公共生命周期：按实际宽高挑版式，共用同一份快照缓存。
 * 2×2 / 4×2 / 4×4 各有一个独立 provider，便于系统小部件列表直接列出不同尺寸。
 */
abstract class StandardRankingWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        runAsync { RankingWidget.refresh(context.applicationContext, appWidgetManager, appWidgetIds, javaClass) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle,
    ) {
        val ids = appWidgetManager.getAppWidgetIds(ComponentName(context, javaClass))
        runAsync { RankingWidget.renderCached(context.applicationContext, appWidgetManager, ids) }
    }

    override fun onEnabled(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, javaClass))
        if (ids.isNotEmpty()) {
            runAsync { RankingWidget.refresh(context.applicationContext, manager, ids, javaClass) }
        }
    }

    private fun runAsync(block: suspend () -> Unit) {
        val pending = goAsync()
        val scope = CoroutineScope(Dispatchers.IO)
        scope.launch {
            try {
                withTimeoutOrNull(9_000L) { block() }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Throwable) {
                // 任何异常都不能把桌面小组件弄崩；有旧快照就继续显示旧图
            } finally {
                pending.finish()
            }
        }
    }
}

/** 2×2：原有标准桌面小组件，保留类名与已有组件数据。 */
class RankingWidgetProvider : StandardRankingWidgetProvider()

/** 4×2：标准桌面宽版（与小米专属的 XiaomiRankingWideWidgetProvider 独立）。 */
class RankingWideWidgetProvider : StandardRankingWidgetProvider()

/** 4×4：标准桌面大尺寸（与小米专属的 XiaomiRankingLargeWidgetProvider 独立）。 */
class RankingLargeWidgetProvider : StandardRankingWidgetProvider()

internal val DefaultWidgetCardColor: Int = 0xFF454C58.toInt()

internal data class WidgetSnapshot(
    val illustId: Long,
    val title: String,
    val author: String,
    val updatedAt: Long,
    val cover: Bitmap?,
    /** 4×2 右侧信息区底色：与主页卡片信息栏同一套封面主色（低饱和 + 中明度）。 */
    val cardColor: Int = DefaultWidgetCardColor,
    /** 主图是指定 PID 的作品；标题/画师/浏览量/收藏量都来自该作品，角标显示 PID。 */
    val custom: Boolean = false,
    val views: Int = 0,
    val bookmarks: Int = 0,
)

/** 小组件按尺寸挑的三种版式。 */
internal enum class WidgetStyle { SMALL, WIDE, LARGE }

internal object RankingWidget {
    private const val WIDE_MIN_WIDTH_DP = 220
    private const val LARGE_MIN_WIDTH_DP = 240
    private const val LARGE_MIN_HEIGHT_DP = 190
    private const val STORE_MAX_PX = 1440
    /** RemoteViews 的单张 Bitmap 走 Binder 有事务大小上限（约 1MB）；超了桌面会报「载入窗口小部件时出现问题」。
     *  这里把最终位图控制在约 660KB（ARGB_8888）以内，同时尽量保留清晰度。 */
    private const val RENDER_MAX_PIXELS = 165_000
    private const val IMAGE_FILE = "ranking_top.png"

    private const val NET_TIMEOUT_SECONDS = 8L
    private const val WIDE_IMAGE_FRACTION = 0.42f

    /** 按最小宽高（dp）挑版式：横向 4×2 走左右卡，2×4 / 4×4 等大尺寸走大图卡，其余走 2×2。 */
    internal fun styleFor(minWidthDp: Int, minHeightDp: Int): WidgetStyle {
        val w = if (minWidthDp > 0) minWidthDp else 150
        val h = if (minHeightDp > 0) minHeightDp else 150
        return when {
            w >= WIDE_MIN_WIDTH_DP && w >= h * 1.25f -> WidgetStyle.WIDE
            h >= LARGE_MIN_HEIGHT_DP || w >= LARGE_MIN_WIDTH_DP -> WidgetStyle.LARGE
            else -> WidgetStyle.SMALL
        }
    }

    /**
     * 每种 provider 的默认版式：桌面尚未回报 options 时也能按该 provider 的目标尺寸渲染。
     * 小米三个 miuiWidget 也走这里，保持与原有行为一致。
     */
    internal fun defaultStyleFor(providerClassName: String?): WidgetStyle = when (providerClassName) {
        RankingWideWidgetProvider::class.java.name,
        XiaomiRankingWideWidgetProvider::class.java.name,
        -> WidgetStyle.WIDE
        RankingLargeWidgetProvider::class.java.name,
        XiaomiRankingLargeWidgetProvider::class.java.name,
        -> WidgetStyle.LARGE
        else -> WidgetStyle.SMALL
    }

    /** 实际宽高都可用时按尺寸挑版式；缺任一维度时回落到该 provider 的默认版式。 */
    internal fun styleFor(defaultStyle: WidgetStyle, minWidthDp: Int, minHeightDp: Int): WidgetStyle =
        if (minWidthDp > 0 && minHeightDp > 0) styleFor(minWidthDp, minHeightDp) else defaultStyle

    /** options 缺失时的兜底绘制尺寸（dp），宽高比贴近各尺寸在标准桌面上的常见实际占位。 */
    internal fun fallbackWidthDp(style: WidgetStyle): Int = when (style) {
        WidgetStyle.SMALL -> 150
        WidgetStyle.WIDE -> 300
        WidgetStyle.LARGE -> 250
    }

    internal fun fallbackHeightDp(style: WidgetStyle): Int = when (style) {
        WidgetStyle.SMALL -> 150
        WidgetStyle.WIDE -> 140
        WidgetStyle.LARGE -> 250
    }

    internal suspend fun cached(context: Context): WidgetSnapshot? = load(context.applicationContext)

    /** 设置页预览刷新：重新拉日榜第一并更新缓存，失败返回 null（保留旧快照）。 */
    internal suspend fun refreshSnapshot(context: Context): WidgetSnapshot? =
        fetchAndStore(context.applicationContext)

    suspend fun renderCached(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val snapshot = load(context)
        ids.forEach { id -> render(context, manager, id, snapshot) }
    }

    suspend fun refresh(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
        provider: Class<out AppWidgetProvider> = RankingWidgetProvider::class.java,
    ) {
        // 先用缓存马上画一遍，避免刷新期间小组件空白
        val deadline = networkDeadline()
        renderCached(context, manager, ids)
        val fresh = fetchAndStore(context, deadline) ?: return
        val registered = manager.getAppWidgetIds(ComponentName(context, provider))
        val all = if (registered.isNotEmpty()) registered else ids
        all.forEach { id -> render(context, manager, id, fresh) }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PrefsKeys.FILE_WIDGET, Context.MODE_PRIVATE)

    private val refreshLock = Mutex()

    // v2 起多了 custom 标记；旧文件留在磁盘上不用，读不到就走 loadLegacy 里的旧偏好兜底。
    // v3 起多存自定义主图作品的浏览量与收藏量；旧文件留在磁盘上不用。
    private fun snapshotFile(context: Context) = File(context.filesDir, "widget/ranking-v3.bin")

    private fun imageFile(context: Context, id: Long) = File(context.filesDir, "widget/ranking_$id.png")

    private suspend fun load(context: Context): WidgetSnapshot? {
        currentCoroutineContext().ensureActive()
        val file = snapshotFile(context)
        if (!file.exists()) return loadLegacy(context)
        return try {
            DataInputStream(file.inputStream().buffered()).use { input ->
                val id = input.readLong()
                val title = input.readUTF()
                val author = input.readUTF()
                val updatedAt = input.readLong()
                val color = input.readInt()
                val custom = input.readBoolean()
                val views = input.readInt()
                val bookmarks = input.readInt()
                currentCoroutineContext().ensureActive()
                val cover = BitmapFactory.decodeStream(input) ?: return null
                WidgetSnapshot(id, title, author, updatedAt, cover, color, custom, views, bookmarks)
            }
        } catch (_: IOException) {
            null
        }
    }

    // 首次刷新成功前，沿用旧版偏好和封面文件。
    private fun loadLegacy(context: Context): WidgetSnapshot? {
        val prefs = prefs(context)
        val id = prefs.getLong(PrefsKeys.WIDGET_ILLUST_ID, 0L)
        if (id <= 0L) return null
        val bitmap = runCatching {
            val file = imageFile(context, id).takeIf { it.exists() } ?: File(context.filesDir, "widget/$IMAGE_FILE")
            if (file.isFile && file.length() > 0) BitmapFactory.decodeFile(file.absolutePath) else null
        }.getOrNull()
        val storedColor = prefs.getInt(PrefsKeys.WIDGET_CARD_COLOR, 0)
        val cardColor = when {
            storedColor != 0 -> storedColor
            bitmap != null -> widgetCardColor(bitmap)
            else -> DefaultWidgetCardColor
        }
        return WidgetSnapshot(
            illustId = id,
            title = prefs.getString(PrefsKeys.WIDGET_TITLE, "").orEmpty(),
            author = prefs.getString(PrefsKeys.WIDGET_AUTHOR, "").orEmpty(),
            updatedAt = prefs.getLong(PrefsKeys.WIDGET_UPDATED_AT, 0L),
            cover = bitmap,
            cardColor = cardColor,
        )
    }

    private fun networkDeadline() = System.nanoTime() + TimeUnit.SECONDS.toNanos(NET_TIMEOUT_SECONDS)

    private suspend fun fetchAndStore(context: Context, deadline: Long = networkDeadline()): WidgetSnapshot? {
        val remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())
        return withTimeoutOrNull(remaining) {
            refreshLock.withLock {
                try {
                    refreshTop(context, deadline)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    private suspend fun refreshTop(context: Context, deadline: Long): WidgetSnapshot? {
        val remaining = TimeUnit.NANOSECONDS.toMillis(deadline - System.nanoTime())
        if (remaining <= 0L) return null
        val client = AppHttp.client.newBuilder()
            .callTimeout(remaining, TimeUnit.MILLISECONDS)
            .build()
        // 指定了 PID 主图：继续拉那件作品（刷新它的数据），不被日榜覆盖
        val pid = customPid(context)
        val top = if (pid > 0L) {
            PixivRepository(client).illustDetail(pid) ?: return null
        } else {
            PixivRepository(client).ranking(RankingMode.DAILY, 1).firstOrNull() ?: return null
        }
        val cover = downloadCover(context, client, top, deadline) ?: return null
        currentCoroutineContext().ensureActive()
        val custom = pid > 0L
        val snapshot = WidgetSnapshot(
            illustId = top.id,
            title = top.title,
            author = top.userName,
            updatedAt = System.currentTimeMillis(),
            cover = cover,
            cardColor = widgetCardColor(cover),
            custom = custom,
            views = if (custom) top.viewCount else 0,
            bookmarks = if (custom) top.bookmarkCount else 0,
        )
        // 图文放在同一份文件中，即使榜首 ID 不变也只需要一次原子替换。
        store(snapshotFile(context), snapshot) { out -> cover.compress(Bitmap.CompressFormat.PNG, 100, out) }
        return snapshot
    }

    internal suspend fun store(file: File, snapshot: WidgetSnapshot, compress: (DataOutputStream) -> Boolean) {
        currentCoroutineContext().ensureActive()
        file.parentFile?.mkdirs()
        val tmp = File.createTempFile("ranking", ".tmp", file.parentFile)
        try {
            DataOutputStream(tmp.outputStream().buffered()).use { out ->
                out.writeLong(snapshot.illustId)
                out.writeUTF(snapshot.title)
                out.writeUTF(snapshot.author)
                out.writeLong(snapshot.updatedAt)
                out.writeInt(snapshot.cardColor)
                out.writeBoolean(snapshot.custom)
                out.writeInt(snapshot.views)
                out.writeInt(snapshot.bookmarks)
                currentCoroutineContext().ensureActive()
                check(compress(out))
            }
            currentCoroutineContext().ensureActive()
            Files.move(tmp.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
    }

    /** 与主页卡片同一套取色：先裁中心方图并缩到 96px 再跑 Palette（整张 1440px 直接跑会慢很多）。 */
    private fun widgetCardColor(source: Bitmap): Int {
        val side = min(source.width, source.height).coerceAtLeast(1)
        val square = runCatching {
            Bitmap.createBitmap(source, (source.width - side) / 2, (source.height - side) / 2, side, side)
        }.getOrNull() ?: return DefaultWidgetCardColor
        val sample = runCatching { square.scale(96, 96) }.getOrNull()
        if (square !== source && square !== sample) square.recycle()
        if (sample == null) return DefaultWidgetCardColor
        val color = runCatching { dominantCardColor(sample).toArgb() }.getOrDefault(DefaultWidgetCardColor)
        if (sample !== source) sample.recycle()
        return color
    }

    /** 当前指定的主图 PID，0 表示走日榜。 */
    internal fun customPid(context: Context): Long =
        prefs(context.applicationContext).getLong(PrefsKeys.WIDGET_CUSTOM_PID, 0L)

    /**
     * 把小组件主图指定为某个 pixiv 作品（PID）：拉作品信息与封面后替换所有小组件画面，
     * 之后日榜刷新不再覆盖；作品不存在或网络失败返回 null，保留原状。
     */
    suspend fun setCustomPid(context: Context, pid: Long): WidgetSnapshot? {
        if (pid <= 0L) return null
        val app = context.applicationContext
        val snapshot = withTimeoutOrNull(TimeUnit.SECONDS.toMillis(NET_TIMEOUT_SECONDS)) {
            refreshLock.withLock {
                val deadline = networkDeadline()
                val client = AppHttp.client.newBuilder()
                    .callTimeout(NET_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .build()
                val illust = PixivRepository(client).illustDetail(pid) ?: return@withLock null
                val cover = downloadCover(app, client, illust, deadline) ?: return@withLock null
                WidgetSnapshot(
                    illustId = pid,
                    title = illust.title,
                    author = illust.userName,
                    updatedAt = System.currentTimeMillis(),
                    cover = cover,
                    cardColor = widgetCardColor(cover),
                    custom = true,
                    views = illust.viewCount,
                    bookmarks = illust.bookmarkCount,
                )
            }
        } ?: return null
        currentCoroutineContext().ensureActive()
        val cover = snapshot.cover ?: return null
        store(snapshotFile(app), snapshot) { out -> cover.compress(Bitmap.CompressFormat.PNG, 100, out) }
        prefs(app).edit { putLong(PrefsKeys.WIDGET_CUSTOM_PID, pid) }
        renderAll(app, snapshot)
        return snapshot
    }

    /** 放弃指定 PID，重新拉日榜主图并立即刷新所有小组件。 */
    suspend fun clearCustomPid(context: Context): WidgetSnapshot? {
        val app = context.applicationContext
        prefs(app).edit { remove(PrefsKeys.WIDGET_CUSTOM_PID) }
        val fresh = fetchAndStore(app, networkDeadline())
        if (fresh != null) renderAll(app, fresh)
        return fresh
    }

    /** 所有小组件 provider：标准桌面三个尺寸 + 小米手机那三个 miuiWidget（2×2 / 4×2 / 4×4）。 */
    internal val providers: List<Class<out AppWidgetProvider>> = listOf<Class<out AppWidgetProvider>>(
        RankingWidgetProvider::class.java,
        RankingWideWidgetProvider::class.java,
        RankingLargeWidgetProvider::class.java,
        XiaomiRankingCompactWidgetProvider::class.java,
        XiaomiRankingWideWidgetProvider::class.java,
        XiaomiRankingLargeWidgetProvider::class.java,
    )

    /** 重画桌面上已添加的小组件（设置页刷新预览后同步生效），所有尺寸的 provider 一起刷。 */
    fun renderAll(context: Context, snapshot: WidgetSnapshot?) {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app)
        providers.forEach { provider ->
            val ids = manager.getAppWidgetIds(ComponentName(app, provider))
            ids.forEach { id -> render(app, manager, id, snapshot) }
        }
    }

    /** 依次尝试 pixiv 原图（jpg/png/gif）、1200px 等比图、540px 封面，取第一张能解码的并等比缩到 1440px 内。 */
    private suspend fun downloadCover(context: Context, client: okhttp3.OkHttpClient, illust: Illust, deadline: Long): Bitmap? {
        val urls = buildList {
            addAll(PixivOriginal.candidates(illust.masterUrl, 0))
            if (illust.masterUrl.isNotBlank()) add(illust.masterUrl)
            if (illust.coverUrl.isNotBlank()) add(illust.coverUrl)
            if (illust.thumbUrl.isNotBlank()) add(illust.thumbUrl)
        }.distinct().filter { it.isNotBlank() }
        val file = File.createTempFile("ranking", ".tmp", context.cacheDir)
        try {
            for (url in urls) {
                currentCoroutineContext().ensureActive()
                if (deadline - System.nanoTime() <= 0L) break
                val bitmap = try {
                    fetchCover(client, url, file, deadline)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    null
                }
                if (bitmap != null) return bitmap
            }
            return null
        } finally {
            file.delete()
        }
    }

    private suspend fun fetchCover(client: okhttp3.OkHttpClient, url: String, file: File, deadline: Long): Bitmap? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", PixivRepository.UA)
            .header("Referer", "https://www.pixiv.net/")
            .build()
        val call = client.newCall(request)
        call.timeout().deadlineNanoTime(deadline)
        val coroutine = currentCoroutineContext()
        val downloaded = call.executeCancellable { response ->
            if (!response.isSuccessful) return@executeCancellable false
            val body = response.body ?: return@executeCancellable false
            coroutine.ensureActive()
            file.outputStream().use { body.byteStream().copyTo(it) }
            true
        }
        coroutine.ensureActive()
        if (!downloaded || deadline - System.nanoTime() <= 0L) return null
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val size = info.size
            val side = max(size.width, size.height)
            if (side > STORE_MAX_PX) {
                val scale = STORE_MAX_PX.toFloat() / side
                decoder.setTargetSize(
                    (size.width * scale).roundToInt().coerceAtLeast(1),
                    (size.height * scale).roundToInt().coerceAtLeast(1),
                )
            }
        }
    }

    /** 按面积预算算缩放比：保证最终位图不超过 RENDER_MAX_PIXELS，避免 RemoteViews 超限。 */
    internal fun renderDownscale(rawW: Float, rawH: Float): Float {
        val area = rawW.coerceAtLeast(1f) * rawH.coerceAtLeast(1f)
        return min(1f, kotlin.math.sqrt(RENDER_MAX_PIXELS.toFloat() / area))
    }

    /**
     * 把封面按目标比例 center-crop 后画进带圆角的位图。
     * 圆角半径按 20dp 换算到目标像素；分辨率上限 1280px（不再压到 512 糊图）。
     */
    private fun roundedCover(
        source: Bitmap,
        widthDp: Float,
        heightDp: Float,
        density: Float,
    ): Bitmap? {
        val rawW = (widthDp * density).coerceAtLeast(1f)
        val rawH = (heightDp * density).coerceAtLeast(1f)
        val downscale = renderDownscale(rawW, rawH)
        val outW = (rawW * downscale).roundToInt().coerceAtLeast(1)
        val outH = (rawH * downscale).roundToInt().coerceAtLeast(1)
        val radius = (20f * density * downscale).coerceAtMost(min(outW, outH) / 2f)
        val output = createBitmap(outW, outH)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val scale = max(outW.toFloat() / source.width, outH.toFloat() / source.height)
        val dx = (outW - source.width * scale) / 2f
        val dy = (outH - source.height * scale) / 2f
        shader.setLocalMatrix(
            Matrix().apply {
                setScale(scale, scale)
                postTranslate(dx, dy)
            },
        )
        paint.shader = shader
        val path = Path().addContinuousRoundRect(outW.toFloat(), outH.toFloat(), radius).asAndroidPath()
        canvas.drawPath(path, paint)
        return output
    }

    /**
     * 4×2 左右卡整张底图：整块圆角矩形先用卡片取色填底，再把封面按左侧 42% 区域 center-crop 画进去
     * （裁切也限制在整体圆角里，左侧两角自然圆角、右侧信息区就是卡片同色）。
     */
    private fun wideCardBitmap(
        source: Bitmap?,
        widthDp: Float,
        heightDp: Float,
        density: Float,
        cardColor: Int,
    ): Bitmap {
        val rawW = (widthDp * density).coerceAtLeast(1f)
        val rawH = (heightDp * density).coerceAtLeast(1f)
        val downscale = renderDownscale(rawW, rawH)
        val outW = (rawW * downscale).roundToInt().coerceAtLeast(1)
        val outH = (rawH * downscale).roundToInt().coerceAtLeast(1)
        val radius = (20f * density * downscale).coerceAtMost(min(outW, outH) / 2f)
        val output = createBitmap(outW, outH)
        val canvas = Canvas(output)
        val path = Path().addContinuousRoundRect(outW.toFloat(), outH.toFloat(), radius).asAndroidPath()
        canvas.withClip(path) {
            drawColor(cardColor)
            if (source != null) {
                val leftW = outW * WIDE_IMAGE_FRACTION
                val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
                val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                val scale = max(leftW / source.width, outH.toFloat() / source.height)
                val dx = (leftW - source.width * scale) / 2f
                val dy = (outH - source.height * scale) / 2f
                shader.setLocalMatrix(
                    Matrix().apply {
                        setScale(scale, scale)
                        postTranslate(dx, dy)
                    },
                )
                paint.shader = shader
                withClip(0f, 0f, leftW, outH.toFloat()) {
                    drawRect(0f, 0f, leftW, outH.toFloat(), paint)
                }
            }
        }
        return output
    }

    /** 自定义主图作品的数据行：浏览量 + 收藏量（千分位按系统语言）。 */
    private fun customStats(views: Int, bookmarks: Int): String {
        val format = NumberFormat.getIntegerInstance(Locale.getDefault())
        return I18n.t(R.string.widget_custom_stats, format.format(views), format.format(bookmarks))
    }

    private fun render(context: Context, manager: AppWidgetManager, widgetId: Int, snapshot: WidgetSnapshot?) {
        val options = manager.getAppWidgetOptions(widgetId)
        val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        val providerName = runCatching { manager.getAppWidgetInfo(widgetId)?.provider?.className }.getOrNull()
        val style = styleFor(defaultStyleFor(providerName), minWidth, minHeight)
        val widthDp = (if (minWidth > 0) minWidth else fallbackWidthDp(style)).toFloat()
        val heightDp = (if (minHeight > 0) minHeight else fallbackHeightDp(style)).toFloat()
        val layout = when (style) {
            WidgetStyle.WIDE -> R.layout.widget_ranking_wide
            WidgetStyle.LARGE -> R.layout.widget_ranking_large
            WidgetStyle.SMALL -> R.layout.widget_ranking_small
        }
        val views = RemoteViews(context.packageName, layout)
        val density = context.resources.displayMetrics.density
        if (style == WidgetStyle.WIDE) {
            // 4×2 / 3×2 左右卡：文字区让出左侧封面那 42%，用 padding 实现（RemoteViews 不允许空 View 占位）
            val leftPx = (widthDp * density * WIDE_IMAGE_FRACTION).roundToInt() + (14f * density).roundToInt()
            val topBottomPx = (10f * density).roundToInt()
            val rightPx = (14f * density).roundToInt()
            views.setViewPadding(R.id.widget_text, leftPx, topBottomPx, rightPx, topBottomPx)
        }

        if (snapshot != null) {
            val customCover = snapshot.custom
            views.setTextViewText(
                R.id.widget_rank,
                if (customCover) {
                    I18n.t(R.string.widget_custom_pid_rank, snapshot.illustId.toString())
                } else {
                    "${I18n.t(R.string.daily_ranking)} · #1"
                },
            )
            views.setTextViewText(
                R.id.widget_title,
                if (snapshot.title.isBlank()) I18n.t(R.string.untitled) else snapshot.title,
            )
            if (style != WidgetStyle.SMALL) {
                views.setTextViewText(R.id.widget_author, snapshot.author)
                val stamp = if (snapshot.updatedAt > 0L) {
                    SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(snapshot.updatedAt))
                } else {
                    ""
                }
                views.setTextViewText(
                    R.id.widget_updated,
                    when {
                        customCover -> customStats(snapshot.views, snapshot.bookmarks)
                        stamp.isEmpty() -> I18n.t(R.string.tap_view)
                        else -> I18n.t(R.string.updated_at, stamp)
                    },
                )
            }
            val bitmap = runCatching {
                when (style) {
                    WidgetStyle.WIDE -> wideCardBitmap(
                        source = snapshot.cover,
                        widthDp = widthDp,
                        heightDp = heightDp,
                        density = density,
                        cardColor = snapshot.cardColor,
                    )
                    else -> snapshot.cover?.let { raw ->
                        roundedCover(
                            source = raw,
                            widthDp = widthDp,
                            heightDp = heightDp,
                            density = density,
                        )
                    }
                }
            }.getOrNull()
            if (bitmap != null) views.setImageViewBitmap(R.id.widget_image, bitmap)
            views.setOnClickPendingIntent(R.id.widget_root, detailIntent(context, widgetId, snapshot.illustId))
        } else {
            views.setTextViewText(R.id.widget_rank, "${I18n.t(R.string.daily_ranking)} · #1")
            views.setTextViewText(R.id.widget_title, I18n.t(R.string.fetching_todays_1))
            if (style != WidgetStyle.SMALL) {
                views.setTextViewText(R.id.widget_author, "")
                views.setTextViewText(R.id.widget_updated, I18n.t(R.string.tap_open_pexiov))
            }
            views.setOnClickPendingIntent(R.id.widget_root, openAppIntent(context, widgetId))
        }
        manager.updateAppWidget(widgetId, views)
    }

    private fun detailIntent(context: Context, widgetId: Int, illustId: Long): PendingIntent {
        val uri = "https://www.pixiv.net/artworks/$illustId".toUri()
        val intent = Intent(Intent.ACTION_VIEW, uri, context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            widgetId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun openAppIntent(context: Context, widgetId: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(
            context,
            widgetId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
