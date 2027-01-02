package com.nexio.pixiv.data

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.PixivParsers.obj
import java.time.OffsetDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request

data class SeriesRef(val id: Long, val title: String, val novel: Boolean) {
    internal val key get() = if (novel) "n$id" else "m$id"
}

/** 通知点击用的应用内链接：`pexiov://series/n123`（小说）或 `/m123`（漫画）。 */
internal fun seriesRefFromLink(raw: String): SeriesRef? {
    val rest = raw.removePrefix("pexiov://series/").takeIf { it != raw } ?: return null
    val novel = when (rest.firstOrNull()) {
        'n' -> true
        'm' -> false
        else -> return null
    }
    val id = rest.drop(1).toLongOrNull()?.takeIf { it > 0 } ?: return null
    return SeriesRef(id, "", novel)
}

/** 目录、最新篇和本地快照都使用同一份显示设置。 */
internal data class SeriesFilter(
    val mature: Boolean,
    val explicit: Boolean,
    val ai: Boolean,
    val muteVersion: Int = 0,
    private val rules: MuteRules? = null,
) {
    fun hiddenUser(id: Long) = rules?.hiddenUser(id) ?: MuteStore.hiddenUser(id)

    fun allows(ref: SeriesRef, work: SeriesLatest): Boolean {
        if ((work.rating >= 1 && !mature) || (work.rating >= 2 && !explicit) || (work.generated && !ai)) return false
        return !(
            rules?.hidden(work.id, work.userId, work.tags, ref.novel)
                ?: MuteStore.hidden(work.id, work.userId, work.tags, ref.novel)
            )
    }

    companion object {
        fun current(): SeriesFilter {
            val range = ContentFilter.allowedRange()
            return SeriesFilter(
                mature = 1 in range,
                explicit = 2 in range,
                ai = AppSettings.showAi,
                muteVersion = MuteStore.version,
            )
        }
    }
}

internal data class SeriesLatest(
    val id: Long,
    val title: String,
    val date: String,
    val rating: Int,
    val generated: Boolean,
    val userId: Long = 0L,
    val tags: List<String> = emptyList(),
    /** 最新篇的封面缩略图，追更架卡片用它显示作品图。 */
    val coverUrl: String = "",
) {
    val timestamp: Long = runCatching { OffsetDateTime.parse(date).toInstant().toEpochMilli() }.getOrDefault(0L)
}

internal data class SeriesChapter(
    val summary: SeriesLatest,
    val illust: Illust? = null,
    val novel: Novel? = null,
)

internal data class SeriesPage(
    val ref: SeriesRef,
    val total: Int,
    val chapters: List<SeriesChapter>,
    val latest: SeriesChapter?,
    val next: HttpUrl?,
    val authorId: Long = 0L,
    private val visited: Set<HttpUrl> = emptySet(),
    // 已确认但被过滤的最新篇也算已解析，不能把较早的作品顶上来。
    // 首屏没找到可显示的最新篇且还有下一页时继续翻页确认（小说与漫画一致）。
    val latestResolved: Boolean = latest != null || next == null,
    private val hiddenLatestId: Long? = null,
) {
    fun append(page: SeriesPage): SeriesPage {
        require(ref.key == page.ref.key)
        val seen = visited + requireNotNull(next)
        val cursor = page.next?.takeUnless { it in seen }
        check(cursor != null || latestResolved || page.latestResolved) { "Missing series tail" }
        // 续页可能再次返回被最新篇对象明确屏蔽的作品，且简略条目不一定携带屏蔽字段。
        val excluded = hiddenLatestId ?: page.hiddenLatestId
        return copy(
            chapters = (chapters + page.chapters).filterNot { it.summary.id == excluded }.distinctBy { it.summary.id },
            hiddenLatestId = excluded,
            latest = if (latestResolved) latest else page.latest,
            latestResolved = latestResolved || page.latestResolved,
            next = cursor,
            visited = seen,
        )
    }

    /** 首屏缺少可显示的最新篇时继续翻页确认。检查追更不缓存整本目录。 */
    suspend fun resolveLatest(fetch: suspend (HttpUrl) -> SeriesPage): SeriesPage {
        var page = this
        val seen = mutableSetOf<HttpUrl>()
        while (!page.latestResolved) {
            val cursor = requireNotNull(page.next)
            check(seen.size < 100 && seen.add(cursor)) { "Invalid series pagination" }
            page = fetch(cursor)
            require(page.ref.key == ref.key)
        }
        return copy(latest = page.latest, latestResolved = true)
    }
}

