package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 本机共用，不修改账号的关注、收藏或远端屏蔽列表。 */
internal object MuteStore {
    private lateinit var prefs: SharedPreferences
    private var rules by mutableStateOf(MuteRules())
    var version by mutableIntStateOf(0)
        private set
    val entries get() = rules.entries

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

    @Synchronized
    fun setMuted(entry: MuteEntry, muted: Boolean) {
        val next = rules.update(entry, muted)
        if (next === rules) return
        prefs.edit().putString(PrefsKeys.ITEMS, next.encode()).apply()
        rules = next
        version++
    }
}
