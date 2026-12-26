package com.nexio.pixiv.data

import com.google.gson.annotations.SerializedName
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request

/**
 * PixShaft 返回的一条作品（一眼沦陷榜、壁纸榜、单图 / 多图榜共用）。
 *
 * 字段全部可空：Gson 走反射赋值，缺字段时不会走 Kotlin 默认值。
 */
internal data class PixShaftWork(
    val rank: Int? = null,
    @SerializedName("work_id") val workId: Long? = null,
    val type: String? = null,
    val title: String? = null,
    val url: String? = null,
    @SerializedName("original_url") val originalUrl: String? = null,
    @SerializedName("page_count") val pageCount: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    @SerializedName("artist_id") val artistId: Long? = null,
    @SerializedName("artist_name") val artistName: String? = null,
    @SerializedName("bookmark_count") val bookmarkCount: Int? = null,
    @SerializedName("view_count") val viewCount: Int? = null,
    @SerializedName("is_ai") val isAi: Boolean? = null,
    @SerializedName("created_at") val createdAt: String? = null,
) {
    /** 转成 App 内通用的 [Illust]；[position] 是列表里的名次（1 起）。 */
    fun toIllust(position: Int): Illust = Illust(
        rank = position,
        id = workId ?: 0L,
        title = title.orEmpty(),
        userName = artistName.orEmpty(),
        userId = artistId ?: 0L,
        tags = emptyList(),
        width = width ?: 0,
        height = height ?: 0,
        viewCount = viewCount ?: 0,
        thumbUrl = url?.takeIf { it.isNotBlank() } ?: originalUrl.orEmpty(),
        bookmarkCount = bookmarkCount ?: 0,
        type = if (type == "manga") 1 else 0,
        pageCount = (pageCount ?: 1).coerceAtLeast(1),
        createDate = createdAt.orEmpty(),
        aiType = when (isAi) {
            true -> 2
            false -> 1
            null -> 0
        },
    )
}

/** PixShaft 作品榜单的一页结果。 */
internal data class PixShaftFeed(
    val items: List<PixShaftWork>? = null,
    @SerializedName("next_cursor") val nextCursor: String? = null,
    @SerializedName("has_more") val hasMore: Boolean? = null,
    /** 后台还在生成数据。 */
    val pending: Boolean? = null,
    /** 结果尚不完整，稍后重试。 */
    val incomplete: Boolean? = null,
) {
    val works: List<PixShaftWork> get() = items.orEmpty()
    val more: Boolean get() = hasMore == true
    val generating: Boolean get() = pending == true || incomplete == true
}

/** 题材画师条目：画师 + 最多三件代表作。 */
internal data class PixShaftArtist(
    @SerializedName("artist_id") val artistId: Long? = null,
    @SerializedName("artist_name") val artistName: String? = null,
    val works: List<PixShaftWork>? = null,
    /** 接口不给头像：进搜索结果前由 PixivRepository.userAvatar 补齐（补不到就留空走首字兜底）。 */
    val avatarUrl: String? = null,
) {
    val id: Long get() = artistId ?: 0L
    val name: String get() = artistName.orEmpty()
    val samples: List<PixShaftWork> get() = works.orEmpty()
    val avatar: String get() = avatarUrl.orEmpty()
}

/** 题材代表画师接口的结果。 */
internal data class PixShaftArtists(
    val items: List<PixShaftArtist>? = null,
    val pending: Boolean? = null,
    val incomplete: Boolean? = null,
) {
    val artists: List<PixShaftArtist> get() = items.orEmpty()
    val generating: Boolean get() = pending == true || incomplete == true
}

/** 无废片实力画师榜的一条：画师 + 收藏统计。 */
internal data class PixShaftArtistRank(
    val rank: Int? = null,
    @SerializedName("artist_id") val artistId: Long? = null,
    @SerializedName("artist_name") val artistName: String? = null,
    @SerializedName("work_count") val workCount: Int? = null,
    @SerializedName("p50_bookmarks") val p50Bookmarks: Int? = null,
    @SerializedName("p25_bookmarks") val p25Bookmarks: Int? = null,
    @SerializedName("hit_rate") val hitRate: Double? = null,
    @SerializedName("consistency_score") val consistencyScore: Double? = null,
)

