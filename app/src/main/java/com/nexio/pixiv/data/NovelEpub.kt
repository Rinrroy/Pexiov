package com.nexio.pixiv.data

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** EPUB 里打包的一张插图：文件名（含扩展名）、MIME 与原始字节。 */
internal class EpubImage(val fileName: String, val mediaType: String, val bytes: ByteArray)

/**
 * 把 pixiv 小说打包成 EPUB 2（纯逻辑，不依赖 Android，可 JVM 单测）。
 *
 * - `[chapter:标题]` 拆成独立章节（没有章节标记时整本一章）；
 * - `[newpage]` 渲染成分隔线；
 * - `[uploadedimage:ID]` / `[pixivimage:ID-PAGE]` 用传入的 [images] 内嵌；
 * - 注音、强调、链接等行内语法按 [NovelBlock.Paragraph.spans] 还原成 HTML。
 */
internal object NovelEpub {
    private const val MIMETYPE = "application/epub+zip"

    fun build(novel: Novel, images: Map<String, EpubImage>): ByteArray {
        val chapters = chapters(novel)
        val out = ByteArrayOutputStream()
        val zip = ZipOutputStream(out)
        zip.putStored("mimetype", MIMETYPE.toByteArray(Charsets.US_ASCII))
        zip.put("META-INF/container.xml", CONTAINER.toByteArray())
        zip.put("OEBPS/style.css", STYLE.toByteArray())
        val manifest = StringBuilder()
        val spine = StringBuilder()
        chapters.forEachIndexed { index, chapter ->
            val file = "chapter_${index + 1}.xhtml"
            zip.put("OEBPS/$file", chapterHtml(novel, chapter, images).toByteArray())
            manifest.append("""<item id="c${index + 1}" href="$file" media-type="application/xhtml+xml"/>""")
            spine.append("""<itemref idref="c${index + 1}"/>""")
        }
        val usedImages = usedImages(chapters, images)
        usedImages.forEachIndexed { index, image ->
            val file = "images/${image.fileName}"
            zip.put("OEBPS/$file", image.bytes)
            manifest.append(
                """<item id="img${index + 1}" href="$file" media-type="${escAttr(image.mediaType)}"/>""",
            )
        }
        zip.put("OEBPS/toc.ncx", toc(novel, chapters).toByteArray())
        zip.put("OEBPS/content.opf", opf(novel, manifest.toString(), spine.toString()).toByteArray())
        zip.close()
        return out.toByteArray()
    }

    /** 正文里真正用到、并且调用方确实拿到的插图（按第一次出现的顺序去重）。 */
    private fun usedImages(chapters: List<Chapter>, images: Map<String, EpubImage>): List<EpubImage> {
        val out = LinkedHashMap<String, EpubImage>()
        chapters.forEach { chapter ->
            chapter.blocks.filterIsInstance<NovelBlock.Image>().forEach { block ->
                val image = resolveImage(block, images) ?: return@forEach
                out.putIfAbsent(image.fileName, image)
            }
        }
        return out.values.toList()
    }

    private fun resolveImage(block: NovelBlock.Image, images: Map<String, EpubImage>): EpubImage? =
        images[block.imageId]
            ?: block.pixivIllustId?.let { images[it] ?: images["$it-1"] }

    private class Chapter(val title: String, val blocks: List<NovelBlock>)

    private fun chapters(novel: Novel): List<Chapter> {
        val blocks = NovelBlocks.build(novel.content, chunkSize = 20000)
        val chapters = ArrayList<Chapter>()
        var title: String? = null
        var body = ArrayList<NovelBlock>()
        fun flush() {
            if (body.isEmpty() && title == null) return
            val name = title?.takeIf { it.isNotBlank() }
                ?: if (chapters.isEmpty()) novel.title.ifBlank { "1" } else "${chapters.size + 1}"
            chapters += Chapter(name, body)
            title = null
            body = ArrayList()
        }
        blocks.forEach { block ->
            if (block is NovelBlock.Chapter) {
                flush()
                title = block.title
            } else {
                body += block
            }
        }
        flush()
        return chapters.ifEmpty { listOf(Chapter(novel.title.ifBlank { "1" }, emptyList())) }
    }

    private fun chapterHtml(novel: Novel, chapter: Chapter, images: Map<String, EpubImage>): String {
        val body = buildString {
            append("<h2>${esc(chapter.title)}</h2>\n")
            chapter.blocks.forEach { block ->
                when (block) {
                    is NovelBlock.Paragraph -> append("<p>${renderSpans(block)}</p>\n")
                    is NovelBlock.PageBreak -> append("<hr class=\"pagebreak\"/>\n")
                    is NovelBlock.Image -> {
                        val image = resolveImage(block, images)
                        if (image != null) {
                            append("<div class=\"image\"><img src=\"images/${escAttr(image.fileName)}\" alt=\"\"/></div>\n")
                        }
                    }
                    is NovelBlock.Chapter -> Unit
                }
            }
        }
        val title = esc("${novel.title} · ${chapter.title}")
        return XHTML_HEAD.replace("<!--TITLE-->", title) + "<body>\n$body</body>\n</html>\n"
    }

