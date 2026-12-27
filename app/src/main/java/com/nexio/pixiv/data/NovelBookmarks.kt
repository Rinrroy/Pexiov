package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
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

    /** 同一位置重复添加时替换旧的；每篇只留最近 [PER_NOVEL_LIMIT] 条。 */
    fun add(items: List<ReaderBookmark>, bookmark: ReaderBookmark): List<ReaderBookmark> {
        val sameNovel = items.filter { it.novelId == bookmark.novelId && it.blockIndex != bookmark.blockIndex }
        val merged = (listOf(bookmark) + sameNovel).sortedByDescending { it.createdAt }
        val kept = merged.take(PER_NOVEL_LIMIT)
        val others = items.filter { it.novelId != bookmark.novelId }
        return kept + others
    }

    fun remove(items: List<ReaderBookmark>, novelId: Long, id: String): List<ReaderBookmark> =
        items.filterNot { it.novelId == novelId && it.id == id }
}

/** 本机小说书签，与正文断点分开存（novel_reader）。只在主线程读写。 */
object NovelBookmarks {
    private var prefs: SharedPreferences? = null
    private val writes = Channel<List<ReaderBookmark>>(Channel.CONFLATED)
    private var items = emptyList<ReaderBookmark>()
    var version by mutableIntStateOf(0)
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val store = context.getSharedPreferences(PrefsKeys.FILE_NOVEL_READER, Context.MODE_PRIVATE)
        prefs = store
        items = NovelBookmarkRecords.decode(store.getString(PrefsKeys.NOVEL_BOOKMARKS, null))
        CoroutineScope(Dispatchers.IO).launch {
            for (snapshot in writes) {
                store.edit().putString(PrefsKeys.NOVEL_BOOKMARKS, NovelBookmarkRecords.encode(snapshot)).apply()
            }
        }
    }

    fun list(novelId: Long): List<ReaderBookmark> {
        version
        return items.filter { it.novelId == novelId }.sortedByDescending { it.createdAt }
    }

    fun add(bookmark: ReaderBookmark) {
        items = NovelBookmarkRecords.add(items, bookmark)
        persist()
    }

    fun remove(novelId: Long, id: String) {
        items = NovelBookmarkRecords.remove(items, novelId, id)
        persist()
    }

    private fun persist() {
        if (prefs != null) writes.trySend(items)
        version++
    }
}
