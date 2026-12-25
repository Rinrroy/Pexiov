package com.nexio.pixiv.data

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * FANBOX（pixiv 的粉丝订阅站）原生页面的数据层：公开接口 `api.fanbox.cc`、
 * 纯解析函数（可 JVM 单测）与链接识别。
 */

/** FANBOX 创作者（`creator.get`）。 */
data class FanboxCreator(
    val creatorId: String,
    val name: String,
    val iconUrl: String,
    val description: String,
    val coverImageUrl: String = "",
)

/** FANBOX 投稿（列表项）。 */
data class FanboxPost(
    val id: String,
    val creatorId: String,
    val title: String,
    val coverImageUrl: String,
    val excerpt: String,
    val publishedAt: String,
    val feeRequired: Int,
    val isRestricted: Boolean,
    val tags: List<String>,
    val type: String = "",
    val authorName: String = "",
    val authorIconUrl: String = "",
)

data class FanboxPostPage(
    val items: List<FanboxPost>,
    val nextUrl: String?,
)

/** 投稿正文块：段落 / 标题 / 图片 / 文件 / 外链嵌入。 */
data class FanboxBlock(
    val type: String,
    val text: String = "",
    val imageId: String = "",
    val fileId: String = "",
    val url: String = "",
)

data class FanboxImage(
    val id: String,
    val url: String,
    val width: Int = 0,
    val height: Int = 0,
)

data class FanboxFile(
    val id: String,
    val name: String,
    val size: Long = 0,
    val url: String,
)

data class FanboxPostDetail(
    val id: String,
    val creatorId: String,
    val title: String,
    val coverImageUrl: String,
    val publishedAt: String,
    val updatedAt: String,
    val feeRequired: Int,
    val isRestricted: Boolean,
    val type: String,
    val tags: List<String>,
    val excerpt: String,
    val blocks: List<FanboxBlock>,
    val images: Map<String, FanboxImage>,
    val files: Map<String, FanboxFile>,
    val authorName: String = "",
    val authorIconUrl: String = "",
)

/** FANBOX 接口地址（纯函数）。 */
internal object FanboxUrls {
    const val API_BASE = "https://api.fanbox.cc"
    const val WEB_BASE = "https://www.fanbox.cc"

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    fun creator(creatorId: String): String = "$API_BASE/creator.get?creatorId=${enc(creatorId)}"

    fun posts(creatorId: String, limit: Int = 20): String =
        "$API_BASE/post.listCreator?creatorId=${enc(creatorId)}&limit=$limit"

    /** 翻页游标只接受 api.fanbox.cc 的投稿列表地址，避免把请求带到别处。 */
    fun nextPosts(cur: String?): String? =
        cur?.takeIf { it.startsWith("$API_BASE/post.listCreator?") }

    fun post(postId: String): String = "$API_BASE/post.info?postId=${enc(postId)}"

    fun postWebUrl(postId: String): String = "$WEB_BASE/posts/${enc(postId)}"

    fun creatorWebUrl(creatorId: String): String = "$WEB_BASE/@${enc(creatorId)}"
}

/** FANBOX 链接识别：`fanbox.cc/@creator`、`fanbox.cc/@creator/posts/123`。 */
sealed interface FanboxLink {
    data class Creator(val creatorId: String) : FanboxLink
    data class Post(val creatorId: String, val postId: String) : FanboxLink

    companion object {
        /** 从任意文本 / URL 里认出 FANBOX 链接；不是 FANBOX 返回 null。 */
        fun parse(raw: String?): FanboxLink? {
            if (raw.isNullOrBlank()) return null
            // 用 java.net.URI 而不是 android.net.Uri：纯 JVM 单测里也能跑
            val uri = runCatching { java.net.URI(raw.trim()) }.getOrNull() ?: return null
            val scheme = uri.scheme?.lowercase().orEmpty()
            if (scheme != "https" && scheme != "http") return null
            val host = uri.host?.lowercase().orEmpty()
            val segments = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
            // 旧版子域：xxx.fanbox.cc
            if (host.endsWith(".fanbox.cc")) {
                val sub = host.removeSuffix(".fanbox.cc")
                if (sub.isNotEmpty() && sub != "www" && sub != "api") {
                    val post = segments.getOrNull(1)?.takeIf { segments.getOrNull(0) == "posts" && it.all { c -> c.isDigit() } }
                    return if (post != null) Post(sub, post) else Creator(sub)
                }
            }
            if (host != "fanbox.cc" && host != "www.fanbox.cc") return null
            val at = segments.firstOrNull()?.takeIf { it.startsWith("@") } ?: return null
            val creatorId = at.removePrefix("@").takeIf { it.isNotBlank() } ?: return null
            if (segments.getOrNull(1) == "posts") {
                val postId = segments.getOrNull(2)?.takeIf { it.isNotBlank() && it.all { c -> c.isDigit() } }
                if (postId != null) return Post(creatorId, postId)
            }
            return Creator(creatorId)
        }
    }
}

