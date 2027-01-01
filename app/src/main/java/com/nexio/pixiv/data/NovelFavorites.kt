package com.nexio.pixiv.data

import android.content.Context
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

/**
 * 喜欢的小说（本地列表 + 登录后同步 pixiv 小说收藏）。
 *
 * 列表卡、详情页和阅读器都用同一份状态：爱心点亮时立刻写本地，登录状态下再异步同步到
 * `/v1/novel/bookmark/add|delete`；同步失败不影响本地「喜欢」，也不会撤销按钮状态。
 */
object NovelFavorites {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var writes: NovelSnapshotWriter<List<Novel>>? = null
    private val pending = mutableMapOf<Pair<Long, Long>, Job>()

    var items by mutableStateOf<List<Novel>>(emptyList())
        private set

    @Synchronized
    fun init(context: Context) {
        if (writes != null) return
        val app = context.applicationContext
        val p = app.getSharedPreferences(PrefsKeys.FILE_NOVEL_FAVORITES, Context.MODE_PRIVATE)
        items = decode(p.getString(PrefsKeys.NOVEL_FAVORITES, null))
        writes = NovelSnapshotWriter(scope) { snapshot ->
            p.edit { putString(PrefsKeys.NOVEL_FAVORITES, encode(snapshot)) }
        }
    }

    internal fun flush() {
        writes?.flush()
    }

    // 列表卡、详情和阅读器的喜欢按钮每次组合都会查成员；仅列表变化时重建一次 ID 集合，滚动中查询为 O(1)。
    private val favoriteIds by derivedStateOf { items.mapTo(HashSet(items.size)) { it.id } }

    fun contains(id: Long): Boolean = id in favoriteIds

    /** 切换喜欢状态，返回切换后是否已喜欢。 */
    fun toggle(novel: Novel): Boolean {
        val liked = !contains(novel.id)
        val next = if (liked) {
            // 正文可能很长，不入本地收藏；详情展开时再重新拉。
            listOf(novel.copy(content = "")) + items.filterNot { it.id == novel.id }
        } else {
            items.filterNot { it.id == novel.id }
        }
        update(next)
        sync(novel.id, liked)
        if (liked) LikeAutomation.onNovelLiked(novel)
        return liked
    }

    fun remove(id: Long) {
        if (!contains(id)) return
        update(items.filterNot { it.id == id })
        sync(id, false)
    }

    private fun update(next: List<Novel>) {
        items = next
        writes?.enqueue(next)
    }

