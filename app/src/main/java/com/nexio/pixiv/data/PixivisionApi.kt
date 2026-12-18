package com.nexio.pixiv.data

import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/** 特辑正文里的一条作品。 */
data class PixivisionWork(
    val id: Long,
    val title: String,
    val userName: String,
    val userId: Long,
    val imageUrl: String,
    val userAvatar: String,
)

/** 正文里的一个块，按原顺序渲染。 */
sealed interface PixivisionBlock {
    data class Heading(val text: String, val anchor: String = "") : PixivisionBlock

    /** 目录：锚点 + 条目名，点一下滚到对应小标题。 */
    data class Toc(val items: List<TocItem>) : PixivisionBlock

    data class Paragraph(val text: String) : PixivisionBlock

    data class Quote(val text: String) : PixivisionBlock

    data class Picture(val url: String) : PixivisionBlock

    data class Work(val work: PixivisionWork) : PixivisionBlock

    /** 站内文章卡（例如百科条目链接）。 */
    data class Article(val title: String, val url: String) : PixivisionBlock
}

/** 目录条目。 */
data class TocItem(val anchor: String, val label: String)

/** 特辑正文：标题、封面与按顺序排好的内容块。 */
data class PixivisionArticle(
    val id: Long,
    val title: String,
    val coverUrl: String,
    val blocks: List<PixivisionBlock>,
) {
    val paragraphs: List<String>
        get() = blocks.filterIsInstance<PixivisionBlock.Paragraph>().map { it.text }

    val works: List<PixivisionWork>
        get() = blocks.filterIsInstance<PixivisionBlock.Work>().map { it.work }
}

/**
 * pixivision：没有公开 JSON 接口，只能抓服务端渲染的 HTML。
 * 首页卡片是 `<article class="_article-card">`，正文按 `_feature-article-body__*` 分块。
 */
object PixivisionApi {
    private const val MARK_WORK = "_feature-article-body__pixiv_illust"
    private const val MARK_ITEM = "class=\"article-item"
    // 站点按 UA 分流：移动端/自定义 UA 只给一页 JS 壳，桌面 UA 才是服务端渲染的完整卡片
    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    private val cardRegex = Regex(
        """<article class="_article-card[^>]*>(.*?)</article>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val idRegex = Regex("""/a/(\d+)""")
    private val coverRegex = Regex("""background-image:\s*url\(([^)]*)\)""")
    private val categoryRegex = Regex("""_category-label[^>]*>([^<]+)<""")
    private val titleRegex = Regex("""arc__title[^>]*>\s*<a[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)

