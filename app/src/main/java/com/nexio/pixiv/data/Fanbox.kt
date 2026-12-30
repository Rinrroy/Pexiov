package com.nexio.pixiv.data

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.net.URLEncoder
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request

/*
 * FANBOX（pixiv 的粉丝订阅站）原生页面的数据层：公开接口 `api.fanbox.cc`、
 * 纯解析函数（可 JVM 单测）与链接识别。接口结构与官网前端（fanbox.cc）一致。
 */

/** FANBOX 创作者（`creator.get` / 推荐列表 / 搜索结果）。 */
data class FanboxCreator(
    val creatorId: String,
    val name: String,
    val iconUrl: String,
    val description: String,
    val coverImageUrl: String = "",
    val category: String = "",
    val hasAdultContent: Boolean = false,
    val isStopped: Boolean = false,
    val profileLinks: List<String> = emptyList(),
)

/** 创作者搜索 / 推荐列表一页。 */
data class FanboxCreatorPage(
    val items: List<FanboxCreator>,
    val count: Int = items.size,
    val nextPage: Int? = null,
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
    val isPinned: Boolean = false,
    val likeCount: Int = 0,
    val commentCount: Int = 0,
    val type: String = "",
    val authorName: String = "",
    val authorIconUrl: String = "",
)

data class FanboxPostRef(
    val id: String,
    val title: String,
    val publishedAt: String = "",
)

data class FanboxPostPage(
    val items: List<FanboxPost>,
    val nextUrl: String? = null,
    val count: Int = 0,
)

