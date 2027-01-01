package com.nexio.pixiv.data

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.withTimeoutOrNull

/** 仅 R-18 口径下插画推荐续页的一条 app-api R-18 排行查询。 */
internal data class R18RankingQuery(val mode: RankingMode, val page: Int)

/**
 * 仅 R-18 口径下插画推荐的续页来源：app-api 的 R-18 排行。
 *
 * app-api 推荐流不出 R-18，官网 R-18 首页的推荐区（recommend / recommendByTag）也可能为空；
 * 只有 R-18 排行能持续给出 R-18 作品。四个 R-18 榜（日 / 周 / 男性向 / 女性向）各翻几页，
 * 按顺序消费，避免「仅 R-18」时推荐列表翻几页就没内容。
 */
internal object R18IllustFeed {
    private const val PAGES_PER_BOARD = 4
    val queries: List<R18RankingQuery> = buildList {
        for (mode in listOf(RankingMode.DAILY_R18, RankingMode.WEEKLY_R18, RankingMode.MALE_R18, RankingMode.FEMALE_R18)) {
            for (page in 1..PAGES_PER_BOARD) add(R18RankingQuery(mode, page))
        }
    }
}

/**
 * 官网首页 R-18 推荐（移植自 Pixiv-Shaft 的 818ec49b 做法）。
 *
 * app-api 的推荐流不返回 R-18 作品，账号开了 R-18 也一样（实测 recommended 85 条全是全年龄）；
 * 官网首页 `/ajax/top/{illust|manga|novel}?mode=r18` 才带 R-18 推荐区，且必须带网页登录 Cookie。
 * 官网返回的是精简缩略图，只在「R-18 请求口径」（[ContentFilter.r18Wanted]）下给推荐页补 R-18 内容。
 */
internal object R18Recommend {
    private const val BASE = "https://www.pixiv.net"
    private const val REFERER = "$BASE/"
    /** 官网首页整包挺大（小说 R-18 首屏约 1.4MB），超时放 12 秒，免得手机网络下拿空。 */
    private const val TIMEOUT_MS = 12_000L
    private val htmlTags = Regex("<[^>]+>")

    /** 插画 R-18 推荐：为你推荐 + 按标签推荐，推荐区为空时用同页 R-18 榜兜底。 */
    suspend fun illusts(): List<Illust> = illustsFrom("illust") { parseTopIllust(it) }

    /** 漫画 R-18：官网 R-18 首页没有推荐区，取 R-18 漫画榜当填充。 */
    suspend fun mangas(): List<Illust> = illustsFrom("manga") { parseTopManga(it) }

    /** 小说 R-18 推荐。 */
    suspend fun novels(): List<Novel> {
        val body = fetchBody("novel") ?: return emptyList()
        return parseTopNovel(body)
    }

    private suspend fun illustsFrom(kind: String, parse: (String) -> List<Illust>): List<Illust> {
        val body = fetchBody(kind) ?: return emptyList()
        return parse(body)
    }

