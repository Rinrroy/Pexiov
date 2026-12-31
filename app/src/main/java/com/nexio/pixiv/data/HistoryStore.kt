package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 特辑与珍藏册仅保留旧路由。小说与插画的数字 ID 分属不同空间。 */
enum class HistoryKind(val key: String, @StringRes val label: Int) {
    Artwork("artwork", R.string.artwork),
    User("user", R.string.artist),
    Novel("novel", R.string.novel),
    Pixivision("pixivision", R.string.features),
    Collection("collection", R.string.collections),
}

@Immutable
data class HistoryEntry(
    val id: String,
    val kind: HistoryKind,
    val title: String,
    val cover: String,
    val ts: Long,
    val progress: NovelProgress? = null,
    val authorId: Long = 0L,
    val tags: List<String> = emptyList(),
    /** 插画总页数；仅 Artwork 有意义，旧数据、未知页数与其他 kind 均为 1。 */
    val pageCount: Int = 1,
) {
    /** 历史里没有缓存正文，和搜索结果一样按 ID 重新请求详情。 */
    fun novelPreview(): Novel? {
        if (kind != HistoryKind.Novel) return null
        return Novel(
            id = id.toLongOrNull()?.takeIf { it > 0 } ?: return null,
            title = title,
            userName = "",
            userId = authorId,
            description = "",
            tags = tags,
            textCount = 0,
            bookmarkCount = 0,
            coverUrl = cover,
            createDate = "",
        )
    }
}

/** 显式字段名，兼容旧版 Gson 的 Artwork / User 枚举名，单条损坏不影响其他记录。 */
internal object HistoryRecords {
    private const val LIMIT = 200
    private const val MAX_PAGES = 9999

    /** 只有插画记录页数：其它 kind 固定 1，<=0 或超界回退到安全范围。 */
    fun safePageCount(value: Int, kind: HistoryKind = HistoryKind.Artwork): Int =
        if (kind == HistoryKind.Artwork) value.coerceIn(1, MAX_PAGES) else 1

    /** 旧记录没有 pages 字段按单页处理；非数字、非正数、非原始值同样回退 1。 */
    private fun decodePageCount(row: JsonObject, kind: HistoryKind): Int {
        if (kind != HistoryKind.Artwork) return 1
        val raw = row.get("pages")?.takeIf { it.isJsonPrimitive } ?: return 1
        val pages = runCatching { raw.asInt }.getOrNull() ?: return 1
        return safePageCount(pages)
    }

    fun decode(raw: String?): List<HistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = runCatching { JsonParser.parseString(raw).asJsonArray }.getOrNull() ?: return emptyList()
        return array.mapNotNull { item ->
            runCatching {
                val row = item.asJsonObject
                val kind = when (row.get("kind").asString.lowercase()) {
                    "artwork" -> HistoryKind.Artwork
                    "user" -> HistoryKind.User
                    "novel" -> HistoryKind.Novel
                    else -> return@mapNotNull null
                }
                val id = row.get("id").asString.toLongOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                HistoryEntry(
                    id.toString(),
                    kind,
                    row.get("title")?.asString.orEmpty(),
                    row.get("cover")?.asString.orEmpty(),
                    row.get("ts").asLong,
                    progress = NovelProgress.decode(row.get("position")?.takeIf { it.isJsonObject }?.asJsonObject),
                    authorId = row.get("author")?.asLong ?: 0L,
                    tags = row.get("tags")?.takeIf { it.isJsonArray }?.asJsonArray?.map { it.asString }.orEmpty(),
                    pageCount = decodePageCount(row, kind),
                )
            }.getOrNull()
        }.sortedByDescending { it.ts }.distinctBy { it.kind to it.id }.take(LIMIT)
    }

    fun encode(entries: List<HistoryEntry>) = JsonArray().apply {
        entries.forEach { entry ->
            val row = JsonObject().apply {
                addProperty("id", entry.id)
                addProperty("kind", entry.kind.key.replaceFirstChar { it.uppercase() })
                addProperty("title", entry.title)
                addProperty("cover", entry.cover)
                addProperty("ts", entry.ts)
                if (entry.kind == HistoryKind.Novel || entry.kind == HistoryKind.Artwork) {
                    entry.progress?.let { add("position", it.encode()) }
                    addProperty("author", entry.authorId)
                    add("tags", JsonArray().apply { entry.tags.forEach { add(it) } })
                    // 单页/未知不落盘，保持与旧版 JSON 一致；多页插画才写 pages。
                    if (entry.kind == HistoryKind.Artwork && entry.pageCount > 1) {
                        addProperty("pages", safePageCount(entry.pageCount))
                    }
                }
            }
            add(row)
        }
    }.toString()

    fun opened(entries: List<HistoryEntry>, entry: HistoryEntry): List<HistoryEntry> {
        fun matches(old: HistoryEntry) = old.kind == entry.kind && old.id == entry.id
        val previous = entries.firstOrNull(::matches)
        // 插画页数不会随浏览变少，1 同时代表旧数据缺省/未知：合并取旧记录与本次的较大值，
        // 新详情补齐更多页时能更新，缺省的调用也不会把已存的多页数冲掉。
        val pageCount = if (entry.kind == HistoryKind.Artwork) {
            maxOf(safePageCount(previous?.pageCount ?: 1), safePageCount(entry.pageCount))
        } else {
            1
        }
        val current = entry.copy(progress = previous?.progress, pageCount = pageCount)
        return (listOf(current) + entries.filterNot(::matches)).take(LIMIT)
    }

    /** 不改变浏览时间。旧页面退场、清空历史后迟到的回调都不能覆盖新进度。 */
    fun save(entries: List<HistoryEntry>, session: HistoryEntry, progress: NovelProgress?): List<HistoryEntry> {
        val index = entries.indexOfFirst { it.kind == HistoryKind.Novel && it.id == session.id && it.ts == session.ts }
        if (index < 0 || entries[index].progress == progress) return entries
        return entries.toMutableList().apply { this[index] = this[index].copy(progress = progress) }
    }
}

