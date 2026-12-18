package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.reflect.TypeToken

/** 浏览历史的类型：作品、画师、特辑、珍藏册都在同一份历史里。 */
enum class HistoryKind(val key: String, val label: String) {
    Artwork("artwork", "作品"),
    User("user", "画师"),
    Pixivision("pixivision", "特辑"),
    Collection("collection", "珍藏册"),
}

/** 一条历史记录。 */
data class HistoryEntry(
    val id: String,
    val kind: HistoryKind,
    val title: String,
    val cover: String,
    val ts: Long,
)

/**
 * 全局浏览历史：作品 / 画师 / 特辑 / 珍藏册共用一份，按时间倒序，最多 [LIMIT] 条。
 * 只存展示要用的字段，点回去时按 id 重新取内容。
 */
object HistoryStore {
    private const val LIMIT = 200
    private lateinit var prefs: SharedPreferences
    private val type = object : TypeToken<List<HistoryEntry>>() {}.type

    /** 内容变化时自增，界面拿它当重组键。 */
    var version by mutableStateOf(0)
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PrefsKeys.FILE_HISTORY, Context.MODE_PRIVATE)
    }

    fun all(): List<HistoryEntry> {
        if (!::prefs.isInitialized) return emptyList()
        val raw = prefs.getString(PrefsKeys.HISTORY_ENTRIES, null) ?: return emptyList()
        // 特辑与珍藏册不再记历史，旧数据里这两类直接过滤掉
        return runCatching { AppJson.gson.fromJson<List<HistoryEntry>>(raw, type) }
            .getOrDefault(emptyList())
            .filter { it.kind == HistoryKind.Artwork || it.kind == HistoryKind.User }
            .sortedByDescending { it.ts }
    }

    fun list(kind: HistoryKind): List<HistoryEntry> = all().filter { it.kind == kind }

    fun record(kind: HistoryKind, id: String, title: String, cover: String) {
        if (!::prefs.isInitialized || id.isBlank()) return
        val next = (
            listOf(HistoryEntry(id, kind, title, cover, System.currentTimeMillis())) +
                all().filterNot { it.kind == kind && it.id == id }
            ).take(LIMIT)
        prefs.edit().putString(PrefsKeys.HISTORY_ENTRIES, AppJson.gson.toJson(next)).apply()
        version++
    }

    fun clear() {
        if (!::prefs.isInitialized) return
        prefs.edit().remove(PrefsKeys.HISTORY_ENTRIES).apply()
        version++
    }
}
