package com.nexio.pixiv.data

import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class I18nTest {
    private val previous = I18n.locale

    @After
    fun restoreLanguage() {
        I18n.applyLocale(previous)
    }

    @Test
    fun followVisibilityAndAnonymousDonorsHaveDifferentLabels() {
        I18n.applyLocale(Locale.ENGLISH)
        assertEquals("Private", I18n.t("非公开"))
        assertEquals("Anonymous", I18n.t("匿名"))
        I18n.applyLocale(Locale.JAPANESE)
        assertEquals("非公開", I18n.t("非公开"))
        assertEquals("匿名", I18n.t("匿名"))
    }

    @Test
    fun traditionalChineseKeepsFallbackCharactersAndFormatsNotifications() {
        I18n.applyLocale(Locale.TAIWAN)
        assertEquals("來源、標籤、下載、過濾", I18n.t("来源、标签、下载、过滤"))
        assertEquals("下載進度", I18n.t("下载进度"))
        assertEquals("已儲存 2 / 5 張", I18n.t("已保存 %d / %d 张").format(Locale.TAIWAN, 2, 5))
        assertEquals("達標率 80%", I18n.t("达标率 %d%%").format(Locale.TAIWAN, 80))
    }
}
