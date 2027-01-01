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
    fun wildcardTagsMatchPrefixSuffixAndInnerSubstrings() {
        val rules = MuteRules()
            .update(MuteEntry.tag("腐向け*")!!, true)
            .update(MuteEntry.tag("腐*")!!, true)
            .update(MuteEntry.tag("*腐*")!!, true)
            .update(MuteEntry.tag("*BL")!!, true)
            .update(MuteEntry.tag("BL*")!!, true)
        // 前后缀通配
        assertTrue(rules.hiddenTag("腐向け"))
        assertTrue(rules.hiddenTag("腐向けhsr"))
        assertTrue(rules.hiddenTag("腐向け1000users入り"))
        assertTrue(rules.hiddenTag("腐術廻戦"))
        // 含「腐」的中间子串也命中（哪怕不在词首）
        assertTrue(rules.hiddenTag("朝腐"))
        assertTrue(rules.hiddenTag("あんさん腐るスターズ!"))
        assertTrue(rules.hiddenTag("創作BL"))
        assertTrue(rules.hiddenTag("BL漫画"))
        assertTrue(rules.hiddenTag("bl"))
        // 大小写不敏感
        assertTrue(rules.hiddenTag("創作bl"))
        // 不含通配模式的普通标签不受影响
        assertFalse(rules.hiddenTag("猫"))
        assertFalse(rules.hiddenTag("百合"))
        // 无通配符的普通规则仍是整词匹配
        val exact = MuteRules().update(MuteEntry.tag("カイ潔")!!, true)
        assertTrue(exact.hiddenTag("カイ潔"))
        assertFalse(exact.hiddenTag("カイ潔1000users入り"))
        // 通配条目可以按原样移除
        val removed = rules.update(MuteEntry.tag("腐*")!!, false)
        // 仍有 *腐* / 腐向け* 时，「腐」开头的标签照样命中
        assertTrue(removed.hiddenTag("腐術廻戦"))
        assertTrue(removed.hiddenTag("腐向け"))
        val withoutFart = removed.update(MuteEntry.tag("*腐*")!!, false)
        assertTrue(withoutFart.hiddenTag("腐向け"))
        assertFalse(withoutFart.hiddenTag("腐術廻戦"))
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