    private suspend fun fetchBody(kind: String): String? {
        val cookie = PixivWeb.cookie() ?: return null
        return runCatching {
            withTimeoutOrNull(TIMEOUT_MS) {
                PixivWeb.getText(
                    url = "$BASE/ajax/top/$kind?mode=r18&lang=zh",
                    referer = REFERER,
                    cookie = cookie,
                    accept = "application/json",
                )
            }
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    // ── 纯解析（JVM 可单测）──────────────────────────────────────────

    /**
     * 插画：只取真正的推荐区 `page.recommend.ids` + `page.recommendByTag[].ids`，按序去重。
     *
     * 同页的 `page.ranking.items` 不再混进来：以前把它拼在后面，结果「R-18 推荐」整块都是排行。
     * 只有推荐区完全为空（没登录网页或官方没给推荐）时才用同一页的 R-18 榜兜底，免得一条都没有。
     */
    internal fun parseTopIllust(body: String): List<Illust> {
        val root = rootOf(body) ?: return emptyList()
        val page = bodyOf(root)?.get("page")
        val pageObj = page?.takeIf { it.isJsonObject }?.asJsonObject
        val recommended = buildList {
            addAll(idsOf(pageObj?.get("recommend")))
            pageObj?.get("recommendByTag")
                ?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { entry ->
                    addAll(idsOf(entry.takeIf { it.isJsonObject }?.asJsonObject))
                }
        }.distinct()
        val ids = recommended.ifEmpty { rankIds(pageObj?.get("ranking")).distinct() }
        return mapIllusts(root, ids)
    }

    /** 漫画：`page.ranking.items[].id`（官网 R-18 漫画首页只有榜单有作品序列）。 */
    internal fun parseTopManga(body: String): List<Illust> {
        val root = rootOf(body) ?: return emptyList()
        val ranking = bodyOf(root)?.get("page")?.takeIf { it.isJsonObject }?.asJsonObject
            ?.get("ranking")?.takeIf { it.isJsonObject }?.asJsonObject
        val ids = ranking?.get("items")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { item ->
            item.takeIf { it.isJsonObject }?.asJsonObject?.get("id")?.let { text(it) }?.toLongOrNull()
        }.orEmpty()
        return mapIllusts(root, ids.distinct())
    }

    /**
     * 小说：官网 R-18 小说首页的 `page.recommend.ids` 全是全年龄（实测 120 条 xRestrict 全 0），
     * 真正带 R-18 的是 `page.ranking.items` 与 `page.genderRanking.{male,female}.items`。
     */
    internal fun parseTopNovel(body: String): List<Novel> {
        val root = rootOf(body) ?: return emptyList()
        val page = bodyOf(root)?.get("page")?.takeIf { it.isJsonObject }?.asJsonObject
        val ids = buildList {
            addAll(rankIds(page?.get("ranking")))
            val gender = page?.get("genderRanking")?.takeIf { it.isJsonObject }?.asJsonObject
            gender?.entrySet()?.forEach { (_, value) -> addAll(rankIds(value)) }
        }.distinct()
        val byId = thumbsOf(root, "novel")
        return ids.mapNotNull { id -> byId[id.toString()]?.let(::parseNovelThumb) }
    }

    /** `{ items: [{ id: "..." }] }` 里的作品 id。 */
    private fun rankIds(container: JsonElement?): List<Long> {
        val items = container?.takeIf { it.isJsonObject }?.asJsonObject
            ?.get("items")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return items.mapNotNull { item ->
            val obj = item.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            (text(obj.get("id")) ?: text(obj.get("novelId")))?.toLongOrNull()
        }
    }

    private fun mapIllusts(root: JsonObject, ids: List<Long>): List<Illust> {
        val byId = thumbsOf(root, "illust")
        return ids.mapIndexedNotNull { index, id ->
            byId[id.toString()]?.let { parseIllustThumb(it, index + 1) }
        }
    }

    private fun rootOf(body: String): JsonObject? = runCatching {
        JsonParser.parseString(body).takeIf { it.isJsonObject }?.asJsonObject
    }.getOrNull()?.takeIf { root ->
        root.get("error")?.takeIf { it.isJsonPrimitive }?.asBoolean != true
    }

    private fun bodyOf(root: JsonObject): JsonObject? =
        root.get("body")?.takeIf { it.isJsonObject }?.asJsonObject

    private fun thumbsOf(root: JsonObject, key: String): Map<String, JsonObject> {
        val array = bodyOf(root)?.get("thumbnails")?.takeIf { it.isJsonObject }?.asJsonObject
            ?.get(key)?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyMap()
        val out = HashMap<String, JsonObject>()
        array.forEach { element ->
            val obj = element.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val id = text(obj.get("id")).orEmpty()
            if (id.isNotEmpty()) out[id] = obj
        }
        return out
    }

    /** `{ ids: [...] }` 里的 id 列表（字符串或数字都认）。 */
    private fun idsOf(container: JsonElement?): List<Long> {
        val array = container?.takeIf { it.isJsonObject }?.asJsonObject
            ?.get("ids")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return array.mapNotNull { item -> text(item)?.toLongOrNull() }
    }

    private fun parseIllustThumb(obj: JsonObject, rank: Int): Illust? {
        val id = text(obj.get("id"))?.toLongOrNull() ?: return null
        return Illust(
            rank = rank,
            id = id,
            title = text(obj.get("title")).orEmpty(),
            userName = text(obj.get("userName")).orEmpty(),
            userId = text(obj.get("userId"))?.toLongOrNull() ?: 0L,
            tags = stringArray(obj.get("tags")),
            width = intOf(obj.get("width")),
            height = intOf(obj.get("height")),
            viewCount = 0,
            thumbUrl = text(obj.get("url")).orEmpty(),
            type = intOf(obj.get("illustType")),
            pageCount = intOf(obj.get("pageCount")).coerceAtLeast(1),
            createDate = text(obj.get("createDate")).orEmpty(),
            xRestrict = intOf(obj.get("xRestrict")),
            aiType = intOf(obj.get("aiType")),
        )
    }

    private fun parseNovelThumb(obj: JsonObject): Novel? {
        val id = text(obj.get("id"))?.toLongOrNull() ?: return null
        val description = text(obj.get("description")).orEmpty()
        return Novel(
            id = id,
            title = text(obj.get("title")).orEmpty(),
            userName = text(obj.get("userName")).orEmpty(),
            userId = text(obj.get("userId"))?.toLongOrNull() ?: 0L,
            description = description.replace(htmlTags, "").trim(),
            tags = stringArray(obj.get("tags")),
            textCount = intOf(obj.get("textCount")),
            bookmarkCount = intOf(obj.get("bookmarkCount")),
            coverUrl = text(obj.get("url")).orEmpty(),
            createDate = text(obj.get("createDate")).orEmpty(),
            readingTime = intOf(obj.get("readingTime")),
            xRestrict = intOf(obj.get("xRestrict")),
            aiType = intOf(obj.get("aiType")),
        )
    }

    private fun stringArray(element: JsonElement?): List<String> {
        val array = element?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return array.mapNotNull { item -> text(item) }
    }

    private fun text(element: JsonElement?): String? = when {
        element == null || element.isJsonNull -> null
        element.isJsonPrimitive -> element.asString
        else -> null
    }

    private fun intOf(element: JsonElement?): Int = when {
        element == null || element.isJsonNull -> 0
        element.isJsonPrimitive -> runCatching { element.asInt }.getOrNull() ?: 0
        else -> 0
    }
}