/** 无废片实力画师榜的一页结果。 */
internal data class PixShaftArtistRankFeed(
    val items: List<PixShaftArtistRank>? = null,
    @SerializedName("next_cursor") val nextCursor: String? = null,
    @SerializedName("has_more") val hasMore: Boolean? = null,
) {
    val artists: List<PixShaftArtistRank> get() = items.orEmpty()
    val more: Boolean get() = hasMore == true
}

/** 把用户输入的标签串拆成一个个标签：空格 / 逗号分隔，去掉开头的 #，去重，最多 12 个。 */
internal object PixShaftTags {
    private val SEPARATORS = Regex("[\\s,，、]+")

    fun parse(input: String): List<String> =
        input.split(SEPARATORS)
            .map { it.trim().trimStart('#', '＃').trim() }
            .filter { it.isNotEmpty() }
            .map { it.take(PixShaftApi.MAX_TAG_LENGTH) }
            .distinct()
            .take(PixShaftApi.MAX_TAGS)
}

/**
 * PixShaft 数据接口（open.pixshaft.com）客户端。
 *
 * 直连 open.pixshaft.com：[PixShaftToken] 换 client_credentials 令牌并缓存，
 * 401 强制刷新重试一次；不再经 VPS 中转。
 */
internal object PixShaftApi {
    /** 榜单每页最多 20 条。 */
    const val PAGE_SIZE = 20

    /** 题材画师一次最多 15 位，取 12 位刚好一屏多一点。 */
    const val ARTIST_LIMIT = 12

    const val MAX_TAGS = 12
    const val MAX_TAG_LENGTH = 64

    /** 一眼沦陷榜地址；[scope] 为 all（全部）或 gem（小众佳作）。 */
    fun conversionUrl(scope: String = "all", cursor: String? = null, limit: Int = PAGE_SIZE): String =
        url(
            "v1/rankings/conversion-works",
            "scope" to scope,
            "limit" to limit.toString(),
            "cursor" to cursor,
        )

    /** 无废片实力画师榜地址；[sort] 为 p50（中位数）/ hit_rate（达标率）/ p25（下四分位数）。 */
    fun consistentArtistsUrl(
        sort: String = "p50",
        type: String = "illust",
        minWorks: String = "20",
        cursor: String? = null,
    ): String =
        url(
            "v1/rankings/consistent-artists",
            "type" to type,
            "sort" to sort,
            "min_works" to minWorks,
            "limit" to PAGE_SIZE.toString(),
            "cursor" to cursor,
        )

    /** 壁纸榜地址；[screen] 为 phone（手机）或 desktop（桌面）。 */
    fun wallpapersUrl(screen: String = "phone", cursor: String? = null): String =
        url(
            "v1/rankings/wallpapers",
            "screen" to screen,
            "limit" to PAGE_SIZE.toString(),
            "cursor" to cursor,
        )

    /** 单图作品榜地址；[scope] 为 all / original / recent（近 180 天）。 */
    fun singleWorksUrl(scope: String = "all", cursor: String? = null): String =
        url(
            "v1/rankings/single-works",
            "scope" to scope,
            "limit" to PAGE_SIZE.toString(),
            "cursor" to cursor,
        )

    /** 多图作品榜地址；[tier] 为 8p / 15p / story。 */
    fun galleryWorksUrl(tier: String = "8p", cursor: String? = null): String =
        url(
            "v1/rankings/gallery-works",
            "tier" to tier,
            "limit" to PAGE_SIZE.toString(),
            "cursor" to cursor,
        )

    /** 题材代表画师地址。 */
    fun topicAuthorsUrl(tag: String, limit: Int = ARTIST_LIMIT): String =
        url("v1/corpus/topic-authors", "tag" to tag, "limit" to limit.toString())

