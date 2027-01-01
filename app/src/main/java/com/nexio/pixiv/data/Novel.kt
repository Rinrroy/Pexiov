package com.nexio.pixiv.data

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import ceui.pixiv.nana7mi.session.SearchCacheProtocol
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t

private val brTagRegex = Regex("<br\\s*/?>")
private val htmlTagRegex = Regex("<[^>]+>")

/** app-api 小说列表的一批：推荐 / 最新 / 新作提醒共用。 */
@Immutable
data class NovelBatch(
    val items: List<Novel>,
    val nextUrl: String?,
)

/**
 * 小说排行榜的榜单类型：`apiValue` 是网页 `novel/ranking.php` 的 mode 值；
 * R-18 榜另带 app-api `v1/novel/ranking` 的 mode（[appMode]）。
 */
enum class NovelRankingMode(
    val apiValue: String,
    @StringRes val label: Int,
    val r18: Boolean = false,
    val periodDays: Int = 0,
    val appMode: String? = null,
) {
    DAILY("daily", R.string.legacy_daily_ranking),
    WEEKLY("weekly", R.string.legacy_weekly_ranking, periodDays = 7),
    MONTHLY("monthly", R.string.legacy_monthly_ranking, periodDays = 30),
    ROOKIE("rookie", R.string.rookie),
    ORIGINAL("weekly_original", R.string.original, periodDays = 7),
    AI("weekly_ai", R.string.ai_generated, periodDays = 7),
    MALE("male", R.string.male_oriented),
    FEMALE("female", R.string.female_oriented),
    DAILY_R18("daily_r18", R.string.legacy_daily_ranking, r18 = true, appMode = "day_r18"),
    WEEKLY_R18("weekly_r18", R.string.legacy_weekly_ranking, r18 = true, periodDays = 7, appMode = "week_r18"),
    AI_R18("weekly_r18_ai", R.string.ai_generated, r18 = true, periodDays = 7, appMode = "week_ai_r18"),
}

/** 小说排行榜一页：作品（每条带 [Novel.rank]）与期号元数据（日期均为 YYYYMMDD）。 */
@Immutable
data class NovelRankingPage(
    val items: List<Novel>,
    val date: String? = null,
    val prevDate: String? = null,
    val nextDate: String? = null,
    val hasNextPage: Boolean = false,
)

/**
 * 小说搜索的一页：`items` 是这一页结果，`nextPage` 是下一次按页码翻页的页码（网页路径），
 * `nextUrl` 是 app-api 的翻页游标（热度 / 日期序共用，为空表示到底）。
 */
@Immutable
data class NovelSearchPage(
    val items: List<Novel>,
    val nextPage: Int,
    val endReached: Boolean,
    val nextUrl: String? = null,
    /** 本次结果是否通过借号会话（实时借号或共享缓存命中）拉取。 */
    val borrowed: Boolean = false,
)

/** 正文内嵌图（`textEmbeddedImages` / `illusts` 里解析出的图片地址）。 */
@Immutable
data class NovelImage(
    val imageId: String,
    /** 列表/内嵌排版用的小图（480mw 等）。 */
    val displayUrl: String,
    /** 全屏查看用的原图（1200x1200 等）。 */
    val originalUrl: String = "",
    val width: Int = 0,
    val height: Int = 0,
) {
    val aspectRatio: Float
        get() = if (width > 0 && height > 0) width.toFloat() / height else 0f
}

/** pixiv 小说：搜索列表项与详情共用一套字段，[content] 只有详情接口才带正文。 */
@Immutable
data class Novel(
    val id: Long,
    val title: String,
    val userName: String,
    val userId: Long,
    val description: String,
    val tags: List<String>,
    /** 标签原名 -> 官方译文（详情接口 `tags[].translation`，没有就空）。 */
    val tagTranslations: Map<String, String> = emptyMap(),
    /** 搜索接口给的字数（详情接口换成 [characterCount]）。 */
    val textCount: Int,
    val bookmarkCount: Int,
    val coverUrl: String,
    val createDate: String,
    val isOriginal: Boolean = false,
    val seriesId: Long? = null,
    val seriesTitle: String? = null,
    val seriesOrder: Int? = null,
    val content: String = "",
    val characterCount: Int = 0,
    val readingTime: Int = 0,
    val viewCount: Int = 0,
    /** 官方标题译文（详情 `titleCaptionTranslation.workTitle`，没有为空）。 */
    val titleTranslation: String = "",
    /** 官方简介译文（详情 `titleCaptionTranslation.workCaption`，没有为空）。 */
    val descriptionTranslation: String = "",
    /** 正文内嵌图：imageId（`[uploadedimage:ID]` 的 ID，或 `[pixivimage:ID]` 的插画 ID）→ 图片。 */
    val embeddedImages: Map<String, NovelImage> = emptyMap(),
    /** 系列下一话（详情 `seriesNavData.next`，最新话为空）。 */
    val nextNovelId: Long? = null,
    val nextNovelTitle: String = "",
    /** 详情明确说明本话已是系列最新（`seriesNavData` 带 `next: null`）。 */
    val seriesLatest: Boolean = false,
    /** 排行榜名次（榜单接口给，其余列表为 0）。 */
    val rank: Int = 0,
    /** 年龄分级：0 全年龄、1 R-18、2 R-18G（app-api `x_restrict` / 网页 `xRestrict`）。 */
    val xRestrict: Int = 0,
    /** AI 生成标记：1 非 AI、2 AI 生成（app-api `novel_ai_type` / 网页 `aiType`）。 */
    val aiType: Int = 0,
    /** 评论总数（网页详情带 `commentCount` 时才有，否则 0）。 */
    val commentCount: Int = 0,
) {
    internal val seriesRef: SeriesRef?
        get() = seriesId?.takeIf { it > 0 }?.let { SeriesRef(it, seriesTitle.orEmpty(), novel = true) }

    /** 目录和搜索结果的系列字段有时比详情更完整。不同系列不能混用名称和篇序。 */
    internal fun withPreview(preview: Novel): Novel {
        require(id == preview.id)
        val sameSeries = seriesId == null || preview.seriesId == null || seriesId == preview.seriesId
        return copy(
            title = title.ifBlank { preview.title },
            coverUrl = coverUrl.ifBlank { preview.coverUrl },
            userId = userId.takeIf { it > 0 } ?: preview.userId,
            userName = userName.ifBlank { preview.userName },
            tags = tags.ifEmpty { preview.tags },
            tagTranslations = tagTranslations.ifEmpty { preview.tagTranslations },
            titleTranslation = titleTranslation.ifEmpty { preview.titleTranslation },
            descriptionTranslation = descriptionTranslation.ifEmpty { preview.descriptionTranslation },
            seriesId = seriesId ?: preview.seriesId,
            seriesTitle = seriesTitle?.takeIf { it.isNotBlank() } ?: preview.seriesTitle?.takeIf { sameSeries },
            seriesOrder = seriesOrder ?: preview.seriesOrder?.takeIf { sameSeries },
            embeddedImages = embeddedImages.ifEmpty { preview.embeddedImages },
            nextNovelId = nextNovelId ?: preview.nextNovelId,
            nextNovelTitle = nextNovelTitle.ifBlank { preview.nextNovelTitle },
            seriesLatest = seriesLatest || preview.seriesLatest,
            xRestrict = maxOf(xRestrict, preview.xRestrict),
            aiType = aiType.takeIf { it > 0 } ?: preview.aiType,
        )
    }

    /** 字数文案（`5613 字`），没有数据时为空串。 */
    val charLabel: String
        get() {
            val count = if (characterCount > 0) characterCount else textCount
            return if (count > 0) t(R.string.novel_character_count, count) else ""
        }

    /** 阅读时长（分钟），不足一分钟返回 0。 */
    val readMinutes: Int get() = readingTime / 60
}

/**
 * 小说接口的纯解析函数（只依赖 Gson，可 JVM 单测）。
 * 搜索：`ajax/search/novels/{word}` 的 `body.novel.data`；
 * 详情：`ajax/novel/{id}` 的 `body`（正文在 `content`，不是 `text`）。
 */
internal object NovelParsers {

    fun parseSearch(body: String): List<Novel> {
        val root = parseObject(body) ?: return emptyList()
        val data = root.getAsJsonObject("body")
            ?.getAsJsonObject("novel")
            ?.getAsJsonArray("data") ?: return emptyList()
        return data.mapIndexedNotNull { index, element ->
            parseItem(element.asJsonObject, rank = index + 1)
        }
    }

    private val nextDataDateTitle = Regex("\\[(\\d{4})\\.(\\d{1,2})\\.(\\d{1,2})\\]")
    private val nextDataDateJa = Regex("(\\d{4})年(\\d{1,2})月(\\d{1,2})日")

    /**
     * 网页小说排行（`novel/ranking.php` 的 HTML）：排行数据在 `__NEXT_DATA__` 的
     * `props.pageProps.assign.display_a` 里（`rank_a` 作品列表，数组或键为序号的对象 + 期号/前后期元数据）。
     */
    fun parseRankingWeb(html: String): NovelRankingPage {
        val data = extractNextDataJson(html) ?: return NovelRankingPage(emptyList())
        val root = runCatching { JsonParser.parseString(data).asJsonObject }.getOrNull()
            ?: return NovelRankingPage(emptyList())
        val pageProps = root.getAsJsonObject("props")?.getAsJsonObject("pageProps")
            ?: return NovelRankingPage(emptyList())
        val assign = pageProps.getAsJsonObject("assign") ?: return NovelRankingPage(emptyList())
        val display = assign.getAsJsonObject("display_a") ?: return NovelRankingPage(emptyList())
        val items = parseRankingItems(display)
        val ogp = display.get("meta_ogp")?.takeIf { it.isJsonObject }?.asJsonObject
        val date = parseRankingDate(ogp?.string("title").orEmpty())
            ?: parseRankingDate(assign.string("date"))
        val next = display.get("next")?.takeIf { !it.isJsonNull }?.let { runCatching { it.asString.toIntOrNull() }.getOrNull() }
        return NovelRankingPage(
            items = items,
            date = date,
            prevDate = display.string("prev_date").takeIf { it.isNotBlank() },
            nextDate = display.string("next_date").takeIf { it.isNotBlank() },
            hasNextPage = next != null && next > 0,
        )
    }

    /**
     * `display_a.rank_a` 可能是数组，也可能是键为序号的对象（日榜 / 女性向榜的桌面 HTML 会返回
     * `{"0": {...}, "1": {...}}`）；对象按序号排序后解析，避免直接 getAsJsonArray 抛错。
     */
    private fun parseRankingItems(display: JsonObject): List<Novel> {
        val raw = display.get("rank_a") ?: return emptyList()
        return when {
            raw.isJsonArray -> raw.asJsonArray.mapIndexedNotNull { index, element ->
                val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapIndexedNotNull null
                parseRankingItem(obj, index)
            }
            raw.isJsonObject -> raw.asJsonObject.entrySet()
                .sortedBy { it.key.toIntOrNull() ?: Int.MAX_VALUE }
                .mapIndexedNotNull { index, entry ->
                    val obj = entry.value.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapIndexedNotNull null
                    parseRankingItem(obj, index)
                }
            else -> emptyList()
        }
    }

    private fun extractNextDataJson(html: String): String? {
        val marker = "id=\"__NEXT_DATA__\""
        val idAt = html.indexOf(marker)
        if (idAt < 0) return null
        val open = html.indexOf('>', idAt)
        if (open < 0) return null
        val close = html.indexOf("</script>", open + 1)
        if (close < 0) return null
        return html.substring(open + 1, close)
    }

    private fun parseRankingDate(raw: String): String? {
        val match = nextDataDateTitle.find(raw) ?: nextDataDateJa.find(raw) ?: return null
        val (year, month, day) = match.destructured
        return year + month.padStart(2, '0') + day.padStart(2, '0')
    }

    /** 排行页里的单条小说：字段都是字符串（`tag_a` 为数组），封面给 100px 缩略图换成 540px。 */
    private fun parseRankingItem(obj: JsonObject, index: Int): Novel? {
        val id = obj.string("id").toLongOrNull() ?: return null
        val rank = obj.string("rank").toIntOrNull()?.takeIf { it > 0 } ?: (index + 1)
        val tags = runCatching {
            obj.getAsJsonArray("tag_a")?.mapNotNull { el ->
                el.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
            }
        }.getOrNull().orEmpty()
        val characters = obj.string("character_count").toIntOrNull() ?: 0
        return Novel(
            id = id,
            title = obj.string("title"),
            userName = obj.string("user_name"),
            userId = obj.string("user_id").toLongOrNull() ?: 0L,
            description = cleanText(obj.string("comment")),
            tags = tags,
            textCount = characters,
            bookmarkCount = obj.string("bookmark_count").toIntOrNull() ?: 0,
            coverUrl = obj.string("url").replace("/c/100x100/", "/c/540x540_70/"),
            createDate = "",
            isOriginal = obj.string("is_original") == "1",
            seriesId = obj.string("series_id").toLongOrNull()?.takeIf { it > 0 },
            seriesTitle = obj.string("series_title").takeIf { it.isNotBlank() },
            characterCount = characters,
            readingTime = obj.string("reading_time").toIntOrNull() ?: 0,
            rank = rank,
            xRestrict = obj.string("x_restrict").toIntOrNull() ?: 0,
            aiType = obj.string("ai_type").toIntOrNull() ?: 0,
        )
    }

    /** app-api 小说列表（`/v1/novel/recommended`、`/v1/novel/new` 等）：`novels[]` + `next_url`。 */
    fun parseAppNovels(body: String): NovelBatch = appNovelPage(body) ?: NovelBatch(emptyList(), null)

    fun requireNovelPage(body: String): NovelBatch = checkNotNull(appNovelPage(body))

    private fun appNovelPage(body: String): NovelBatch? {
        val root = parseObject(body) ?: return null
        val array = root.getAsJsonArray("novels") ?: return null
        val next = root.get("next_url")?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() }
        val items = array.mapNotNull { element ->
            element.takeIf { it.isJsonObject }?.asJsonObject?.let { parseAppNovel(it) }
        }.distinctBy { it.id }
        return NovelBatch(items, next)
    }

    /**
     * 共享搜索缓存里的小说页（跨客户端 L1）：同样解析 `novels[]` + `next_url`。
     * 缺 `novels`、解析失败或 `next_url` 不是 app-api 自家地址时返回 null，SDK 会当作未命中走实时请求，
     * 避免缓存的游标把借来的 token 带去外部域名。
     */
    fun parseCachedAppNovelBatch(body: String): NovelBatch? = runCatching {
        val root = parseObject(body) ?: return null
        val array = root.get("novels")?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
        val next = root.get("next_url")?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() }
        if (!SearchCacheProtocol.isSafePixivNextUrl(next)) return null
        val items = array.mapNotNull { element ->
            element.takeIf { it.isJsonObject }?.asJsonObject?.let { parseAppNovel(it) }
        }.distinctBy { it.id }
        NovelBatch(items, next)
    }.getOrNull()

    /** app-api 单条小说：字段名有下划线版（text_length/total_bookmarks）也有驼峰版，两种都认。 */
    private fun parseAppNovel(obj: JsonObject): Novel? {
        val id = obj.string("id").toLongOrNull() ?: return null
        val user = obj.get("user")?.takeIf { it.isJsonObject }?.asJsonObject
        val images = obj.get("image_urls")?.takeIf { it.isJsonObject }?.asJsonObject
        val cover = listOf("medium", "large", "square_medium")
            .mapNotNull { key -> images?.string(key)?.takeIf { it.isNotBlank() } }
            .firstOrNull()
            ?: obj.string("url").ifEmpty { obj.string("coverUrl") }
        val series = obj.get("series")?.takeIf { it.isJsonObject }?.asJsonObject
        val seriesId = series?.string("id")?.toLongOrNull()?.takeIf { it > 0 }
            ?: obj.long("seriesId").takeIf { it > 0 }
        val tags = ArrayList<String>()
        val translations = LinkedHashMap<String, String>()
        obj.get("tags")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { element ->
            val row = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val name = row.string("name").ifEmpty { row.string("tag") }
            if (name.isEmpty()) return@forEach
            tags += name
            val translated = row.string("translated_name")
            if (translated.isNotBlank() && translated != name) translations[name] = translated
        }
        val textCount = obj.int("text_length").takeIf { it > 0 }
            ?: obj.int("text_count").takeIf { it > 0 }
            ?: obj.int("textCount").takeIf { it > 0 }
            ?: obj.int("characterCount")
        return Novel(
            id = id,
            title = obj.string("title"),
            userName = user?.string("name") ?: obj.string("userName"),
            userId = user?.string("id")?.toLongOrNull() ?: obj.string("userId").toLongOrNull() ?: 0L,
            description = cleanText(obj.string("caption").ifEmpty { obj.string("description") }),
            tags = tags,
            tagTranslations = translations,
            textCount = textCount,
            bookmarkCount = obj.int("total_bookmarks").takeIf { it > 0 }
                ?: obj.int("bookmark_count").takeIf { it > 0 }
                ?: obj.int("bookmarkCount"),
            coverUrl = cover,
            createDate = obj.string("create_date").ifEmpty { obj.string("createDate") },
            isOriginal = obj.get("is_original")?.takeIf { !it.isJsonNull }?.let { runCatching { it.asBoolean }.getOrNull() } ?: false,
            seriesId = seriesId,
            seriesTitle = series?.string("title")?.takeIf { it.isNotBlank() } ?: obj.string("seriesTitle").takeIf { it.isNotBlank() },
            seriesOrder = obj.int("seriesContentOrder").takeIf { it > 0 },
            characterCount = textCount,
            readingTime = obj.int("readingTime"),
            viewCount = obj.int("total_view").takeIf { it > 0 } ?: obj.int("view_count").takeIf { it > 0 } ?: obj.int("viewCount"),
            xRestrict = obj.int("x_restrict").takeIf { it > 0 } ?: obj.int("xRestrict"),
            aiType = obj.int("novel_ai_type").takeIf { it > 0 }
                ?: obj.int("ai_type").takeIf { it > 0 }
                ?: obj.int("aiType"),
        )
    }

    fun parseDetail(body: String): Novel? {
        val root = parseObject(body) ?: return null
        val obj = root.getAsJsonObject("body") ?: return null
        val base = parseItem(obj, rank = 0) ?: return null
        val series = obj.get("seriesNavData")?.takeIf { it.isJsonObject }?.asJsonObject
        val official = obj.get("titleCaptionTranslation")?.takeIf { it.isJsonObject }?.asJsonObject
        val nextNav = series?.get("next")?.takeIf { it.isJsonObject }?.asJsonObject
        val nextId = nextNav?.long("id")?.takeIf { it > 0 }
            ?: nextNav?.string("id")?.toLongOrNull()?.takeIf { it > 0 }
        // 只有 seriesNavData 明确带 next 且为 null 时才认定「本话为系列最新」，字段缺失时不乱下结论。
        val latest = series != null && series.has("next") && nextId == null
        return base.copy(
            tagTranslations = readTagTranslations(obj),
            titleTranslation = official?.string("workTitle").orEmpty(),
            descriptionTranslation = official?.string("workCaption").orEmpty(),
            description = cleanText(obj.string("description")),
            content = obj.string("content"),
            characterCount = obj.int("characterCount"),
            readingTime = obj.int("readingTime"),
            viewCount = obj.int("viewCount"),
            bookmarkCount = obj.int("bookmarkCount"),
            commentCount = obj.int("commentCount"),
            seriesId = series?.long("seriesId")?.takeIf { it > 0 }
                ?: series?.long("id")?.takeIf { it > 0 } ?: base.seriesId,
            seriesTitle = series?.string("title")?.takeIf { it.isNotBlank() } ?: base.seriesTitle,
            seriesOrder = series?.int("order")?.takeIf { it > 0 } ?: base.seriesOrder,
            embeddedImages = parseEmbeddedImages(obj),
            nextNovelId = nextId,
            nextNovelTitle = nextNav?.string("title").orEmpty(),
            seriesLatest = latest,
        )
    }

    /** 正文内嵌图：`textEmbeddedImages`（作者上传图）与 `illusts`（`[pixivimage:]` 引用的插画）。 */
    private fun parseEmbeddedImages(obj: JsonObject): Map<String, NovelImage> {
        val out = LinkedHashMap<String, NovelImage>()
        obj.get("textEmbeddedImages")?.takeIf { it.isJsonObject }?.asJsonObject?.entrySet()?.forEach { (key, el) ->
            val entry = el.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val urls = entry.get("urls")?.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val preview = listOf("480mw", "240mw", "600x600", "1200x1200", "250x250", "original")
                .map { urls.string(it) }.firstOrNull { it.isNotBlank() } ?: return@forEach
            val full = listOf("1200x1200", "original", "480mw")
                .map { urls.string(it) }.firstOrNull { it.isNotBlank() } ?: preview
            val imageId = entry.string("novelImageId").ifBlank { key }
            val image = NovelImage(imageId, preview, full, entry.int("width"), entry.int("height"))
            out[imageId] = image
            if (imageId != key) out[key] = image
        }
        obj.get("illusts")?.takeIf { it.isJsonObject }?.asJsonObject?.entrySet()?.forEach { (key, el) ->
            if (out.containsKey(key)) return@forEach
            val entry = el.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val urls = entry.get("illust")?.takeIf { it.isJsonObject }?.asJsonObject
                ?.get("images")?.takeIf { it.isJsonObject }?.asJsonObject
                ?: entry.get("urls")?.takeIf { it.isJsonObject }?.asJsonObject
                ?: return@forEach
            val preview = listOf("medium", "small", "regular", "large", "original")
                .map { urls.string(it) }.firstOrNull { it.isNotBlank() } ?: return@forEach
            val full = listOf("original", "large", "regular", "medium")
                .map { urls.string(it) }.firstOrNull { it.isNotBlank() } ?: preview
            out[key] = NovelImage(key, preview, full)
        }
        return out
    }

    /**
     * app-api `/webview/v2/novel` 的返回：HTML 里嵌的 `window.pixiv.novel` JSON（键名驼峰）。
     * 登录后才有，R-18 这类网页接口匿名不给正文的作品靠它补 `text`。
     */
    fun parseWebviewNovel(html: String): Novel? {
        val obj = parseObject(extractNovelJson(html) ?: return null) ?: return null
        val id = obj.string("id").toLongOrNull() ?: return null
        val tags = runCatching {
            obj.getAsJsonArray("tags")?.mapNotNull { it.takeIf { t -> t.isJsonPrimitive }?.asString }
        }.getOrNull().orEmpty()
        return Novel(
            id = id,
            title = obj.string("title"),
            userName = "",
            userId = obj.string("userId").toLongOrNull() ?: 0L,
            description = cleanText(obj.string("caption")),
            tags = tags,
            textCount = 0,
            bookmarkCount = 0,
            coverUrl = obj.string("coverUrl"),
            createDate = obj.string("cdate"),
            content = obj.string("text"),
            isOriginal = obj.get("isOriginal")?.takeIf { !it.isJsonNull }?.let { runCatching { it.asBoolean }.getOrNull() } ?: false,
            embeddedImages = parseEmbeddedImages(obj),
            xRestrict = obj.int("xRestrict").takeIf { it > 0 } ?: obj.int("x_restrict"),
            aiType = obj.int("aiType").takeIf { it > 0 }
                ?: obj.int("novel_ai_type").takeIf { it > 0 }
                ?: obj.int("ai_type"),
        )
    }

    /**
     * 网页详情（元数据）和 app-api webview（正文）合并：
     * 正文缺了用 app 的补（R-18 匿名网页正文/封面都是空），其余字段两边有一边缺就互补。
     */
    fun mergeDetail(web: Novel?, app: Novel?): Novel? = when {
        web == null -> app
        app == null -> web
        else -> web.copy(
            content = web.content.ifBlank { app.content },
            description = web.description.ifBlank { app.description },
            tags = web.tags.ifEmpty { app.tags },
            coverUrl = web.coverUrl.ifBlank { app.coverUrl },
            title = web.title.ifBlank { app.title },
            userId = web.userId.takeIf { it > 0 } ?: app.userId,
            seriesId = web.seriesId ?: app.seriesId,
            embeddedImages = web.embeddedImages.ifEmpty { app.embeddedImages },
            nextNovelId = web.nextNovelId ?: app.nextNovelId,
            nextNovelTitle = web.nextNovelTitle.ifBlank { app.nextNovelTitle },
            seriesLatest = web.seriesLatest || app.seriesLatest,
            xRestrict = maxOf(web.xRestrict, app.xRestrict),
            aiType = web.aiType.takeIf { it > 0 } ?: app.aiType,
        )
    }

    /** 从 webview 页面里抠 `novel: {...}`：按括号配对，字符串里的括号和转义引号不算。 */
    private fun extractNovelJson(html: String): String? {
        var from = 0
        while (true) {
            val key = html.indexOf("novel:", from)
            if (key < 0) return null
            var start = key + "novel:".length
            while (start < html.length && html[start].isWhitespace()) start++
            if (start < html.length && html[start] == '{') {
                balancedJson(html, start)?.let { return it }
            }
            from = key + 1
        }
    }

    private fun balancedJson(html: String, start: Int): String? {
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until html.length) {
            val c = html[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    c == '\\' -> escaped = true
                    c == '"' -> inString = false
                }
            } else {
                when (c) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> if (--depth == 0) return html.substring(start, i + 1)
                }
            }
        }
        return null
    }

    private fun parseItem(obj: JsonObject, rank: Int): Novel? {
        val id = obj.string("id").toLongOrNull() ?: return null
        return Novel(
            id = id,
            title = obj.string("title"),
            userName = obj.string("userName"),
            userId = obj.string("userId").toLongOrNull() ?: 0L,
            description = cleanText(obj.string("description")),
            tags = readTags(obj),
            tagTranslations = readTagTranslations(obj),
            textCount = obj.int("textCount"),
            bookmarkCount = obj.int("bookmarkCount"),
            coverUrl = obj.string("url").ifEmpty { obj.string("coverUrl") },
            createDate = obj.string("createDate"),
            isOriginal = obj.get("isOriginal")?.takeIf { !it.isJsonNull }?.asBoolean ?: false,
            seriesId = obj.long("seriesId").takeIf { it > 0 },
            seriesTitle = obj.string("seriesTitle").takeIf { it.isNotBlank() },
            seriesOrder = obj.int("seriesOrder").takeIf { it > 0 },
            xRestrict = obj.int("xRestrict").takeIf { it > 0 } ?: obj.int("x_restrict"),
            aiType = obj.int("aiType").takeIf { it > 0 }
                ?: obj.int("novel_ai_type").takeIf { it > 0 }
                ?: obj.int("ai_type"),
        )
    }

    /** 作者的小说 id 列表：`ajax/user/{id}/profile/all` 的 `body.novels` 键（新→旧）。 */
    fun parseUserNovelIds(body: String): List<Long> = userNovelIdsOrNull(body).orEmpty()

    fun userNovelIdsOrNull(body: String): List<Long>? {
        val root = parseObject(body) ?: return null
        if (root.get("error")?.asBoolean == true) return null
        val novels = root.get("body")?.takeIf { it.isJsonObject }?.asJsonObject?.get("novels") ?: return null
        // profile/all 在没有小说时也可能返回空数组。
        if (novels.isJsonArray && novels.asJsonArray.size() == 0) return emptyList()
        if (!novels.isJsonObject) return null
        return novels.asJsonObject.keySet().mapNotNull { it.toLongOrNull() }.sortedDescending()
    }

    /**
     * 作者的小说批量详情：`ajax/user/{id}/profile/novels?ids[]=…` 的 `body.works` 映射。
     * 按传入 [ids] 的顺序返回，缺的条目直接跳过。
     */
    fun parseUserNovels(body: String, ids: List<Long>): List<Novel> = userNovelPage(body, ids).orEmpty()

    fun requireUserNovels(body: String, ids: List<Long>): List<Novel> = checkNotNull(userNovelPage(body, ids))

    private fun userNovelPage(body: String, ids: List<Long>): List<Novel>? {
        val root = parseObject(body) ?: return null
        val works = root.getAsJsonObject("body")?.getAsJsonObject("works") ?: return null
        return ids.mapNotNull { id ->
            val obj = works.get(id.toString())?.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val parsedId = obj.string("id").toLongOrNull() ?: id
            Novel(
                id = parsedId,
                title = obj.string("title"),
                userName = obj.string("userName"),
                userId = obj.string("userId").toLongOrNull() ?: 0L,
                description = cleanText(obj.string("description")),
                tags = runCatching {
                    obj.getAsJsonArray("tags")?.mapNotNull { it.takeIf { t -> t.isJsonPrimitive }?.asString }
                }.getOrNull().orEmpty(),
                textCount = obj.int("textCount"),
                bookmarkCount = obj.int("bookmarkCount"),
                coverUrl = obj.string("url").ifEmpty { obj.string("coverUrl") },
                createDate = obj.string("createDate"),
                isOriginal = obj.get("isOriginal")?.takeIf { !it.isJsonNull }?.asBoolean ?: false,
                seriesId = obj.long("seriesId").takeIf { it > 0 },
                seriesTitle = obj.string("seriesTitle").takeIf { it.isNotBlank() },
                seriesOrder = obj.int("seriesContentOrder").takeIf { it > 0 },
                characterCount = obj.int("textCount"),
                readingTime = obj.int("readingTime"),
                xRestrict = obj.int("xRestrict").takeIf { it > 0 } ?: obj.int("x_restrict"),
                aiType = obj.int("aiType").takeIf { it > 0 }
                    ?: obj.int("novel_ai_type").takeIf { it > 0 }
                    ?: obj.int("ai_type"),
            )
        }
    }

    /** 标签官方译文：`tags.tags[].translation`（键名固定 en，内容随请求语言本地化）。 */
    private fun readTagTranslations(obj: JsonObject): Map<String, String> {
        val element = obj.get("tags")?.takeIf { it.isJsonObject } ?: return emptyMap()
        val nodes = element.asJsonObject.getAsJsonArray("tags") ?: return emptyMap()
        val out = LinkedHashMap<String, String>()
        nodes.forEach { node ->
            val row = node.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val tag = row.string("tag")
            if (tag.isEmpty()) return@forEach
            val translation = row.get("translation")?.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val value = listOf("zh", "zh_tw", "zh-CN", "en")
                .mapNotNull { key -> translation.get(key)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() } }
                .firstOrNull()
                ?: translation.entrySet().firstOrNull { it.value.isJsonPrimitive && it.value.asString.isNotBlank() }
                    ?.value?.asString
            if (!value.isNullOrBlank() && value != tag) out[tag] = value
        }
        return out
    }

    /** 搜索接口的 `tags` 是字符串数组，详情接口是 `{ tags: [{ tag }] }`，两种都认。 */
    private fun readTags(obj: JsonObject): List<String> {
        val element = obj.get("tags")?.takeIf { !it.isJsonNull } ?: return emptyList()
        return runCatching {
            if (element.isJsonArray) {
                element.asJsonArray.mapNotNull { el ->
                    if (el.isJsonPrimitive) el.asString else el.asJsonObject?.string("tag")
                }
            } else {
                element.asJsonObject.getAsJsonArray("tags")?.mapNotNull { it.asJsonObject?.string("tag") }
            }
        }.getOrNull() ?: emptyList()
    }

    /** 接口里的说明文字带 `<br />`，转成换行；其余标签清掉。 */
    private fun cleanText(raw: String): String =
        raw.replace(brTagRegex, "\n")
            .replace(htmlTagRegex, "")
            .trim()

    private fun parseObject(body: String): JsonObject? =
        runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull()

    private fun JsonObject.string(key: String): String =
        get(key)?.takeIf { !it.isJsonNull }?.asString.orEmpty()

    private fun JsonObject.int(key: String): Int =
        get(key)?.takeIf { !it.isJsonNull }?.let { runCatching { it.asInt }.getOrNull() } ?: 0

    private fun JsonObject.long(key: String): Long =
        get(key)?.takeIf { !it.isJsonNull }?.let { runCatching { it.asLong }.getOrNull() } ?: 0L
}