/** FANBOX 公开接口的解析（只依赖 Gson，可 JVM 单测）。 */
internal object FanboxParsers {

    private fun parseObject(body: String): JsonObject? = runCatching {
        JsonParser.parseString(body).takeIf { it.isJsonObject }?.asJsonObject
    }.getOrNull()

    private fun JsonObject.str(key: String): String =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()

    private fun JsonObject.int(key: String): Int =
        get(key)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asInt }.getOrNull() } ?: 0

    private fun JsonObject.bool(key: String): Boolean =
        get(key)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asBoolean }.getOrNull() } ?: false

    private fun JsonObject.obj(key: String): JsonObject? = get(key)?.takeIf { it.isJsonObject }?.asJsonObject

    private fun JsonObject.arr(key: String): JsonArray? = get(key)?.takeIf { it.isJsonArray }?.asJsonArray

    /** `body` 可能是对象（新版 `{items, nextUrl}`）也可能是数组（旧版列表）。 */
    private fun bodyOf(root: JsonObject): JsonElement? = root.get("body")

    fun parseCreator(body: String): FanboxCreator? {
        val root = parseObject(body) ?: return null
        val b = bodyOf(root)?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val user = b.obj("user")
        val creatorId = b.str("creatorId").ifBlank { user?.str("creatorId").orEmpty() }
        val name = user?.str("name").orEmpty().ifBlank { b.str("name") }
        if (creatorId.isBlank() && name.isBlank()) return null
        return FanboxCreator(
            creatorId = creatorId,
            name = name.ifBlank { creatorId },
            iconUrl = user?.str("iconUrl").orEmpty().ifBlank { b.str("iconUrl") },
            description = b.str("description"),
            coverImageUrl = b.str("coverImageUrl"),
        )
    }

    fun parsePostList(body: String): FanboxPostPage? {
        val root = parseObject(body) ?: return null
        val b = bodyOf(root) ?: return null
        val itemsArr: JsonArray
        var next: String? = null
        when {
            b.isJsonArray -> itemsArr = b.asJsonArray
            b.isJsonObject -> {
                val o = b.asJsonObject
                itemsArr = o.arr("items") ?: return null
                next = o.str("nextUrl").takeIf { it.isNotBlank() }
            }
            else -> return null
        }
        val items = itemsArr.mapNotNull { it.takeIf { e -> e.isJsonObject }?.asJsonObject?.let { o -> parsePost(o) } }
        return FanboxPostPage(items, next)
    }

    private fun parsePost(o: JsonObject): FanboxPost? {
        val id = o.str("id").ifBlank { o.str("postId") }
        if (id.isBlank()) return null
        val user = o.obj("user")
        val tags = o.arr("tags")?.mapNotNull { e ->
            if (e.isJsonPrimitive) e.asString else e.takeIf { it.isJsonObject }?.asJsonObject?.str("name")?.takeIf { it.isNotBlank() }
        }.orEmpty()
        return FanboxPost(
            id = id,
            creatorId = o.str("creatorId").ifBlank { user?.str("creatorId").orEmpty() },
            title = o.str("title").ifBlank { "（无标题）" },
            coverImageUrl = o.str("coverImageUrl"),
            excerpt = o.str("excerpt"),
            publishedAt = o.str("publishedDatetime").ifBlank { o.str("publishedAt") },
            feeRequired = o.int("feeRequired"),
            isRestricted = o.bool("isRestricted"),
            tags = tags,
            type = o.str("type"),
            authorName = user?.str("name").orEmpty(),
            authorIconUrl = user?.str("iconUrl").orEmpty(),
        )
    }

    fun parsePostDetail(body: String): FanboxPostDetail? {
        val root = parseObject(body) ?: return null
        val o = bodyOf(root)?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val id = o.str("id").ifBlank { o.str("postId") }
        if (id.isBlank()) return null
        val user = o.obj("user")
        val postBody = o.obj("body")
        val blocks = ArrayList<FanboxBlock>()
        postBody?.arr("blocks")?.forEach { e ->
            val b = e.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            blocks += FanboxBlock(
                type = b.str("type"),
                text = b.str("text"),
                imageId = b.str("imageId"),
                fileId = b.str("fileId"),
                url = b.str("url"),
            )
        }
        val images = LinkedHashMap<String, FanboxImage>()
        postBody?.obj("imageMap")?.entrySet()?.forEach { (key, value) ->
            val im = value.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val url = im.str("originalUrl").ifBlank { im.str("thumbnailUrl") }
            if (url.isNotBlank()) {
                images[key] = FanboxImage(key, url, im.int("width"), im.int("height"))
            }
        }
        val files = LinkedHashMap<String, FanboxFile>()
        postBody?.obj("fileMap")?.entrySet()?.forEach { (key, value) ->
            val f = value.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val url = f.str("url")
            if (url.isNotBlank()) {
                files[key] = FanboxFile(
                    id = key,
                    name = f.str("name").ifBlank { key },
                    size = f.get("size")?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asLong }.getOrNull() } ?: 0L,
                    url = url,
                )
            }
        }
        val tags = o.arr("tags")?.mapNotNull { e ->
            if (e.isJsonPrimitive) e.asString else e.takeIf { it.isJsonObject }?.asJsonObject?.str("name")?.takeIf { it.isNotBlank() }
        }.orEmpty()
        return FanboxPostDetail(
            id = id,
            creatorId = o.str("creatorId").ifBlank { user?.str("creatorId").orEmpty() },
            title = o.str("title").ifBlank { "（无标题）" },
            coverImageUrl = o.str("coverImageUrl"),
            publishedAt = o.str("publishedDatetime"),
            updatedAt = o.str("updatedDatetime"),
            feeRequired = o.int("feeRequired"),
            isRestricted = o.bool("isRestricted"),
            type = o.str("type"),
            tags = tags,
            excerpt = o.str("excerpt"),
            blocks = blocks,
            images = images,
            files = files,
            authorName = user?.str("name").orEmpty(),
            authorIconUrl = user?.str("iconUrl").orEmpty(),
        )
    }
}

