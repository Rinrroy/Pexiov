package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderVolumeKeysTest {
    private val keys = ReaderVolumeKeys()
    private val enabled = ReaderStyle(volumeKeyPaging = true)

    @Test
    fun systemKeepsKeysWhenDisabledScrollingOrCovered() {
        var visible = true
        keys.register({ visible }) { error("Unexpected turn") }
        assertFalse(keys.down(1, 0, ReaderStyle()))
        assertFalse(keys.down(1, 0, enabled.copy(pageAnimation = ReaderPageAnimation.SCROLL)))
        visible = false
        assertFalse(keys.down(1, 0, enabled))
        visible = true
        assertFalse(keys.down(1, 1, enabled))
        assertFalse(keys.up(1))
    }

    @Test
    fun poppingEpisodeRestoresPreviousReaderBeforeTransitionEnds() {
        val turns = mutableListOf<String>()
        var top = 1
        val removeFirst = keys.register({ top == 1 }) { turns.add("first:$it") }
        top = 2
        val removeSecond = keys.register({ top == 2 }) { turns.add("second:$it") }
        assertTrue(keys.down(1, 0, enabled))
        top = 1
        assertTrue(keys.down(1, 1, enabled))
        assertTrue(keys.up(1))
        assertTrue(keys.down(-1, 0, enabled))
        assertTrue(keys.up(-1))
        removeSecond()
        assertTrue(keys.down(1, 0, enabled))
        removeFirst()
        assertTrue(keys.up(1))
        assertFalse(keys.down(1, 0, enabled))
        assertEquals(listOf("second:1", "first:-1", "first:1"), turns)
    }
}
