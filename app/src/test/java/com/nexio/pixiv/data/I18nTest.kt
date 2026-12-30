package com.nexio.pixiv.data

import android.app.LocaleManager
import android.content.Context
import com.nexio.pixiv.R
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment

class I18nTest : LocalizedTest() {
    private val previous = I18n.locale

    @After
    fun restoreLanguage() {
        I18n.applyLocale(previous)
    }

    @Test
    fun unsupportedLanguageUsesEnglishResourcesAndPluralRules() {
        assertEquals("Download progress", I18n.resourcesFor(Locale.FRENCH).getString(R.string.download_progress))
        I18n.applyLocale(Locale.FRENCH)
        assertEquals(Locale.ENGLISH, I18n.locale)
        assertEquals("0 columns", I18n.quantity(R.plurals.onboarding_columns, 0))
        I18n.applyLocale(Locale.forLanguageTag("zh-SG"))
        assertEquals("下载进度", I18n.t(R.string.download_progress))
    }

    @Test
    fun followVisibilityAndAnonymousDonorsHaveDifferentLabels() {
        I18n.applyLocale(Locale.ENGLISH)
        assertEquals("Private", I18n.t(R.string.visibility_private))
        assertEquals("Anonymous", I18n.t(R.string.anonymous))
        I18n.applyLocale(Locale.JAPANESE)
        assertEquals("非公開", I18n.t(R.string.visibility_private))
        assertEquals("匿名", I18n.t(R.string.anonymous))
    }

    @Test
    fun traditionalChineseMatchesScriptAndFormatsNotifications() {
        I18n.applyLocale(Locale.TAIWAN)
        assertEquals("下載進度", I18n.t(R.string.download_progress))
        I18n.applyLocale(Locale.forLanguageTag("zh-Hant-HK"))
        assertEquals("下載進度", I18n.t(R.string.download_progress))
        assertEquals("已儲存 2 / 5 張", I18n.t(R.string.download_saved_progress, 2, 5))
        assertEquals("達標率 80%", I18n.t(R.string.artist_hit_rate_percent, 80))
    }

    @Test
    fun languageChangesUpdatePluralFormsAndStoredDownloadLabels() {
        I18n.applyLocale(Locale.ENGLISH)
        assertEquals("1 column", I18n.quantity(R.plurals.onboarding_columns, 1))
        assertEquals("3 columns", I18n.quantity(R.plurals.onboarding_columns, 3))
        assertEquals(" · 1 work", I18n.quantity(R.plurals.works_count, 1))
        assertEquals(" · 2 works", I18n.quantity(R.plurals.works_count, 2))
        assertEquals("1 minute ago", cacheAge(60_000L, 0L))
        assertEquals("2 minutes ago", cacheAge(120_000L, 0L))
        assertEquals("Recording… 1:05 left", FeatureLog.recordingCountdown(65))
        assertEquals(I18n.t(R.string.connection_timed_out), downloadLabel("连接超时"))
        assertEquals("HTTP 404", downloadLabel("HTTP 404"))
        I18n.applyLocale(Locale.SIMPLIFIED_CHINESE)
        assertEquals("连接超时", downloadLabel("连接超时"))
    }

    @Test
    fun legacyLanguageMigratesOnceAndSystemChoiceSurvivesRestart() {
        val app = RuntimeEnvironment.getApplication()
        val prefs = app.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
        prefs.edit().putString(PrefsKeys.APP_LANGUAGE, "ja").apply()
        LangSettings.init(app)
        assertEquals(AppLanguage.Japanese, LangSettings.current)
        assertEquals("ダウンロード進捗", I18n.t(R.string.download_progress))

        LangSettings.select(app, AppLanguage.English)
        assertEquals("Download progress", I18n.t(R.string.download_progress))
        LangSettings.select(app, AppLanguage.System)
        LangSettings.init(app)
        val manager = checkNotNull(app.getSystemService(LocaleManager::class.java))
        assertEquals(AppLanguage.System, LangSettings.current)
        assertEquals(manager.systemLocales[0], I18n.locale)
    }

    @Test
    fun settingsAndProgressUseTheirOwnLocalizedLabels() {
        val ids = listOf(R.string.settings_interface, R.string.settings_content, R.string.settings_data, R.string.settings_off)
        for ((locale, labels) in listOf(
            Locale.SIMPLIFIED_CHINESE to listOf("界面与操作", "内容与工具", "数据与应用", "未启用"),
            Locale.TAIWAN to listOf("介面與操作", "內容與工具", "資料與應用程式", "未啟用"),
            Locale.ENGLISH to listOf("Interface & controls", "Content & tools", "Data & app", "Off"),
            Locale.JAPANESE to listOf("画面と操作", "コンテンツとツール", "データとアプリ", "オフ"),
        )) {
            I18n.applyLocale(locale)
            assertEquals(labels, ids.map { I18n.t(it) })
            assertTrue(I18n.t(R.string.download_percent, 62L).contains("62%"))
            assertTrue(I18n.t(R.string.page_number, 3).contains("3"))
        }
    }
}
