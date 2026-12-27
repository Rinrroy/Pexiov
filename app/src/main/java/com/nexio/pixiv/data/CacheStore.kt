package com.nexio.pixiv.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.nexio.pixiv.R
import java.io.File
import java.util.Locale

/**
 * 可清理的缓存分类。
 *
 * 只收能重新生成或重新下载的东西；已保存到相册 / 下载目录的文件不在此列。
 */
enum class CacheKind {
    Images,
    NovelTranslations,
    MangaTranslations,
    TagTranslations,
    UpdatePackages,
}

/** 某一类缓存的占用：[oldestAt] 是最早一条的修改时间，拿不到（如标签译文存在偏好里）时为 null。 */
internal data class CacheBucket(
    val kind: CacheKind,
    val bytes: Long = 0L,
    val files: Int = 0,
    val oldestAt: Long? = null,
)

/** 一次统计的结果：五类固定都在，缺的那类按 0 处理。 */
internal data class CacheReport(val buckets: List<CacheBucket> = emptyList()) {
    val totalBytes: Long get() = buckets.sumOf { it.bytes }
    val totalFiles: Int get() = buckets.sumOf { it.files }
    val empty: Boolean get() = totalBytes == 0L

    operator fun get(kind: CacheKind): CacheBucket =
        buckets.firstOrNull { it.kind == kind } ?: CacheBucket(kind)
}

/**
 * 缓存统计与清理。
 *
 * - 图片缓存：Coil 的磁盘缓存（cacheDir/image_cache），清掉后看过的图会重新下载；
 * - 译文缓存：filesDir/ai-translations 里的 AI 翻译结果，文件名以 `-` 开头的是漫画（-illustId），其余是小说；
 * - 标签译文：tag_translations 偏好里的词条简介译文；
 * - 安装包：更新下载好的 APK 与半截的临时文件。
 */
@OptIn(ExperimentalCoilApi::class)
internal object CacheStore {
    private const val IMAGE_DIR = "image_cache"
    private const val TRANSLATION_DIR = "ai-translations"
    private const val UPDATE_DIR = "verified-updates"
    private const val UPDATE_PART = "pexiov-download.part.apk"

    /** 每次清理后自增，设置页的占用摘要据此刷新。 */
    var revision by mutableIntStateOf(0)
        private set

    fun scan(context: Context): CacheReport {
        val app = context.applicationContext
        return CacheReport(
            listOf(
                scanImages(app),
                scanTranslations(app, manga = false),
                scanTranslations(app, manga = true),
                scanTags(app),
                scanPackages(app),
            ),
        )
    }

    /** [kind] 为 null 时清全部。 */
    fun clear(context: Context, kind: CacheKind?) {
        val app = context.applicationContext
        when (kind) {
            null -> {
                clearImages(app)
                AiTranslationCache.clear(app)
                TagAbstractTranslation.clear(app)
                clearPackages(app)
            }

            CacheKind.Images -> clearImages(app)
            CacheKind.NovelTranslations -> AiTranslationCache.clear(app, manga = false)
            CacheKind.MangaTranslations -> AiTranslationCache.clear(app, manga = true)
            CacheKind.TagTranslations -> TagAbstractTranslation.clear(app)
            CacheKind.UpdatePackages -> clearPackages(app)
        }
        revision++
    }

    private fun scanImages(app: Context): CacheBucket {
        val walk = totals(File(app.cacheDir, IMAGE_DIR)) { name -> !name.startsWith("journal") }
        // 目录名万一随 Coil 版本变了，至少还能拿磁盘缓存自己记的大小兜底。
        val disk = runCatching { app.imageLoader.diskCache?.size }.getOrNull() ?: 0L
        return CacheBucket(CacheKind.Images, maxOf(walk.bytes, disk), walk.files, walk.oldestAt)
    }

    private fun scanTranslations(app: Context, manga: Boolean): CacheBucket {
        val kind = if (manga) CacheKind.MangaTranslations else CacheKind.NovelTranslations
        val walk = totals(File(app.filesDir, TRANSLATION_DIR)) { name -> translationKind(name) == kind }
        return CacheBucket(kind, walk.bytes, walk.files, walk.oldestAt)
    }

