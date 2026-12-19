package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchQueryTest {

    @Test
    fun plainWords_are_keywords() {
        val parsed = SearchQuery.parse(" 猫  女の子　空 ")
        assertEquals(listOf("猫", "女の子", "空"), parsed.keywords)
        assertTrue(parsed.tags.isEmpty())
        assertTrue(parsed.isKeywordOnly)
        assertEquals("猫 女の子 空", parsed.keywordWord)
        assertEquals("", parsed.tagWord)
    }

    @Test
    fun hashtags_are_tags_and_multiple_tags_are_kept() {
        val parsed = SearchQuery.parse("#猫 #女の子 ＃猫")
        assertTrue(parsed.keywords.isEmpty())
        assertEquals(listOf("猫", "女の子"), parsed.tags)
        assertTrue(parsed.isTagOnly)
        assertEquals("猫 女の子", parsed.tagWord)
        assertEquals("猫 女の子", parsed.word)
    }

    @Test
    fun mixed_keywords_and_tags_are_split() {
        val parsed = SearchQuery.parse("猫 #女の子 空 #青")
        assertEquals(listOf("猫", "空"), parsed.keywords)
        assertEquals(listOf("女の子", "青"), parsed.tags)
        assertTrue(parsed.isMixed)
        assertEquals("猫 空", parsed.keywordWord)
        assertEquals("女の子 青", parsed.tagWord)
        assertEquals("猫 空 女の子 青", parsed.word)
    }

    @Test
    fun bare_hash_and_blank_are_empty() {
        assertTrue(SearchQuery.parse("").isEmpty)
        assertTrue(SearchQuery.parse("   ").isEmpty)
        assertTrue(SearchQuery.parse("# ＃").isEmpty)
        assertFalse(SearchQuery.parse("#猫").isEmpty)
    }

    @Test
    fun tagToken_prefixes_only_when_missing() {
        assertEquals("#猫", SearchQuery.tagToken("猫"))
        assertEquals("#猫", SearchQuery.tagToken(" #猫 "))
        assertEquals("#猫", SearchQuery.tagToken("＃猫"))
        assertEquals("", SearchQuery.tagToken("  "))
    }
}
