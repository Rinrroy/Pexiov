package com.nexio.pixiv.ui.components

import com.nexio.pixiv.data.I18n
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** 紧凑数字按界面语言切换单位。 */
class FormatCountTest {

    private val originalLocale = Locale.getDefault()

    @Before
    fun setUp() {
        I18n.applyLocale(Locale.SIMPLIFIED_CHINESE)
    }

    @After
    fun tearDown() {
        I18n.applyLocale(originalLocale)
    }

    @Test
    fun chineseAndJapaneseUseWan() {
        I18n.applyLocale(Locale.SIMPLIFIED_CHINESE)
        assertEquals("1.2万", formatCount(12345))
        assertEquals("1.2k", formatCount(1234))
        assertEquals("999", formatCount(999))

        I18n.applyLocale(Locale.JAPANESE)
        assertEquals("1.2万", formatCount(12345))
        assertEquals("1.2k", formatCount(1234))
    }

    @Test
    fun englishUsesKAndM() {
        I18n.applyLocale(Locale.ENGLISH)
        assertEquals("12.3K", formatCount(12345))
        assertEquals("1.2K", formatCount(1234))
        assertEquals("1.2M", formatCount(1_234_567))
        assertEquals("999", formatCount(999))
    }
}
