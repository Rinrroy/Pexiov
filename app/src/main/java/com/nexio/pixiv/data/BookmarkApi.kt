package com.nexio.pixiv.data

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.data.PixivParsers.obj
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink

internal enum class BookmarkVisibility(val value: String) { PUBLIC("public"), PRIVATE("private") }

/**
 * 点按收藏按钮（卡片星标 / 详情顶栏星标）时的快捷动作。
 * 长按始终是「编辑公开 / 私密与标签」，不受这里影响。
 */
internal object BookmarkQuick {
    /** 默认：本地星标开关；登录后收藏时同步到 pixiv 公开收藏。 */
    const val DEFAULT = 0
    /** 点按即收藏为公开收藏（已私密则改为公开，保留标签）。 */
    const val PUBLIC = 1
    /** 点按即收藏为私密收藏（已公开则改为私密，保留标签）。 */
    const val PRIVATE = 2
    /** 点按即取消收藏：移除本地星标，登录时同时删掉 pixiv 上的这条收藏。 */
    const val REMOVE = 3

    val all = listOf(DEFAULT, PUBLIC, PRIVATE, REMOVE)

    fun normalize(value: Int): Int = if (value in all) value else DEFAULT
}

internal data class BookmarkSelection(val visibility: BookmarkVisibility, val tags: Set<String>) {
    val valid get() = tags.all { tag -> tag.isNotBlank() && tag.none { it.isWhitespace() || it.isISOControl() } }
}

private val tagSeparator = Regex("[\\s\\p{Z}]+")

internal fun bookmarkTags(input: String): Set<String> = input.split(tagSeparator).filterTo(linkedSetOf()) { it.isNotBlank() }

/** null 明确表示服务端返回了未收藏。详情缺失、字段不完整均抛错。 */
internal data class BookmarkDetail(val saved: BookmarkSelection?, val suggestions: List<String>)

internal data class BookmarkTag(val name: String, val count: Int)

internal data class BookmarkCursor(val offset: Long? = null, val maxId: Long? = null)

internal data class BookmarkPage<T>(val items: List<T>, val next: BookmarkCursor?)

internal data class BookmarkQuery(
    val owner: Long,
    val visibility: BookmarkVisibility,
    val tag: String? = null,
    val listTags: Boolean = false,
) {
    init {
        require(owner > 0 && (tag == null || (!listTags && tag.isNotBlank())))
    }

    private val path get() = if (listTags) "/v1/user/bookmark-tags/illust" else "/v1/user/bookmarks/illust"

    fun url(cursor: BookmarkCursor? = null): HttpUrl = (BOOKMARK_BASE + path).toHttpUrl().newBuilder().apply {
        addQueryParameter("user_id", owner.toString())
        addQueryParameter("restrict", visibility.value)
        if (!listTags) addQueryParameter("filter", "for_android")
        tag?.let { addQueryParameter("tag", it) }
        cursor?.offset?.let { addQueryParameter("offset", it.toString()) }
        cursor?.maxId?.let { addQueryParameter("max_bookmark_id", it.toString()) }
    }.build()

    /** 只提取递进的数字游标，账号、可见性和标签始终从原请求重建。异常时中止整个同步。 */
    fun next(root: JsonObject, current: BookmarkCursor?): BookmarkCursor? {
        val raw = root.get("next_url")?.takeUnless { it.isJsonNull }?.asString?.takeIf { it.isNotBlank() } ?: return null
        val next = raw.toHttpUrl()
        require(raw.startsWith("$BOOKMARK_BASE$path?") && next.encodedPath == path && next.fragment == null)
        require(next.querySize == next.queryParameterNames.size)
        fun matches(key: String, expected: String?) = key !in next.queryParameterNames || next.queryParameter(key) == expected
        require(matches("user_id", owner.toString()) && matches("restrict", visibility.value) && matches("tag", tag))
        fun number(key: String): Long? {
            if (key !in next.queryParameterNames) return null
            val value = requireNotNull(next.queryParameter(key))
            require(value.isNotEmpty() && value.all { it in '0'..'9' })
            return value.toLong()
        }
        val offset = number("offset")
        val maxId = number("max_bookmark_id")
        require(offset != null || maxId != null)
        if (current?.maxId != null) require(maxId != null)
        if (maxId != null) {
            require(maxId > 0 && (current?.maxId == null || maxId < current.maxId))
        } else {
            require(checkNotNull(offset) > (current?.offset ?: 0L))
        }
        return BookmarkCursor(offset, maxId)
    }
}

private const val BOOKMARK_BASE = "https://app-api.pixiv.net"