/** 投稿正文块：段落 / 标题 / 图片 / 文件 / 外链嵌入。 */
data class FanboxBlock(
    val type: String,
    val text: String = "",
    val imageId: String = "",
    val fileId: String = "",
    val url: String = "",
    val urlEmbedId: String = "",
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

/** 正文里的 url-embed：站内投稿引用（fanbox.post）或外部网页卡片（html.card）。 */
data class FanboxEmbed(
    val type: String,
    val postId: String = "",
    val postTitle: String = "",
    val url: String = "",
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
    val embeds: Map<String, FanboxEmbed> = emptyMap(),
    val isPinned: Boolean = false,
    val likeCount: Int = 0,
    val commentCount: Int = 0,
    val prevPost: FanboxPostRef? = null,
    val nextPost: FanboxPostRef? = null,
    val authorName: String = "",
    val authorIconUrl: String = "",
)

/** FANBOX 方案（`plan.listCreator`）。 */
data class FanboxPlan(
    val id: String,
    val title: String,
    val fee: Int,
    val description: String,
    val coverImageUrl: String = "",
)

/** 创作者推荐标签（`tag.getFeatured`）。 */
data class FanboxTag(
    val tag: String,
    val count: Int = 0,
    val coverImageUrl: String = "",
)

/** 搜索联想 / 标签搜索结果（`tag.search`、`tag.getSuggested`）。 */
data class FanboxTagCount(
    val value: String,
    val count: Int = 0,
)

/** FANBOX 接口地址（纯函数）。 */
internal object FanboxUrls {
    const val API_BASE = "https://api.fanbox.cc"
    const val WEB_BASE = "https://www.fanbox.cc"

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    fun creator(creatorId: String): String = "$API_BASE/creator.get?creatorId=${enc(creatorId)}"

    fun recommendedCreators(limit: Int = 12): String = "$API_BASE/creator.listRecommended?limit=$limit"

    fun officialPosts(limit: Int = 5): String = "$API_BASE/post.getOfficial?limit=$limit"

    fun searchCreators(query: String, page: Int = 1): String =
        "$API_BASE/creator.search?q=${enc(query)}&page=$page"

    /** 按 pixiv 用户 ID 批量查 FANBOX 创作者（`creatorUserIds[]=` 才是官网口径，逗号分隔会 400）。 */
    fun creatorsByIds(userIds: List<Long>): String =
        "$API_BASE/creator.listByIds?" + userIds.joinToString("&") { "creatorUserIds%5B%5D=$it" }

    fun searchTags(query: String): String = "$API_BASE/tag.search?q=${enc(query)}"

    fun featuredTags(creatorId: String): String = "$API_BASE/tag.getFeatured?creatorId=${enc(creatorId)}"

    fun plans(creatorId: String): String = "$API_BASE/plan.listCreator?creatorId=${enc(creatorId)}"

    /** 创作者投稿分页清单（官网同款：先拿 pageUrls，再逐页请求 post.listCreator）。 */
    fun creatorPostPages(creatorId: String, sort: String = "newest"): String =
        "$API_BASE/post.paginateCreator?creatorId=${enc(creatorId)}&sort=$sort"

    fun creatorPosts(creatorId: String, limit: Int = 10, sort: String? = null, withPinned: Boolean = false): String {
        val tail = if (!sort.isNullOrBlank()) "&sort=$sort" else ""
        val pinned = if (withPinned) "&withPinned=true" else ""
        return "$API_BASE/post.listCreator?creatorId=${enc(creatorId)}&limit=$limit$tail$pinned"
    }

    fun taggedPosts(tag: String, limit: Int = 20): String =
        "$API_BASE/post.listTagged?tag=${enc(tag)}&limit=$limit"

    /** 翻页游标只接受 api.fanbox.cc 的投稿列表地址，避免把请求带到别处。 */
    fun nextTagged(cur: String?): String? =
        cur?.takeIf { it.startsWith("$API_BASE/post.listTagged?") }

    fun nextCreatorPage(cur: String?): String? =
        cur?.takeIf { it.startsWith("$API_BASE/post.listCreator?") }

    fun post(postId: String): String = "$API_BASE/post.info?postId=${enc(postId)}"

    fun postWebUrl(postId: String): String = "$WEB_BASE/posts/${enc(postId)}"

    fun creatorWebUrl(creatorId: String): String = "$WEB_BASE/@${enc(creatorId)}"

    fun tagWebUrl(tag: String): String = "$WEB_BASE/tags/${enc(tag)}"

    /** 创作者的方案列表页（网页端加入会员 / 订阅入口）。 */
    fun plansWebUrl(creatorId: String): String = "$WEB_BASE/@${enc(creatorId)}/plans"

    /** 某个方案的加入页（网页端完成登录与支付）。 */
    fun planWebUrl(creatorId: String, planId: String): String = "$WEB_BASE/@${enc(creatorId)}/plans/${enc(planId)}"
}

/** FANBOX 链接识别：`fanbox.cc/@creator`、`/@creator/posts/123`、`/posts/123`、`/tags/xx`、旧子域。 */
sealed interface FanboxLink {
    data class Creator(val creatorId: String) : FanboxLink
    data class Post(val creatorId: String, val postId: String) : FanboxLink
    data class Tag(val tag: String) : FanboxLink
    data class Search(val query: String) : FanboxLink

    companion object {
        private fun digits(s: String?): String? = s?.takeIf { it.isNotBlank() && it.all { c -> c.isDigit() } }

        private fun decode(s: String): String =
            runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)

        private fun queryParam(rawQuery: String?, name: String): String? {
            if (rawQuery.isNullOrBlank()) return null
            return rawQuery.split('&').firstOrNull { it.startsWith("$name=") }
                ?.substringAfter('=')
                ?.let { decode(it) }
        }

        /** 从任意文本 / URL 里认出 FANBOX 链接；不是 FANBOX 返回 null。 */
        fun parse(raw: String?): FanboxLink? {
            if (raw.isNullOrBlank()) return null
            // 用 java.net.URI 而不是 android.net.Uri：纯 JVM 单测里也能跑
            val uri = runCatching { java.net.URI(raw.trim()) }.getOrNull() ?: return null
            val scheme = uri.scheme?.lowercase().orEmpty()
            if (scheme != "https" && scheme != "http") return null
            val host = uri.host?.lowercase().orEmpty()
            val segments = uri.path.orEmpty().split('/').filter { it.isNotEmpty() }
            // 旧版子域：xxx.fanbox.cc（downloads / uploads 等资源子域不是创作者）
            if (host.endsWith(".fanbox.cc")) {
                val sub = host.removeSuffix(".fanbox.cc")
                if (sub.isNotEmpty() && sub !in nonCreatorSubdomains) {
                    val post = if (segments.getOrNull(0) == "posts") digits(segments.getOrNull(1)) else null
                    return if (post != null) Post(sub, post) else Creator(sub)
                }
            }
            if (host != "fanbox.cc" && host != "www.fanbox.cc") return null
            val first = segments.firstOrNull().orEmpty()
            if (first == "posts") {
                val postId = digits(segments.getOrNull(1)) ?: return null
                return Post("", postId)
            }
            if (first == "tags") {
                val tag = decode(segments.getOrNull(1).orEmpty())
                return tag.takeIf { it.isNotBlank() }?.let { Tag(it) }
            }
            if (first == "search") {
                val q = queryParam(uri.rawQuery, "q")
                return q?.takeIf { it.isNotBlank() }?.let { Search(it) }
            }
            val at = segments.firstOrNull()?.takeIf { it.startsWith("@") } ?: return null
            val creatorId = at.removePrefix("@").takeIf { it.isNotBlank() } ?: return null
            when (segments.getOrNull(1)) {
                "posts" -> {
                    val postId = digits(segments.getOrNull(2))
                    if (postId != null) return Post(creatorId, postId)
                }
                // 方案 / 加入会员页要登录支付，不是站内页面：不识别，交回浏览器
                "plans" -> return null
            }
            return Creator(creatorId)
        }

        private val nonCreatorSubdomains = setOf(
            "www",
            "api",
            "downloads",
            "uploads",
            "static",
            "assets",
            "pixiv",
        )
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

    private fun JsonObject.stringList(key: String): List<String> =
        arr(key)?.mapNotNull { e -> e.takeIf { it.isJsonPrimitive }?.asString }?.filter { it.isNotBlank() }.orEmpty()

    private fun JsonObject.tagList(): List<String> =
        arr("tags")?.mapNotNull { e ->
            if (e.isJsonPrimitive) {
                e.asString
            } else {
                e.takeIf { it.isJsonObject }?.asJsonObject?.str("name")?.takeIf { it.isNotBlank() }
            }
        }.orEmpty()

    /** `body` 是 `{...}` 时的内层对象。 */
    private fun bodyObject(root: JsonObject): JsonObject? = root.obj("body")

    private fun parseCreator(o: JsonObject): FanboxCreator? {
        val user = o.obj("user")
        val creatorId = o.str("creatorId").ifBlank { user?.str("creatorId").orEmpty() }
        val name = user?.str("name").orEmpty().ifBlank { o.str("name") }
        if (creatorId.isBlank() && name.isBlank()) return null
        return FanboxCreator(
            creatorId = creatorId,
            name = name.ifBlank { creatorId },
            iconUrl = user?.str("iconUrl").orEmpty().ifBlank { o.str("iconUrl") },
            description = o.str("description"),
            coverImageUrl = o.str("coverImageUrl"),
            category = o.str("category"),
            hasAdultContent = o.bool("hasAdultContent"),
            isStopped = o.bool("isStopped"),
            profileLinks = o.stringList("profileLinks"),
        )
    }

    fun parseCreator(body: String): FanboxCreator? {
        val root = parseObject(body) ?: return null
        val b = bodyObject(root) ?: return null
        return parseCreator(b)
    }

    /** `creator.listRecommended` / `creator.search` / `creator.listFollowing`：`body.creators[]`。 */
    private fun parseCreators(body: String): FanboxCreatorPage? {
        val root = parseObject(body) ?: return null
        val b = bodyObject(root) ?: return null
        val arr = b.arr("creators") ?: return null
        val items = arr.mapNotNull { e -> e.takeIf { it.isJsonObject }?.asJsonObject?.let { parseCreator(it) } }
        val count = b.int("count").takeIf { it > 0 } ?: items.size
        val next = b.int("nextPage").takeIf { it > 0 }
        return FanboxCreatorPage(items, count, next)
    }

    fun parseCreatorSearch(body: String): FanboxCreatorPage? = parseCreators(body)

    /** `creator.listByIds`：`body` 直接是创作者数组（兼容 `{creators:[]}`）。 */
    fun parseCreatorsByIds(body: String): List<FanboxCreator> {
        val root = parseObject(body) ?: return emptyList()
        val raw = root.get("body") ?: return emptyList()
        val arr = when {
            raw.isJsonArray -> raw.asJsonArray
            raw.isJsonObject -> raw.asJsonObject.arr("creators") ?: return emptyList()
            else -> return emptyList()
        }
        return arr.mapNotNull { e -> e.takeIf { it.isJsonObject }?.asJsonObject?.let { parseCreator(it) } }
    }

    fun parseRecommendedCreators(body: String): List<FanboxCreator> = parseCreators(body)?.items.orEmpty()

    /** `tag.getFeatured`：`body.featuredTags[]`。 */
    fun parseFeaturedTags(body: String): List<FanboxTag> {
        val root = parseObject(body) ?: return emptyList()
        val arr = bodyObject(root)?.arr("featuredTags") ?: return emptyList()
        return arr.mapNotNull { e ->
            val o = e.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val tag = o.str("tag").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            FanboxTag(tag = tag, count = o.int("count"), coverImageUrl = o.str("coverImageUrl"))
        }
    }

    /** `tag.search` / `tag.getSuggested`：`body` 直接是 `[{value,count}]`。 */
    fun parseTagCounts(body: String): List<FanboxTagCount> {
        val root = parseObject(body) ?: return emptyList()
        val arr = root.arr("body") ?: return emptyList()
        return arr.mapNotNull { e ->
            val o = e.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val value = o.str("value").ifBlank { o.str("tag") }.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            FanboxTagCount(value = value, count = o.int("count"))
        }
    }

    /** `plan.listCreator`：`body.plans[]`。 */
    fun parsePlans(body: String): List<FanboxPlan> {
        val root = parseObject(body) ?: return emptyList()
        val arr = bodyObject(root)?.arr("plans") ?: return emptyList()
        return arr.mapNotNull { e ->
            val o = e.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val id = o.str("id").ifBlank { o.str("planId") }.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            FanboxPlan(
                id = id,
                title = o.str("title").ifBlank { t(R.string.plan, id) },
                fee = o.int("fee"),
                description = o.str("description"),
                coverImageUrl = o.str("coverImageUrl"),
            )
        }
    }

    /** `post.paginateCreator`：`body.pageUrls[]`（只保留 post.listCreator 的自家地址）。 */
    fun parseCreatorPostPages(body: String): List<String> {
        val root = parseObject(body) ?: return emptyList()
        val arr = bodyObject(root)?.arr("pageUrls") ?: return emptyList()
        return arr.mapNotNull { e -> e.takeIf { it.isJsonPrimitive }?.asString?.let { FanboxUrls.nextCreatorPage(it) } }
    }

    private fun parsePost(o: JsonObject): FanboxPost? {
        val id = o.str("id").ifBlank { o.str("postId") }
        if (id.isBlank()) return null
        val user = o.obj("user")
        val cover = o.obj("cover")?.str("url").orEmpty().ifBlank { o.str("coverImageUrl") }
        return FanboxPost(
            id = id,
            creatorId = o.str("creatorId").ifBlank { user?.str("creatorId").orEmpty() },
            title = o.str("title").ifBlank { t(R.string.untitled) },
            coverImageUrl = cover,
            excerpt = o.str("excerpt"),
            publishedAt = o.str("publishedDatetime").ifBlank { o.str("publishedAt") },
            feeRequired = o.int("feeRequired"),
            isRestricted = o.bool("isRestricted"),
            tags = o.tagList(),
            isPinned = o.bool("isPinned"),
            likeCount = o.int("likeCount"),
            commentCount = o.int("commentCount"),
            type = o.str("type"),
            authorName = user?.str("name").orEmpty(),
            authorIconUrl = user?.str("iconUrl").orEmpty(),
        )
    }

    /**
     * 投稿列表：`post.listCreator` 是 `body.posts[]`，`post.listTagged` 是 `body.items[]`，
     * `post.getOfficial` 是 `body.posts[]`；旧版测试数据里的 `body.items` 与 `body[]` 也兼容。
     */
    fun parsePostList(body: String): FanboxPostPage? {
        val root = parseObject(body) ?: return null
        val b = root.get("body") ?: return null
        val itemsArr: JsonArray
        var next: String? = null
        var count = 0
        when {
            b.isJsonArray -> itemsArr = b.asJsonArray
            b.isJsonObject -> {
                val o = b.asJsonObject
                itemsArr = o.arr("posts") ?: o.arr("items") ?: return null
                next = o.str("nextUrl").takeIf { it.isNotBlank() }
                count = o.int("count")
            }
            else -> return null
        }
        val items = itemsArr.mapNotNull { e -> e.takeIf { it.isJsonObject }?.asJsonObject?.let { parsePost(it) } }
        return FanboxPostPage(items = items, nextUrl = next, count = count.takeIf { it > 0 } ?: items.size)
    }

    private fun parsePostRef(o: JsonObject?): FanboxPostRef? {
        if (o == null) return null
        val id = o.str("id").takeIf { it.isNotBlank() } ?: return null
        return FanboxPostRef(id = id, title = o.str("title"), publishedAt = o.str("publishedDatetime"))
    }

    fun parsePostDetail(body: String): FanboxPostDetail? {
        val root = parseObject(body) ?: return null
        val raw = bodyObject(root) ?: return null
        // post.info 的正文包在 body.post 里；也兼容直接给投稿对象的数据
        val o = raw.obj("post") ?: raw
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
                urlEmbedId = b.str("urlEmbedId"),
            )
        }
        val images = LinkedHashMap<String, FanboxImage>()
        postBody?.obj("imageMap")?.entrySet()?.forEach { (key, value) ->
            val im = value.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val url = im.str("originalUrl").ifBlank { im.str("thumbnailUrl").ifBlank { im.str("url") } }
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
        val embeds = LinkedHashMap<String, FanboxEmbed>()
        postBody?.obj("urlEmbedMap")?.entrySet()?.forEach { (key, value) ->
            val e = value.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            embeds[key] = parseEmbed(e)
        }
        postBody?.obj("embedMap")?.entrySet()?.forEach { (key, value) ->
            val e = value.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            if (key !in embeds) embeds[key] = parseEmbed(e)
        }
        return FanboxPostDetail(
            id = id,
            creatorId = o.str("creatorId").ifBlank { user?.str("creatorId").orEmpty() },
            title = o.str("title").ifBlank { t(R.string.untitled) },
            coverImageUrl = o.str("coverImageUrl").ifBlank { o.obj("cover")?.str("url").orEmpty() },
            publishedAt = o.str("publishedDatetime"),
            updatedAt = o.str("updatedDatetime"),
            feeRequired = o.int("feeRequired"),
            isRestricted = o.bool("isRestricted"),
            type = o.str("type"),
            tags = o.tagList(),
            excerpt = o.str("excerpt"),
            blocks = blocks,
            images = images,
            files = files,
            embeds = embeds,
            isPinned = o.bool("isPinned"),
            likeCount = o.int("likeCount"),
            commentCount = o.int("commentCount"),
            prevPost = parsePostRef(o.obj("prevPost")),
            nextPost = parsePostRef(o.obj("nextPost")),
            authorName = user?.str("name").orEmpty(),
            authorIconUrl = user?.str("iconUrl").orEmpty(),
        )
    }

    private fun parseEmbed(o: JsonObject): FanboxEmbed {
        val type = o.str("type")
        val postInfo = o.obj("postInfo")
        val html = o.str("html")
        var url = ""
        if (html.isNotBlank()) {
            val href = Regex("href=\"([^\"]+)\"").find(html)?.groupValues?.getOrNull(1)
            val src = Regex("src=\"([^\"]+)\"").find(html)?.groupValues?.getOrNull(1)
            url = (href ?: src).orEmpty().replace("&amp;", "&")
        }
        return FanboxEmbed(
            type = type,
            postId = postInfo?.str("id").orEmpty(),
            postTitle = postInfo?.str("title").orEmpty(),
            url = url,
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
                code == 403 -> t(R.string.fanbox_blocked_request_http_403)
                code == 404 -> t(R.string.fanbox_not_found)
                code == 429 -> t(R.string.fanbox_rate_limited_request_http)
                code in 500..599 -> t(R.string.fanbox_hiccuped_http_try_again, code)
                code == 400 -> t(R.string.couldnt_find_that_fanbox_http)
                else -> t(R.string.fanbox_request_failed, code)
            }
        }
        return when (error) {
            is UnknownHostException -> t(R.string.cant_reach_fanbox_check_network)
            is ConnectException -> t(R.string.fanbox_connect_error)
            is SocketTimeoutException -> t(R.string.connection_timed_out_try_another)
            is SSLException -> t(R.string.proxy_handshake_error)
            is IOException -> t(R.string.proxy_connection_error)
            else -> message.takeIf { it.isNotBlank() } ?: t(R.string.something_went_wrong_try_again)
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
            ?: error(t(R.string.fanbox_creator_not_found))
    }

    suspend fun recommendedCreators(limit: Int = 12): Result<List<FanboxCreator>> = runCatching {
        FanboxParsers.parseRecommendedCreators(get(FanboxUrls.recommendedCreators(limit)))
    }

    suspend fun officialPosts(limit: Int = 5): Result<List<FanboxPost>> = runCatching {
        FanboxParsers.parsePostList(get(FanboxUrls.officialPosts(limit)))?.items.orEmpty()
    }

    suspend fun searchCreators(query: String, page: Int = 1): Result<FanboxCreatorPage> = runCatching {
        FanboxParsers.parseCreatorSearch(get(FanboxUrls.searchCreators(query, page)))
            ?: error(t(R.string.fanbox_creator_parse_error))
    }

    suspend fun creatorsByIds(userIds: List<Long>): Result<List<FanboxCreator>> = runCatching {
        if (userIds.isEmpty()) emptyList()
        else FanboxParsers.parseCreatorsByIds(get(FanboxUrls.creatorsByIds(userIds)))
    }

    suspend fun searchTags(query: String): Result<List<FanboxTagCount>> = runCatching {
        FanboxParsers.parseTagCounts(get(FanboxUrls.searchTags(query)))
    }

    suspend fun featuredTags(creatorId: String): Result<List<FanboxTag>> = runCatching {
        FanboxParsers.parseFeaturedTags(get(FanboxUrls.featuredTags(creatorId)))
    }

    suspend fun plans(creatorId: String): Result<List<FanboxPlan>> = runCatching {
        FanboxParsers.parsePlans(get(FanboxUrls.plans(creatorId)))
    }

    suspend fun creatorPostPages(creatorId: String, sort: String = "newest"): Result<List<String>> = runCatching {
        FanboxParsers.parseCreatorPostPages(get(FanboxUrls.creatorPostPages(creatorId, sort)))
    }

    suspend fun creatorPosts(
        creatorId: String,
        limit: Int = 10,
        sort: String? = null,
        withPinned: Boolean = false,
    ): Result<FanboxPostPage> =
        runCatching {
            FanboxParsers.parsePostList(get(FanboxUrls.creatorPosts(creatorId, limit, sort, withPinned)))
                ?: error(t(R.string.couldnt_parse_fanbox_post_list))
        }

    suspend fun postsByUrl(url: String): Result<FanboxPostPage> = runCatching {
        val safe = FanboxUrls.nextCreatorPage(url) ?: error(t(R.string.couldnt_parse_fanbox_post_list))
        FanboxParsers.parsePostList(get(safe)) ?: error(t(R.string.couldnt_parse_fanbox_post_list))
    }

    suspend fun taggedPosts(tag: String): Result<FanboxPostPage> = runCatching {
        FanboxParsers.parsePostList(get(FanboxUrls.taggedPosts(tag))) ?: error(t(R.string.couldnt_parse_fanbox_post_list))
    }

    suspend fun taggedNext(nextUrl: String): Result<FanboxPostPage> = runCatching {
        val safe = FanboxUrls.nextTagged(nextUrl) ?: error(t(R.string.couldnt_parse_fanbox_post_list))
        FanboxParsers.parsePostList(get(safe)) ?: error(t(R.string.couldnt_parse_fanbox_post_list))
    }

    suspend fun post(postId: String): Result<FanboxPostDetail> = runCatching {
        FanboxParsers.parsePostDetail(get(FanboxUrls.post(postId)))
            ?: error(t(R.string.couldnt_parse_fanbox_post))
    }
}

