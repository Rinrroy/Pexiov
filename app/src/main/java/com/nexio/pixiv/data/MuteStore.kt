package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/** 本机共用，不修改账号的关注、收藏或远端屏蔽列表。 */
internal object MuteStore {
    private lateinit var prefs: SharedPreferences
    private var rules by mutableStateOf(MuteRules())
    var version by mutableIntStateOf(0)
        private set
    val entries get() = rules.entries
    /** 过滤一整页时只读取一次当前规则，空规则不必逐项查询索引。 */
    val activeRules: MuteRules? get() = rules.takeIf { it.entries.isNotEmpty() }

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PrefsKeys.FILE_MUTES, Context.MODE_PRIVATE)
        rules = MuteRules.decode(prefs.getString(PrefsKeys.ITEMS, null))
        version++
    }

    fun hiddenUser(id: Long): Boolean = rules.hiddenUser(id)
    fun hiddenTag(name: String): Boolean = rules.hiddenTag(name)
    fun hidden(id: Long, userId: Long, tags: List<String>, novel: Boolean = false): Boolean = rules.hidden(id, userId, tags, novel)
    fun contains(entry: MuteEntry): Boolean = rules.contains(entry)

    fun setMuted(entry: MuteEntry, muted: Boolean) = applyChanges(mapOf(entry to muted))

    /** 只写本次调整的规则。多选标签时仅发布一次，防止详情页提前退出。 */
    @Synchronized
    fun applyChanges(changes: Map<MuteEntry, Boolean>) {
        val next = changes.entries.fold(rules) { current, (entry, muted) -> current.update(entry, muted) }
        if (next === rules) return
        prefs.edit { putString(PrefsKeys.ITEMS, next.encode()) }
        rules = next
        version++
    }
}
