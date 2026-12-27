package com.nexio.pixiv.data

import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AiTranslationCacheTest {
    @get:Rule val folder = TemporaryFolder()

    private val source = listOf("原文甲", "原文乙", "原文丙")
    private val partial = TranslationProgress(listOf("A\n📖", null, null), mapOf(1 to TranslationIssue.FILTERED))

    private fun open(id: Long = 42, lang: String = "中文", rules: String = "", lines: List<String> = source) =
        AiTranslationCache.open(folder.root, id, lang, rules, lines)

    @Test
    fun restoresSparseProgressWithoutStoringSourceOrRules() {
        val rules = "自定义规则正文"
        assertTrue(open(rules = rules).save(partial))
        assertEquals(partial, open(rules = rules).load())
        val file = folder.root.listFiles()!!.single()
        for (text in source + rules) {
            assertFalse(text in file.name || text in file.readText())
        }
    }

    @Test
    fun keepsNovelLanguageRulesContentAndParagraphBoundariesSeparate() {
        val lines = listOf("a", "b\nc", "d")
        assertEquals("Aa".hashCode(), "BB".hashCode())
        assertTrue(open(lang = "Aa", lines = lines).save(partial))
        assertNull(open(id = 43, lang = "Aa", lines = lines).load())
        assertNull(open(lang = "BB", lines = lines).load())
        assertNull(open(lang = "Aa", rules = "规则", lines = lines).load())
        assertNull(open(lang = "Aa", lines = listOf("a", "b\nc", "e")).load())
        assertNull(open(lang = "Aa", lines = listOf("a\nb", "c", "d")).load())
    }

    @Test
    fun migratesOnlyCompleteLegacyTextOnce() {
        val legacy = File(folder.root, "42_${"中文".hashCode().toString(16)}${TranslationRules.cacheSuffix("规则")}.txt")
        for (text in listOf("A\nB", "A\n\nC", "A\nB\nC\nD")) {
            legacy.writeText(text)
            assertNull(open(rules = "规则").load())
        }
        legacy.writeText("A\r\nB\r\nC")
        val complete = TranslationProgress(listOf("A", "B", "C"))
        assertNull(open().load())
        assertEquals(complete, open(rules = "规则").load())
        assertFalse(legacy.exists())
        assertNull(open(rules = "规则", lines = source.reversed()).load())
        assertEquals(complete, open(rules = "规则").load())
    }

    @Test
    fun mergesParallelWritesAndIgnoresLateFailuresForFinishedLines() {
        val pool = Executors.newFixedThreadPool(3)
        val start = CountDownLatch(1)
        try {
            val jobs = source.indices.map { i ->
                val store = open()
                pool.submit<Boolean> {
                    start.await()
                    store.save(TranslationProgress(source.indices.map { if (i == it) "译$i" else null }))
                }
            }
            start.countDown()
            jobs.forEach { assertTrue(it.get(10, TimeUnit.SECONDS)) }
        } finally {
            pool.shutdownNow()
        }
        assertTrue(open().save(partial))
        assertEquals(TranslationProgress(listOf("译0", "译1", "译2")), open().load())
    }

    @Test
    fun keepsPendingIssuesUntilRetriedAndAllowsLongParagraphs() {
        val line = "文".repeat(30_000)
        assertTrue(open().save(partial))
        assertTrue(open().save(TranslationProgress(listOf(null, null, line))))
        assertEquals(partial.copy(lines = listOf("A\n📖", null, line)), open().load())
        assertTrue(open().save(TranslationProgress(listOf(null, "B", null))))
        assertEquals(TranslationProgress(listOf("A\n📖", "B", line)), open().load())
    }

    @Test
    fun failedReplacementAndInvalidInputKeepPreviousSnapshot() {
        assertTrue(open().save(partial))
        assertFalse(open().save(TranslationProgress(listOf("A"))))
        assertFalse(open().save(partial.copy(issues = mapOf(3 to TranslationIssue.FORMAT))))
        val target = folder.root.listFiles()!!.single()
        val temp = File(target.path + ".tmp")
        assertTrue(temp.mkdir())
        assertFalse(open().save(TranslationProgress(listOf(null, "B", null))))
        assertEquals(partial, open().load())
    }

    @Test
    fun consecutiveSavesSeeOtherWritersAndCacheClears() {
        val first = open()
        assertTrue(first.save(partial))
        assertTrue(open().save(TranslationProgress(listOf(null, "B", null))))
        val last = TranslationProgress(listOf(null, null, "C"))
        assertTrue(first.save(last))
        assertEquals(listOf("A\n📖", "B", "C"), first.load()?.lines)
        assertTrue(folder.root.listFiles()!!.single().delete())
        assertTrue(first.save(last))
        assertEquals(last, open().load())
    }

    @Test
    fun ignoresCorruptionAndCanReplaceDamagedProgress() {
        assertTrue(open().save(partial))
        val file = folder.root.listFiles()!!.single()
        val bytes = file.readBytes()
        file.writeBytes(bytes.copyOf(bytes.size - 1))
        assertNull(open().load())
        bytes[bytes.lastIndex] = bytes.last().inc()
        file.writeBytes(bytes)
        assertNull(open().load())
        assertTrue(open().save(partial))
        assertEquals(partial, open().load())
    }
}
