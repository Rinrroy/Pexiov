package com.nexio.pixiv.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/** 阅读器里手动收藏的一个位置。 */
data class ReaderBookmark(
    val id: String,
    val novelId: Long,
    /** [NovelBlock] 列表下标。 */
    val blockIndex: Int,
    /** 段落序号（0 起），断点恢复用。 */
    val paragraphIndex: Int,
    val chapterTitle: String,
    val excerpt: String,
    val createdAt: Long,
)

/** 书签 JSON 编解码（纯逻辑，可 JVM 单测）。 */
internal object NovelBookmarkRecords {
    const val PER_NOVEL_LIMIT = 80

    fun decode(raw: String?): List<ReaderBookmark> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = runCatching { JsonParser.parseString(raw).asJsonArray }.getOrNull() ?: return emptyList()
        return array.mapNotNull { element ->
            runCatching {
                val row = element.asJsonObject
                ReaderBookmark(
                    id = row.get("id").asString,
                    novelId = row.get("novel").asLong,
                    blockIndex = row.get("block").asInt.coerceAtLeast(0),
                    paragraphIndex = row.get("para").asInt.coerceAtLeast(0),
                    chapterTitle = row.get("chapter")?.asString.orEmpty(),
                    excerpt = row.get("excerpt")?.asString.orEmpty(),
                    createdAt = row.get("ts").asLong,
                )
            }.getOrNull()
        }
    }

    fun encode(items: List<ReaderBookmark>): String = JsonArray().apply {
        items.forEach { item ->
            add(
                JsonObject().apply {
                    addProperty("id", item.id)
                    addProperty("novel", item.novelId)
                    addProperty("block", item.blockIndex)
                    addProperty("para", item.paragraphIndex)
                    addProperty("chapter", item.chapterTitle)
                    addProperty("excerpt", item.excerpt)
                    addProperty("ts", item.createdAt)
                },
            )
        }
    }.toString()

    /**
     * 同一位置重复添加时替换旧的；每篇只留最近 [PER_NOVEL_LIMIT] 条。
     * 列表未变时返回相同列表，调用方可跳过落盘。
     */
    fun add(items: List<ReaderBookmark>, bookmark: ReaderBookmark): List<ReaderBookmark> {
        // 同一 novelId + blockIndex 的旧条目去掉（位置重复替换）
        val filtered = items.filterNot { it.novelId == bookmark.novelId && it.blockIndex == bookmark.blockIndex }
        val merged = (listOf(bookmark) + filtered.filter { it.novelId == bookmark.novelId })
            .sortedByDescending { it.createdAt }
            .take(PER_NOVEL_LIMIT)
        val others = filtered.filter { it.novelId != bookmark.novelId }
        return merged + others
    }

    /**
     * 删除一条；本来就没有时返回 null，调用方可跳过落盘。
     */
    fun remove(items: List<ReaderBookmark>, novelId: Long, id: String): List<ReaderBookmark> =
        items.filterNot { it.novelId == novelId && it.id == id }
}

/** 后台只接收唤醒信号。取最新快照和提交偏好共用一把锁，退后台补写后旧信号也不会回写旧值。 */
internal class NovelSnapshotWriter<T : Any>(scope: CoroutineScope, private val write: (T) -> Unit) {
    private val pending = AtomicReference<T?>(null)
    private val signals = Channel<Unit>(Channel.CONFLATED)

    init {
        scope.launch {
            for (signal in signals) flush()
        }
    }

    fun enqueue(snapshot: T) {
        pending.set(snapshot)
        signals.trySend(Unit)
    }

    @Synchronized
    fun flush() {
        val snapshot = pending.getAndSet(null) ?: return
        write(snapshot)
    }
}

/** 本机小说书签，与正文断点分开存（novel_reader）。只在主线程读写。 */
object NovelBookmarks {
    private var writes: NovelSnapshotWriter<List<ReaderBookmark>>? = null
    private var items = emptyList<ReaderBookmark>()
    /** 按 novelId 缓存排序后的列表，items 变更时清空。 */
    private val listCache = mutableMapOf<Long, List<ReaderBookmark>>()
    var version by mutableIntStateOf(0)
        private set

    @Synchronized
    fun init(context: Context) {
        if (writes != null) return
        val store = context.getSharedPreferences(PrefsKeys.FILE_NOVEL_READER, Context.MODE_PRIVATE)
        items = NovelBookmarkRecords.decode(store.getString(PrefsKeys.NOVEL_BOOKMARKS, null))
        writes = NovelSnapshotWriter(CoroutineScope(Dispatchers.IO)) { snapshot ->
            store.edit { putString(PrefsKeys.NOVEL_BOOKMARKS, NovelBookmarkRecords.encode(snapshot)) }
        }
    }

    internal fun flush() {
        writes?.flush()
    }

    fun list(novelId: Long): List<ReaderBookmark> {
        version
        return listCache.getOrPut(novelId) {
            items.filter { it.novelId == novelId }.sortedByDescending { it.createdAt }
        }
    }

    fun add(bookmark: ReaderBookmark) {
        val next = NovelBookmarkRecords.add(items, bookmark)
        if (next == items) return
        items = next
        listCache.clear()
        persist()
    }

    fun remove(novelId: Long, id: String) {
        val next = NovelBookmarkRecords.remove(items, novelId, id)
        if (next == items) return
        items = next
        listCache.clear()
        persist()
    }

    private fun persist() {
        writes?.enqueue(items)
        version++
    }
}
