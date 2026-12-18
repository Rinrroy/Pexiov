package com.nexio.pixiv.data

import android.content.Context
import android.os.LocaleList
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

/** 应用内语言。 */
enum class AppLanguage(val tag: String, val label: String, val nativeLabel: String) {
    System("", "跟随系统", "跟随系统"),
    ZhHans("zh-CN", "简体中文", "简体中文"),
    ZhHant("zh-TW", "繁體中文", "繁體中文"),
    English("en", "English", "English"),
    Japanese("ja", "日本語", "日本語"),
}

/**
 * 语言选择与落地。
 *
 * Android 13+ 有系统级的「应用语言」API（LocaleManager），改完系统会重建 Activity；
 * 语言本身的翻译在 [I18n] 里按源文案查表，缺条目就回落到简体中文。
 */
object LangSettings {
    private const val KEY_LANG = "app_language"

    var current by mutableStateOf(AppLanguage.System)
        private set

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
        val tag = prefs.getString(KEY_LANG, "").orEmpty()
        current = AppLanguage.entries.firstOrNull { it.tag == tag } ?: AppLanguage.System
        I18n.applyLocale(resolveLocale(current))
    }

    /** 选择语言：先落盘，再交给系统应用语言 API。 */
    fun select(context: Context, language: AppLanguage) {
        current = language
        context.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
            .edit().putString(KEY_LANG, language.tag).apply()
        val applied = resolveLocale(language)
        I18n.applyLocale(applied)
        runCatching {
            context.getSystemService(android.app.LocaleManager::class.java)
                ?.applicationLocales = if (language.tag.isEmpty()) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList(applied)
            }
        }
    }

    private fun resolveLocale(language: AppLanguage): Locale = when (language) {
        AppLanguage.System -> Locale.getDefault()
        else -> Locale.forLanguageTag(language.tag)
    }
}
