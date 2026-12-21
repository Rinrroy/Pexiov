package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonListTest {
    @Test
    fun readsLegacyPlainArray() {
        assertEquals(listOf("初音ミク", "猫"), JsonList.decodeStrings("""["初音ミク","猫"]"""))
    }

    @Test
    fun readsVersionedEnvelope() {
        assertEquals(listOf("a", "b"), JsonList.decodeStrings("""{"v":1,"items":["a","b"]}"""))
    }

    @Test
    fun badOrEmptyDataReadsAsEmpty() {
        assertTrue(JsonList.decodeStrings(null).isEmpty())
        assertTrue(JsonList.decodeStrings("").isEmpty())
        assertTrue(JsonList.decodeStrings("{oops").isEmpty())
        assertTrue(JsonList.decodeStrings("""{"v":1}""").isEmpty())
        assertTrue(JsonList.decodeStrings("42").isEmpty())
    }

    @Test
    fun encodeStaysPlainArrayForOlderVersions() {
        val encoded = JsonList.encode(listOf("猫", "空"))
        assertEquals("""["猫","空"]""", encoded)
        assertEquals(listOf("猫", "空"), JsonList.decodeStrings(encoded))
    }
}
