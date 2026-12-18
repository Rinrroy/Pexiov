package com.nexio.pixiv.data

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** pixiv 小说：搜索列表项与详情共用一套字段，[content] 只有详情接口才带正文。 */
data class Novel(
    val id: Long,
    val title: String,
    val userName: String,
    val userId: Long,
    val description: String,
    val tags: List<String>,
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
            seriesId = seriesId ?: preview.seriesId,
            seriesTitle = seriesTitle?.takeIf { it.isNotBlank() } ?: preview.seriesTitle?.takeIf { sameSeries },
            seriesOrder = seriesOrder ?: preview.seriesOrder?.takeIf { sameSeries },
        )
    }

    /** 字数文案（`5613 字`），没有数据时为空串。 */
    val charLabel: String
        get() {
            val count = if (characterCount > 0) characterCount else textCount
            return if (count > 0) "$count 字" else ""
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

    fun parseDetail(body: String): Novel? {
        val root = parseObject(body) ?: return null
        val obj = root.getAsJsonObject("body") ?: return null
        val base = parseItem(obj, rank = 0) ?: return null
        val series = obj.get("seriesNavData")?.takeIf { it.isJsonObject }?.asJsonObject
        return base.copy(
            description = cleanText(obj.string("description")),
            content = obj.string("content"),
            characterCount = obj.int("characterCount"),
            readingTime = obj.int("readingTime"),
            viewCount = obj.int("viewCount"),
            bookmarkCount = obj.int("bookmarkCount"),
            seriesId = series?.long("seriesId")?.takeIf { it > 0 }
                ?: series?.long("id")?.takeIf { it > 0 } ?: base.seriesId,
            seriesTitle = series?.string("title")?.takeIf { it.isNotBlank() } ?: base.seriesTitle,
            seriesOrder = series?.int("order")?.takeIf { it > 0 } ?: base.seriesOrder,
        )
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
            textCount = obj.int("textCount"),
            bookmarkCount = obj.int("bookmarkCount"),
            coverUrl = obj.string("url").ifEmpty { obj.string("coverUrl") },
            createDate = obj.string("createDate"),
            isOriginal = obj.get("isOriginal")?.takeIf { !it.isJsonNull }?.asBoolean ?: false,
            seriesId = obj.long("seriesId").takeIf { it > 0 },
            seriesTitle = obj.string("seriesTitle").takeIf { it.isNotBlank() },
            seriesOrder = obj.int("seriesOrder").takeIf { it > 0 },
        )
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
        raw.replace(Regex("<br\\s*/?>"), "\n")
            .replace(Regex("<[^>]+>"), "")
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
