package com.nexio.pixiv.data

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.nexio.pixiv.R
import java.util.concurrent.atomic.AtomicReferenceArray

private val pageSuffix = Regex("_p\\d+_")
private val croppedSuffix = Regex("_(square|custom)1200(\\.\\w+)$")

/** 排行榜里的一条作品。字段与 ranking.php?format=json 的 contents 一一对应。 */
@Immutable
data class Illust(
    val rank: Int,
    val id: Long,
    val title: String,
    val userName: String,
    val userId: Long,
    val tags: List<String>,
    val width: Int,
    val height: Int,
    val viewCount: Int,
    val thumbUrl: String,
    val bookmarkCount: Int = 0,
    /** 作品类型：0 插画、1 漫画、2 动图（app-api `illustType`）。 */
    val type: Int = 0,
    /** 总页数，多页漫画 > 1。 */
    val pageCount: Int = 1,
    /** 点赞数（只有网页 `ajax/illust/{id}` 给，app-api 恒 0）。 */
    val likeCount: Int = 0,
    /** 评论总数（只有网页 `ajax/illust/{id}` 给 `commentCount`，其余接口恒 0）。 */
    val commentCount: Int = 0,
    /** 发布时间 ISO8601（`createDate`），列表接口不返回时为空。 */
    val createDate: String = "",
    /** 年龄分级：0 全年龄、1 R-18、2 R-18G（`xRestrict`）。 */
    val xRestrict: Int = 0,
    /** AI 生成标记：1 非 AI、2 AI 生成（`aiType`）。 */
    val aiType: Int = 0,
    /** 作品说明（`illustComment` HTML），插画通常为空。 */
    val comment: String = "",
    /** 所属系列 id，无系列为 0。 */
    val seriesId: Long = 0L,
    /** 系列标题（`seriesNavData.title`）。 */
    val seriesTitle: String = "",
    /** 本篇在系列里的序号（从 1 起）。 */
    val seriesOrder: Int = 0,
    /** 系列内的上一话 / 下一话 id，0 表示没有。 */
    val seriesPrevId: Long = 0L,
    val seriesNextId: Long = 0L,
    /** 标签译文（标签原名 -> 译文），来自网页详情的 `tags.tags[].translation`。 */
    val tagTranslations: Map<String, String> = emptyMap(),
    /** 官方标题译文（网页详情 `titleCaptionTranslation.workTitle`，没有为空）。 */
    val titleTranslation: String = "",
    /** 官方简介译文（网页详情 `titleCaptionTranslation.workCaption`，没有为空）。 */
    val captionTranslation: String = "",
    /** 列表/引文卡片里已经加载过的封面地址（如 pixivision 作品卡），详情页主图就绪前直接复用这张图。 */
    val previewCoverUrl: String = "",
) {
    val isManga: Boolean get() = type == 1
    val isUgoira: Boolean get() = type == 2

    /** 类型文案：插画 / 漫画 / 动图。 */
    val typeLabel: String
        get() = when (type) {
            1 -> I18n.t(R.string.manga)
            2 -> I18n.t(R.string.ugoira)
            else -> I18n.t(R.string.illustration)
        }

    /** 发布时间只留日期（`2026-02-08`）。 */
    val createDateLabel: String
        get() = createDate.take(10).takeIf { it.length == 10 } ?: ""

    /** 系列行文案：`系列「标题」第 3 话`。 */
    val seriesLabel: String?
        get() = if (seriesId == 0L) null else {
            val name = seriesTitle.ifBlank { I18n.t(R.string.serial) }
            if (seriesOrder > 0) I18n.t(R.string.series_episode, name, seriesOrder) else I18n.t(R.string.series_title, name)
        }

    /** 分级角标：R-18 / R-18G，全年龄为 null。 */
    val ratingLabel: String?
        get() = when (xRestrict) {
            1 -> "R-18"
            2 -> "R-18G"
            else -> null
        }

    /** 多页作品角标文案（`3P` / `12P`），单页返回 null。 */
    val pageLabel: String? get() = pageCount.takeIf { it > 1 }?.let { "${it}P" }

    /**
     * 多页作品第 [index] 页（0 起）的地址。
     * pixiv 的多页文件按 `_p0_` / `_p1_` 递增命名，直接替换文件名里的页码段即可；
     * [thumb] 为 true 时取 540px 缩略图（做页码缩略条用）。
     */
    fun pageUrl(index: Int, thumb: Boolean = false): String {
        val base = if (thumb) coverUrl else masterUrl
        if (index <= 0 || base.isEmpty()) return base
        return base.replaceFirst(pageSuffix, "_p${index}_")
    }

    /**
     * 列表 / 缩略条用的等比小图：540 长边由服务端缩放，不做裁切。
     * 接口给的 `thumbUrl` 多半是方形裁切版（`_p0_square1200`），直接拿来当封面会把画面切掉。
     */
    val coverUrl: String
        get() = masterUrl.ifEmpty { thumbUrl }.replace("/img-master/", "/c/540x540_70/img-master/")

    /** 所有页的地址（单页作品只有一个元素）。 */
    val pageUrls: List<String>
        get() = buildPageUrls(masterUrl)

    val pageThumbnails: List<String>
        get() = buildPageUrls(coverUrl)

    // 展开漫画时每种尺寸只解析一次路径，页号以外的前后缀复用。
    private fun buildPageUrls(base: String): List<String> {
        val count = pageCount.coerceAtLeast(1)
        if (count == 1) return listOf(base)
        return PageUrls(base, count)
    }

    /**
     * 等比完整图（1200px 长边）。
     *
     * 处理三件事，缺一张都会「被裁」：
     * 1. 去掉 `/c/480x960` 之类的裁剪段（接口返回的是裁好的方图）；
     * 2. `custom-thumb/` 换成 `img-master/`（自定义缩略图不是标准尺寸）；
     * 3. `_square1200` / `_custom1200` 换成 `_master1200` —— 前者是方形裁切版，只有后者是等比缩放。
     */
    val masterUrl: String
        get() {
            val parts = thumbUrl.split("/")
            val noCrop = if (parts.size > 5 && parts[3] == "c" && parts[4].contains("x")) {
                (parts.subList(0, 3) + parts.subList(5, parts.size)).joinToString("/")
            } else {
                thumbUrl
            }
            return noCrop
                .replace("/custom-thumb/", "/img-master/")
                .replace(croppedSuffix, "_master1200$2")
        }
}

