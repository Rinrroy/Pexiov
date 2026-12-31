package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SearchInputPolicyTest {

    @Test
    fun pid_requires_one_numeric_keyword_of_at_least_six_digits() {
        assertEquals(123456L, SearchInputPolicy.pidSearchId(SearchQuery.parse("123456")))
        assertEquals(123456L, SearchInputPolicy.pidSearchId(SearchQuery.parse(" 123456 ")))
        assertNull(SearchInputPolicy.pidSearchId(SearchQuery.parse("12345")))
        assertNull(SearchInputPolicy.pidSearchId(SearchQuery.parse("12345a")))
        assertNull(SearchInputPolicy.pidSearchId(SearchQuery.parse("123456 789012")))
        assertNull(SearchInputPolicy.pidSearchId(SearchQuery.parse("123456 #猫")))
        assertNull(SearchInputPolicy.pidSearchId(SearchQuery.parse("#123456")))
    }

    @Test
    fun pid_preserves_fullwidth_digits_and_leading_zeros() {
        assertEquals(123456L, SearchInputPolicy.pidSearchId(SearchQuery.parse("１２３４５６")))
        val padded = "0".repeat(210) + "123456"
        assertEquals(123456L, SearchInputPolicy.pidSearchId(SearchQuery.parse(padded)))
        val mixed = SearchQuery.parse("$padded #猫")
        assertEquals(listOf("猫"), mixed.tags)
        assertNull(SearchInputPolicy.pidSearchId(mixed))
    }

    @Test
    fun pid_rejects_zero_and_overflow() {
        assertNull(SearchInputPolicy.pidSearchId(SearchQuery.parse("000000")))
        assertNull(SearchInputPolicy.pidSearchId(SearchQuery.parse("9223372036854775808")))
        assertNull(SearchInputPolicy.pidSearchId(SearchQuery.parse("1".repeat(250))))
        assertEquals(Long.MAX_VALUE, SearchInputPolicy.pidSearchId(SearchQuery.parse(Long.MAX_VALUE.toString())))
    }
}
