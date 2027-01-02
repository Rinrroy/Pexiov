package com.nexio.pixiv.data

import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModelFileTest {
    @get:Rule val folder = TemporaryFolder()
    private val spec = modelCatalog.first().copy(
        bytes = 3,
        sha256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
    )
    private val file by lazy { ModelFile(spec, folder.root.resolve("test.gguf")) }

    @Test
    fun interruptedTransferCanResumeBeforeAtomicInstall() {
        assertThrows(IOException::class.java) { file.receive("ab".byteInputStream(), 0) {} }
        assertEquals(2L, file.offset)
        assertThrows(IOException::class.java) { file.receive("c".byteInputStream(), 1) {} }
        file.receive("c".byteInputStream(), 2) {}
        assertFalse(file.target.exists())
        assertThrows(IOException::class.java) { file.install { throw IOException() } }
        assertEquals(3L, file.offset)
        file.install {}
        assertEquals("abc", file.target.readText())
        assertFalse(file.partial.exists())
    }

    @Test
    fun fullResponseReplacesPartialInsteadOfAppending() {
        file.partial.writeText("ab")
        file.receive("abc".byteInputStream(), 0) {}
        file.install {}
        assertEquals("abc", file.target.readText())
    }

    @Test
    fun badDownloadsNeverReplaceInstalledModel() {
        file.target.writeText("old")
        assertThrows(IOException::class.java) { file.receive("abcd".byteInputStream(), 0) {} }
        file.receive("bad".byteInputStream(), 0) {}
        assertThrows(IOException::class.java) { file.install {} }
        assertFalse(file.partial.exists())
        assertEquals("old", file.target.readText())
    }
}