// 翻译缓存可能在 IO 线程遍历，缩略条和分页器在主线程按需取图。
private class PageUrls(private val base: String, override val size: Int) : AbstractList<String>(), RandomAccess {
    private val token = pageSuffix.find(base)?.range
    private val prefix = token?.let { base.substring(0, it.first) + "_p" }
    private val suffix = token?.let { base.substring(it.last + 1) }
    private val entries = AtomicReferenceArray<String>(size)

    override fun get(index: Int): String {
        entries.get(index)?.let { return it }
        if (index == 0 || token == null) return base
        return "$prefix${index}_$suffix".also { entries.set(index, it) }
    }
}

/** 一次推荐批量：本页作品 + 下一页地址（响应 next_url，为空/缺失表示到底）。 */
@Immutable
data class RecommendBatch(
    val items: List<Illust>,
    val nextUrl: String?,
)

/** 一次搜索批量：结果 + 下一批起始页 + 是否到底；会员热度分页会带上响应游标。 */
@Immutable
data class SearchBatch(
    val items: List<Illust>,
    val nextPage: Int,
    val endReached: Boolean,
    val nextUrl: String? = null,
    /** 本次结果是否通过借号会话（实时借号或共享缓存命中）拉取。 */
    val borrowed: Boolean = false,
)

/** 推荐标签：标签名 + 代表缩略图 + 该标签热度最高作品的收藏数。 */
@Immutable
data class RecommendedTag(
    val tag: String,
    val thumbUrl: String,
    val bookmarkCount: Int,
)

/** 热门标签的官方预览图 + 预览作品的分级（0 全年龄 / 1 R-18 / 2 R-18G）。 */
@Immutable
data class TrendingTagPreview(
    val tag: String,
    val thumbUrl: String,
    val rating: Int = 0,
)

enum class RankingMode(val apiValue: String, @StringRes val label: Int, val r18: Boolean = false) {
    DAILY("daily", R.string.daily_ranking),
    WEEKLY("weekly", R.string.weekly_ranking),
    MONTHLY("monthly", R.string.monthly_ranking),
    ROOKIE("rookie", R.string.rookie),
    ORIGINAL("original", R.string.original),
    MALE("male", R.string.male_oriented),
    FEMALE("female", R.string.female_oriented),
    DAILY_R18("daily_r18", R.string.ranking_daily, r18 = true),
    WEEKLY_R18("weekly_r18", R.string.ranking_weekly, r18 = true),
    MALE_R18("male_r18", R.string.male_oriented, r18 = true),
    FEMALE_R18("female_r18", R.string.female_oriented, r18 = true),
}

/** 一页排行榜数据与 pixiv 返回的期号元数据（日期均为 YYYYMMDD）。 */
data class RankingPage(
    val items: List<Illust>,
    val date: String? = null,
    val prevDate: String? = null,
    val nextDate: String? = null,
    val rangeText: String? = null,
    /** app-api R-18 榜的下一页游标（`next_url`）；null 表示没有更多。 */
    val nextUrl: String? = null,
)

private val coverIllustIdRegex = Regex("""/(\d+)_p\d+_""")

/**
 * 从 pixiv 缩略图地址反推封面作品 id（`.../img/2024/01/02/03/04/05/123456789_p0_master1200.jpg`）。
 *
 * 标签墙只拿到缩略图地址，靠它把「封面作品」认出来；不是插画缩略图（如小说封面）返回 null。
 */
internal fun coverIllustIdFromUrl(url: String): Long? =
    coverIllustIdRegex.find(url)?.groupValues?.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }
