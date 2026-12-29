package com.nexio.pixiv.data

import ceui.pixiv.nana7mi.session.SearchCacheProtocol
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * pixiv 各接口 JSON 响应的纯解析函数：只依赖 Gson，无 Android 依赖，可直接 JVM 单测。
 * 数组缺失 / 结构不符时返回空列表或 null，不抛异常（字段缺省按 0 / 空串处理）。
 */
internal object PixivParsers {
    private val newlineSpacesRegex = Regex("\\s*\\n\\s*")

    /** 网页排行 `ranking.php?format=json` 的 `contents`。 */
    fun parseRankingWeb(body: String): List<Illust> = parseRankingWebPage(body).items

    /** 网页排行整页响应：作品列表 + `date` / `prev_date` / `next_date` / `date_range_text`。 */
    fun parseRankingWebPage(body: String): RankingPage {
        val root = parseObject(body) ?: return RankingPage(emptyList())
        val contents = root.getAsJsonArray("contents")?.map { element ->
            val obj = element.asJsonObject
            Illust(
                rank = obj.intOrZero("rank"),
                id = obj.longOrZero("illust_id"),
                title = obj.stringOrEmpty("title"),
                userName = obj.stringOrEmpty("user_name"),
                userId = obj.longOrZero("user_id"),
                tags = obj.getAsJsonArray("tags")?.map { it.asString } ?: emptyList(),
                width = obj.intOrZero("width"),
                height = obj.intOrZero("height"),
                viewCount = obj.intOrZero("view_count"),
                thumbUrl = obj.stringOrEmpty("url"),
                bookmarkCount = obj.intOrZero("bookmark_count"),
                type = obj.intOrZero("illust_type"),
                pageCount = obj.flexIntOr("illust_page_count", 1).coerceAtLeast(1),
            )
        }.orEmpty()
        return RankingPage(
            items = contents,
            date = root.stringOrNull("date"),
            prevDate = root.stringOrNull("prev_date"),
            nextDate = root.stringOrNull("next_date"),
            rangeText = root.stringOrNull("date_range_text"),
        )
    }

    /** app-api 通用 `illusts` 数组（排行 / 推荐 / 相关 / 收藏 / 搜索）。 */
    fun parseAppRanking(body: String): List<Illust> = parseAppIllusts(body)

    /** 推荐接口响应：`illusts` + 翻页游标 `next_url`（缺失 / 空串 / null 视为到底）。 */
    fun parseRecommendBatch(body: String): RecommendBatch {
        val root = parseObject(body) ?: return RecommendBatch(emptyList(), null)
        return RecommendBatch(items = parseAppIllusts(root), nextUrl = nextUrlOf(root))
    }

    /** 分页加载需要区分返回空数组与请求失败。 */
    fun requireIllustPage(body: String): RecommendBatch {
        val root = checkNotNull(parseObject(body))
        check(root.get("illusts")?.isJsonArray == true)
        return RecommendBatch(parseAppIllusts(root), nextUrlOf(root))
    }

    /** app-api 搜索响应：`illusts` + 翻页游标 `next_url`（缺失 / 空串 / null 视为到底）。 */
    fun parseAppSearchBatch(body: String): RecommendBatch {
        val root = parseObject(body) ?: return RecommendBatch(emptyList(), null)
        return RecommendBatch(items = parseAppIllusts(root), nextUrl = nextUrlOf(root))
    }

    /**
     * 解析共享搜索缓存返回的单页原始 JSON。
     * 结构缺失（无 `illusts` 数组）、JSON 异常或 `next_url` 不安全时返回 `null`，
     * 由 SDK 自动视为未命中并继续发起实时请求。
     */
    fun parseCachedAppSearchBatch(body: String): RecommendBatch? = runCatching {
        val root = parseObject(body) ?: return null
        val illusts = root.get("illusts")?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
        val nextUrl = nextUrlOf(root)
        if (!SearchCacheProtocol.isSafePixivNextUrl(nextUrl)) return null
        val items = illusts.mapIndexedNotNull { index, element ->
            element.takeIf { it.isJsonObject }?.asJsonObject?.let { parseAppIllust(it, index + 1) }
        }
        RecommendBatch(items = items, nextUrl = nextUrl)
    }.getOrNull()

