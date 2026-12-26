package com.nexio.pixiv.data

import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * pixivision：没有公开 JSON 接口，首页卡片只能抓服务端渲染的 HTML。
 * 正文不再本地解析，交给 WebView 打开原页，站点改版也不用跟着改代码。
 */
object PixivisionApi {
    // 站点按 UA 分流：移动端/自定义 UA 只给一页 JS 壳，桌面 UA 才是服务端渲染的完整卡片
    private const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/126.0.0.0 Safari/537.36"

    private val cardRegex = Regex(
        """<article class="_article-card[^>]*>(.*?)</article>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val idRegex = Regex("""/a/(\d+)""")
    private val coverRegex = Regex("""background-image:\s*url\(([^)]*)\)""")
    private val categoryRegex = Regex("""_category-label[^>]*>([^<]+)<""")
    private val titleRegex = Regex(
        """arc__title[^>]*>\s*<a[^>]*>(.*?)</a>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val htmlTagRegex = Regex("<[^>]+>")
    private val spacesRegex = Regex("\\s+")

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
        .replace(htmlTagRegex, "")
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&nbsp;", " ")
        .replace(spacesRegex, " ")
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