/**
 * FANBOX「关注」数据：pixiv 的关注（公开 + 私密）→ 用 `creator.listByIds` 查出开了 FANBOX 的作者，
 * 再拉每位作者最新投稿合成关注流。官网的站内关注接口要 FANBOX 登录态（匿名 401），这里按 pixiv 关注来算。
 * 结果内存缓存 10 分钟（登录账号变了自动失效）。
 */
internal object FanboxFollowing {
    private const val CACHE_MS = 10 * 60_000L
    private var creatorOwner = -1L
    private var creatorAt = 0L
    private var creatorCache: List<FanboxCreator> = emptyList()
    private var feedOwner = -1L
    private var feedAt = 0L
    private var feedCache: List<FanboxPost> = emptyList()

    suspend fun creators(force: Boolean = false): List<FanboxCreator> = withContext(Dispatchers.IO) {
        val uid = AuthManager.userId
        if (!AuthManager.isLoggedIn || uid <= 0L) return@withContext emptyList()
        val now = System.currentTimeMillis()
        if (!force && creatorOwner == uid && now - creatorAt < CACHE_MS) return@withContext creatorCache
        val repository = PixivRepository()
        val ids = LinkedHashSet<Long>()
        for (visibility in listOf(FollowVisibility.PUBLIC, FollowVisibility.PRIVATE)) {
            var offset: Int? = 0
            var pages = 0
            while (offset != null && pages < 4) {
                val page = repository.following(uid, visibility, offset)
                page.authors.forEach { ids.add(it.user.userId) }
                offset = page.nextOffset
                pages += 1
            }
        }
        val found = LinkedHashMap<String, FanboxCreator>()
        ids.toList().chunked(50).forEach { chunk ->
            FanboxApi.creatorsByIds(chunk).getOrThrow().forEach { c -> found.putIfAbsent(c.creatorId, c) }
        }
        val list = found.values.toList()
        creatorCache = list
        creatorOwner = uid
        creatorAt = now
        // 关注的作者变了，关注流也作废
        if (feedOwner != uid || feedCache.isEmpty()) {
            feedCache = emptyList()
            feedAt = 0L
        }
        list
    }

