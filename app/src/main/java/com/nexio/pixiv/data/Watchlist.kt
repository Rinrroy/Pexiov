package com.nexio.pixiv.data

import android.webkit.CookieManager
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request

/** pixiv 云端追更列表里的一部小说系列（`watchedSeriesIds` 加上系列详情）。 */
internal data class WatchSeries(
    val ref: SeriesRef,
    val latest: SeriesLatest? = null,
    val authorId: Long = 0L,
)

/** 需要先在应用内用网页登录过（WebView CookieManager 里要有 pixiv 的 Cookie）才能读云端追更。 */
internal class WatchWebLoginError : Exception(t(R.string.web_sign_required))

/**
 * pixiv 云端「追更列表」（小说系列 / 漫画系列）。
 *
 * 官方 App 的追更数据只对网页端接口开放：`/ajax/top/novel/watchlist?mode=all` 返回
 * `body.page.watchedSeriesIds`（追更的系列 id），配 WebView 里 pixiv 网页版的登录 Cookie 才能读。
 * 系列标题与最新篇再走 app-api 的系列详情接口（[SeriesApi.load]）补齐。
 */
internal object WatchlistApi {
    private const val ENDPOINT = "https://www.pixiv.net/ajax/top/novel/watchlist?mode=all&lang=zh"
    private const val WEB_REFERER = "https://www.pixiv.net/following/watchlist/novels"
    private const val WEB_UA =
        "Mozilla/5.0 (Linux; Android 15; 23127PN0CC) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0.0.0 Mobile Safari/537.36"

    /** WebView 里 pixiv 网页版的 Cookie；没网页登录过就是 null。 */
    fun webCookie(): String? = runCatching {
        CookieManager.getInstance().getCookie("https://www.pixiv.net")
    }.getOrNull()?.takeIf { it.isNotBlank() }

    /** 解析 `watchedSeriesIds`：数字或字符串都认，去重且丢掉非正数。 */
    internal fun parseWatchedIds(body: String): List<Long> {
        val root = JsonParser.parseString(body).asJsonObject
        if (root.get("error")?.takeIf { it.isJsonPrimitive }?.asBoolean == true) {
            error(root.get("message")?.takeIf { it.isJsonPrimitive }?.asString ?: "watchlist error")
        }
        val ids = root.objOrNull("body")?.objOrNull("page")?.get("watchedSeriesIds")
            ?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return ids.mapNotNull { item ->
            item.takeIf { it.isJsonPrimitive }?.asString?.trim()?.toLongOrNull()
        }.filter { it > 0L }.distinct()
    }

    private fun JsonObject.objOrNull(name: String): JsonObject? =
        get(name)?.takeIf { it.isJsonObject }?.asJsonObject

    /** 拉追更的系列 id 列表。没有网页登录 Cookie 时抛 [WatchWebLoginError]。 */
    suspend fun watchedSeriesIds(): List<Long> = withContext(Dispatchers.IO) {
        val cookie = webCookie() ?: throw WatchWebLoginError()
        currentCoroutineContext().ensureActive()
        val request = Request.Builder()
            .url(ENDPOINT)
            .header("User-Agent", WEB_UA)
            .header("Referer", WEB_REFERER)
            .header("Accept", "application/json")
            .header("Accept-Language", I18n.locale.toLanguageTag())
            .header("Cookie", cookie)
            .build()
        AppHttp.client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            parseWatchedIds(response.body?.string().orEmpty())
        }
    }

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

    /** 把追更的系列 id 补成可显示的条目（标题 + 最新篇）。单个系列失败不影响其它。 */
    suspend fun load(account: Long): List<WatchSeries> {
        val ids = watchedSeriesIds()
        val filter = SeriesFilter(mature = true, explicit = true, ai = true)
        val out = ArrayList<WatchSeries>(ids.size)
        for (id in ids) {
            currentCoroutineContext().ensureActive()
            val ref = SeriesRef(id, "", novel = true)
            val page = runCatching { SeriesApi.load(account, ref, filter) }.getOrNull()
            out += WatchSeries(
                ref = SeriesRef(id, page?.ref?.title.orEmpty(), novel = true),
                latest = page?.latest?.summary,
                authorId = page?.authorId ?: 0L,
            )
        }
        return out
    }
}
