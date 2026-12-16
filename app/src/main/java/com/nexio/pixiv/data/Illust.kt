package com.nexio.pixiv.data

/** 排行榜里的一条作品。字段与 ranking.php?format=json 的 contents 一一对应。 */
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
) {
    val isManga: Boolean get() = type == 1
    val isUgoira: Boolean get() = type == 2

    /** 多页作品角标文案（`3P` / `12P`），单页返回 null。 */
    val pageLabel: String? get() = pageCount.takeIf { it > 1 }?.let { "${it}P" }

    /**
     * 多页作品第 [index] 页（0 起）的地址。
     * pixiv 的多页文件按 `_p0_` / `_p1_` 递增命名，直接替换文件名里的页码段即可；
     * [thumb] 为 true 时取 540px 缩略图（做页码缩略条用）。
     */
    fun pageUrl(index: Int, thumb: Boolean = false): String {
        val base = if (thumb) thumbUrl else masterUrl
        if (index <= 0 || base.isEmpty()) return base
        return base.replaceFirst(Regex("_p\\d+_"), "_p${index}_")
    }

    /** 所有页的地址（单页作品只有一个元素）。 */
    val pageUrls: List<String>
        get() = (0 until pageCount.coerceAtLeast(1)).map { pageUrl(it) }

    /** 去掉 `/c/480x960` 裁剪段后的 1200px 长边原图。 */
    val masterUrl: String
        get() {
            val parts = thumbUrl.split("/")
            return if (parts.size > 5 && parts[3] == "c" && parts[4].contains("x")) {
                (parts.subList(0, 3) + parts.subList(5, parts.size)).joinToString("/")
            } else {
                thumbUrl
            }
        }
}

/** 一次推荐批量：本页作品 + 下一页地址（响应 next_url，为空/缺失表示到底）。 */
data class RecommendBatch(
    val items: List<Illust>,
    val nextUrl: String?,
)

/** 一次搜索批量：结果 + 下一批起始页 + 是否到底。 */
data class SearchBatch(
    val items: List<Illust>,
    val nextPage: Int,
    val endReached: Boolean,
)

/** 推荐标签：标签名 + 代表缩略图 + 该标签热度最高作品的收藏数。 */
data class RecommendedTag(
    val tag: String,
    val thumbUrl: String,
    val bookmarkCount: Int,
)

enum class RankingMode(val apiValue: String, val label: String, val r18: Boolean = false) {
    DAILY("daily", "日排行"),
    WEEKLY("weekly", "周排行"),
    MONTHLY("monthly", "月排行"),
    ROOKIE("rookie", "新人"),
    ORIGINAL("original", "原创"),
    MALE("male", "男性向"),
    FEMALE("female", "女性向"),
    DAILY_R18("daily_r18", "日", r18 = true),
    WEEKLY_R18("weekly_r18", "周", r18 = true),
    MALE_R18("male_r18", "男性向", r18 = true),
    FEMALE_R18("female_r18", "女性向", r18 = true),
}
