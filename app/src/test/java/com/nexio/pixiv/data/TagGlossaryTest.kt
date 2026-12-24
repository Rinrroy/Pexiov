package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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
}
