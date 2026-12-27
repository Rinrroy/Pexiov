package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 搜索历史的纯列表运算（无 Android 依赖，可直接 JVM 单测）。
 *
 * 运算结果为 null 表示「列表内容没变」：调用方据此跳过 SharedPreferences 落盘，
 * 重复添加同一个词、删除不存在的词都不再白写一次磁盘。
 */
internal object SearchHistoryItems {
    /** 历史条数上限。 */
    const val LIMIT = 30

    /** 去重、最新在前、截断到上限。空白词忽略。 */
    fun add(items: List<String>, word: String): List<String>? {
        val w = word.trim()
        if (w.isEmpty()) return null
        val next = (listOf(w) + items.filterNot { it == w }).take(LIMIT)
        return if (next == items) null else next
    }

    /** 删除一条；本来就没有时返回 null。 */
    fun remove(items: List<String>, word: String): List<String>? {
        val next = items.filterNot { it == word }
        return if (next == items) null else next
    }
}

/** 搜索历史：去重、最新在前、上限 30 条，可单条删除。 */
class SearchHistory(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PrefsKeys.FILE_SEARCH_HISTORY, Context.MODE_PRIVATE)

    var items by mutableStateOf(load())
        private set

    private fun load(): List<String> = JsonPrefs.readStrings(prefs, PrefsKeys.ITEMS)

    private fun persist() {
        JsonPrefs.writeStrings(prefs, PrefsKeys.ITEMS, items)
    }

    fun add(word: String) {
        val next = SearchHistoryItems.add(items, word) ?: return
        items = next
        persist()
    }

    fun remove(word: String) {
        val next = SearchHistoryItems.remove(items, word) ?: return
        items = next
        persist()
    }

    fun clear() {
        if (items.isEmpty()) return
        items = emptyList()
        persist()
    }
}
