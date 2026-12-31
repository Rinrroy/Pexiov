package com.nexio.pixiv.data

import android.net.Uri
import androidx.compose.runtime.Immutable
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** 珍藏册（pixiv 网页的 collections，一册里可以混放插画、漫画、小说）。 */
@Immutable
data class CollectionItem(
    val id: String,
    val title: String,
    val userId: Long,
    val userName: String,
    val userAvatar: String,
    val coverUrl: String,
    val tags: List<String>,
    val viewCount: Int,
    val xRestrict: Int,
    val publishedAt: String,
) {
    /** 网页版地址，详情只能在浏览器里看。 */
    val webUrl: String get() = "https://www.pixiv.net/collections/$id"
}

/** 珍藏册里的一件作品（插画或小说）。 */
@Immutable
data class CollectionWork(
    val id: Long,
    val kind: String,
    val title: String,
    val userName: String,
    val imageUrl: String,
    /** 作品 P 数；单页、未知或旧格式页面回退为 1。 */
    val pageCount: Int = 1,
)

/**
 * 珍藏册接口。官方只在网页端提供，走 `/ajax/collections/search`（匿名可用）。
 * 详情页没有 JSON 接口，点开交给浏览器。
 */
object CollectionApi {
    private const val BASE = "https://www.pixiv.net/ajax/collections/search"
    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    /**
     * 按标签筛。服务端认的是 `tags[0]=` 这种数组参数；用 `word=` / `tags=` 都会被忽略
     * （结果和不过滤完全一样），这也是之前「推荐和网页不一致」的原因。
     */
    suspend fun search(tags: List<String>, offset: Int): List<CollectionItem> = withContext(Dispatchers.IO) {
        val url = buildString {
            append(BASE)
            append("?limit=40&offset=").append(offset.coerceAtLeast(0))
            tags.filter { it.isNotBlank() }.forEachIndexed { index, tag ->
                append("&tags[").append(index).append("]=").append(Uri.encode(tag))
            }
        }
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Referer", "https://www.pixiv.net/")
            .header("Accept-Language", "zh-CN")
            .build()
        val body = AppHttp.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            response.body?.string()?.takeIf { it.isNotBlank() } ?: error("Empty response")
        }
        parse(body)
    }

    /**
     * 一册里可见的作品，保持页面 DOM 瓦片顺序。
     *
     * 可见范围仍由页面实际渲染的锚点瓦片决定；SSR `thumbnail` 只用于补充页数，
     * 不把未渲染或被遮罩的作品加入列表。`props.pageProps.serverSerializedPreloadedState`
     * 是 JSON 字符串，解析后 `thumbnail.illust[workId].pageCount` 为真实 P 数。
     * `thumbnail.novel[workId]` 没有 pageCount，按 workType 分桶取，不用同号插画顶替。
     * 取不到、非正数或旧格式页面没有 SSR 数据时为 1。
     */
    suspend fun detail(id: String): List<CollectionWork> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://www.pixiv.net/collections/$id")
            .header("User-Agent", UA)
            .header("Referer", "https://www.pixiv.net/")
            .header("Accept-Language", "zh-CN")
            .build()
        val html = AppHttp.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            response.body?.string()?.takeIf { it.isNotBlank() } ?: error("Empty response")
        }
        parseCollectionWorks(html)
    }

    internal fun parseCollectionWorks(html: String): List<CollectionWork> {
        val visible = parseHtmlCollectionWorks(html)
        if (visible.isEmpty()) return visible
        val thumbnail = parseSsrThumbnail(html) ?: return visible
        return visible.map { work ->
            val pageCount = thumbnail.thumbnailEntry(work.kind, work.id.toString())
                ?.get("pageCount").positivePageCount() ?: 1
            work.copy(pageCount = pageCount)
        }
    }

    private val nextDataRegex = Regex("""<script\b[^>]*\bid=["']__NEXT_DATA__["'][^>]*>([\s\S]*?)</script>""")
    private val htmlTileRegex = Regex("""data-ga4-entity-id="(illust|novel)/(\d+)"[^>]*>\s*(<img\b[^>]*>)""")
    private val imgSrcRegex = Regex("""(?:^|\s)src="([^"]+)"""")
    private val imgAltRegex = Regex("""(?:^|\s)alt="([^"]*)"""")

    /** 读取 SSR 缩略图缓存；只给 DOM 已渲染作品补页数，缺失、非对象或损坏时为 null。 */
    private fun parseSsrThumbnail(html: String): JsonObject? {
        val nextData = nextDataRegex.find(html)?.groupValues?.getOrNull(1) ?: return null
        return runCatching {
            JsonParser.parseString(nextData).asJsonObject
                .get("props")?.asJsonObject
                ?.get("pageProps")?.asJsonObject
                ?.prim("serverSerializedPreloadedState")?.let { raw ->
                    JsonParser.parseString(raw).asJsonObject
                        .get("thumbnail")?.asJsonObjectOrNull()
                }
        }.getOrNull()
    }

    private fun JsonObject.thumbnailEntry(kind: String, workId: String): JsonObject? =
        get(kind)?.asJsonObjectOrNull()?.get(workId)?.asJsonObjectOrNull()

    private val altAuthorSuffixRegex = Regex(
        """(?:の(?:イラスト|小説|マンガ|イラストレーション)|的(?:插画|插畫|漫画|漫畫|小说|小說))$""",
    )

    /** 只认锚点里紧接着 img 的已渲染瓦片，避免把某个 tile 的 id 配到后面别的 tile 的图上。 */
    private fun parseHtmlCollectionWorks(html: String): List<CollectionWork> =
        htmlTileRegex.findAll(html).mapNotNull { match ->
            val kind = match.groupValues[1]
            val workId = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
            val imgTag = match.groupValues[3]
            val image = imgSrcRegex.find(imgTag)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val alt = imgAltRegex.find(imgTag)?.groupValues?.getOrNull(1).orEmpty()
            // alt 形如「标题 - 画师名のイラスト」或「标题 - 画师名的插画」。
            val title = alt.substringBefore(" - ").trim()
            val userName = alt.substringAfter(" - ", "").replace(altAuthorSuffixRegex, "").trim()
            CollectionWork(
                id = workId,
                kind = kind,
                title = title,
                userName = userName,
                imageUrl = image,
            )
        }.distinctBy { it.id }.toList()

    private fun JsonElement?.positivePageCount(): Int? {
        val primitive = this?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive ?: return null
        val count = runCatching { primitive.asBigDecimal.intValueExact() }.getOrNull() ?: return null
        return count.takeIf { it > 0 }
    }

    private fun JsonObject.prim(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }

    /** 官方给的推荐标签，用来当「推荐内容」的入口。 */
    suspend fun recommendedTags(): List<String> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("https://www.pixiv.net/ajax/collections/search/recommended_tags")
                .header("User-Agent", UA)
                .header("Referer", "https://www.pixiv.net/")
                .header("Accept-Language", "zh-CN")
                .build()
            val body = AppHttp.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use ""
                response.body?.string().orEmpty()
            }
            if (body.isBlank()) return@runCatching emptyList()
            val root = JsonParser.parseString(body).asJsonObject
            root.getAsJsonObject("body")?.getAsJsonArray("recommendedTags")
                ?.mapNotNull { it.asString }
                .orEmpty()
        }.getOrDefault(emptyList())
    }

    internal fun parse(body: String): List<CollectionItem> {
        val root = JsonParser.parseString(body).asJsonObject
        check(root.get("error")?.asBoolean != true && root.get("body")?.isJsonObject == true)
        val thumbnails = root.getAsJsonObject("body")?.getAsJsonObject("thumbnails")
            ?: return emptyList()
        val array = thumbnails.getAsJsonArray("collection") ?: return emptyList()
        return array.mapNotNull { element ->
            val obj = element.asJsonObjectOrNull() ?: return@mapNotNull null
            val id = obj.str("id") ?: return@mapNotNull null
            CollectionItem(
                id = id,
                title = obj.str("title").orEmpty(),
                userId = obj.str("userId")?.toLongOrNull() ?: 0L,
                userName = obj.str("userName").orEmpty(),
                userAvatar = obj.str("profileImageUrl").orEmpty(),
                // 缩略图端点不带 format 会 400，补上 ?format=png 才给图
                coverUrl = obj.str("thumbnailImageUrl").orEmpty()
                    .let { if (it.contains("/thumbnail")) "$it?format=png" else it },
                tags = obj.getAsJsonArray("tags")?.mapNotNull { it.asStringOrNull() } ?: emptyList(),
                viewCount = obj.get("viewCount")?.takeIf { !it.isJsonNull }?.asInt ?: 0,
                xRestrict = obj.get("xRestrict")?.takeIf { !it.isJsonNull }?.asInt ?: 0,
                publishedAt = obj.str("publishedDateTime").orEmpty(),
            )
        }
    }

    private fun com.google.gson.JsonElement.asJsonObjectOrNull(): JsonObject? =
        if (isJsonObject) asJsonObject else null

    private fun com.google.gson.JsonElement.asStringOrNull(): String? =
        if (isJsonPrimitive) asString else null

    private fun JsonObject.str(key: String): String? =
        get(key)?.takeIf { !it.isJsonNull }?.asString?.takeIf { it.isNotBlank() }
}

/**
 * 下一页追加到已有珍藏册列表：只过滤已在旧列表里的 ID，保留服务端同批里的重复项和原有顺序。
 * 先把旧 ID 收成集合，避免逐条对整份旧列表线性查找。
 */
internal fun appendCollectionPage(
    existing: List<CollectionItem>,
    incoming: List<CollectionItem>,
): List<CollectionItem> {
    val existingIds = existing.mapTo(HashSet(existing.size)) { it.id }
    return existing + incoming.filterNot { it.id in existingIds }
}