    private fun scanTags(app: Context): CacheBucket {
        val prefs = app.getSharedPreferences(PrefsKeys.FILE_TAG_TRANSLATION, Context.MODE_PRIVATE)
        val entries = prefs.all
        // 偏好里的字符串按 UTF-16 计：一个字符两字节。
        val bytes = entries.entries.sumOf { (key, value) -> (key.length + value.toString().length) * 2L }
        return CacheBucket(CacheKind.TagTranslations, bytes, entries.size)
    }

    private fun scanPackages(app: Context): CacheBucket {
        val walk = totals(File(app.cacheDir, UPDATE_DIR)) { name -> name.endsWith(".apk") }
        val part = File(app.cacheDir, UPDATE_PART).takeIf { it.isFile }
        return CacheBucket(
            CacheKind.UpdatePackages,
            walk.bytes + (part?.length() ?: 0L),
            walk.files + if (part != null) 1 else 0,
            listOfNotNull(walk.oldestAt, part?.lastModified()?.takeIf { it > 0 }).minOrNull(),
        )
    }

    private fun clearImages(app: Context) {
        try {
            val loader = app.imageLoader
            loader.memoryCache?.clear()
            loader.diskCache?.clear()
        } catch (_: Exception) {
            // 缓存自己清失败也不影响下面的兜底删除。
        }
        File(app.cacheDir, IMAGE_DIR).listFiles().orEmpty().forEach { it.deleteRecursively() }
    }

    private fun clearPackages(app: Context) {
        File(app.cacheDir, UPDATE_DIR).listFiles().orEmpty().forEach { it.deleteRecursively() }
        File(app.cacheDir, UPDATE_PART).delete()
    }
}

/** 译文缓存文件归哪一类：漫画用 `-illustId` 前缀，小说是正数 id；写到一半的 `.tmp` 不算。 */
internal fun translationKind(name: String): CacheKind? = when {
    name.endsWith(".tmp") -> null
    name.startsWith("-") -> CacheKind.MangaTranslations
    else -> CacheKind.NovelTranslations
}

internal data class DirTotals(val bytes: Long = 0L, val files: Int = 0, val oldestAt: Long? = null)

/** 递归统计目录里文件名符合 [accept] 的文件；目录不存在返回空统计。 */
internal fun totals(dir: File, accept: (String) -> Boolean): DirTotals {
    if (!dir.isDirectory) return DirTotals()
    var bytes = 0L
    var files = 0
    var oldest = Long.MAX_VALUE
    dir.walkTopDown().forEach { file ->
        if (!file.isFile || !accept(file.name)) return@forEach
        bytes += file.length()
        files++
        val at = file.lastModified()
        if (at > 0 && at < oldest) oldest = at
    }
    return DirTotals(bytes, files, oldest.takeIf { it != Long.MAX_VALUE })
}

/** 把字节拆成「数值 + 单位」两段：头部大数字与列表右侧用同一套口径。 */
internal fun cacheSizeParts(bytes: Long): Pair<String, String> {
    val gb = 1024.0 * 1024 * 1024
    val mb = 1024.0 * 1024
    return when {
        bytes >= gb -> oneDecimal(bytes / gb) to "GB"
        bytes >= mb -> {
            val value = bytes / mb
            (if (value >= 100) "%.0f".format(Locale.ROOT, value) else oneDecimal(value)) to "MB"
        }

        bytes >= 1024 -> (bytes / 1024).toString() to "KB"
        else -> bytes.toString() to "B"
    }
}

internal fun cacheSizeLabel(bytes: Long): String = cacheSizeParts(bytes).let { (value, unit) -> "$value $unit" }

/** 「3 天前」这类相对时间，用界面语言拼；[at] 为空返回 null。 */
internal fun cacheAge(now: Long, at: Long?): String? {
    if (at == null) return null
    val delta = (now - at).coerceAtLeast(0L)
    val minute = 60_000L
    val hour = 60 * minute
    val day = 24 * hour
    val month = 30 * day
    val year = 365 * day
    return when {
        delta < minute -> I18n.t(R.string.just_now)
        delta < hour -> I18n.quantity(R.plurals.minutes_ago, (delta / minute).toInt())
        delta < day -> I18n.quantity(R.plurals.hours_ago, (delta / hour).toInt())
        delta < month -> I18n.quantity(R.plurals.days_ago, (delta / day).toInt())
        delta < year -> I18n.quantity(R.plurals.months_ago, (delta / month).toInt())
        else -> I18n.quantity(R.plurals.years_ago, (delta / year).toInt())
    }
}

private fun oneDecimal(value: Double): String = "%.1f".format(Locale.ROOT, value)
