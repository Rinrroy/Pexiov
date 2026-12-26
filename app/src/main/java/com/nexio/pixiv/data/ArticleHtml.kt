package com.nexio.pixiv.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** 正文节点：只保留排版需要的语义，站点换样式也不影响渲染。 */
sealed interface ArticleNode {
    data class Heading(val level: Int, val text: String) : ArticleNode

    data class Text(val text: String) : ArticleNode

    data class Quote(val text: String) : ArticleNode

    data class Bullet(val text: String) : ArticleNode

    data class Image(val url: String) : ArticleNode

    data class Link(val text: String, val url: String) : ArticleNode
}

/** 抓下来的文章：标题 + 按顺序的节点 + 本文标签。 */
data class ArticleContent(
    val title: String,
    val url: String,
    val nodes: List<ArticleNode>,
    val tags: List<String> = emptyList(),
)

/**
 * 通用 HTML → 原生节点。
 *
 * 不依赖站点类名：只按标签语义（标题 / 段落 / 引用 / 列表 / 图片 / 链接）走一遍，
 * 站点改版、换样式都不影响；页面里的脚本、样式、导航、弹窗不会进正文。
 * 正文范围取 `_feature-article-body`（没有就退回 body），尽量只拿文章本体。
 */
object ArticleHtml {
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0.0.0 Safari/537.36"

    private val tagRegex = Regex("<[^>]+>")
    private val imgSrcRegex = Regex("""src="([^"]+)"""")
    private val hrefRegex = Regex("""href="([^"]+)"""")
    private val titleRegex = Regex("""<title[^>]*>(.*?)</title>""", RegexOption.DOT_MATCHES_ALL)
    private val bgImageRegex = Regex("""background-image:\s*url\(([^)]*)\)""")
    private val classRegex = Regex("""class="([^"]*)"""")
    /** 装饰图标：引号标记、站点 logo、动效遮罩之类，不进正文。 */
    private val decorativeMarks = listOf("mark", "logo", "icon", "effect", "placeholder", "loading", "avatar")
    private val h1Regex = Regex("""<h1[^>]*>(.*?)</h1>""", RegexOption.DOT_MATCHES_ALL)

    suspend fun fetch(url: String): ArticleContent? = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", UA)
                .header("Accept", "text/html")
                .build()
            val html = AppHttp.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use ""
                response.body?.string().orEmpty()
            }
            if (html.isBlank()) return@runCatching null
            val title = (h1Regex.find(html) ?: titleRegex.find(html))
                ?.groupValues?.getOrNull(1)?.let(::cleanText).orEmpty()
            ArticleContent(title = title, url = url, nodes = parse(html, url), tags = parseTags(html))
        }.getOrNull()
    }

