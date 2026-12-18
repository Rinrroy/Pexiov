package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.reflect.TypeToken

/** 本地星标存储；登录后可与账号收藏双向同步。 */
class FavoritesStore(context: Context) {

    private val prefs: SharedPreferences =
        context.getSharedPreferences(PrefsKeys.FILE_FAVORITES, Context.MODE_PRIVATE)

    var items by mutableStateOf(load())
        private set

    private fun load(): List<Illust> {
        val json = prefs.getString(PrefsKeys.ITEMS, null) ?: return emptyList()
        return runCatching {
            AppJson.gson.fromJson<List<Illust>>(json, object : TypeToken<List<Illust>>() {}.type)
        }.getOrDefault(emptyList())
    }

    private fun persist() {
        prefs.edit().putString(PrefsKeys.ITEMS, AppJson.gson.toJson(items)).apply()
    }

    fun contains(id: Long): Boolean = items.any { it.id == id }

    /** 星标变化的同步钩子：参数是作品与「是否新加」，由 App 层接到账号接口。 */
    var onSync: ((Illust, Boolean) -> Unit)? = null

    fun toggle(illust: Illust) {
        val adding = !contains(illust.id)
        items = if (adding) {
            listOf(illust) + items
        } else {
            items.filterNot { it.id == illust.id }
        }
        persist()
        onSync?.invoke(illust, adding)
    }

    /** 账号收藏合并进本地（按 id 去重，账号的在前）。 */
    fun mergeFromAccount(remote: List<Illust>) {
        val seen = HashSet<Long>()
        items = (remote + items).filter { seen.add(it.id) }
        persist()
    }
}
