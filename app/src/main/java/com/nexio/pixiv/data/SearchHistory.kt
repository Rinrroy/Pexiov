package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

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
        val w = word.trim()
        if (w.isEmpty()) return
        items = (listOf(w) + items.filterNot { it == w }).take(30)
        persist()
    }

    fun remove(word: String) {
        items = items.filterNot { it == word }
        persist()
    }

    fun clear() {
        items = emptyList()
        persist()
    }
}
