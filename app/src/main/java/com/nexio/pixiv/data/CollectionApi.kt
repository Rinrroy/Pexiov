package com.nexio.pixiv.data

import android.net.Uri
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** 珍藏册（pixiv 网页的 collections，一册里可以混放插画、漫画、小说）。 */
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

/**
 * 珍藏册接口。官方只在网页端提供，走 `/ajax/collections/search`（匿名可用）。
 * 详情页没有 JSON 接口，点开交给浏览器。
 */
object CollectionApi {
    private const val BASE = "https://www.pixiv.net/ajax/collections/search"
    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    suspend fun search(word: String, page: Int): List<CollectionItem> = withContext(Dispatchers.IO) {
        runCatching {
            val url = buildString {
                append(BASE)
                append("?page=").append(page.coerceAtLeast(1))
                if (word.isNotBlank()) append("&word=").append(Uri.encode(word))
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