    private fun nextUrlOf(root: JsonObject): String? = root.get("next_url")
        ?.takeIf { !it.isJsonNull }
        ?.asString
        ?.takeIf { it.isNotBlank() }

    private fun parseAppIllusts(root: JsonObject): List<Illust> {
        val illusts = root.getAsJsonArray("illusts") ?: return emptyList()
        return illusts.mapIndexed { index, element ->
            val obj = element.asJsonObject
            parseAppIllust(obj, index + 1)
        }
    }

    private fun parseAppIllusts(body: String): List<Illust> {
        val root = parseObject(body) ?: return emptyList()
        return parseAppIllusts(root)
    }

    internal fun parseAppIllust(obj: JsonObject, rank: Int): Illust {
        val images = obj.obj("image_urls")
        val series = obj.obj("series")
        return Illust(
            rank = rank,
            id = obj.longOrZero("id"),
            title = obj.stringOrEmpty("title"),
            userName = obj.obj("user")?.stringOrEmpty("name").orEmpty(),
            userId = obj.obj("user")?.longOrZero("id") ?: 0L,
            tags = obj.tagNames(),
            width = obj.intOrZero("width"),
            height = obj.intOrZero("height"),
            viewCount = obj.intOrZero("total_view"),
            thumbUrl = images?.stringOrEmpty("medium").orEmpty().ifBlank { images?.stringOrEmpty("square_medium").orEmpty() },
            bookmarkCount = obj.intOrZero("total_bookmarks"),
            type = when (obj.stringOrEmpty("type")) {
                "manga" -> 1
                "ugoira" -> 2
                else -> obj.intOrZero("illustType")
            },
            pageCount = obj.flexIntOr("page_count", obj.flexIntOr("pageCount", 1)).coerceAtLeast(1),
            seriesId = series?.longOrZero("id") ?: 0L,
            seriesTitle = series?.stringOrEmpty("title").orEmpty(),
            seriesOrder = series?.intOrZero("order") ?: 0,
            createDate = obj.stringOrEmpty("create_date"),
            // 三态过滤靠这两个字段，App API 是下划线命名
            xRestrict = obj.intOrZero("x_restrict"),
            aiType = obj.flexIntOr("illust_ai_type", obj.intOrZero("ai_type")),
        )
    }

    /** 网页搜索响应里的作品总数 `body.illustManga.total`。 */
    fun parseWebSearchTotal(body: String): Int {
        val root = parseObject(body) ?: return 0
        return root.obj("body")?.obj("illustManga")?.intOrZero("total") ?: 0
    }

    /** 网页搜索 `ajax/search/artworks/{q}` 的 `body.illustManga.data`（无浏览量，收藏数可能缺失）。 */
    fun parseWebSearch(body: String): List<Illust> {
        val root = parseObject(body) ?: return emptyList()
        val data = root.obj("body")
            ?.obj("illustManga")
            ?.getAsJsonArray("data") ?: return emptyList()
        return data.mapIndexed { index, element ->
            val obj = element.asJsonObject
            Illust(
                rank = index + 1,
                id = obj.stringOrEmpty("id").toLongOrNull() ?: 0L,
                title = obj.stringOrEmpty("title"),
                userName = obj.stringOrEmpty("userName"),
                userId = obj.stringOrEmpty("userId").toLongOrNull() ?: 0L,
                tags = obj.getAsJsonArray("tags")?.mapNotNull { it.takeIf { t -> !t.isJsonNull }?.asString }
                    ?: emptyList(),
                width = obj.intOrZero("width"),
                height = obj.intOrZero("height"),
                viewCount = 0,
                thumbUrl = obj.stringOrEmpty("url"),
                bookmarkCount = obj.intOrZero("bookmarkCount"),
                type = obj.intOrZero("illustType"),
                pageCount = obj.flexIntOr("pageCount", 1).coerceAtLeast(1),
                // 网页搜索用驼峰；不解析的话搜索结果全是 xRestrict=0，R-18 过滤形同虚设
                xRestrict = obj.intOrZero("xRestrict"),
                aiType = obj.intOrZero("aiType"),
            )
        }
    }