internal object BookmarkApi {
    val owner get() = synchronized(AuthManager) { if (AuthManager.isLoggedIn) AuthManager.userId else 0L }

    fun checkOwner(account: Long) = check(account > 0 && owner == account)

    // accessToken 期间可能续期或切号再切回。只使用在同一份账号资料下取得的令牌。
    private suspend fun tokenFor(account: Long): String {
        repeat(2) {
            val info = synchronized(AuthManager) {
                checkOwner(account)
                AuthManager.info
            }
            val token = checkNotNull(AuthManager.accessToken())
            synchronized(AuthManager) {
                checkOwner(account)
                if (info === AuthManager.info) return token
            }
        }
        error("Account changed")
    }

    // 禁止 OkHttp 在 503 + Retry-After: 0 等情况下自动重放写请求。
    internal fun oneShot(form: FormBody): RequestBody = object : RequestBody() {
        override fun isOneShot() = true

        override fun contentType() = form.contentType()

        override fun contentLength() = form.contentLength()

        override fun writeTo(sink: BufferedSink) = form.writeTo(sink)
    }

    private suspend fun request(account: Long, url: HttpUrl, body: FormBody? = null): JsonObject = withContext(Dispatchers.IO) {
        val token = tokenFor(account)
        val request = Request.Builder().url(url)
            .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
            .header("Accept-Language", I18n.locale.toLanguageTag())
            .header("Authorization", "Bearer $token")
            .apply { if (body != null) post(oneShot(body)) }
            .build()
        val client = AppHttp.client.newBuilder().followRedirects(false).retryOnConnectionFailure(body == null)
            .addNetworkInterceptor { chain ->
                // DNS/TLS 期间可能已退出登录，发送首字节前再检查一次。
                checkOwner(account)
                chain.proceed(chain.request())
            }.build()
        val call = client.newCall(request)
        val result = suspendCancellableCoroutine<JsonObject> { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            val outcome = runCatching {
                checkOwner(account)
                call.execute().use { response ->
                    check(response.isSuccessful) { "HTTP ${response.code}" }
                    val text = response.body?.string().orEmpty()
                    if (body != null && text.isBlank()) JsonObject() else JsonParser.parseString(text).asJsonObject
                }
            }
            continuation.resumeWith(outcome)
        }
        currentCoroutineContext().ensureActive()
        checkOwner(account)
        check(!result.has("error") || result.get("error").isJsonNull || result.get("error").toString() == "false")
        result
    }

    suspend fun works(query: BookmarkQuery, cursor: BookmarkCursor?): BookmarkPage<Illust> = withContext(Dispatchers.IO) {
        require(!query.listTags)
        val root = request(query.owner, query.url(cursor))
        val items = parseWorks(root)
        BookmarkPage(items, query.next(root, cursor))
    }

    fun parseWorks(root: JsonObject): List<Illust> = checkNotNull(root.getAsJsonArray("illusts")).mapIndexedNotNull { index, entry ->
        val item = entry.asJsonObject
        fun JsonObject.hidden() = text("visible") in listOf("false", "0") ||
            text("is_muted") in listOf("true", "1") || text("is_access_blocking_user") in listOf("true", "1")
        if (item.hidden() || item.obj("user")?.hidden() == true) return@mapIndexedNotNull null
        val work = PixivParsers.parseAppIllust(item, index + 1)
        // 公开快照是整批替换，不能将损坏的响应静默当成空列表。
        require(work.id > 0)
        work
    }.distinctBy { it.id }

    suspend fun tags(query: BookmarkQuery, cursor: BookmarkCursor?): BookmarkPage<BookmarkTag> {
        require(query.listTags)
        val root = request(query.owner, query.url(cursor))
        return BookmarkPage(parseTags(root), query.next(root, cursor))
    }

    fun parseTags(root: JsonObject): List<BookmarkTag> = checkNotNull(root.getAsJsonArray("bookmark_tags")).map { entry ->
        val item = entry.asJsonObject
        val name = checkNotNull(item.getAsJsonPrimitive("name")?.takeIf { it.isString }).asString
        val count = item.text("count").toInt()
        require(name.isNotBlank() && count >= 0)
        BookmarkTag(name, count)
    }.distinctBy { it.name }

