package com.nexio.pixiv.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [MangaTags] 单测：漫画相关标签识别。 */
class MangaTagsTest {

    @Test
    fun recognizesChineseMangaTags() {
        listOf("漫画", "四格漫画", "條漫", "连环画", "漫画随笔").forEach {
            assertTrue(it, MangaTags.isManga(it))
        }
    }

    @Test
    fun recognizesJapaneseAndEnglishTags() {
        listOf("マンガ", "4コマ", "コミック", "Manga", "webcomic", "WEBTOON", "4-koma").forEach {
            assertTrue(it, MangaTags.isManga(it))
        }
    }

    @Test
    fun ignoresUnrelatedTags() {
        listOf("插画", "同人创作", "药屋少女的呢喃", "illustration", "風景", "VOCALOID").forEach {
            assertFalse(it, MangaTags.isManga(it))
        }
    }

    @Test
    fun anyMangaScansWholeList() {
        assertTrue(MangaTags.anyManga(listOf("插画", "4コマ漫画")))
        assertFalse(MangaTags.anyManga(listOf("插画", "同人")))
        assertFalse(MangaTags.anyManga(emptyList()))
    }
}
