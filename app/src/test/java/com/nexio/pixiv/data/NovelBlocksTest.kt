package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [NovelBlocks] 的纯 JVM 单测：分块、行内标记、目录、查找与缩进。 */
class NovelBlocksTest {

    @Test
    fun build_parses_chapter_pagebreak_and_paragraphs() {
        val blocks = NovelBlocks.build(
            "[chapter:第一话 雨夜]\n　　「你好。」\n\n[newpage]\n第二段",
        )
        assertEquals(4, blocks.size)
        assertEquals(NovelBlock.Chapter("第一话 雨夜"), blocks[0])
        val first = blocks[1] as NovelBlock.Paragraph
        assertEquals("「你好。」", first.text)
        assertTrue(first.first)
        assertEquals("\u3000\u3000", first.leadingWhitespace)
        assertEquals(NovelBlock.PageBreak, blocks[2])
        assertEquals("第二段", (blocks[3] as NovelBlock.Paragraph).text)
        assertEquals(listOf("「你好。」", "第二段"), NovelBlocks.paragraphLines(blocks))
    }

    @Test
    fun build_parses_inline_markup() {
        val line = "[[rb:猫 > ねこ]]と｜犬《いぬ》　[b:粗体]　[i:斜体]　《《着》》　[jump:2]　[[jumpuri:链接 > https://example.com/a]]"
        val blocks = NovelBlocks.build(line)
        val spans = (blocks.single() as NovelBlock.Paragraph).spans
        assertTrue(spans.contains(NovelSpan.Ruby("猫", "ねこ")))
        assertTrue(spans.contains(NovelSpan.Ruby("犬", "いぬ")))
        assertTrue(spans.contains(NovelSpan.Text("粗体", bold = true)))
        assertTrue(spans.contains(NovelSpan.Text("斜体", italic = true)))
        assertTrue(spans.contains(NovelSpan.Emphasis("着")))
        assertTrue(spans.contains(NovelSpan.JumpPage(2)))
        assertTrue(spans.contains(NovelSpan.JumpUri("链接", "https://example.com/a")))
        val plain = (blocks.single() as NovelBlock.Paragraph).text
        assertFalse(plain.contains("[["))
        assertFalse(plain.contains("[b:"))
    }

    @Test
    fun skipsCoveredMarkersWithoutDroppingLaterMatches() {
        val line = "[b:《《内》》][i:斜]《《外》》[[rb:猫 > 猫]]|字《じ》[jump:0][b:未闭合"
        assertEquals(
            listOf(
                NovelSpan.Text("《《内》》", bold = true),
                NovelSpan.Text("斜", italic = true),
                NovelSpan.Emphasis("外"),
                NovelSpan.Text("猫"),
                NovelSpan.Ruby("字", "じ"),
                NovelSpan.Text("[jump:0]"),
                NovelSpan.Text("[b:未闭合"),
            ),
            NovelBlocks.parseInlineSpans(line),
        )
    }

    @Test
    fun styledTextPreservesEmptyUnknownAndUnclosedMarkers() {
        assertEquals(
            listOf(
                NovelSpan.Text("前[b:][B:无效]"),
                NovelSpan.Text("甲[i:乙", bold = true),
                NovelSpan.Text("]"),
                NovelSpan.Text("𠮷", italic = true),
                NovelSpan.Text("尾[b:缺少右括号"),
            ),
            NovelBlocks.parseInlineSpans("前[b:][B:无效][b:甲[i:乙]][i:𠮷]尾[b:缺少右括号"),
        )
        assertEquals(
            listOf(NovelSpan.Text("[b:换\r行]"), NovelSpan.Text("后", bold = true)),
            NovelBlocks.parseInlineSpans("[b:换\r行][b:后]"),
        )
    }

    @Test
    fun denseInlineMarkupKeepsChunkBoundariesAndStyles() {
        val paragraphs = NovelBlocks.build("　" + "[b:甲][i:乙]".repeat(2001)).filterIsInstance<NovelBlock.Paragraph>()
        assertEquals(listOf("甲乙".repeat(2000), "甲乙"), paragraphs.map { it.text })
        assertEquals(listOf("　", ""), paragraphs.map { it.leadingWhitespace })
        assertEquals(listOf(true, false), paragraphs.map { it.first })
        paragraphs.flatMap { it.spans }.forEachIndexed { i, span ->
            assertEquals(if (i % 2 == 0) NovelSpan.Text("甲", bold = true) else NovelSpan.Text("乙", italic = true), span)
        }
    }

    @Test
    fun build_keeps_emphasis_mark_and_handles_empty_ruby() {
        val blocks = NovelBlocks.build("[[emphasismark:間 > 丶]]と[[rb:猫 > 猫]]と[[rb:猫 > ねこ]]")
        val spans = (blocks.single() as NovelBlock.Paragraph).spans
        assertTrue(spans.contains(NovelSpan.Emphasis("間", "丶")))
        assertTrue(spans.filterIsInstance<NovelSpan.Ruby>().single().ruby == "ねこ")
        assertTrue(spans.any { it is NovelSpan.Text && it.text == "猫" })
    }

