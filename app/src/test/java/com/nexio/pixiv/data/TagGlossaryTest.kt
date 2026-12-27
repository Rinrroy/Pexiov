package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [TagGlossary.applyGlossaryPairs] 与 [TagGlossary.parse] 的纯 JVM 单测。 */
class TagGlossaryTest {

    @Test
    fun parseReadsPairsAndSkipsBlankOrSame() {
        val raw = """{"バーチャルYouTuber":"虚拟主播","VTuber":"虚拟主播","初音ミク":""," 猫 ":"猫","": "x"}"""
        val list = TagGlossary.parse(raw)
        assertEquals(
            listOf(
                TagGlossaryEntry("バーチャルYouTuber", "虚拟主播"),
                TagGlossaryEntry("VTuber", "虚拟主播"),
            ),
            list,
        )
        assertEquals(emptyList<TagGlossaryEntry>(), TagGlossary.parse(null))
        assertEquals(emptyList<TagGlossaryEntry>(), TagGlossary.parse("not json"))
    }

    @Test
    fun normalizeStripsWhitespaceAndHash() {
        assertEquals("虚拟主播", TagGlossary.normalize("  #虚拟主播 "))
        assertEquals("初音ミク", TagGlossary.normalize("＃初音ミク"))
        assertEquals("a#b", TagGlossary.normalize("a#b"))
        assertNull(TagGlossary.normalize(" # "))
        assertNull(TagGlossary.normalize("   "))
    }

    @Test
    fun apply_adds_new_and_updates_existing_keeping_insertion_order() {
        val map = LinkedHashMap<String, TagGlossaryEntry>()
        val changed = TagGlossary.applyGlossaryPairs(map, mapOf("cat" to "猫", "dog" to "狗"))
        assertTrue(changed)
        assertEquals(
            listOf(
                TagGlossaryEntry("cat", "猫"),
                TagGlossaryEntry("dog", "狗"),
            ),
            map.values.toList(),
        )

        val changed2 = TagGlossary.applyGlossaryPairs(map, mapOf("cat" to "kitten", "bird" to "鸟"))
        assertTrue(changed2)
        assertEquals(
            listOf(
                TagGlossaryEntry("cat", "kitten"),
                TagGlossaryEntry("dog", "狗"),
                TagGlossaryEntry("bird", "鸟"),
            ),
            map.values.toList(),
        )
    }

    @Test
    fun apply_skips_invalid_and_unchanged_pairs_returns_false() {
        val map = LinkedHashMap<String, TagGlossaryEntry>(
            mapOf("cat" to TagGlossaryEntry("cat", "猫")),
        )
        val changed = TagGlossary.applyGlossaryPairs(
            map,
            mapOf(
                "cat" to "猫",
                "" to "空原文",
                "只空译文" to "",
                "same" to "same",
            ),
        )
        assertFalse(changed)
        assertEquals(1, map.size)
        assertEquals("猫", map["cat"]?.translation)
    }

    @Test
    fun apply_uses_last_write_wins_for_duplicate_keys() {
        val map = LinkedHashMap<String, TagGlossaryEntry>()
        val changed = TagGlossary.applyGlossaryPairs(map, mapOf("dup" to "第一", "dup" to "第二"))
        assertTrue(changed)
        assertEquals(TagGlossaryEntry("dup", "第二"), map["dup"])
    }

    @Test
    fun apply_case_insensitive_key_replaces_original_case() {
        val map = LinkedHashMap<String, TagGlossaryEntry>()
        TagGlossary.applyGlossaryPairs(map, mapOf("Cat" to "猫"))
        val changed = TagGlossary.applyGlossaryPairs(map, mapOf("cat" to "猫咪"))
        assertTrue(changed)
        assertEquals(1, map.size)
        assertEquals(TagGlossaryEntry("cat", "猫咪"), map["cat"])
    }
}
