package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

/** 搜索历史：去重、最新在前、上限 30 条，可单条删除。 */
class SearchHistory(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PrefsKeys.FILE_SEARCH_HISTORY, Context.MODE_PRIVATE)
    private val gson = Gson()

    var items by mutableStateOf(load())
        private set

    private fun load(): List<String> {
        val json = prefs.getString(PrefsKeys.ITEMS, null) ?: return emptyList()
        return runCatching {
            gson.fromJson<List<String>>(json, object : TypeToken<List<String>>() {}.type)
        }.getOrDefault(emptyList())
    }

    private fun persist() {
        prefs.edit().putString(PrefsKeys.ITEMS, gson.toJson(items)).apply()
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
