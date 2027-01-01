package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MuteTagPresetsTest {
    private val generic = setOf("同性愛", "同性爱", "同性戀", "同性恋")

    @Test
    fun presetsParseIntoTagsAndSkipGenericTerms() {
        assertEquals(3, MuteTagPresets.all.size)
        for (preset in MuteTagPresets.all) {
            assertTrue(preset.id.isNotBlank())
            assertTrue(preset.tags.isNotEmpty())
            for (tag in preset.tags) {
                assertNotNull("bad tag: $tag", MuteEntry.tag(tag))
                assertFalse("generic term in ${preset.id}: $tag", tag.lowercase() in generic)
            }
        }
    }

    @Test
    fun futanariAndYuriPresetsCoverKnownTags() {
        assertTrue(MuteTagPresets.FUTANARI.tags.containsAll(listOf("ふたなり", "扶她", "男の娘", "futanari")))
        assertTrue(MuteTagPresets.YURI.tags.containsAll(listOf("百合", "yuri", "女×女")))
        assertTrue(MuteTagPresets.BL.tags.containsAll(listOf("腐向け*", "腐*", "*腐*", "*BL", "gay")))
    }

    @Test
    fun presetsMuteAllTheirTagsInOnePass() {
        val rules = MuteTagPresets.YURI.tags.mapNotNull(MuteEntry::tag)
            .fold(MuteRules()) { acc, entry -> acc.update(entry, true) }
        assertTrue(rules.hiddenTag("百合"))
        assertTrue(rules.hiddenTag("yuri"))
        assertTrue(rules.hiddenTag("女×女"))
        assertFalse(rules.hiddenTag("猫"))
    }
}
