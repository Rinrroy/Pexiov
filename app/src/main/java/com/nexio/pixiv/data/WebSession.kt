package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * pixiv 网页会话（cookie）。
 *
 * App 的 OAuth token 只能调 App API；网页的「浏览与显示」设置、头像原图、
 * 资料编辑都只认网页会话，所以单独存一份 cookie。
 */
object WebSession {
    private lateinit var prefs: SharedPreferences

    /** 当前是否有网页会话（cookie 里带 PHPSESSID）。 */
    var loggedIn by mutableStateOf(false)
        private set

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PrefsKeys.FILE_WEB_SESSION, Context.MODE_PRIVATE)
        loggedIn = prefs.getString(PrefsKeys.WEB_COOKIE, "").orEmpty().contains("PHPSESSID")
    }

    fun cookie(): String = prefs.getString(PrefsKeys.WEB_COOKIE, "").orEmpty()

    fun save(cookie: String) {
        prefs.edit().putString(PrefsKeys.WEB_COOKIE, cookie).apply()
        loggedIn = cookie.contains("PHPSESSID")
    }

    fun clear() {
        prefs.edit().remove(PrefsKeys.WEB_COOKIE).apply()
        loggedIn = false
    }
}
