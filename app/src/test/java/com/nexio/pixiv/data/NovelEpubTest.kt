package com.nexio.pixiv.data

import java.io.ByteArrayInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** EPUB 打包：mimetype 首条不压缩、章节拆分、插图嵌入与行内语法。 */
class NovelEpubTest {
    private fun novel(content: String, images: Map<String, NovelImage> = emptyMap()) = Novel(
        id = 42L,
        title = "测试 & 小说",
        userName = "作者",
        userId = 7L,
        description = "简介",
        tags = listOf("纯爱"),
        textCount = 20,
        bookmarkCount = 1,
        coverUrl = "https://example.com/cover.jpg",
        createDate = "2027-01-02T00:00:00+09:00",
        content = content,
        embeddedImages = images,
    )

    private fun entries(bytes: ByteArray): List<Pair<ZipEntry, ByteArray>> {
        val out = ArrayList<Pair<ZipEntry, ByteArray>>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                out += entry to zip.readBytes()
                zip.closeEntry()
            }
        }
        return out
    }

    @Test
    fun packsMimetypeFirstAndChaptersWithImagesAndRuby() {
        val image = NovelImage(
            imageId = "123",
            displayUrl = "https://i.pximg.net/img.jpg",
            originalUrl = "https://i.pximg.net/img_original.jpg",
            width = 10,
            height = 10,
        )
        val epub = NovelEpub.build(
            novel(
                "[chapter:第一章]\n开头\n[[rb:漢字 > かんじ]] 与 [b:粗体]\n[uploadedimage:123]\n[newpage]\n第一章末\n[chapter:第二章]\n第二章内容",
                mapOf("123" to image),
            ),
            mapOf(
                "123" to EpubImage("123.jpg", "image/jpeg", byteArrayOf(1, 2, 3)),
                "unused" to EpubImage("unused.jpg", "image/jpeg", byteArrayOf(4)),
            ),
        )
        val list = entries(epub)
        assertEquals("mimetype", list.first().first.name)
        assertEquals(ZipEntry.STORED, list.first().first.method)
        assertEquals("application/epub+zip", list.first().second.toString(Charsets.US_ASCII))
        val names = list.map { it.first.name }
        assertTrue("META-INF/container.xml" in names)
        assertTrue("OEBPS/content.opf" in names)
        assertTrue("OEBPS/toc.ncx" in names)
        assertTrue("OEBPS/chapter_1.xhtml" in names)
        assertTrue("OEBPS/chapter_2.xhtml" in names)
        assertTrue("OEBPS/images/123.jpg" in names)
        assertFalse("OEBPS/images/unused.jpg" in names)

        val chap1 = list.first { it.first.name == "OEBPS/chapter_1.xhtml" }.second.toString(Charsets.UTF_8)
        assertTrue(chap1.contains("<ruby>漢字<rt>かんじ</rt></ruby>"))
        assertTrue(chap1.contains("<b>粗体</b>"))
        assertTrue(chap1.contains("images/123.jpg"))
        assertTrue(chap1.contains("pagebreak"))
        assertTrue(chap1.contains("<h2>第一章</h2>"))
        val chap2 = list.first { it.first.name == "OEBPS/chapter_2.xhtml" }.second.toString(Charsets.UTF_8)
        assertTrue(chap2.contains("第二章内容"))

        val opf = list.first { it.first.name == "OEBPS/content.opf" }.second.toString(Charsets.UTF_8)
        assertTrue(opf.contains("测试 &amp; 小说"))
        assertTrue(opf.contains("urn:pixiv:novel:42"))
        assertTrue(opf.contains("images/123.jpg"))
        val ncx = list.first { it.first.name == "OEBPS/toc.ncx" }.second.toString(Charsets.UTF_8)
        assertTrue(ncx.contains("第一章") && ncx.contains("chapter_2.xhtml"))
    }

    @Test
    fun novelWithoutChapterMarkersIsSingleChapter() {
        val epub = NovelEpub.build(novel("只有一段正文"), emptyMap())
        val names = entries(epub).map { it.first.name }
        assertTrue("OEBPS/chapter_1.xhtml" in names)
        assertFalse("OEBPS/chapter_2.xhtml" in names)
    }
}
