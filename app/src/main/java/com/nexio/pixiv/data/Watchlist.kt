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
internal class WatchWebLoginError : Exception(t(R.string.web_sign_required))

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

    /** 解析云端追更一页：`watchedSeriesIds` 数字或字符串都认，去重且丢掉非正数。 */
    internal fun parseWatchPage(body: String): WatchPage {
        val root = JsonParser.parseString(body).asJsonObject
        if (root.get("error")?.takeIf { it.isJsonPrimitive }?.asBoolean == true) {
            error(root.get("message")?.takeIf { it.isJsonPrimitive }?.asString ?: "watchlist error")
        }
        val page = root.objOrNull("body")?.objOrNull("page") ?: return WatchPage(emptyList(), 0, 1)
        val ids = page.get("watchedSeriesIds")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { item ->
            item.takeIf { it.isJsonPrimitive }?.asString?.trim()?.toLongOrNull()
        }.orEmpty().filter { it > 0L }.distinct()
        val total = page.intOrNull("total")?.coerceAtLeast(0) ?: ids.size
        val maxPage = page.intOrNull("maxPage")?.coerceAtLeast(1) ?: 1
        return WatchPage(ids, total, maxPage)
    }

    /** 解析 `watchedSeriesIds`：数字或字符串都认，去重且丢掉非正数。 */
    internal fun parseWatchedIds(body: String): List<Long> = parseWatchPage(body).ids

    internal fun mangaPageUrl(page: Int): String {
        require(page > 0) { "invalid watchlist page" }
        return "$MANGA_ENDPOINT?p=$page"
    }

    /** 漫画追更的下一页页码；到达末页返回 null。页数超过上限时拒绝继续，避免截断后误判。 */
    internal fun nextMangaPage(page: Int, result: WatchPage): Int? {
        check(result.maxPage <= MAX_MANGA_PAGES) { "watchlist too many pages" }
        return if (page >= result.maxPage) null else page + 1
    }

    private fun JsonObject.objOrNull(name: String): JsonObject? =
        get(name)?.takeIf { it.isJsonObject }?.asJsonObject

    private fun JsonObject.intOrNull(name: String): Int? =
        get(name)?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.toIntOrNull()

    private suspend fun fetchWatchPage(url: String, referer: String, cookie: String): WatchPage = withContext(Dispatchers.IO) {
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
            parseWatchPage(response.body?.string().orEmpty())
        }
    }

    /** 拉云端追更的小说系列 id 列表。没有网页登录 Cookie 时抛 [WatchWebLoginError]。 */
    suspend fun watchedSeriesIds(): List<Long> = withContext(Dispatchers.IO) {
        val cookie = webCookie() ?: throw WatchWebLoginError()
        fetchWatchPage(NOVEL_ENDPOINT, NOVEL_REFERER, cookie).ids
    }

    /** 分页拉云端追更的漫画系列 id 列表。没有网页登录 Cookie 时抛 [WatchWebLoginError]。 */
    suspend fun watchedMangaSeriesIds(): List<Long> = withContext(Dispatchers.IO) {
        val cookie = webCookie() ?: throw WatchWebLoginError()
        val ids = LinkedHashSet<Long>()
        var page = 1
        while (true) {
            currentCoroutineContext().ensureActive()
            val result = fetchWatchPage(mangaPageUrl(page), MANGA_REFERER, cookie)
            ids += result.ids
            page = nextMangaPage(page, result) ?: break
        }
        ids.toList()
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
        val refs = watchRefs(watchedSeriesIds(), watchedMangaSeriesIds())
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
