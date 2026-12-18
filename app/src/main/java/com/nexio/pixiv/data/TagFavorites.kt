package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.reflect.TypeToken

/**
 * 收藏的标签：本地保存、最新在前、上限 60 条。
 *
 * 点收藏标签会把它拼进搜索词（空格分隔 = 多标签 AND），
 * 长按可删除，和 pixiv 网页的多标签表达式一致。
 */
class TagFavorites(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PrefsKeys.FILE_TAG_FAVORITES, Context.MODE_PRIVATE)

    var items by mutableStateOf(load())
        private set

    private fun load(): List<String> {
        val json = prefs.getString(PrefsKeys.ITEMS, null) ?: return emptyList()
        return runCatching {
            AppJson.gson.fromJson<List<String>>(json, object : TypeToken<List<String>>() {}.type)
        }.getOrDefault(emptyList())
    }

    private fun persist() {
        prefs.edit().putString(PrefsKeys.ITEMS, AppJson.gson.toJson(items)).apply()
    }

    fun contains(tag: String): Boolean = items.any { it.equals(tag, ignoreCase = true) }

    /** 收藏 / 取消收藏，返回操作后是否处于收藏状态。 */
    fun toggle(tag: String): Boolean {
        val t = tag.trim()
        if (t.isEmpty()) return false
        return if (contains(t)) {
            items = items.filterNot { it.equals(t, ignoreCase = true) }
            persist()
            false
        } else {
            items = (listOf(t) + items.filterNot { it.equals(t, ignoreCase = true) }).take(60)
            persist()
            true
        }
    }

    fun remove(tag: String) {
        items = items.filterNot { it.equals(tag, ignoreCase = true) }
        persist()
    }
}