    private fun renderSpans(block: NovelBlock.Paragraph): String {
        if (block.spans.isEmpty()) return esc(block.text)
        return buildString {
            block.spans.forEach { span ->
                when (span) {
                    is NovelSpan.Text -> {
                        val text = esc(span.text)
                        when {
                            span.bold -> append("<b>$text</b>")
                            span.italic -> append("<i>$text</i>")
                            else -> append(text)
                        }
                    }
                    is NovelSpan.Ruby -> append("<ruby>${esc(span.base)}<rt>${esc(span.ruby)}</rt></ruby>")
                    is NovelSpan.Emphasis -> append(esc(span.text))
                    is NovelSpan.JumpUri -> append("<a href=\"${escAttr(span.url)}\">${esc(span.label)}</a>")
                    is NovelSpan.JumpPage -> Unit
                }
            }
        }
    }

    private fun toc(novel: Novel, chapters: List<Chapter>): String = buildString {
        append("""<?xml version="1.0" encoding="utf-8"?>""")
        append("""<ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">""")
        append("<head><meta name=\"dtb:uid\" content=\"urn:pixiv:novel:${novel.id}\"/></head>")
        append("<docTitle><text>toc</text></docTitle>")
        append("<navMap>")
        chapters.forEachIndexed { index, chapter ->
            append("<navPoint id=\"n${index + 1}\" playOrder=\"${index + 1}\">")
            append("<navLabel><text>${esc(chapter.title)}</text></navLabel>")
            append("<content src=\"chapter_${index + 1}.xhtml\"/>")
            append("</navPoint>")
        }
        append("</navMap></ncx>")
    }

    private fun opf(novel: Novel, manifest: String, spine: String): String =
        """<?xml version="1.0" encoding="utf-8"?>""" +
            """<package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="bookid">""" +
            """<metadata xmlns:dc="http://purl.org/dc/elements/1.1/">""" +
            """<dc:identifier id="bookid">urn:pixiv:novel:${novel.id}</dc:identifier>""" +
            """<dc:title>${esc(novel.title.ifBlank { "pixiv novel ${novel.id}" })}</dc:title>""" +
            """<dc:creator>${esc(novel.userName)}</dc:creator>""" +
            """<dc:language>und</dc:language>""" +
            """<meta name="cover" content=""/>""" +
            """</metadata><manifest>""" +
            """<item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>""" +
            """<item id="css" href="style.css" media-type="text/css"/>""" +
            manifest +
            """</manifest><spine toc="ncx">""" +
            spine +
            """</spine></package>"""

    private fun ZipOutputStream.put(name: String, bytes: ByteArray) {
        putNextEntry(ZipEntry(name).apply { time = 0L })
        write(bytes)
        closeEntry()
    }

    /** mimetype 必须是第一个条目且不压缩（EPUB OCF 规范）。 */
    private fun ZipOutputStream.putStored(name: String, bytes: ByteArray) {
        val entry = ZipEntry(name).apply {
            time = 0L
            method = ZipEntry.STORED
            size = bytes.size.toLong()
            compressedSize = bytes.size.toLong()
            crc = CRC32().apply { update(bytes) }.value
        }
        putNextEntry(entry)
        write(bytes)
        closeEntry()
    }

    private fun esc(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    private fun escAttr(text: String): String = esc(text).replace("\"", "&quot;")

    private const val CONTAINER =
        """<?xml version="1.0" encoding="utf-8"?>""" +
            """<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">""" +
            """<rootfiles><rootfile full-path="OEBPS/content.opf" """ +
            """media-type="application/oebps-package+xml"/></rootfiles></container>"""

    private const val STYLE =
        """body { line-height: 1.7; margin: 0 5%; }""" +
            """p { text-indent: 2em; margin: 0.6em 0; }""" +
            """h2 { font-size: 1.2em; margin: 1.2em 0 0.8em; }""" +
            """hr.pagebreak { border: none; border-top: 1px solid #ccc; margin: 1.2em 0; }""" +
            """div.image { text-align: center; margin: 1em 0; }""" +
            """img { max-width: 100%; }"""

    private const val XHTML_HEAD =
        """<?xml version="1.0" encoding="utf-8"?>""" +
            """<!DOCTYPE html PUBLIC "-//W3C//DTD XHTML 1.1//EN" "http://www.w3.org/TR/xhtml11/DTD/xhtml11.dtd">""" +
            """<html xmlns="http://www.w3.org/1999/xhtml" xml:lang="und"><head>""" +
            """<meta name="viewport" content="width=600"/>""" +
            """<title><!--TITLE--></title>""" +
            """<link rel="stylesheet" type="text/css" href="style.css"/>""" +
            """</head>"""
}