    suspend fun list(limit: Int = 10): List<PixivisionItem> = withContext(Dispatchers.IO) {
        runCatching {
            val lang = langCode()
            val request = Request.Builder()
                .url("https://www.pixivision.net/$lang/")
                .header("User-Agent", UA)
                .header("Accept", "text/html")
                .build()
            val html = AppHttp.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use ""
                response.body?.string().orEmpty()
            }
            parse(html, lang).take(limit)
        }.getOrDefault(emptyList())
    }

    private val titleTagRegex = Regex("""<title>(.*?)</title>""", RegexOption.DOT_MATCHES_ALL)
    private val headingRegex = Regex("""<h1[^>]*>(.*?)</h1>""", RegexOption.DOT_MATCHES_ALL)
    private val paragraphBlockRegex = Regex(
        """_feature-article-body__paragraph[^>]*>(.*?)</div>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val paragraphTextRegex = Regex("""<p[^>]*>(.*?)</p>""", RegexOption.DOT_MATCHES_ALL)
    private val imgTagRegex = Regex("""<img[^>]*>""")
    private val srcRegex = Regex("""src="([^"]+)"""")
    private val workTitleRegex = Regex("""am__work__title[^>]*>\s*<a[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
    private val workUserRegex = Regex(
        """am__work__user-name[^>]*>\s*by\s*<a[^>]*>(.*?)</a>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val workIdRegex = Regex("""/artworks/(\d+)""")
    private val userIdRegex = Regex("""/users/(\d+)""")
    private val anchorRegex = Regex("""id="(id-[^"]+)"""")
    private val tocLinkRegex = Regex("""<a href="#(id-[^"]+)">([^<]+)</a>""")
    private val articleCardTitleRegex = Regex(
        """(?:am__work__title|ac__title|article-card__title)[^>]*>\s*(?:<a[^>]*>)?(.*?)<""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val articleCardUrlRegex = Regex("""href="(https?://www\.pixiv\.net/[^"]+)"""")

    /** 取某个 class 的 img 的 src：`src` 和 `class` 的先后顺序不固定，只能整个标签读完再挑。 */
    private fun imageByClass(html: String, className: String, exclude: String? = null): String =
        imgTagRegex.findAll(html).firstNotNullOfOrNull { match ->
            val tag = match.value
            if (!tag.contains(className)) return@firstNotNullOfOrNull null
            if (exclude != null && tag.contains(exclude)) return@firstNotNullOfOrNull null
            srcRegex.find(tag)?.groupValues?.getOrNull(1)
        }.orEmpty()

    /** 正文块：按 `article-item` 的出现顺序切块，按类型解析，保住原排版。 */
    private fun blocksOf(html: String): List<PixivisionBlock> {
        val out = ArrayList<PixivisionBlock>()
        var from = 0
        while (true) {
            val start = html.indexOf(MARK_ITEM, from)
            if (start < 0) break
            val next = html.indexOf(MARK_ITEM, start + MARK_ITEM.length)
            val end = if (next > 0) next else html.length
            val block = html.substring(start, minOf(end, start + 12000))
            from = end
            when {
                block.contains("_feature-article-body__heading") -> {
                    val text = textOf(block)
                    val anchor = anchorRegex.find(block)?.groupValues?.getOrNull(1).orEmpty()
                    if (text.isNotEmpty()) out += PixivisionBlock.Heading(text, anchor)
                }

                block.contains("_feature-article-body__table_of_contents") -> {
                    val items = tocLinkRegex.findAll(block).mapNotNull { match ->
                        val anchor = match.groupValues[1]
                        val label = clean(match.groupValues[2])
                        label.takeIf { it.isNotEmpty() }?.let { TocItem(anchor, it) }
                    }.toList()
                    if (items.isNotEmpty()) out += PixivisionBlock.Toc(items)
                }

                block.contains("_feature-article-body__paragraph") -> {
                    val paragraphs = paragraphTextRegex.findAll(block)
                        .map { clean(it.groupValues[1]) }
                        .filter { it.isNotEmpty() }
                        .toList()
                    if (paragraphs.isEmpty()) {
                        // 有些段落没有 <p> 包裹，直接是文本
                        val text = textOf(block)
                        if (text.isNotEmpty()) out += PixivisionBlock.Paragraph(text)
                    } else {
                        paragraphs.forEach { out += PixivisionBlock.Paragraph(it) }
                    }
                }

                block.contains("_feature-article-body__quote") -> {
                    val text = textOf(block)
                    if (text.isNotEmpty()) out += PixivisionBlock.Quote(text)
                }

                block.contains("_feature-article-body__image") -> {
                    val url = imageByClass(block, "aie__image").ifBlank { firstImage(block) }
                    if (url.isNotEmpty()) out += PixivisionBlock.Picture(url)
                }

                block.contains("_feature-article-body__pixiv_illust") -> {
                    workOf(block)?.let { out += PixivisionBlock.Work(it) }
                }

                block.contains("_feature-article-body__article_card") -> {
                    val title = articleCardTitleRegex.find(block)?.groupValues?.getOrNull(1)
                        ?.let(::clean).orEmpty()
                    val url = articleCardUrlRegex.find(block)?.groupValues?.getOrNull(1).orEmpty()
                    if (title.isNotEmpty() && url.isNotEmpty()) {
                        out += PixivisionBlock.Article(title, url)
                    }
                }
            }
        }
        return out
    }

    /** 块里的第一张图（兜底用）。 */
    private fun firstImage(block: String): String =
        imgTagRegex.findAll(block)
            .mapNotNull { srcRegex.find(it.value)?.groupValues?.getOrNull(1) }
            .firstOrNull { url -> url.contains("/img") || url.contains("embed.pixiv.net") }
            .orEmpty()

    /** 去掉标签的纯文本。 */
    private fun textOf(block: String): String = clean(
        Regex("""<(h1|h2|h3|p|blockquote)[^>]*>(.*?)</\1>""", RegexOption.DOT_MATCHES_ALL)
            .find(block)?.groupValues?.getOrNull(2) ?: block,
    )

    /** 单块里的作品。 */
    private fun workOf(block: String): PixivisionWork? {
        val id = workIdRegex.find(block)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: return null
        val image = imageByClass(block, "am__work__illust", exclude = "seasonal-effect")
        if (image.isEmpty()) return null
        return PixivisionWork(
            id = id,
            title = workTitleRegex.find(block)?.groupValues?.getOrNull(1)?.let(::clean).orEmpty(),
            userName = workUserRegex.find(block)?.groupValues?.getOrNull(1)?.let(::clean).orEmpty(),
            userId = userIdRegex.find(block)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L,
            imageUrl = image,
            userAvatar = imageByClass(block, "am__work__uesr-icon"),
        )
    }

    /** 抓一篇特辑的正文。 */
    suspend fun detail(id: Long): PixivisionArticle? = withContext(Dispatchers.IO) {
        runCatching {
            val lang = langCode()
            val request = Request.Builder()
                .url("https://www.pixivision.net/$lang/a/$id")
                .header("User-Agent", UA)
                .header("Accept", "text/html")
                .build()
            val html = AppHttp.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use ""
                response.body?.string().orEmpty()
            }
            if (html.isBlank()) return@runCatching null
            val title = (headingRegex.find(html) ?: titleTagRegex.find(html))
                ?.groupValues?.getOrNull(1)?.let(::clean)
                .orEmpty()
            val cover = imageByClass(html, "aie__image")
            PixivisionArticle(id = id, title = title, coverUrl = cover, blocks = blocksOf(html))
        }.getOrNull()
    }

    private fun parse(html: String, lang: String): List<PixivisionItem> =
        cardRegex.findAll(html).mapNotNull { match ->
            val block = match.groupValues[1]
            val id = idRegex.find(block)?.groupValues?.getOrNull(1)?.toLongOrNull()
                ?: return@mapNotNull null
            val cover = coverRegex.find(block)?.groupValues?.getOrNull(1)
                ?.trim()?.trim('\'', '"', ' ')
                ?.takeIf { it.isNotEmpty() }
                ?.let { if (it.startsWith("//")) "https:$it" else it }
                ?: "https://embed.pixiv.net/pixivision/$lang/a/$id/ogimage.jpg"
            val title = titleRegex.find(block)?.groupValues?.getOrNull(1)?.let(::clean).orEmpty()
            if (title.isEmpty()) return@mapNotNull null
            PixivisionItem(
                id = id,
                title = title,
                category = categoryRegex.find(block)?.groupValues?.getOrNull(1)?.let(::clean).orEmpty(),
                coverUrl = cover,
                url = "https://www.pixivision.net/$lang/a/$id",
            )
        }.toList()

    /** 首页给的是 html 实体与多余空白，标题要洗一遍。 */
    private fun clean(raw: String): String = raw
        .replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    /** 站点分 zh / zh-tw / en / ja 四套语言目录。 */
    private fun langCode(): String {
        val locale = Locale.getDefault()
        return when {
            locale.language == "ja" -> "ja"
            locale.language == "zh" && (locale.country == "TW" || locale.country == "HK") -> "zh-tw"
            locale.language == "zh" -> "zh"
            else -> "en"
        }
    }
}