    /** 网页详情每条标签自带 `translation`（键名固定为 en，内容随 Accept-Language 本地化）。 */
    private fun parseTagTranslations(nodes: JsonArray?): Map<String, String> {
        if (nodes == null) return emptyMap()
        val out = LinkedHashMap<String, String>()
        nodes.forEach { element ->
            val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val tag = obj.stringOrEmpty("tag")
            if (tag.isEmpty()) return@forEach
            val tr = obj.obj("translation") ?: return@forEach
            val value = listOf("zh", "zh_tw", "zh-CN", "en")
                .mapNotNull { key -> tr.get(key)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() } }
                .firstOrNull()
                ?: tr.entrySet().firstOrNull { it.value.isJsonPrimitive && it.value.asString.isNotBlank() }?.value?.asString
            if (!value.isNullOrBlank() && value != tag) out[tag] = value
        }
        return out
    }

    /** 网页作品详情 `ajax/illust/{id}`：`tags` 是对象 `{ tags: [{ tag }] }`，不是数组。 */
    fun parseWebIllust(body: String): Illust? {
        val root = parseObject(body) ?: return null
        val b = root.obj("body") ?: return null
        val id = b.stringOrEmpty("id").toLongOrNull() ?: return null
        if (id == 0L) return null
        // seriesNavData 无系列时是 JSON null：直接 getAsJsonObject 会 ClassCastException，
        // 被上层 runCatching 吞掉后整条详情都解析失败（页码 / 日期 / 点赞全丢）。
        val series = b.get("seriesNavData")?.takeIf { it.isJsonObject }?.asJsonObject
        // 官方译文：登录后且作品语言与界面语言不同时才有值，可能是 null
        val official = b.get("titleCaptionTranslation")?.takeIf { it.isJsonObject }?.asJsonObject
        return Illust(
            rank = 1,
            id = id,
            title = b.stringOrEmpty("title"),
            userName = b.stringOrEmpty("userName"),
            userId = b.stringOrEmpty("userId").toLongOrNull() ?: 0L,
            tags = b.obj("tags")?.getAsJsonArray("tags")?.mapNotNull {
                it.asJsonObject?.stringOrEmpty("tag")?.takeIf { tag -> tag.isNotEmpty() }
            } ?: emptyList(),
            tagTranslations = parseTagTranslations(b.obj("tags")?.getAsJsonArray("tags")),
            titleTranslation = official?.stringOrEmpty("workTitle").orEmpty(),
            captionTranslation = official?.stringOrEmpty("workCaption").orEmpty(),
            width = b.intOrZero("width"),
            height = b.intOrZero("height"),
            viewCount = b.intOrZero("viewCount"),
            thumbUrl = b.obj("urls")?.stringOrEmpty("thumb").orEmpty(),
            bookmarkCount = b.intOrZero("bookmarkCount"),
            type = b.intOrZero("illustType"),
            pageCount = b.flexIntOr("pageCount", 1).coerceAtLeast(1),
            likeCount = b.intOrZero("likeCount"),
            createDate = b.stringOrEmpty("createDate"),
            xRestrict = b.intOrZero("xRestrict"),
            aiType = b.intOrZero("aiType"),
            comment = b.stringOrEmpty("illustComment"),
            seriesId = series?.stringOrEmpty("seriesId")?.toLongOrNull() ?: series?.longOrZero("id") ?: 0L,
            seriesTitle = series?.stringOrEmpty("title").orEmpty(),
            seriesOrder = series?.intOrZero("order") ?: 0,
            seriesPrevId = series?.obj("prev")?.stringOrEmpty("id")?.toLongOrNull() ?: 0L,
            seriesNextId = series?.obj("next")?.stringOrEmpty("id")?.toLongOrNull() ?: 0L,
        )
    }

    /** app-api 作品详情 `v1/illust/detail`：取 `illust` 对象（兼容包在 `body` 里）。 */
    fun parseAppIllustDetail(body: String): Illust? {
        val root = parseObject(body) ?: return null
        val obj = root.obj("illust") ?: root.obj("body")?.obj("illust") ?: return null
        return parseAppIllust(obj, 1).takeIf { it.id > 0 }
    }

    /** 网页详情是否只是「作品不可见」占位（标题与缩略图都空）。 */
    fun isWebPlaceholder(illust: Illust): Boolean = illust.title.isBlank() && illust.thumbUrl.isBlank()

    /** 标签信息 `ajax/search/tags/{tag}`：pixpedia 词条 + 译文 + 上下级标签 + 详细说明。 */
    fun parseTagInfo(body: String, fallbackTag: String): TagInfo? {
        val root = parseObject(body) ?: return null
        val b = root.obj("body") ?: return null
        val tag = b.stringOrEmpty("tag").ifBlank { fallbackTag }
        val pixpedia = b.obj("pixpedia")
        val abstract = pixpedia?.stringOrEmpty("abstract").orEmpty()
        val siblings = pixpedia?.getAsJsonArray("siblingsTags")?.mapNotNull { el ->
            el.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
        }.orEmpty()
        val children = pixpedia?.getAsJsonArray("childrenTags")?.mapNotNull { el ->
            el.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
        }.orEmpty()
        val description = parsePixpediaDescription(pixpedia?.obj("description"))
        val names = b.obj("tagTranslation")?.getAsJsonObject(tag)
        val order = when {
            I18n.locale.language == "ja" -> listOf("ja", "zh_tw", "zh", "en")
            I18n.locale.language == "zh" && I18n.locale.country in setOf("TW", "HK", "MO") -> listOf("zh_tw", "zh", "en")
            I18n.locale.language == "zh" -> listOf("zh", "zh_tw", "en")
            else -> listOf("en", "zh", "zh_tw")
        }
        val picked = order.firstNotNullOfOrNull { key ->
            names?.stringOrEmpty(key)?.trim()?.takeIf { it.isNotEmpty() }?.let { key to it }
        }
        val translation = picked?.second.orEmpty()
        val translationLang = picked?.first.orEmpty()
        val romaji = names?.stringOrEmpty("romaji").orEmpty()
        val yomigana = pixpedia?.stringOrEmpty("yomigana").orEmpty()
        val parentTag = pixpedia?.stringOrEmpty("parentTag").orEmpty().ifBlank {
            // 旧响应没有 parentTag 时，从面包屑里取当前标签的上一个
            val trail = b.obj("breadcrumbs")?.getAsJsonArray("successor")?.mapNotNull { el ->
                el.takeIf { it.isJsonObject }?.asJsonObject?.stringOrEmpty("tag")?.takeIf { it.isNotEmpty() }
            }.orEmpty()
            val at = trail.indexOf(tag)
            if (at > 0) trail[at - 1] else ""
        }
        val rich = description.isNotBlank() || siblings.isNotEmpty() || children.isNotEmpty()
        return TagInfo(
            tag = tag,
            abstract = abstract,
            coverUrl = pixpedia?.stringOrEmpty("image").orEmpty(),
            hasPixpedia = pixpedia != null && (abstract.isNotBlank() || rich),
            translation = translation,
            yomigana = yomigana,
            romaji = romaji,
            description = description,
            siblings = siblings,
            children = children,
            parentTag = parentTag.takeIf { it != tag }.orEmpty(),
            translationLang = translationLang,
        )
    }

    /**
     * 标签联想 `rpc/cps.php?keyword=…&lang=…`：`candidates[].tag_name`（原标签）+ `tag_translation`（译文）。
     * 输入译文时，pixiv 会返回指向它的原标签（type = tag_translation）；没有译文时为空串。
     */
    fun parseTagCandidates(body: String): List<TagCandidate> {
        val root = runCatching { parseObject(body) }.getOrNull() ?: return emptyList()
        val candidates = root.get("candidates")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return candidates.mapNotNull { element ->
            val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val name = obj.stringOrEmpty("tag_name").trim()
            if (name.isEmpty()) return@mapNotNull null
            TagCandidate(
                tagName = name,
                translation = obj.stringOrEmpty("tag_translation").trim(),
                type = obj.stringOrEmpty("type"),
            )
        }.distinctBy { it.tagName.lowercase() }
    }

    /** pixpedia 详述按界面语言挑一套，内容是一串 text / tag 片段，标签片段还原成 `#标签`。 */
    private fun parsePixpediaDescription(description: JsonObject?): String {
        if (description == null) return ""
        val wanted = when {
            I18n.locale.language == "ja" -> listOf("ja")
            I18n.locale.language == "zh" && I18n.locale.country in setOf("TW", "HK", "MO") -> listOf("zh_tw", "zh", "ja", "en")
            I18n.locale.language == "zh" -> listOf("zh", "zh_tw", "ja", "en")
            else -> listOf("en", "ja")
        }
        val parts = wanted.firstNotNullOfOrNull { key ->
            description.get(key)?.takeIf { it.isJsonArray }?.asJsonArray
        } ?: description.entrySet().firstOrNull { it.value.isJsonArray }?.value?.asJsonArray ?: return ""
        return parts.mapNotNull { el ->
            val obj = el.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val content = obj.stringOrEmpty("content").trim()
            if (content.isEmpty()) return@mapNotNull null
            if (obj.stringOrEmpty("type") == "tag") "#$content" else content
        }.joinToString("")
            .replace(newlineSpacesRegex, "\n")
            .trim()
    }

    /**
     * 作者作品 `ajax/user/{id}/profile/illusts` 的 `body.works`（map：id -> work）。
     * 按 id 降序（新的在前），最多取 [limit] 条。
     */
    fun parseUserWorks(body: String, limit: Int = 12): List<Illust> {
        val root = parseObject(body) ?: return emptyList()
        val works = root.obj("body")?.obj("works") ?: return emptyList()
        return works.entrySet()
            .mapNotNull { entry ->
                val w = entry.value.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val id = w.stringOrEmpty("id").toLongOrNull() ?: entry.key.toLongOrNull() ?: return@mapNotNull null
                val url = w.stringOrEmpty("url")
                if (url.isEmpty()) return@mapNotNull null
                Illust(
                    rank = 1,
                    id = id,
                    title = w.stringOrEmpty("title"),
                    userName = w.stringOrEmpty("userName"),
                    userId = w.longOrZero("userId"),
                    tags = w.tagNames(),
                    width = 0,
                    height = 0,
                    viewCount = 0,
                    thumbUrl = url.replace("/c/250x250_80_a2/", "/c/540x540_70/"),
                    type = w.intOrZero("illustType"),
                    pageCount = w.flexIntOr("pageCount", 1).coerceAtLeast(1),
                    aiType = w.intOrZero("aiType"),
                    xRestrict = w.intOrZero("xRestrict"),
                )
            }
            .sortedByDescending { it.id }
            .take(limit)
    }

    /**
     * 画师主页 `ajax/user/{id}/profile/all`：作者作品总数 = `illusts` + `manga` + `novels` 三个映射的键数。
     * 拿不到（结构不对）返回 0，调用方自行兜底。
     */
    fun parseUserWorkTotal(body: String): Int = runCatching {
        val root = parseObject(body) ?: return@runCatching 0
        val b = root.obj("body") ?: return@runCatching 0
        listOf("illusts", "manga", "novels").sumOf { key -> b.obj(key)?.size() ?: 0 }
    }.getOrDefault(0)

    /** 热门标签 `trending-tags/illust` 的 `trend_tags[].tag`。 */
    fun parseTrendingTags(body: String): List<String> = parseTrendingTagPreviews(body).map { it.tag }

    /**
     * 官方热门标签 + 官方预览图：`trend_tags[].illust/novel.image_urls`（px_540 > px_360 > px_170 > px_128 > px_64）。
     * 没带预览图的标签返回空串，由调用方回落到该标签首图。
     * 预览作品如果带了 x_restrict / R-18 标签，也一并解析出来供调用方过滤。
     */
    fun parseTrendingTagPreviews(body: String): List<TrendingTagPreview> {
        val root = parseObject(body) ?: return emptyList()
        val array = root.getAsJsonArray("trend_tags") ?: return emptyList()
        return array.mapNotNull { el ->
            val obj = el.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val tag = obj.get("tag")?.takeIf { v -> !v.isJsonNull }?.asString ?: return@mapNotNull null
            val work = listOf("illust", "novel", "manga")
                .asSequence()
                .mapNotNull { key -> obj.get(key)?.takeIf { it.isJsonObject }?.asJsonObject }
                .firstOrNull { it.get("image_urls")?.takeIf { v -> v.isJsonObject } != null }
            val preview = work?.get("image_urls")?.asJsonObject?.let { images ->
                sequenceOf("px_540", "px_360", "px_170", "px_128", "px_64")
                    .mapNotNull { key -> images.get(key)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() } }
                    .firstOrNull()
            }.orEmpty()
            TrendingTagPreview(tag, preview, work?.let { previewRating(it) } ?: 0)
        }
    }

    /** 推荐用户：`v1/user/recommended` 的 `user_previews[].user` + `next_url`。 */
    fun parseRecommendedUsers(body: String): UserBatch {
        val root = parseObject(body) ?: return UserBatch(emptyList(), null)
        val next = root.get("next_url")?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() }
        return UserBatch(parseUserPreviews(body).distinctBy { it.userId }, next)
    }

    /** 用户搜索 `v1/search/user` 的 `user_previews[].user`。 */
    fun parseUserPreviews(body: String): List<PixivUser> {
        val root = parseObject(body) ?: return emptyList()
        return root.getAsJsonArray("user_previews")?.mapNotNull { el ->
            val obj = el.asJsonObject ?: return@mapNotNull null
            val user = obj.obj("user") ?: return@mapNotNull null
            PixivUser(
                userId = user.longOrZero("id"),
                name = user.stringOrEmpty("name"),
                // App API 头像字段是 medium（网页才有 px_170x170），两个都认，先 medium
                avatarUrl = user.obj("profile_image_urls")?.let {
                    it.stringOrEmpty("medium").ifBlank { it.stringOrEmpty("px_170x170") }
                }.orEmpty(),
                // 作品预览：插画/漫画在前，没插画就退到小说封面，最多 3 张
                previews = previewThumbs(obj),
                // 接口带了关注状态就用它，省得每张卡再单独查一次 follow/detail
                isFollowed = user.get("is_followed")
                    ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }
                    ?.asBoolean,
            )
        } ?: emptyList()
    }

    /** `user_previews[]` 里作品的缩略图：`illusts[].image_urls` 优先，空则用 `novels[].image_urls`。 */
    private fun previewThumbs(obj: JsonObject): List<UserPreviewThumb> {
        fun thumbs(key: String): List<UserPreviewThumb> = obj.get(key)
            ?.takeIf { it.isJsonArray }
            ?.asJsonArray
            ?.mapNotNull { el ->
                val work = el.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
                val images = work.get("image_urls")?.takeIf { it.isJsonObject }?.asJsonObject
                    ?: return@mapNotNull null
                val url = listOf("medium", "square_medium", "large")
                    .mapNotNull { k -> images.get(k)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() } }
                    .firstOrNull() ?: return@mapNotNull null
                UserPreviewThumb(url, previewRating(work))
            }
            .orEmpty()
        val illusts = thumbs("illusts")
        val novels = thumbs("novels")
        return (illusts + novels).distinctBy { it.url }.take(3)
    }

    /** 预览作品的分级：接口的 x_restrict 优先，缺省时退回 R-18 / R-18G 标签兜底。 */
    private fun previewRating(work: JsonObject): Int {
        val restrict = work.intOrZero("x_restrict")
        if (restrict > 0) return restrict
        val tags = work.tagNames()
        if (tags.any { it.equals("R-18G", ignoreCase = true) }) return 2
        if (tags.any { it.equals("R-18", ignoreCase = true) }) return 1
        return 0
    }

    /** 画师主页资料 `ajax/user/{id}?full=1` 的 `body`。 */
    fun parseUserProfile(body: String): UserProfile? {
        val root = parseObject(body)?.obj("body") ?: return null
        val id = root.stringOrEmpty("userId").toLongOrNull() ?: return null
        if (id == 0L) return null
        return UserProfile(
            userId = id,
            name = root.stringOrEmpty("name"),
            avatarUrl = root.stringOrEmpty("image"),
            comment = root.stringOrEmpty("comment").replace("\r\n", "\n").trim(),
            isFollowed = root.get("isFollowed")?.takeIf { !it.isJsonNull }?.asBoolean ?: false,
            following = root.intOrZero("following"),
            illustCount = root.intOrZero("illusts"),
        )
    }

    /** 网页用户信息 `ajax/user/{id}?full=1` 的头像：优先 `imageBig`（原图），再退回 `image`（缩略图）。 */
    fun parseUserAvatar(body: String): String {
        val root = parseObject(body) ?: return ""
        val b = root.obj("body") ?: return ""
        return b.stringOrEmpty("imageBig").ifBlank { b.stringOrEmpty("image") }
    }

    private fun JsonObject.tagNames() = get("tags")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { item ->
        when {
            item.isJsonObject -> item.asJsonObject.stringOrEmpty("name").ifBlank { item.asJsonObject.stringOrEmpty("tag") }
            item.isJsonPrimitive && item.asJsonPrimitive.isString -> item.asString
            else -> null
        }?.takeIf { it.isNotBlank() }
    }.orEmpty()

    /**
     * 关注详情 `v1/user/follow/detail`：真实响应是 `{"follow_detail":{"is_followed":true}}`；
     * 也兼容放在 `body` 里或直接返回顶层的写法。
     */
    fun parseFollowDetail(body: String): Boolean? {
        return runCatching {
            val root = parseObject(body) ?: return@runCatching null
            val container = root.obj("follow_detail") ?: root.obj("body") ?: root
            container.get("is_followed")?.takeIf { it.isJsonPrimitive }?.asBoolean
        }.getOrNull()
    }

    private fun parseObject(body: String): JsonObject? =
        body.takeIf { it.isNotBlank() }?.let { JsonParser.parseString(it).asJsonObject }

    /** 数字字段可能是 `3`，也可能是 `"3"`（网页接口常见），两种都认。 */
    private fun JsonObject.flexIntOr(key: String, fallback: Int): Int {
        val value = get(key)?.takeIf { !it.isJsonNull } ?: return fallback
        return runCatching { value.asInt }.getOrNull()
            ?: value.asString.toIntOrNull()
            ?: fallback
    }

    private fun JsonObject.intOrZero(key: String): Int =
        get(key)?.takeIf { !it.isJsonNull }?.asInt ?: 0

    private fun JsonObject.longOrZero(key: String): Long =
        get(key)?.takeIf { !it.isJsonNull }?.asLong ?: 0L

    private fun JsonObject.stringOrEmpty(key: String): String =
        get(key)?.takeIf { !it.isJsonNull }?.asString.orEmpty()

    /** 仅接受真正的 JSON 字符串；`next_date: false` 这类布尔值视为没有下一期。 */
    private fun JsonObject.stringOrNull(key: String): String? =
        get(key)
            ?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
            ?.asString
            ?.takeIf { it.isNotBlank() }

/**
     * 安全取子对象：Gson 的 `getAsJsonObject` 遇到 JSON null 会抛 ClassCastException，
     * 而 pixiv 的 `seriesNavData` / `pixpedia` / `prev` 这些字段经常就是 null。
     * 一律走这里，别直接调 getAsJsonObject。
     */
    internal fun com.google.gson.JsonObject.obj(key: String): com.google.gson.JsonObject? =
        get(key)?.takeIf { it.isJsonObject }?.asJsonObject
}
