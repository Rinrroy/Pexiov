package com.nexio.pixiv.data

import android.net.Uri
import androidx.compose.runtime.Immutable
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
        runCatching {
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
                if (!response.isSuccessful) return@use ""
                response.body?.string().orEmpty()
            }
            parse(body)
        }.getOrDefault(emptyList())
    }

    private val tileRegex = Regex(
        """data-ga4-entity-id="(illust|novel)/(\d+)".*?<img src="([^"]+)" alt="([^"]*)"""",
        RegexOption.DOT_MATCHES_ALL,
    )

    /** 一册里的作品：详情页是服务端渲染的瓦片，直接抓 id / 图 / alt。 */
    suspend fun detail(id: String): List<CollectionWork> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("https://www.pixiv.net/collections/$id")
                .header("User-Agent", UA)
                .header("Referer", "https://www.pixiv.net/")
                .header("Accept-Language", "zh-CN")
                .build()
            val html = AppHttp.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use ""
                response.body?.string().orEmpty()
            }
            tileRegex.findAll(html).mapNotNull { match ->
                val kind = match.groupValues[1]
                val workId = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
                val image = match.groupValues[3]
                val alt = match.groupValues[4]
                // alt 形如「标题 - 画师名のイラスト」
                val title = alt.substringBefore(" - ").trim()
                val userName = alt.substringAfter(" - ", "").substringBefore("の").trim()
                CollectionWork(
                    id = workId,
                    kind = kind,
                    title = title,
                    userName = userName,
                    imageUrl = image,
                )
            }.distinctBy { it.id }.toList()
        }.getOrDefault(emptyList())
    }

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

    private fun parse(body: String): List<CollectionItem> {
        if (body.isBlank()) return emptyList()
        val root = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull()
            ?: return emptyList()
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
