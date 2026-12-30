package com.nexio.pixiv.data

import android.app.Application
import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.nexio.pixiv.R

/** 空语言列表表示跟随系统。 */
enum class AppLanguage(val tag: String, @StringRes val label: Int) {
    System("", R.string.follow_system),
    ZhHans("zh-CN", R.string.language_simplified_chinese),
    ZhHant("zh-TW", R.string.language_traditional_chinese),
    English("en", R.string.language_english),
    Japanese("ja", R.string.language_japanese),
}

object LangSettings {
    var current by mutableStateOf(AppLanguage.System)
        private set

    fun init(app: Application) {
        I18n.init(app)
        val manager = app.getSystemService(LocaleManager::class.java) ?: return
        // 旧版同时记录了偏好与应用语言。只迁移一次，之后以系统「应用语言」为准。
        val prefs = app.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
        if (prefs.contains(PrefsKeys.APP_LANGUAGE)) {
            val tag = prefs.getString(PrefsKeys.APP_LANGUAGE, "")
            if (manager.applicationLocales.isEmpty && AppLanguage.entries.any { it.tag == tag }) {
                manager.applicationLocales = LocaleList.forLanguageTags(tag)
            }
            prefs.edit { remove(PrefsKeys.APP_LANGUAGE) }
        }
        refresh(manager)
    }

    fun select(context: Context, language: AppLanguage) {
        val manager = context.getSystemService(LocaleManager::class.java) ?: return
        manager.applicationLocales = LocaleList.forLanguageTags(language.tag)
        refresh(manager)
    }

    fun refresh(manager: LocaleManager) {
        val selected = manager.applicationLocales[0]
        current = AppLanguage.entries.firstOrNull { it.tag == selected?.toLanguageTag() } ?: AppLanguage.System
        I18n.applyLocale(selected ?: manager.systemLocales[0])
    }
}
