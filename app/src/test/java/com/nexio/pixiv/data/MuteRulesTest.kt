package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MuteRulesTest {
    @Test
    fun uidAndPidAreIndependentAndUnknownIdsNeverMatch() {
        val user = MuteEntry.user(12, "Name")!!
        val work = MuteEntry.work(12, "Title")!!
        val artistOnly = MuteRules().update(user, true)
        assertFalse(artistOnly.hidden(12, 0, emptyList()))
        assertTrue(artistOnly.hidden(0, 12, emptyList()))
        val workOnly = artistOnly.update(work, true).update(user, false)
        assertTrue(workOnly.hidden(12, 0, emptyList()))
        assertFalse(workOnly.hidden(0, 12, emptyList()))
        assertNull(MuteEntry.user(0, ""))
        assertNull(MuteEntry.work(-1, ""))
        assertNull(MuteEntry.tag("　 "))
    }

    @Test
    fun tagsMatchExactlyWithoutCaseAndCanBeRemovedByVariant() {
        val rules = MuteRules().update(MuteEntry.tag("  Cat  ")!!, true)
        val variant = MuteEntry.tag("cat")!!
        assertSame(rules, rules.update(variant, true))
        assertFalse(rules.hidden(8, 1, listOf("Catgirl")))
        assertTrue(rules.hidden(8, 1, listOf("sky", "CAT　")))
        assertTrue(rules.update(variant, false).entries.isEmpty())
    }

    @Test
    fun storageRetainsOrderLabelsAndOverlappingRules() {
        val work = MuteEntry.work(Long.MAX_VALUE, "作品\"\n")!!
        val user = MuteEntry.user(42, "作者")!!
        val tag = MuteEntry.tag("Blue:空")!!
        val stored = MuteRules().update(user, true).update(work, true).update(tag, true)
        val restored = MuteRules.decode(stored.encode())
        assertEquals(listOf(tag, work, user), restored.entries)
        assertTrue(restored.update(user, false).hidden(Long.MAX_VALUE, 42, emptyList()))
        assertTrue(restored.update(work, false).hidden(Long.MAX_VALUE, 42, emptyList()))
        assertTrue(restored.hidden(0, 0, listOf("blue:空")))
    }

    @Test
    fun damagedAndDuplicateEntriesDoNotDropValidNeighbors() {
        val restored = MuteRules.decode(
            """[null,{}, {"kind":"tag","value":"  "},{"kind":"user","value":"-5"},
                {"kind":"user","value":"003"},{"kind":"user","value":"3"},
                {"kind":"work","value":{}},{"kind":"tag","value":"猫"}]""",
        )
        assertTrue(restored.hiddenUser(3))
        assertTrue(restored.hiddenTag("猫"))
        assertEquals(2, restored.entries.size)
        assertTrue(MuteRules.decode("broken").entries.isEmpty())
    }

    @Test
    fun novelAndArtIdsDoNotCollide() {
        val rule = requireNotNull(MuteEntry.novel(12, "雨"))
        val restored = MuteRules.decode(MuteRules().update(rule, true).encode())
        assertFalse(restored.hidden(12, 0, emptyList()))
        assertTrue(restored.hidden(12, 0, emptyList(), novel = true))
        assertFalse(restored.update(rule, false).hidden(12, 0, emptyList(), novel = true))
    }
}