    /** 关注作者的最新投稿（每位取最新 4 条，按发布时间倒序）。 */
    // 关注流按 id 保留首次出现，按发布时间倒序；每条的发布时间只解析一次。
    internal fun sortFeed(posts: List<FanboxPost>): List<FanboxPost> = posts
        .distinctBy { it.id }
        .map { post ->
            val published = runCatching {
                java.time.OffsetDateTime.parse(post.publishedAt).toInstant().toEpochMilli()
            }.getOrDefault(0L)
            post to published
        }
        .sortedByDescending { it.second }
        .map { it.first }

    suspend fun feed(force: Boolean = false): List<FanboxPost> = withContext(Dispatchers.IO) {
        val uid = AuthManager.userId
        if (!AuthManager.isLoggedIn || uid <= 0L) return@withContext emptyList()
        val now = System.currentTimeMillis()
        if (!force && feedOwner == uid && now - feedAt < CACHE_MS) return@withContext feedCache
        val people = creators(force)
        val out = ArrayList<FanboxPost>()
        people.chunked(4).forEach { chunk ->
            val pages = coroutineScope {
                chunk.map { c ->
                    async {
                        runCatching { FanboxApi.creatorPosts(c.creatorId, limit = 4, sort = "newest").getOrNull()?.items }
                            .getOrNull().orEmpty()
                    }
                }.awaitAll()
            }
            pages.forEach { out.addAll(it) }
        }
        val sorted = sortFeed(out)
        feedCache = sorted
        feedOwner = uid
        feedAt = now
        sorted
    }

    fun invalidate() {
        creatorOwner = -1L
        feedOwner = -1L
        creatorAt = 0L
        feedAt = 0L
    }
}
