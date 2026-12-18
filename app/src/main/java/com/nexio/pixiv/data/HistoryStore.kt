package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/** 浏览历史的两条独立线：pixivision 特辑、珍藏册。 */
enum class HistoryKind(val key: String) {
    Pixivision("pixivision"),
    Collection("collection"),
}

/** 一条历史记录。 */
data class HistoryEntry(
    val id: String,
    val title: String,
    val cover: String,
    val ts: Long,
)

/**
 * 特辑与珍藏册各自的浏览历史（最近在前，最多 60 条）。
 * 只存展示要用的字段，点回去时按 id 重新取内容。
 */
object HistoryStore {
    private const val LIMIT = 60
    private lateinit var prefs: SharedPreferences
    private val gson get() = AppJson.gson
    private val type = object : TypeToken<List<HistoryEntry>>() {}.type

    var version by mutableStateOf(0)
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PrefsKeys.FILE_HISTORY, Context.MODE_PRIVATE)
    }

    fun list(kind: HistoryKind): List<HistoryEntry> {
        if (!::prefs.isInitialized) return emptyList()
        val raw = prefs.getString(kind.key, null) ?: return emptyList()
        return runCatching { gson.fromJson<List<HistoryEntry>>(raw, type) }.getOrDefault(emptyList())
    }

    fun record(kind: HistoryKind, id: String, title: String, cover: String) {
        if (!::prefs.isInitialized || id.isBlank()) return
        val next = (
            listOf(HistoryEntry(id, title, cover, System.currentTimeMillis())) +
                list(kind).filterNot { it.id == id }
            ).take(LIMIT)
        prefs.edit().putString(kind.key, gson.toJson(next)).apply()
        version++
    }

    fun clear(kind: HistoryKind) {
        if (!::prefs.isInitialized) return
        prefs.edit().remove(kind.key).apply()
        version++
    }
}
