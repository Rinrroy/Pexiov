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
    val imageUrl: String,
    val userAvatar: String,
)

/** 特辑正文：开头几段说明 + 一组作品卡片。 */
data class PixivisionArticle(
    val id: Long,
    val title: String,
    val coverUrl: String,
    val paragraphs: List<String>,
    val works: List<PixivisionWork>,
)

/**
 * pixivision：没有公开 JSON 接口，只能抓服务端渲染的 HTML。
 * 首页卡片是 `<article class="_article-card">`，正文按 `_feature-article-body__*` 分块。
 */
object PixivisionApi {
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
    private val workBlockRegex = Regex(
        """_feature-article-body__pixiv_illust[^>]*>(.*?)</div></div></div>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val workImageRegex = Regex("""class="am__work__illust[^"]*"\s*src="([^"]+)"""")
    private val workTitleRegex = Regex("""am__work__title[^>]*>\s*<a[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
    private val workUserRegex = Regex("""am__work__user-name[^>]*>\s*by\s*<a[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
    private val workIdRegex = Regex("""/artworks/(\d+)""")
    private val workAvatarRegex = Regex("""am__work__uesr-icon"\s*src="([^"]+)"""")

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
            val cover = Regex("""class="aie__image"\s*src="([^"]+)"""")
                .find(html)?.groupValues?.getOrNull(1).orEmpty()
            val paragraphs = paragraphBlockRegex.findAll(html)
                .flatMap { block -> paragraphTextRegex.findAll(block.groupValues[1]) }
                .map { clean(it.groupValues[1]) }
                .filter { it.isNotEmpty() }
                .take(6)
                .toList()
            val works = workBlockRegex.findAll(html).mapNotNull { block ->
                val body = block.groupValues[1]
                val image = workImageRegex.find(body)?.groupValues?.getOrNull(1)
                    ?.takeIf { it.isNotBlank() && !it.contains("seasonal-effect") }
                    ?: return@mapNotNull null
                val workId = workIdRegex.find(body)?.groupValues?.getOrNull(1)?.toLongOrNull()
                    ?: return@mapNotNull null
                PixivisionWork(
                    id = workId,
                    title = workTitleRegex.find(body)?.groupValues?.getOrNull(1)?.let(::clean).orEmpty(),
                    userName = workUserRegex.find(body)?.groupValues?.getOrNull(1)?.let(::clean).orEmpty(),
                    imageUrl = image,
                    userAvatar = workAvatarRegex.find(body)?.groupValues?.getOrNull(1).orEmpty(),
                )
            }.distinctBy { it.id }.toList()
            PixivisionArticle(id = id, title = title, coverUrl = cover, paragraphs = paragraphs, works = works)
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
