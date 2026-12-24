package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 小说双语模式：符号分隔行过滤、等价比对、标题对照。 */
class NovelTranslationTest {

    @Test
    fun symbol_only_dividers_are_not_translatable_prose() {
        listOf("***", "――――", "ーーーー", "◇", "◆◇◆", "……", "───", "123456", "「」", "♪ ♪", "❤️").forEach {
            assertFalse("应该跳过：$it", isTranslatableProse(it))
        }
        listOf("こんにちは", "Hello world", "第一話", "*** 标题 ***", "123 abc").forEach {
            assertTrue("应该翻译：$it", isTranslatableProse(it))
        }
    }

    @Test
    fun equivalent_translation_ignores_case_and_spaces() {
        assertTrue(isEquivalentTranslation("Hello　World", "  hello world "))
        assertTrue(isEquivalentTranslation("同じ", "同じ"))
        assertFalse(isEquivalentTranslation("こんにちは", "こんばんは"))
        assertTrue(isEquivalentTranslation("  ", "anything"))
        assertTrue(isEquivalentTranslation("text", "   "))
    }

    @Test
    fun display_lines_respects_mode_and_skips_symbols() {
        val lines = listOf("こんにちは", "***", "同じ", "世界")
        val translated = listOf<String?>("Hello", "★誤訳★", "同じ", "world")
        assertEquals(
            listOf(
                NovelLineDisplay("こんにちは", "こんにちは", paired = false),
                NovelLineDisplay("***", "***", paired = false),
                NovelLineDisplay("同じ", "同じ", paired = false),
                NovelLineDisplay("世界", "世界", paired = false),
            ),
            displayNovelLines(lines, translated, NovelTranslationMode.OFF),
        )
        assertEquals(
            listOf(
                NovelLineDisplay("こんにちは", "Hello", paired = false),
                NovelLineDisplay("***", "***", paired = false),
                NovelLineDisplay("同じ", "同じ", paired = false),
                NovelLineDisplay("世界", "world", paired = false),
            ),
            displayNovelLines(lines, translated, NovelTranslationMode.TRANSLATED),
        )
        // 双语：符号行与等价译文不成对，只保留原文
        assertEquals(
            listOf(
                NovelLineDisplay("こんにちは", "Hello", paired = true),
                NovelLineDisplay("***", "***", paired = false),
                NovelLineDisplay("同じ", "同じ", paired = false),
                NovelLineDisplay("世界", "world", paired = true),
            ),
            displayNovelLines(lines, translated, NovelTranslationMode.BILINGUAL),
        )
    }

    @Test
    fun missing_or_blank_translations_fall_back_to_original() {
        val lines = listOf("こんにちは", "世界")
        val translated = listOf<String?>(null, "   ")
        val original = lines.map { NovelLineDisplay(it, it, paired = false) }
        assertEquals(original, displayNovelLines(lines, translated, NovelTranslationMode.TRANSLATED))
        assertEquals(original, displayNovelLines(lines, translated, NovelTranslationMode.BILINGUAL))
    }

    @Test
    fun translation_lines_include_chapter_titles_and_paragraphs() {
        val blocks = NovelBlocks.build("[chapter:第一話]\n本文\n[newpage]\n[x] 不是标记\n[uploadedimage:123]")
        assertEquals(listOf("第一話", "本文", "[x] 不是标记"), NovelBlocks.translationLines(blocks))
        assertEquals(listOf("本文", "[x] 不是标记"), NovelBlocks.paragraphLines(blocks))
    }

    @Test
    fun heading_title_keeps_original_and_adds_subtitle_in_bilingual() {
        val off = resolveReaderHeadingTitle("夜の物語", "Night Story", NovelTranslationMode.OFF)
        assertEquals("夜の物語", off.primary)
        assertNull(off.originalSubtitle)

        val translated = resolveReaderHeadingTitle("夜の物語", "Night Story", NovelTranslationMode.TRANSLATED)
        assertEquals("Night Story", translated.primary)
        assertNull(translated.originalSubtitle)

        val bilingual = resolveReaderHeadingTitle("夜の物語", "Night Story", NovelTranslationMode.BILINGUAL)
        assertEquals("Night Story", bilingual.primary)
        assertEquals("夜の物語", bilingual.originalSubtitle)

        // 译文与原文相同 / 标题是符号时不再重复显示对照
        val same = resolveReaderHeadingTitle("Night Story", "night story", NovelTranslationMode.BILINGUAL)
        assertEquals("Night Story", same.primary)
        assertNull(same.originalSubtitle)

        val symbol = resolveReaderHeadingTitle("◇◆◇", "◇◆◇", NovelTranslationMode.BILINGUAL)
        assertEquals("◇◆◇", symbol.primary)
        assertNull(symbol.originalSubtitle)
    }

    @Test
    fun translation_mode_ids_round_trip_and_unknown_reads_null() {
        NovelTranslationMode.entries.forEach { mode ->
            assertEquals(mode, NovelTranslationMode.fromId(mode.id))
        }
        assertNull(NovelTranslationMode.fromId(null))
        assertNull(NovelTranslationMode.fromId(""))
        assertNull(NovelTranslationMode.fromId("bogus"))
    }

    @Test
    fun favorites_round_trip_keeps_core_fields() {
        val novel = Novel(
            id = 29900720L,
            title = "可怕的发情期！",
            userName = "作者",
            userId = 111L,
            description = "第一行\n第二行",
            tags = listOf("纯爱", "猫耳"),
            tagTranslations = mapOf("猫耳" to "cat ears"),
            textCount = 5613,
            bookmarkCount = 7,
            coverUrl = "https://example.com/a.jpg",
            createDate = "2026-12-16T12:40:41+09:00",
            isOriginal = true,
            seriesId = 16767031L,
            seriesTitle = "系列名",
            seriesOrder = 4,
            characterCount = 5613,
            readingTime = 841,
            viewCount = 1234,
            titleTranslation = "Title",
            descriptionTranslation = "Desc",
        )
        val decoded = NovelFavorites.decode(NovelFavorites.encode(listOf(novel)))
        assertEquals(1, decoded.size)
        val back = decoded[0]
        assertEquals(novel.id, back.id)
        assertEquals(novel.title, back.title)
        assertEquals(novel.userName, back.userName)
        assertEquals(novel.userId, back.userId)
        assertEquals(novel.description, back.description)
        assertEquals(novel.tags, back.tags)
        assertEquals(novel.tagTranslations, back.tagTranslations)
        assertEquals(novel.bookmarkCount, back.bookmarkCount)
        assertEquals(novel.coverUrl, back.coverUrl)
        assertEquals(novel.seriesId, back.seriesId)
        assertEquals(novel.seriesTitle, back.seriesTitle)
        assertEquals(novel.seriesOrder, back.seriesOrder)
        assertEquals(novel.titleTranslation, back.titleTranslation)
        assertTrue(NovelFavorites.decode("oops").isEmpty())
        assertTrue(NovelFavorites.decode(null).isEmpty())
    }
}