    /** 账号的 pixiv 小说收藏（分页，`/v1/user/bookmarks/novel`）。 */
    suspend fun novelWorks(
        account: Long,
        visibility: BookmarkVisibility,
        cursor: BookmarkCursor?,
    ): BookmarkPage<Novel> = withContext(Dispatchers.IO) {
        checkOwner(account)
        val url = "$BOOKMARK_BASE/v1/user/bookmarks/novel".toHttpUrl().newBuilder().apply {
            addQueryParameter("user_id", account.toString())
            addQueryParameter("restrict", visibility.value)
            cursor?.offset?.let { addQueryParameter("offset", it.toString()) }
            cursor?.maxId?.let { addQueryParameter("max_bookmark_id", it.toString()) }
        }.build()
        val root = request(account, url)
        val batch = NovelParsers.parseAppNovels(root.toString())
        BookmarkPage(batch.items, parseNovelCursor(root, cursor))
    }

    private fun parseNovelCursor(root: JsonObject, current: BookmarkCursor?): BookmarkCursor? {
        val raw = root.get("next_url")?.takeUnless { it.isJsonNull }?.asString?.takeIf { it.isNotBlank() } ?: return null
        val next = runCatching { raw.toHttpUrl() }.getOrNull() ?: return null
        if (next.host != "app-api.pixiv.net" || next.encodedPath != "/v1/user/bookmarks/novel") return null
        val offset = next.queryParameter("offset")?.toLongOrNull()
        val maxId = next.queryParameter("max_bookmark_id")?.toLongOrNull()
        if (offset == null && maxId == null) return null
        if (current?.maxId != null && maxId == null) return null
        if (offset != null && offset <= (current?.offset ?: 0L)) return null
        if (maxId != null && maxId <= 0) return null
        return BookmarkCursor(offset, maxId)
    }

    /** 喜欢 / 取消喜欢小说：登录时同步到 pixiv 小说收藏（默认公开）。 */
    suspend fun setNovelLiked(
        account: Long,
        novelId: Long,
        liked: Boolean,
        visibility: BookmarkVisibility = BookmarkVisibility.PUBLIC,
    ) {
        require(novelId > 0)
        val path = if (liked) "/v2/novel/bookmark/add" else "/v1/novel/bookmark/delete"
        val form = FormBody.Builder().add("novel_id", novelId.toString()).apply {
            if (liked) add("restrict", visibility.value)
        }.build()
        request(account, (BOOKMARK_BASE + path).toHttpUrl(), form)
    }

    suspend fun detail(account: Long, id: Long): BookmarkDetail {
        require(id > 0)
        return parseDetail(request(account, "$BOOKMARK_BASE/v2/illust/bookmark/detail?illust_id=$id".toHttpUrl()))
    }

    private fun JsonObject.text(name: String) = get(name)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()

    fun parseDetail(root: JsonObject): BookmarkDetail {
        val detail = checkNotNull(root.obj("bookmark_detail"))
        fun JsonObject.flag(key: String) = checkNotNull(getAsJsonPrimitive(key)?.takeIf { it.isBoolean }).asBoolean
        val exists = detail.flag("is_bookmarked")
        val registered = linkedSetOf<String>()
        val suggestions = checkNotNull(detail.getAsJsonArray("tags")).map {
            val item = it.asJsonObject
            val name = checkNotNull(item.getAsJsonPrimitive("name")?.takeIf { value -> value.isString }).asString
            require(name.isNotBlank())
            if (item.flag("is_registered")) registered.add(name)
            name
        }.distinct()
        if (!exists) {
            check(registered.isEmpty())
            return BookmarkDetail(null, suggestions)
        }
        val mode = BookmarkVisibility.entries.single { it.value == detail.text("restrict") }
        return BookmarkDetail(BookmarkSelection(mode, registered), suggestions)
    }

    fun form(id: Long, target: BookmarkSelection?): FormBody {
        require(id > 0)
        return FormBody.Builder().add("illust_id", id.toString()).apply {
            if (target != null) {
                add("restrict", target.visibility.value)
                require(target.valid)
                if (target.tags.isNotEmpty()) add("tags[]", target.tags.joinToString(" "))
            }
        }.build()
    }

    /** 写前复核并发编辑，写后确认服务端实际保存了可见性和所有标签。失败后由用户重读，绝不回退到公开。 */
    suspend fun change(account: Long, id: Long, original: BookmarkSelection?, target: BookmarkSelection?) {
        val path = if (target == null) "/v1/illust/bookmark/delete" else "/v2/illust/bookmark/add"
        applyChange(original, target, read = { detail(account, id).saved }) {
            request(account, (BOOKMARK_BASE + path).toHttpUrl(), form(id, target))
        }
    }

    internal suspend fun applyChange(
        original: BookmarkSelection?,
        target: BookmarkSelection?,
        read: suspend () -> BookmarkSelection?,
        write: suspend () -> Unit,
    ) {
        require(original != target)
        check(read() == original)
        write()
        check(read() == target)
    }
}