    private fun url(path: String, vararg params: Pair<String, String?>): String {
        val builder = PixShaftRelay.dataUrl(path).toHttpUrl().newBuilder()
        params.forEach { (key, value) -> if (!value.isNullOrBlank()) builder.addQueryParameter(key, value) }
        return builder.build().toString()
    }

    suspend fun conversionWorks(scope: String = "all", cursor: String? = null): PixShaftFeed =
        withContext(Dispatchers.Default) { PixShaftParsers.parseFeed(request(conversionUrl(scope, cursor))) }

    suspend fun consistentArtists(
        sort: String = "p50",
        type: String = "illust",
        minWorks: String = "20",
        cursor: String? = null,
    ): PixShaftArtistRankFeed =
        withContext(Dispatchers.Default) {
            PixShaftParsers.parseArtistRanks(request(consistentArtistsUrl(sort, type, minWorks, cursor)))
        }

    suspend fun wallpapers(screen: String = "phone", cursor: String? = null): PixShaftFeed =
        withContext(Dispatchers.Default) { PixShaftParsers.parseFeed(request(wallpapersUrl(screen, cursor))) }

    suspend fun singleWorks(scope: String = "all", cursor: String? = null): PixShaftFeed =
        withContext(Dispatchers.Default) { PixShaftParsers.parseFeed(request(singleWorksUrl(scope, cursor))) }

    suspend fun galleryWorks(tier: String = "8p", cursor: String? = null): PixShaftFeed =
        withContext(Dispatchers.Default) { PixShaftParsers.parseFeed(request(galleryWorksUrl(tier, cursor))) }

    suspend fun topicAuthors(tag: String): PixShaftArtists =
        withContext(Dispatchers.Default) { PixShaftParsers.parseArtists(request(topicAuthorsUrl(tag))) }

    /** 短时缓存（60 秒、最多 64 条）：切筛选来回看同一榜单不再重复打上游。 */
    private val cache = object : LinkedHashMap<String, Pair<Long, String>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, String>>?): Boolean =
            size > 64
    }
    private val cacheLock = Any()
    private const val CACHE_TTL_MS = 60_000L

    private fun cacheGet(url: String): String? = synchronized(cacheLock) {
        val hit = cache[url] ?: return null
        if (System.currentTimeMillis() - hit.first > CACHE_TTL_MS) {
            cache.remove(url)
            return null
        }
        hit.second
    }

    private fun cachePut(url: String, text: String) = synchronized(cacheLock) {
        cache[url] = System.currentTimeMillis() to text
    }

    private suspend fun request(url: String): String = withContext(Dispatchers.IO) {
        cacheGet(url)?.let { return@withContext it }
        var retried = false
        while (true) {
            val token = PixShaftToken.get(force = retried)
            val builder = Request.Builder().url(url).header("Accept", "application/json")
            if (token != null) builder.header("Authorization", "Bearer $token")
            val result: String? = AppHttp.base.newCall(builder.build()).execute().use { response ->
                val text = response.body?.string().orEmpty()
                when {
                    response.code == 401 && !retried -> null
                    !response.isSuccessful -> throw IOException("PixShaft HTTP ${response.code}")
                    else -> text
                }
            }
            if (result != null) {
                cachePut(url, result)
                return@withContext result
            }
            retried = true
        }
        @Suppress("UNREACHABLE_CODE")
        ""
    }
}

/** 独立出来的纯解析函数，方便单测直接喂 JSON。 */
internal object PixShaftParsers {
    fun parseFeed(json: String): PixShaftFeed = runCatching {
        AppJson.gson.fromJson(json, PixShaftFeed::class.java)
    }.getOrNull() ?: PixShaftFeed()

    fun parseArtists(json: String): PixShaftArtists = runCatching {
        AppJson.gson.fromJson(json, PixShaftArtists::class.java)
    }.getOrNull() ?: PixShaftArtists()

    fun parseArtistRanks(json: String): PixShaftArtistRankFeed = runCatching {
        AppJson.gson.fromJson(json, PixShaftArtistRankFeed::class.java)
    }.getOrNull() ?: PixShaftArtistRankFeed()
}