internal object SeriesApi {
    private const val BASE = "https://app-api.pixiv.net"
    private val htmlTagRegex = Regex("<[^>]+>")
    private val SeriesRef.path get() = if (novel) "/v2/novel/series" else "/v1/illust/series"
    private val SeriesRef.parameter get() = if (novel) "series_id" else "illust_series_id"
    val owner get() = if (AuthManager.isLoggedIn) AuthManager.userId else 0L

    /** 不向跨站、跨系列或其他 API 发送带登录态的翻页请求。 */
    fun url(ref: SeriesRef, cursor: HttpUrl? = null): HttpUrl {
        require(ref.id > 0)
        val first = "$BASE${ref.path}?${ref.parameter}=${ref.id}".toHttpUrl()
        if (cursor == null) return first
        require(cursor.isHttps && cursor.host == first.host && cursor.port == first.port)
        require(cursor.username.isEmpty() && cursor.password.isEmpty() && cursor.fragment == null)
        require(cursor.encodedPath == ref.path && cursor.querySize == cursor.queryParameterNames.size)
        require(cursor.queryParameter(ref.parameter) == ref.id.toString() && cursor != first)
        if ("offset" in cursor.queryParameterNames) require((cursor.queryParameter("offset")?.toLongOrNull() ?: 0L) > 0)
        // 同一游标仅交换参数顺序也应终止翻页。
        return first.newBuilder().query(null).apply {
            cursor.queryParameterNames.sorted().forEach { addQueryParameter(it, cursor.queryParameter(it)) }
        }.build()
    }

    /** 一次拉完整个系列目录（最多 30 页），给阅读器末尾的续读卡片找下一话。 */
    suspend fun loadAll(account: Long, ref: SeriesRef, filter: SeriesFilter): List<SeriesChapter> {
        var page = load(account, ref, filter, null)
        repeat(29) {
            val next = page.next ?: return page.chapters
            page = page.append(load(account, ref, filter, next))
        }
        return page.chapters
    }

    suspend fun load(account: Long, ref: SeriesRef, filter: SeriesFilter, cursor: HttpUrl? = null): SeriesPage =
        withContext(Dispatchers.IO) {
            check(account > 0 && owner == account)
            val token = AuthManager.accessToken() ?: throw SeriesLoginError()
            val request = Request.Builder().url(url(ref, cursor))
                .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
                .header("Accept-Language", I18n.locale.toLanguageTag())
                .header("Authorization", "Bearer $token")
                .build()
            currentCoroutineContext().ensureActive()
            check(owner == account)
            val client = AppHttp.client.newBuilder().followRedirects(false).build()
            val page = client.newCall(request).execute().use { response ->
                if (response.code == 401) throw SeriesLoginError()
                check(response.isSuccessful) { "HTTP ${response.code}" }
                parse(ref, response.body?.string().orEmpty(), filter)
            }
            currentCoroutineContext().ensureActive()
            check(owner == account)
            page
        }