/** 本机浏览历史与小说断点同存同清。只在主线程打开、更新，SharedPreferences.apply 异步落盘。 */
object HistoryStore {
    private lateinit var prefs: SharedPreferences
    // 单 worker 串行处理快照：连续更新只编码最新的一份，避免每次都在主线程跑 JSON 编码。
    private val writer = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val writeLock = Any()
    private var pendingSnapshot: List<HistoryEntry>? = null
    private var writeScheduled = false

    @Volatile
    private var entries = emptyList<HistoryEntry>()
    var version by mutableIntStateOf(0)
        private set

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.getSharedPreferences(PrefsKeys.FILE_HISTORY, Context.MODE_PRIVATE)
        entries = HistoryRecords.decode(prefs.getString(PrefsKeys.HISTORY_ENTRIES, null))
    }

    fun all(): List<HistoryEntry> = entries

    fun list(kind: HistoryKind): List<HistoryEntry> = entries.filter { it.kind == kind }

    private fun persist(next: List<HistoryEntry>) {
        if (!::prefs.isInitialized || next === entries) return
        entries = next
        val startWorker = synchronized(writeLock) {
            pendingSnapshot = next
            if (writeScheduled) {
                false
            } else {
                writeScheduled = true
                true
            }
        }
        if (startWorker) {
            writer.launch {
                try {
                    while (true) {
                        val snapshot = synchronized(writeLock) {
                            val current = pendingSnapshot
                            pendingSnapshot = null
                            if (current == null) writeScheduled = false
                            current
                        } ?: break
                        if (snapshot.isEmpty()) {
                            prefs.edit { remove(PrefsKeys.HISTORY_ENTRIES) }
                            continue
                        }
                        val json = HistoryRecords.encode(snapshot)
                        synchronized(writeLock) {
                            // 编码期间又有更新或清空时，旧结果不再落盘。
                            if (pendingSnapshot == null && snapshot === entries) {
                                prefs.edit { putString(PrefsKeys.HISTORY_ENTRIES, json) }
                            }
                        }
                    }
                } finally {
                    synchronized(writeLock) {
                        // 若循环异常退出时还有待写快照，重置标记让下次更新能重新拉起 worker。
                        if (pendingSnapshot != null) writeScheduled = false
                    }
                }
            }
        }
        version++
    }

    fun record(
        kind: HistoryKind,
        id: String,
        title: String,
        cover: String,
        authorId: Long = 0L,
        tags: List<String> = emptyList(),
        pageCount: Int = 1,
    ) {
        if (id.isBlank() || !AppSettings.localFeaturesEnabled) return
        val entry = HistoryEntry(
            id,
            kind,
            title,
            cover,
            System.currentTimeMillis(),
            authorId = authorId,
            tags = tags.toList(),
            pageCount = HistoryRecords.safePageCount(pageCount, kind),
        )
        persist(HistoryRecords.opened(entries, entry))
    }

    internal fun openNovel(novel: Novel): HistoryEntry {
        val entry = HistoryEntry(
            novel.id.toString(),
            HistoryKind.Novel,
            novel.title,
            novel.coverUrl,
            System.currentTimeMillis(),
            authorId = novel.userId,
            tags = novel.tags.toList(),
        )
        val next = HistoryRecords.opened(entries, entry)
        // 关掉「本地功能」后不再写入本地历史，但仍返回本次会话供阅读进度使用。
        if (AppSettings.localFeaturesEnabled) persist(next)
        return next.first()
    }

    internal fun saveNovel(session: HistoryEntry, progress: NovelProgress?) {
        if (!AppSettings.localFeaturesEnabled) return
        persist(HistoryRecords.save(entries, session, progress))
    }

    fun clear() = persist(emptyList())
}
