package com.nexio.pixiv.data

import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CacheStoreTest : LocalizedTest() {
    @Test
    fun sizePartsFollowTheReferenceFormat() {
        assertEquals("8.8" to "GB", cacheSizeParts((8.8 * 1024 * 1024 * 1024).toLong()))
        assertEquals("1.7" to "GB", cacheSizeParts((1.7 * 1024 * 1024 * 1024).toLong()))
        assertEquals("982" to "MB", cacheSizeParts(982L * 1024 * 1024))
        assertEquals("3.5" to "MB", cacheSizeParts((3.5 * 1024 * 1024).toLong()))
        assertEquals("194" to "MB", cacheSizeParts(194L * 1024 * 1024))
        assertEquals("34" to "KB", cacheSizeParts(34L * 1024 + 500))
        assertEquals("0" to "B", cacheSizeParts(0))
    }

    @Test
    fun sizeLabelJoinsValueAndUnit() {
        assertEquals("1.7 GB", cacheSizeLabel((1.7 * 1024 * 1024 * 1024).toLong()))
        assertEquals("0 B", cacheSizeLabel(0))
    }

    @Test
    fun translationFilesSplitByPrefixAndSkipTmp() {
        assertEquals(CacheKind.NovelTranslations, translationKind("12345_abc.v2"))
        assertEquals(CacheKind.NovelTranslations, translationKind("12345_abc.v2.txt"))
        assertEquals(CacheKind.MangaTranslations, translationKind("-67890_def.v2"))
        assertNull(translationKind("-67890_def.v2.tmp"))
        assertNull(translationKind("12345_abc.v2.tmp"))
    }

    @Test
    fun totalsCountsAcceptedFilesAndOldestTime() {
        val dir = File.createTempFile("cache-test", "").let { file ->
            file.delete()
            file.mkdirs()
            file
        }
        try {
            val a = File(dir, "a.bin").apply { writeBytes(ByteArray(100)) }
            val sub = File(dir, "sub").apply { mkdirs() }
            val c = File(sub, "c.bin").apply { writeBytes(ByteArray(50)) }
            File(dir, "skip.txt").writeBytes(ByteArray(10))
            a.setLastModified(1_000_000L)
            c.setLastModified(2_000_000L)
            val result = totals(dir) { it.endsWith(".bin") }
            assertEquals(150L, result.bytes)
            assertEquals(2, result.files)
            assertEquals(1_000_000L, result.oldestAt)
            assertEquals(0, totals(File(dir, "missing")) { true }.files)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun ageLabelReadsInSimplifiedChinese() {
        val prev = I18n.locale
        I18n.applyLocale(Locale.SIMPLIFIED_CHINESE)
        try {
            val now = 100L * 24 * 60 * 60 * 1000
            assertEquals("刚刚", cacheAge(now, now - 10_000L))
            assertEquals("5 分钟前", cacheAge(now, now - 5 * 60_000L))
            assertEquals("3 小时前", cacheAge(now, now - 3 * 3_600_000L))
            assertEquals("3 天前", cacheAge(now, now - 3 * 86_400_000L))
            assertEquals("3 个月前", cacheAge(now, now - 3 * 30 * 86_400_000L))
            assertEquals("2 年前", cacheAge(now, now - 2 * 365 * 86_400_000L))
            assertNull(cacheAge(now, null))
        } finally {
            I18n.applyLocale(prev)
        }
    }
}