    /**
     * 「同步公开收藏」的小说部分：逐页拉当前账号的 pixiv 公开小说收藏，把本地还没有的导进本地喜欢。
     *
     * 只导入不删除：本地已存在的小说（哪怕云端没有）保持原样，正文不落盘。
     * 返回拉到的云端公开收藏总数；未登录、切号或分页失败都按失败返回，不改本地列表。
     */
    suspend fun syncPublic(): Result<Int> {
        val owner = BookmarkApi.owner
        if (owner <= 0) return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val cloud = pullPublic(owner)
            if (BookmarkApi.owner != owner) return Result.failure(IllegalStateException("Account changed"))
            val merged = mergePublicNovels(items, cloud)
            if (merged !== items) update(merged)
            Result.success(cloud.size)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Exception) {
            Result.failure(error)
        }
    }

    private suspend fun pullPublic(owner: Long): List<Novel> {
        val unique = LinkedHashMap<Long, Novel>()
        val seen = hashSetOf<BookmarkCursor?>()
        var cursor: BookmarkCursor? = null
        do {
            currentCoroutineContext().ensureActive()
            check(seen.add(cursor))
            val page = BookmarkApi.novelWorks(owner, BookmarkVisibility.PUBLIC, cursor)
            page.items.forEach { if (it.id > 0) unique.putIfAbsent(it.id, it) }
            cursor = page.next
        } while (cursor != null)
        return unique.values.toList()
    }

    private fun sync(novelId: Long, liked: Boolean) {
        val owner = BookmarkApi.owner
        if (owner <= 0) return
        val key = owner to novelId
        val job = synchronized(pending) {
            val previous = pending[key]
            scope.launch(start = CoroutineStart.LAZY) {
                previous?.join()
                runCatching { BookmarkApi.setNovelLiked(owner, novelId, liked) }
            }.also { pending[key] = it }
        }
        job.invokeOnCompletion {
            synchronized(pending) { pending.remove(key, job) }
        }
        job.start()
    }

    internal fun encode(list: List<Novel>): String = JsonArray().apply {
        list.forEach { add(encodeNovel(it)) }
    }.toString()

    internal fun decode(raw: String?): List<Novel> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            JsonParser.parseString(raw).asJsonArray.mapNotNull { element ->
                element.takeIf { it.isJsonObject }?.asJsonObject?.let(::decodeNovel)
            }.distinctBy { it.id }
        }.getOrDefault(emptyList())
    }

    private fun encodeNovel(novel: Novel): JsonObject = JsonObject().apply {
        addProperty("id", novel.id)
        addProperty("title", novel.title)
        addProperty("userName", novel.userName)
        addProperty("userId", novel.userId)
        addProperty("description", novel.description)
        add("tags", JsonArray().apply { novel.tags.forEach { add(it) } })
        add(
            "tagTranslations",
            JsonObject().apply {
                novel.tagTranslations.forEach { (key, value) -> addProperty(key, value) }
            },
        )
        addProperty("textCount", novel.textCount)
        addProperty("bookmarkCount", novel.bookmarkCount)
        addProperty("coverUrl", novel.coverUrl)
        addProperty("createDate", novel.createDate)
        addProperty("isOriginal", novel.isOriginal)
        addProperty("xRestrict", novel.xRestrict)
        addProperty("aiType", novel.aiType)
        novel.seriesId?.let { addProperty("seriesId", it) }
        novel.seriesTitle?.let { addProperty("seriesTitle", it) }
        novel.seriesOrder?.let { addProperty("seriesOrder", it) }
        addProperty("characterCount", novel.characterCount)
        addProperty("readingTime", novel.readingTime)
        addProperty("viewCount", novel.viewCount)
        addProperty("titleTranslation", novel.titleTranslation)
        addProperty("descriptionTranslation", novel.descriptionTranslation)
    }

    private fun decodeNovel(row: JsonObject): Novel? {
        val id = row.string("id").toLongOrNull()?.takeIf { it > 0 } ?: return null
        val tags = runCatching {
            row.get("tags")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull {
                it.takeIf { v -> v.isJsonPrimitive }?.asString
            }.orEmpty()
        }.getOrDefault(emptyList())
        val translations = runCatching {
            row.get("tagTranslations")?.takeIf { it.isJsonObject }?.asJsonObject?.entrySet()
                ?.mapNotNull { (key, value) ->
                    value.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }?.let { key to it }
                }?.toMap().orEmpty()
        }.getOrDefault(emptyMap())
        return Novel(
            id = id,
            title = row.string("title"),
            userName = row.string("userName"),
            userId = row.string("userId").toLongOrNull() ?: 0L,
            description = row.string("description"),
            tags = tags,
            tagTranslations = translations,
            textCount = row.int("textCount"),
            bookmarkCount = row.int("bookmarkCount"),
            coverUrl = row.string("coverUrl"),
            createDate = row.string("createDate"),
            isOriginal = row.bool("isOriginal"),
            xRestrict = row.int("xRestrict"),
            aiType = row.int("aiType"),
            seriesId = row.string("seriesId").toLongOrNull()?.takeIf { it > 0 },
            seriesTitle = row.string("seriesTitle").takeIf { it.isNotBlank() },
            seriesOrder = row.string("seriesOrder").toIntOrNull()?.takeIf { it > 0 },
            characterCount = row.int("characterCount"),
            readingTime = row.int("readingTime"),
            viewCount = row.int("viewCount"),
            titleTranslation = row.string("titleTranslation"),
            descriptionTranslation = row.string("descriptionTranslation"),
        )
    }

    private fun JsonObject.string(key: String): String =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()

    private fun JsonObject.int(key: String): Int =
        get(key)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asInt }.getOrNull() } ?: 0

    private fun JsonObject.bool(key: String): Boolean =
        get(key)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asBoolean }.getOrNull() } ?: false
}

/** 把云端公开收藏并入本地喜欢：只追加本地没有的，正文不入本地；没有新增时原样返回。 */
internal fun mergePublicNovels(local: List<Novel>, cloud: List<Novel>): List<Novel> {
    val known = local.mapTo(HashSet(local.size)) { it.id }
    val added = cloud.filter { it.id > 0 && it.id !in known }.distinctBy { it.id }
        .map { it.copy(content = "") }
    return if (added.isEmpty()) local else local + added
}
