package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchInputPolicyTest {

    @Test
    fun sanitize_blank_and_controls_yield_empty() {
        assertEquals("", SearchInputPolicy.sanitize(""))
        assertEquals("", SearchInputPolicy.sanitize(" \t\n\u3000 "))
        assertEquals("", SearchInputPolicy.sanitize("\u0000\u0007"))
    }

    @Test
    fun sanitize_collapses_whitespace_and_strips_control_chars() {
        assertEquals("猫 女の子 空", SearchInputPolicy.sanitize("  猫\n\n女の子\t　空  "))
        assertEquals("猫女孩子", SearchInputPolicy.sanitize("猫\u0000女\u0007孩子"))
    }

    @Test
    fun sanitize_feeds_parser_with_clean_keywords_and_tags() {
        val clean = SearchInputPolicy.sanitize("  猫\r\n#标签\u0000  ")
        val parsed = SearchQuery.parse(clean)
        assertEquals(listOf("猫"), parsed.keywords)
        assertEquals(listOf("标签"), parsed.tags)
    }

    @Test
    fun sanitize_caps_length_and_never_leaves_trailing_space() {
        val long = SearchInputPolicy.sanitize("猫 ".repeat(150))
        assertTrue(long.length <= SearchInputPolicy.MAX_QUERY_LENGTH)
        assertFalse(long.endsWith(" "))
        assertEquals(199, long.length)
        assertTrue(long.endsWith("猫"))
        assertEquals("猫", SearchQuery.parse(long).keywordWord)
    }

    @Test
    fun sanitize_does_not_split_surrogate_pair_at_limit() {
        val raw = "a".repeat(SearchInputPolicy.MAX_QUERY_LENGTH - 1) + "😀"
        val clean = SearchInputPolicy.sanitize(raw)
        assertEquals(SearchInputPolicy.MAX_QUERY_LENGTH - 1, clean.length)
        assertFalse(clean.last().isHighSurrogate())
    }

    @Test
    fun pid_accepts_only_six_plus_ascii_digits_in_range() {
        assertEquals(123456L, SearchInputPolicy.pidSearchId(SearchQuery.parse("123456")))
        assertEquals(123456L, SearchInputPolicy.pidSearchId(SearchQuery.parse(" 123456 ")))
        assertNull(SearchInputPolicy.pidSearchId(SearchQuery.parse("12345")))
        assertNull(SearchInputPolicy.pidSearchId(SearchQuery.parse("12345a")))
        assertNull(SearchInputPolicy.pidSearchId(SearchQuery.parse("123456 789012")))
        assertNull(SearchInputPolicy.pidSearchId(SearchQuery.parse("123456 #猫")))
        assertNull(SearchInputPolicy.pidSearchId(SearchQuery.parse("#123456")))
    }

    @Test
    fun pid_rejects_fullwidth_digits_zero_and_long_overflow() {
        assertNull(SearchInputPolicy.pidSearchId(SearchQuery.parse("１２３４５６")))
        assertNull(SearchInputPolicy.pidSearchId(SearchQuery.parse("000000")))
        assertNull(SearchInputPolicy.pidSearchId(SearchQuery.parse("9999999999999999999")))
        assertNull(SearchInputPolicy.pidSearchId(SearchQuery.parse("1".repeat(250))))
        assertEquals(999999999999999999L, SearchInputPolicy.pidSearchId(SearchQuery.parse("999999999999999999")))
    }
}