    private val tagAnchorRegex = Regex(
        """<a[^>]*href="([^"]+)"[^>]*>(.*?)</a>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val amTagsRegex = Regex("am__tags")
    private val tagListRegex = Regex("_tag-list")
    private val scriptRegex = Regex("<script[\\s\\S]*?</script>", RegexOption.IGNORE_CASE)
    private val styleRegex = Regex("<style[\\s\\S]*?</style>", RegexOption.IGNORE_CASE)
    private val originRegex = Regex("^(https?://[^/]+)")
    private val horizontalSpaceRegex = Regex("[ \\t]+")
    private val blankLinesRegex = Regex("\\n{3,}")

    /** 「本文标签」区块里的标签链接（/t/ 或 /tags/ 路径），站点改版时取不到就返回空。 */
    internal fun parseTags(html: String): List<String> {
        // 页面顶部导航也有 _tag-list，先认 am__tags；逐个区块找，取第一个真有标签链接的。
        val markers = amTagsRegex.findAll(html).map { it.range.first } +
            tagListRegex.findAll(html).map { it.range.first }
        for (start in markers) {
            val end = html.indexOf("</ul>", start).takeIf { it > start } ?: continue
            val region = html.substring(start, end)
            val tags = tagAnchorRegex.findAll(region).mapNotNull { match ->
                val href = match.groupValues[1]
                if (!href.contains("/t/") && !href.contains("/tags/")) return@mapNotNull null
                cleanText(match.groupValues[2].replace(tagRegex, ""))
                    .takeIf { it.isNotEmpty() && it.length <= 40 }
            }.distinct().take(12).toList()
            if (tags.isNotEmpty()) return tags
        }
        return emptyList()
    }

    private fun parse(html: String, baseUrl: String): List<ArticleNode> {
        val body = articleRegion(html)
            .replace(scriptRegex, " ")
            .replace(styleRegex, " ")

        val out = ArrayList<ArticleNode>()
        val buffer = StringBuilder()
        var anchorHref: String? = null
        var anchorTextStart = -1
        var skipDepth = 0

        var index = 0
        for (match in tagRegex.findAll(body)) {
            buffer.append(body, index, match.range.first)
            index = match.range.last + 1
            val raw = match.value
            val tag = raw.removePrefix("<").removePrefix("/").substringBefore(' ').substringBefore('>')
                .lowercase()
            val closing = raw.startsWith("</")

            when {
                tag == "script" || tag == "style" -> {
                    if (!closing) skipDepth++ else if (skipDepth > 0) skipDepth--
                }

                skipDepth > 0 -> Unit

                tag == "img" -> {
                    val src = imgSrcRegex.find(raw)?.groupValues?.getOrNull(1)?.let { absolute(it, baseUrl) }
                    if (src != null && isContentImage(raw, src)) {
                        flushText(buffer, out)
                        out += ArticleNode.Image(src)
                    }
                }

                // 有些插图是背景图（style="background-image:url(...)"）
                raw.contains("background-image") -> {
                    val src = bgImageRegex.find(raw)?.groupValues?.getOrNull(1)
                        ?.trim()?.trim('\'', '"')
                        ?.takeIf { it.isNotEmpty() && !it.endsWith(".svg") }
                        ?.let { absolute(it, baseUrl) }
                    if (src != null) {
                        flushText(buffer, out)
                        out += ArticleNode.Image(src)
                    }
                }

                tag == "a" -> {
                    if (!closing) {
                        anchorHref = hrefRegex.find(raw)?.groupValues?.getOrNull(1)?.let { absolute(it, baseUrl) }
                        anchorTextStart = buffer.length
                    } else {
                        val href = anchorHref
                        if (href != null && anchorTextStart in 0..buffer.length) {
                            val text = cleanText(buffer.substring(anchorTextStart))
                            if (text.isNotEmpty() && !href.startsWith("#")) {
                                // 链接单独成条，正文不至于粘在一起
                                buffer.setLength(anchorTextStart)
                                flushText(buffer, out)
                                out += ArticleNode.Link(text, href)
                            }
                        }
                        anchorHref = null
                        anchorTextStart = -1
                    }
                }

                tag == "br" -> buffer.append('\n')

                tag in blockTags -> {
                    if (closing) {
                        val text = cleanText(buffer.toString())
                        buffer.setLength(0)
                        if (text.isEmpty()) continue
                        out += when {
                            tag.startsWith("h") && tag.length == 2 -> ArticleNode.Heading(tag[1].digitToIntOrNull() ?: 2, text)
                            tag == "blockquote" -> ArticleNode.Quote(text)
                            tag == "li" -> ArticleNode.Bullet(text)
                            else -> ArticleNode.Text(text)
                        }
                    } else {
                        // 块开始：把上块里的文字先收掉
                        flushText(buffer, out)
                    }
                }
            }
        }
        flushText(buffer, out)
        return out.distinctAdjacent()
    }

    private val blockTags = setOf(
        "p", "div", "section", "article", "li", "ul", "ol", "blockquote",
        "h1", "h2", "h3", "h4", "h5", "h6", "td", "tr", "table", "dl", "dd", "dt",
    )

    private fun flushText(buffer: StringBuilder, out: MutableList<ArticleNode>) {
        val text = cleanText(buffer.toString())
        buffer.setLength(0)
        if (text.isNotEmpty()) out += ArticleNode.Text(text)
    }

    /** 过滤装饰图：svg 图标、引号标记、logo 之类。 */
    private fun isContentImage(rawTag: String, src: String): Boolean {
        if (src.endsWith(".svg") || src.startsWith("data:")) return false
        val cls = classRegex.find(rawTag)?.groupValues?.getOrNull(1)?.lowercase().orEmpty()
        if (decorativeMarks.any { cls.contains(it) }) return false
        if (rawTag.contains("alt=\"&ldquo;") || rawTag.contains("alt=\"&rdquo;")) return false
        return true
    }

    /** 只取文章本体那一块，避开导航与站点公告。 */
    private fun articleRegion(html: String): String {
        val marker = html.indexOf("_feature-article-body")
        val start = if (marker > 0) {
            html.lastIndexOf('<', marker).coerceAtLeast(0)
        } else {
            html.indexOf("<body")
        }
        if (start <= 0) return html
        val endFrom = listOf("</main>", "<footer", "</article>")
            .map { html.indexOf(it, start) }
            .filter { it > 0 }
            .minOrNull() ?: html.length
        return html.substring(start, endFrom)
    }

    private fun absolute(url: String, base: String): String = when {
        url.startsWith("//") -> "https:$url"
        url.startsWith("http") -> url
        url.startsWith("/") -> {
            val root = originRegex.find(base)?.groupValues?.getOrNull(1).orEmpty()
            root + url
        }

        url.startsWith("#") -> url
        else -> base.substringBeforeLast('/') + "/" + url
    }

    private fun cleanText(raw: String): String = raw
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")
        .replace(horizontalSpaceRegex, " ")
        .replace(blankLinesRegex, "\n\n")
        .trim()

    private fun List<ArticleNode>.distinctAdjacent(): List<ArticleNode> =
        filterIndexed { i, node -> i == 0 || node != this[i - 1] }
}