    @Test
    fun build_splits_long_paragraph_without_losing_spans() {
        val long = "あ".repeat(1200) + "[b:粗]" + "い".repeat(900)
        val blocks = NovelBlocks.build(long, chunkSize = 1000)
        val paragraphs = blocks.filterIsInstance<NovelBlock.Paragraph>()
        assertEquals(3, paragraphs.size)
        assertTrue(paragraphs.first().first)
        assertTrue(paragraphs.drop(1).none { it.first })
        assertEquals(1200 + 1 + 900, paragraphs.sumOf { it.text.length })
        assertTrue(paragraphs.flatMap { it.spans }.any { it is NovelSpan.Text && it.bold })
    }

    @Test
    fun build_parses_image_markers_between_text() {
        val blocks = NovelBlocks.build("前文[pixivimage:12345-2]后文\n[uploadedimage:999]")
        assertEquals(4, blocks.size)
        val first = blocks[0] as NovelBlock.Paragraph
        assertEquals("前文", first.text)
        assertEquals(NovelBlock.Image("12345-2", pixivIllustId = "12345", pixivPage = 2), blocks[1])
        val tail = blocks[2] as NovelBlock.Paragraph
        assertEquals("后文", tail.text)
        assertFalse(tail.first)
        assertEquals(NovelBlock.Image("999"), blocks[3])
    }

    @Test
    fun detects_author_indentation_and_resolves_prefix() {
        val authored = NovelBlocks.build("\u3000\u3000\u3000\u3000一行\n\u3000\u3000\u3000\u3000二行\n三行")
        assertTrue(NovelBlocks.hasExplicitAuthorIndentation(authored))
        val plain = NovelBlocks.build("一行\n二行\n三行")
        assertFalse(NovelBlocks.hasExplicitAuthorIndentation(plain))

        val first = (plain[0] as NovelBlock.Paragraph)
        val second = (plain[1] as NovelBlock.Paragraph)
        assertEquals("\u3000\u3000", NovelBlocks.resolveIndentPrefix(first, indentSetting = true, hasExplicitAuthorIndent = false))
        // 每行都是一段：段首缩进对每一段都生效。
        assertEquals("\u3000\u3000", NovelBlocks.resolveIndentPrefix(second, indentSetting = true, hasExplicitAuthorIndent = false))
        assertEquals("", NovelBlocks.resolveIndentPrefix(first, indentSetting = false, hasExplicitAuthorIndent = false))
        assertEquals("", NovelBlocks.resolveIndentPrefix(first, indentSetting = true, hasExplicitAuthorIndent = true))

        val authoredFirst = (authored[0] as NovelBlock.Paragraph)
        assertEquals("\u3000\u3000\u3000\u3000", NovelBlocks.resolveIndentPrefix(authoredFirst, true, true))
    }

    @Test
    fun resolve_chapters_prefers_explicit_and_falls_back_to_plain_headings() {
        val explicit = NovelBlocks.build("[chapter:序]\n正文\n[chapter:后篇]\n尾")
        val chapters = NovelBlocks.resolveChapters(explicit, "序章")
        assertEquals(listOf(NovelChapterEntry(0, "序"), NovelChapterEntry(2, "后篇")), chapters)

        val plain = NovelBlocks.build("开场白\n第一章 起程\n正文\n第二章 归途\n正文")
        val fallback = NovelBlocks.resolveChapters(plain, "序章")
        assertEquals(
            listOf(
                NovelChapterEntry(0, "序章", isPrologue = true),
                NovelChapterEntry(1, "第一章 起程"),
                NovelChapterEntry(3, "第二章 归途"),
            ),
            fallback,
        )
        assertTrue(NovelBlocks.resolveChapters(plain, "序章", plainHeadingFallback = false).isEmpty())

        val quoted = NovelBlocks.build("「第一章」这种是对话\n第一章 真标题\n正文")
        assertEquals(
            listOf(NovelChapterEntry(0, "序章", isPrologue = true), NovelChapterEntry(1, "第一章 真标题")),
            NovelBlocks.resolveChapters(quoted, "序章"),
        )
        assertTrue(NovelBlocks.resolveChapters(NovelBlocks.build("只有正文"), "序章").isEmpty())
    }

    @Test
    fun section_page_and_search_and_plain_text() {
        val blocks = NovelBlocks.build("第一节\n[newpage]\n第二节\n[chapter:标题]\n猫耳出现\n[newpage]\n第三节点")
        assertEquals(0, NovelBlocks.blockIndexForSectionPage(blocks, 1))
        assertEquals(2, NovelBlocks.blockIndexForSectionPage(blocks, 2))
        assertEquals(
            blocks.indexOfFirst {
                it == NovelBlock.Paragraph("第三节点", first = true)
            },
            NovelBlocks.blockIndexForSectionPage(blocks, 3),
        )
        assertNull(NovelBlocks.blockIndexForSectionPage(blocks, 4))
        assertNull(NovelBlocks.blockIndexForSectionPage(blocks, 0))

        val hits = NovelBlocks.search(blocks, "第二")
        assertEquals(1, hits.size)
        assertEquals("第二节", hits[0].snippet)
        assertEquals(1, NovelBlocks.search(blocks, "猫耳").size)
        assertEquals(1, NovelBlocks.search(blocks, "标题").size)
        assertTrue(NovelBlocks.search(blocks, " ").isEmpty())

        val text = NovelBlocks.toPlainText(blocks)
        assertTrue(text.contains("标题"))
        assertTrue(text.contains("猫耳出现"))
        assertTrue(text.contains("---"))
        assertFalse(text.contains("[newpage]"))
    }
}