/** FANBOX 失败提示：按失败类型给一句话（纯 JVM 可单测）。 */
internal object FanboxErrors {
    private val httpPattern = Regex("FANBOX HTTP\\s*(\\d{3})")

    fun of(error: Throwable?): String {
        val message = error?.message.orEmpty()
        httpPattern.find(message)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { code ->
            return when {
                code == 403 -> "FANBOX 拦了这次请求喵（HTTP 403），换个代理节点试试？"
                code == 404 -> "FANBOX 上找不到这个内容喵（HTTP 404）"
                code == 429 -> "请求太快被 FANBOX 限流了喵（HTTP 429），歇一会儿再来"
                code in 500..599 -> "FANBOX 那边打喷嚏了喵（HTTP $code），等会儿再试"
                else -> "FANBOX 接口没成功喵（HTTP $code），等会儿再试"
            }
        }
        return when (error) {
            is UnknownHostException -> "找不到 FANBOX 的地址喵…检查下网络或代理？"
            is ConnectException -> "连不上 FANBOX 喵，代理是不是没启动？"
            is SocketTimeoutException -> "等太久啦喵…代理有点慢，换一个试试？"
            is SSLException -> "握手失败喵，这个节点好像不太行"
            is IOException -> "网络出小差喵，检查下代理和网络"
            else -> message.takeIf { it.isNotBlank() } ?: "出了点小状况喵，待会儿再试试"
        }
    }
}

/** FANBOX 公开接口请求（复用 AppHttp 的客户端与统一 UA）。 */
internal object FanboxApi {
    private const val WEB_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private suspend fun get(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", WEB_UA)
            .header("Accept", "application/json")
            .header("Origin", "https://www.fanbox.cc")
            .header("Referer", "https://www.fanbox.cc/")
            .build()
        AppHttp.client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) error("FANBOX HTTP ${response.code}")
            text
        }
    }

    suspend fun creator(creatorId: String): Result<FanboxCreator> = runCatching {
        FanboxParsers.parseCreator(get(FanboxUrls.creator(creatorId)))
            ?: error("找不到这个 FANBOX 创作者喵")
    }

    suspend fun posts(creatorId: String, nextUrl: String? = null): Result<FanboxPostPage> = runCatching {
        val url = FanboxUrls.nextPosts(nextUrl) ?: FanboxUrls.posts(creatorId)
        FanboxParsers.parsePostList(get(url)) ?: error("FANBOX 投稿列表解析失败喵")
    }

    suspend fun post(postId: String): Result<FanboxPostDetail> = runCatching {
        FanboxParsers.parsePostDetail(get(FanboxUrls.post(postId)))
            ?: error("FANBOX 投稿解析失败喵")
    }
}
