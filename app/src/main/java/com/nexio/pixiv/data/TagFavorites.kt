package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 收藏的标签：本地保存、最新在前、上限 60 条。
 *
 * 点收藏标签会把它拼进搜索词（空格分隔 = 多标签 AND），
 * 长按可删除，和 pixiv 网页的多标签表达式一致。
 */
class TagFavorites(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PrefsKeys.FILE_TAG_FAVORITES, Context.MODE_PRIVATE)

    var items by mutableStateOf(load())
        private set

    private fun load(): List<String> = JsonPrefs.readStrings(prefs, PrefsKeys.ITEMS)

    private fun persist() {
        JsonPrefs.writeStrings(prefs, PrefsKeys.ITEMS, items)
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

    fun clear() {
        if (items.isEmpty()) return
        items = emptyList()
        persist()
    }

    companion object {
        @Volatile
        private var shared: TagFavorites? = null

        /** 全局共用一份（搜索页标签墙与作品详情页的标签菜单要看到同一份收藏状态）。 */
        fun get(context: Context): TagFavorites =
            shared ?: synchronized(this) {
                shared ?: TagFavorites(context.applicationContext).also { shared = it }
            }
    }
}
