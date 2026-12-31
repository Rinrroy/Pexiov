package com.nexio.pixiv.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class TagCompletionTest {
    @Test
    fun preservesPreviousWordsWhitespaceAndExclusions() {
        val query = "  猫　空  -初音"
        assertEquals("初音", TagCompletion.lastWord(query))
        assertEquals("  猫　空  -初音ミク", TagCompletion.replaceLast(query, "初音ミク"))
        assertEquals("Cat", TagCompletion.replaceLast("Ca", "Cat"))
        assertEquals("猫 青空", TagCompletion.replaceLast("猫 ", "青空"))
    }

    @Test
    fun pickedSuggestionIsFilledAsTagWithoutDuplicatingHash() {
        assertEquals("#初音ミク", TagCompletion.replaceLastTag("初音", "初音ミク"))
        assertEquals("猫 #初音ミク", TagCompletion.replaceLastTag("猫 初音", "初音ミク"))
        assertEquals("猫 #初音ミク", TagCompletion.replaceLastTag("猫 #初音", "初音ミク"))
        assertEquals("#東方Project", TagCompletion.replaceLastTag("#東方", "東方Project"))
    }

    @Test
    fun hashtagPrefixIsSkippedForSuggestionButKeptOnReplace() {
        assertEquals("初音", TagCompletion.lastWord("#初音"))
        assertEquals("#初音ミク", TagCompletion.replaceLast("#初音", "初音ミク"))
        assertEquals("猫 #初音ミク", TagCompletion.replaceLast("猫 #初音", "初音ミク"))
        assertEquals("", TagCompletion.lastWord("#"))
    }

    @Test
    fun noSuggestionsForPidOrMissingWord() {
        listOf("", "　", "犬 ", "123456", "鳥 -", "a".repeat(101)).forEach {
            assertEquals("", TagCompletion.lastWord(it))
        }
        assertEquals("2B", TagCompletion.lastWord("ゲーム 2B"))
    }

    @Test
    fun parsesOriginalAndOptionalTranslationAndIgnoresInvalidRows() {
        val result = TagCompletion.parse(
            """{"tags":[{"name":"初音ミク","translated_name":"初音未来"},null,{"name":{}},
                {"name":"Cat","translated_name":null},{"name":"cat"},{"name":"海","translated_name":"海"}]}""",
        )
        assertEquals(listOf(SuggestedTag("初音ミク", "初音未来"), SuggestedTag("Cat"), SuggestedTag("海")), result)
    }

    @Test
    fun offlineMatchesAreCaseInsensitiveAndUnique() {
        val names = listOf("Cat", "cat", "Dog", "bobcat")
        assertEquals(listOf(SuggestedTag("Cat"), SuggestedTag("bobcat")), TagCompletion.local("CAT", names))
        assertEquals(listOf(SuggestedTag("Cat")), TagCompletion.local("CAT", names, limit = 1))
        assertEquals(emptyList<SuggestedTag>(), TagCompletion.local("CAT", names, limit = 0))
    }
}