    fun parse(ref: SeriesRef, body: String, filter: SeriesFilter): SeriesPage {
        require(ref.id > 0)
        val root = JsonParser.parseString(body).asJsonObject
        check(root.get("error")?.toString() in listOf(null, "null", "false"))
        val detail = root.obj(if (ref.novel) "novel_series_detail" else "illust_series_detail")
        if (detail?.has("id") == true) require(detail.text("id").toLongOrNull() == ref.id)
        val resolved = ref.copy(title = detail?.text("title").orEmpty().ifBlank { ref.title })
        val array = requireNotNull(root.getAsJsonArray(if (ref.novel) "novels" else "illusts"))
        val total = detail?.number(if (ref.novel) "content_count" else "series_work_count") ?: 0
        val author = detail?.obj("user")
        val authorId = author?.text("id")?.toLongOrNull() ?: 0L
        val hidden = detail?.hidden() == true || author?.hidden() == true || filter.hiddenUser(authorId)
        val generated = detail?.number("novel_ai_type") == 2 || detail?.number("illust_ai_type") == 2
        fun chapter(item: JsonObject, rank: Int): SeriesChapter? {
            if (hidden || item.hidden() || item.obj("user")?.hidden() == true) return null
            val id = item.text("id").toLongOrNull()?.takeIf { it > 0 } ?: return null
            val series = item.obj("series")
            if (series?.text("id")?.toLongOrNull()?.let { it > 0 && it != ref.id } == true) return null
            val tags = item.get("tags")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull {
                when {
                    it.isJsonObject -> it.asJsonObject.text("name")
                    it.isJsonPrimitive -> it.asString
                    else -> null
                }
            }.orEmpty()
            val rating = maxOf(
                detail?.number("x_restrict") ?: 0,
                item.number("x_restrict"),
                when {
                    tags.any { it.equals("R-18G", true) } -> 2
                    tags.any { it.equals("R-18", true) } -> 1
                    else -> 0
                },
            )
            val ai = generated || item.number("ai_type") == 2 ||
                item.number(if (ref.novel) "novel_ai_type" else "illust_ai_type") == 2
            val user = item.obj("user") ?: author
            val userId = user?.text("id")?.toLongOrNull()?.takeIf { it > 0 } ?: authorId
            val images = item.obj("image_urls")
            val cover = images?.text("medium").orEmpty().ifBlank { images?.text("square_medium").orEmpty() }
            val summary = SeriesLatest(id, item.text("title"), item.text("create_date"), rating, ai, userId, tags, cover)
            if (!filter.allows(ref, summary)) return null
            val order = sequenceOf(item.number("content_order"), series?.number("order") ?: 0).firstOrNull { it > 0 }
            if (ref.novel) {
                val novel = Novel(
                    id = id, title = summary.title, userName = user?.text("name").orEmpty(), userId = userId,
                    description = item.text("caption").replace(htmlTagRegex, " ").trim(),
                    tags = tags, textCount = item.number("text_length"), bookmarkCount = item.number("total_bookmarks"),
                    coverUrl = cover, createDate = summary.date, isOriginal = item.flag("is_original"),
                    seriesId = ref.id, seriesTitle = resolved.title, seriesOrder = order, viewCount = item.number("total_view"),
                )
                return SeriesChapter(summary, novel = novel)
            }
            val base = PixivParsers.parseAppIllust(item, rank)
            val illust = base.copy(
                userId = userId, userName = user?.text("name").orEmpty(), tags = tags, thumbUrl = cover,
                type = when (item.text("type")) {
                    "illust" -> 0
                    "ugoira" -> 2
                    else -> 1
                },
                pageCount = item.number("page_count").takeIf { it > 0 } ?: base.pageCount,
                createDate = summary.date, xRestrict = rating, aiType = if (ai) 2 else base.aiType,
                seriesId = ref.id, seriesTitle = resolved.title, seriesOrder = order ?: 0,
            )
            return SeriesChapter(summary, illust = illust)
        }
        val latestKey = if (ref.novel) "novel_series_latest_novel" else "illust_series_latest_illust"
        val next = root.get("next_url")?.takeUnless { it.isJsonNull || hidden }?.let {
            require(it.isJsonPrimitive && it.asJsonPrimitive.isString)
            it.asString.takeIf { value -> value.isNotBlank() }?.let { value -> url(ref, value.toHttpUrl()) }
        }
        // PixEz 漫画倒序，illust_series_first_illust 是第一话。小说正序，可能只在末页知道最新篇。
        // 先按原始位置定位，再过滤，避免隐藏新章时把旧章误报成更新。
        val explicit = root.get(latestKey)?.takeUnless { it.isJsonNull }?.asJsonObject
        val candidate = when {
            hidden -> null
            explicit != null -> explicit
            !ref.novel -> array.firstOrNull()?.asJsonObject
            next == null -> array.lastOrNull()?.asJsonObject
            else -> null
        }
        if (candidate != null) {
            require((candidate.text("id").toLongOrNull() ?: 0L) > 0)
            candidate.obj("series")?.text("id")?.toLongOrNull()?.let { require(it == 0L || it == ref.id) }
        }
        val items = array.mapIndexed { index, value ->
            if (value.isJsonObject) chapter(value.asJsonObject, index + 1) else null
        }
        val explicitId = explicit?.text("id")?.toLongOrNull()
        val latest = when {
            hidden -> null
            explicit != null -> {
                val index = array.indexOfFirst { it.isJsonObject && it.asJsonObject.text("id").toLongOrNull() == explicitId }
                chapter(explicit, 1)?.let { if (index >= 0) items[index] else it }
            }
            !ref.novel -> items.firstOrNull()
            next == null -> items.lastOrNull()
            else -> null
        }
        val works = items.filterNotNull().filterNot { latest == null && it.summary.id == explicitId }.distinctBy { it.summary.id }
        return SeriesPage(
            resolved,
            total,
            works,
            latest,
            next,
            authorId,
            latestResolved = explicit != null || latest != null || next == null,
            hiddenLatestId = explicitId?.takeIf { latest == null },
        )
    }

    private fun JsonObject.text(name: String) = get(name)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
    private fun JsonObject.number(name: String) = text(name).toIntOrNull() ?: 0
    private fun JsonObject.flag(name: String) = text(name) in listOf("1", "true")
    private fun JsonObject.hidden() = text("visible") in listOf("0", "false") || flag("is_muted") ||
        flag("is_x_restricted") || flag("is_X_restricted") || flag("is_access_blocking_user")
}

internal class SeriesLoginError : IllegalStateException()

internal fun seriesError(error: Exception): String =
    if (error is SeriesLoginError) t(R.string.session_check_failed) else ErrorText.of(error)
