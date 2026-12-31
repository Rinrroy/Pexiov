package com.nexio.pixiv.data

import android.webkit.CookieManager
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request

/** pixiv 云端追更列表里的一部系列（小说或漫画，`watchedSeriesIds` 加上系列详情）。 */
internal data class WatchSeries(
    val ref: SeriesRef,
    val latest: SeriesLatest? = null,
    val authorId: Long = 0L,
)

/** 云端追更列表的一页：系列 id、总数和最大页码。 */
internal data class WatchPage(
    val ids: List<Long>,
    val total: Int,
    val maxPage: Int,
)

/** 需要先在应用内用网页登录过（WebView CookieManager 里要有 pixiv 的 Cookie）才能读云端追更。 */
internal class WatchWebLoginError(message: String? = null) : Exception(message)

/**
 * 分别拉取小说与漫画追更 id；一侧业务失败时保留另一侧已成功的数据。
 * 取消和网页登录失效继续向上传播，两侧都失败才让列表加载整体失败。
 */
internal suspend fun loadWatchRefs(
    fetchNovels: suspend () -> List<Long>,
    fetchManga: suspend () -> List<Long>,
): List<SeriesRef> {
    var firstFailure: Exception? = null
    val novels = try {
        fetchNovels()
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (login: WatchWebLoginError) {
        throw login
    } catch (error: Exception) {
        firstFailure = error
        null
    }
    val manga = try {
        fetchManga()
    } catch (cancel: CancellationException) {
        throw cancel
    } catch (login: WatchWebLoginError) {
        throw login
    } catch (error: Exception) {
        if (firstFailure == null) firstFailure = error
        null
    }
    if (novels == null && manga == null) {
        throw firstFailure ?: IllegalStateException("watchlist unavailable")
    }
    return WatchlistApi.watchRefs(novels.orEmpty(), manga.orEmpty())
}

/** 按页收集漫画追更 id；总数、末页或实际拿到的 id 对不上时整体失败，不返回半份列表。 */
internal suspend fun collectMangaWatchlist(fetchPage: suspend (Int) -> WatchPage): List<Long> {
    val ids = LinkedHashSet<Long>()
    var page = 1
    var expectedTotal = -1
    while (true) {
        currentCoroutineContext().ensureActive()
        val result = fetchPage(page)
        check(result.total >= 0) { "invalid watchlist total" }
        if (page == 1) expectedTotal = result.total
        check(result.total == expectedTotal) { "watchlist changed during paging" }
        ids += result.ids
        check(ids.size <= expectedTotal) { "watchlist returned too many ids" }
        page = WatchlistApi.nextMangaPage(page, result) ?: break
    }
    check(ids.size == expectedTotal) { "incomplete manga watchlist" }
    return ids.toList()
}

/**
 * pixiv 云端「追更列表」（小说系列 / 漫画系列）。
 *
 * 官方 App 的追更数据只对网页端接口开放，需要 WebView 里 pixiv 网页版的登录 Cookie：
 * - 小说：`/ajax/top/novel/watchlist?mode=all` 返回全部 `body.page.watchedSeriesIds`；
 * - 漫画：`/ajax/watch_list/manga?p=1` 起分页返回 `body.page.{watchedSeriesIds,total,maxPage}`。
 * 系列标题与最新篇再走 app-api 的系列详情接口（[SeriesApi.load]）补齐。
 */
internal object WatchlistApi {
    private const val NOVEL_ENDPOINT = "https://www.pixiv.net/ajax/top/novel/watchlist?mode=all&lang=zh"
    private const val MANGA_ENDPOINT = "https://www.pixiv.net/ajax/watch_list/manga"
    private const val NOVEL_REFERER = "https://www.pixiv.net/following/watchlist/novels"
    private const val MANGA_REFERER = "https://www.pixiv.net/following/watchlist/manga"
    private const val WEB_UA =
        "Mozilla/5.0 (Linux; Android 15; 23127PN0CC) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"

    /** 漫画追更分页上限，防止异常响应里的 maxPage 让同步无限翻页。 */
    internal const val MAX_MANGA_PAGES = 100

    /** WebView 里 pixiv 网页版的 Cookie；没网页登录过就是 null。 */
    fun webCookie(): String? = runCatching {
        CookieManager.getInstance().getCookie("https://www.pixiv.net")
    }.getOrNull()?.takeIf { it.isNotBlank() }

    /**
     * 解析云端追更一页。`watchedSeriesIds` 接受正整数或正整数字符串并保序去重。
     *
     * 缺页、字段类型不对或出现无效 id 时直接失败，不能把坏响应当成空列表或完整列表。
     * [requirePaging] 为 true 时还要求 `total` 与 `maxPage` 都存在且合法；缺元数据的分页
     * 响应无法证明已拿全，不能交给云端同步去写回。
     */
    internal fun parseWatchPage(body: String, requirePaging: Boolean = true): WatchPage {
        val root = JsonParser.parseString(body).takeIf { it.isJsonObject }?.asJsonObject
            ?: error("watchlist response is not an object")
        if (root.get("error")?.takeIf { it.isJsonPrimitive }?.asBoolean == true) {
            error(root.get("message")?.takeIf { it.isJsonPrimitive }?.asString ?: "watchlist error")
        }
        val page = root.objOrNull("body")?.objOrNull("page") ?: error("watchlist page is missing")
        val rawIds = page.get("watchedSeriesIds")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: error("watchlist ids are missing")
        val ids = rawIds.map { item ->
            val id = item.takeIf { it.isJsonPrimitive && !it.asJsonPrimitive.isBoolean }
                ?.asString?.trim()?.toLongOrNull()
            require(id != null && id > 0L) { "invalid watched series id" }
            id
        }.distinct()
        val parsedTotal = page.strictIntOrNull("total")
        val parsedMaxPage = page.strictIntOrNull("maxPage")
        if (requirePaging) {
            require(parsedTotal != null && parsedMaxPage != null) { "watchlist paging metadata is missing" }
        }
        val total = parsedTotal ?: ids.size
        val maxPage = parsedMaxPage ?: 1
        require(total >= ids.size) { "watchlist total is smaller than the page" }
        require(maxPage >= 1) { "invalid watchlist max page" }
        return WatchPage(ids, total, maxPage)
    }

    /** 解析小说追更的单次全量响应；分页完整性由漫画专用的 [requirePaging] 校验。 */
    internal fun parseWatchedIds(body: String): List<Long> = parseWatchPage(body, requirePaging = false).ids

    /** 小说接口一次返回全量：头部总数多于实际 id 说明响应不完整，不能拿去写回云端。 */
    internal fun completeNovelIds(page: WatchPage): List<Long> {
        check(page.ids.size == page.total) { "incomplete novel watchlist" }
        return page.ids
    }

    internal fun mangaPageUrl(page: Int): String {
        require(page > 0) { "invalid watchlist page" }
        return "$MANGA_ENDPOINT?p=$page"
    }

    /** 漫画追更的下一页页码；到达末页返回 null。页数超过上限时拒绝继续，避免截断后误判。 */
    internal fun nextMangaPage(page: Int, result: WatchPage): Int? {
        check(page > 0 && result.maxPage >= page) { "invalid watchlist page metadata" }
        check(result.maxPage <= MAX_MANGA_PAGES) { "watchlist too many pages" }
        return if (page >= result.maxPage) null else page + 1
    }

    private fun JsonObject.objOrNull(name: String): JsonObject? =
        get(name)?.takeIf { it.isJsonObject }?.asJsonObject

    /** 字段缺省返回 null；字段存在但类型/内容错误抛异常，不能静默降级成默认页码。 */
    private fun JsonObject.strictIntOrNull(name: String): Int? {
        val value = get(name) ?: return null
        require(value.isJsonPrimitive && !value.asJsonPrimitive.isBoolean) { "invalid watchlist $name" }
        return value.asString.trim().toIntOrNull() ?: error("invalid watchlist $name")
    }

    private suspend fun fetchWatchPage(
        url: String,
        referer: String,
        cookie: String,
        requirePaging: Boolean,
    ): WatchPage = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", WEB_UA)
            .header("Referer", referer)
            .header("Accept", "application/json")
            .header("Accept-Language", I18n.locale.toLanguageTag())
            .header("Cookie", cookie)
            .build()
        AppHttp.client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            parseWatchPage(response.body?.string().orEmpty(), requirePaging)
        }
    }

    /** 拉云端追更的小说系列 id 列表。响应声称还有更多项却没给全时失败，不返回部分列表。 */
    suspend fun watchedSeriesIds(): List<Long> = withContext(Dispatchers.IO) {
        val cookie = webCookie() ?: throw WatchWebLoginError(t(R.string.web_sign_required))
        val result = fetchWatchPage(NOVEL_ENDPOINT, NOVEL_REFERER, cookie, requirePaging = false)
        completeNovelIds(result)
    }

    /** 分页拉云端追更的漫画系列 id 列表。没有网页登录 Cookie 时抛 [WatchWebLoginError]。 */
    suspend fun watchedMangaSeriesIds(): List<Long> = withContext(Dispatchers.IO) {
        val cookie = webCookie() ?: throw WatchWebLoginError(t(R.string.web_sign_required))
        collectMangaWatchlist { page ->
            fetchWatchPage(mangaPageUrl(page), MANGA_REFERER, cookie, requirePaging = true)
        }
    }

    /** 把云端的小说与漫画 id 合成待加载的系列引用；两种类型各自去重，id 数字相同也互不覆盖。 */
    internal fun watchRefs(novels: List<Long>, manga: List<Long>): List<SeriesRef> =
        novels.distinct().map { SeriesRef(it, "", novel = true) } +
            manga.distinct().map { SeriesRef(it, "", novel = false) }

    /**
     * 追更 / 取消追更：pixiv 网页接口（需要应用内网页登录 Cookie + csrf）。
     * 小说系列走 `/ajax/novel/series/{id}/watch|unwatch`，漫画系列走 `/ajax/illust/series/{id}/watch|unwatch`。
     */
    suspend fun setWatched(ref: SeriesRef, watched: Boolean) {
        require(ref.id > 0) { "invalid series id" }
        val kind = if (ref.novel) "novel" else "illust"
        val action = if (watched) "watch" else "unwatch"
        val referer = if (ref.novel) "https://www.pixiv.net/novel/series/${ref.id}" else "https://www.pixiv.net/"
        PixivWeb.postJson(
            path = "/ajax/$kind/series/${ref.id}/$action",
            referer = referer,
            mapFailure = { code, message -> PixivWeb.webFailureMessage(code, message) },
        ) { "{}" }
    }

    /** 把追更的小说与漫画系列 id 补成可显示的条目（标题 + 最新篇）。单个系列失败不影响其它。 */
    suspend fun load(account: Long): List<WatchSeries> {
        val refs = loadWatchRefs(::watchedSeriesIds, ::watchedMangaSeriesIds)
        val filter = SeriesFilter(mature = true, explicit = true, ai = true)
        val out = ArrayList<WatchSeries>(refs.size)
        for (ref in refs) {
            currentCoroutineContext().ensureActive()
            val page = try {
                SeriesApi.load(account, ref, filter)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                null
            }
            out += WatchSeries(
                ref = SeriesRef(ref.id, page?.ref?.title.orEmpty(), novel = ref.novel),
                latest = page?.latest?.summary,
                authorId = page?.authorId ?: 0L,
            )
        }
        return out
    }
}
