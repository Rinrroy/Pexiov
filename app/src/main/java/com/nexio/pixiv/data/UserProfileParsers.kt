package com.nexio.pixiv.data

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.data.PixivParsers.obj

/**
 * 画师主页相关接口的纯解析函数（无 Android 依赖，可直接 JVM 单测）：
 * - app-api `/v2/user/detail`
 * - 网页 `/ajax/user/{id}?full=1`
 * - 网页 `/ajax/user/{id}/profile/all`（插画/漫画/小说 ID + 漫画/小说系列）
 * - app-api `/v1/user/illust-series`、`/v1/user/novel-series`
 * - app-api `/v1/user/request-plans`
 */
internal object UserProfileParsers {

    private val htmlTagRegex = Regex("<[^>]+>")

    /** 解析 app-api `/v2/user/detail?user_id=…&filter=for_ios`。 */
    fun parseAppUserDetail(body: String): UserProfile? {
        val root = parseObject(body) ?: return null
        val user = root.obj("user") ?: return null
        val id = user.longOrZero("id")
        if (id <= 0L) return null
        val profile = root.obj("profile")
        val workspace = parseAppWorkspace(root.obj("workspace"))
        val twitterAccount = profile?.str("twitter_account").orEmpty()
        val twitterUrl = profile?.str("twitter_url").orEmpty().takeIf(::isHttpUrl).orEmpty()
        val webpage = profile?.str("webpage").orEmpty().takeIf(::isHttpUrl).orEmpty()
        val pawooUrl = profile?.str("pawoo_url").orEmpty().takeIf(::isHttpUrl).orEmpty()
        val socialLinks = buildSocialLinks(
            twitterAccount = twitterAccount,
            twitterUrl = twitterUrl,
            webpage = webpage,
            pawooUrl = pawooUrl,
        )
        val followedProp = user.boolOrNull("is_followed")
        val avatar = user.obj("profile_image_urls")?.let { urls ->
            urls.str("medium").ifBlank { urls.str("px_170x170") }
        }.orEmpty()
        return UserProfile(
            userId = id,
            name = user.str("name"),
            avatarUrl = avatar,
            comment = user.str("comment").normalizeNewlines(),
            isFollowed = followedProp ?: false,
            following = profile?.intOrZero("total_follow_users") ?: 0,
            illustCount = profile?.intOrZero("total_illusts") ?: 0,
            account = user.str("account"),
            backgroundImageUrl = profile?.str("background_image_url").orEmpty(),
            followedKnown = followedProp != null,
            isPremium = (profile?.boolOrNull("is_premium") ?: false) || (user.boolOrNull("is_premium") ?: false),
            isAcceptRequest = (user.boolOrNull("is_accept_request") ?: false) ||
                (profile?.boolOrNull("is_accept_request") ?: false),
            mypixivCount = profile?.intOrZero("total_mypixiv_users") ?: 0,
            mangaCount = profile?.intOrZero("total_manga") ?: 0,
            novelCount = profile?.intOrZero("total_novels") ?: 0,
            mangaSeriesCount = profile?.intOrZero("total_illust_series") ?: 0,
            novelSeriesCount = profile?.intOrZero("total_novel_series") ?: 0,
            publicBookmarkCount = profile?.intOrZero("total_illust_bookmarks_public") ?: 0,
            gender = profile?.str("gender").orEmpty(),
            region = profile?.str("region").orEmpty(),
            countryCode = profile?.str("country_code").orEmpty(),
            birthDay = profile?.str("birth_day").orEmpty(),
            birthYear = profile?.intOrZero("birth_year") ?: 0,
            birth = profile?.str("birth").orEmpty(),
            job = profile?.str("job").orEmpty(),
            webpage = webpage,
            twitterAccount = twitterAccount,
            twitterUrl = twitterUrl,
            pawooUrl = pawooUrl,
            socialLinks = socialLinks,
            workspace = workspace,
        )
    }

    /** 解析网页 `ajax/user/{id}?full=1` 的 `body`。 */
    fun parseWebUserDetail(body: String): UserProfile? {
        val root = parseObject(body)?.obj("body") ?: return null
        val id = root.str("userId").toLongOrNull() ?: return null
        if (id <= 0L) return null
        val followedProp = root.boolOrNull("isFollowed")
        val webpage = root.str("webpage").takeIf(::isHttpUrl).orEmpty()
        val socialLinks = parseWebSocialLinks(root.obj("social"), webpage)
        val twitterUrl = socialLinks.firstOrNull { it.platform == "twitter" }?.url.orEmpty()
        val pawooUrl = socialLinks.firstOrNull { it.platform == "pawoo" }?.url.orEmpty()
        val birthYearStr = root.privacyField("birthYear")
        val birthYear = birthYearStr.filter { it.isDigit() }.toIntOrNull() ?: 0
        return UserProfile(
            userId = id,
            name = root.str("name"),
            avatarUrl = root.str("imageBig").ifBlank { root.str("image") },
            comment = root.str("comment").normalizeNewlines(),
            isFollowed = followedProp ?: false,
            following = root.intOrZero("following"),
            illustCount = root.intOrZero("illusts"),
            backgroundImageUrl = root.obj("background")?.str("url").orEmpty(),
            // 网页详情匿名也能返回 isFollowed=false，不能当成登录态关注结论；以 app-api 为准。
            followedKnown = false,
            followedBack = root.boolOrNull("followedBack") ?: false,
            isMypixiv = root.boolOrNull("isMypixiv") ?: false,
            isPremium = root.boolOrNull("premium") ?: false,
            isOfficial = root.boolOrNull("official") ?: false,
            isAcceptRequest = root.boolOrNull("acceptRequest") ?: false,
            mypixivCount = root.intOrZero("mypixivCount"),
            gender = root.privacyField("gender"),
            region = root.privacyField("region"),
            birthDay = root.privacyField("birthDay"),
            birthYear = birthYear,
            job = root.privacyField("job"),
            webpage = webpage,
            twitterUrl = twitterUrl,
            pawooUrl = pawooUrl,
            socialLinks = socialLinks,
            workspace = parseWebWorkspace(root.obj("workspace")),
        )
    }

    /** 解析网页 `ajax/user/{id}/profile/all`：插画 / 漫画 / 小说 ID 与漫画 / 小说系列。 */
    fun parseProfileCatalog(body: String): UserProfileCatalog? {
        val root = parseObject(body) ?: return null
        if (root.boolOrNull("error") == true) return null
        val b = root.obj("body") ?: return null
        return UserProfileCatalog(
            illustIds = parseIdKeys(b.get("illusts")),
            mangaIds = parseIdKeys(b.get("manga")),
            novelIds = parseIdKeys(b.get("novels")),
            mangaSeries = parseWebMangaSeries(b.get("mangaSeries")),
            novelSeries = parseWebNovelSeries(b.get("novelSeries")),
        )
    }

    /** 解析 app-api `/v1/user/illust-series`。 */
    fun parseMangaSeriesBatch(body: String): MangaSeriesBatch {
        val root = parseObject(body) ?: return MangaSeriesBatch(emptyList(), null)
        val array = root.get("illust_series_details")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return MangaSeriesBatch(emptyList(), null)
        val items = array.mapNotNull { el ->
            val obj = el.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val id = obj.longOrZero("id")
            if (id <= 0L) return@mapNotNull null
            UserMangaSeries(
                id = id,
                title = obj.str("title"),
                caption = obj.str("caption").normalizeNewlines(),
                coverUrl = obj.obj("cover_image_urls")?.let { urls ->
                    urls.str("medium").ifBlank { urls.str("large").ifBlank { urls.str("square_medium") } }
                }.orEmpty(),
                workCount = obj.intOrZero("series_work_count"),
                createDate = obj.str("create_date"),
            )
        }.distinctBy { it.id }
        val next = root.str("next_url").ifBlank { null }
        return MangaSeriesBatch(items, next)
    }

    /** 解析 app-api `/v1/user/novel-series`。 */
    fun parseNovelSeriesBatch(body: String): NovelSeriesBatch {
        val root = parseObject(body) ?: return NovelSeriesBatch(emptyList(), null)
        val array = root.get("novel_series_details")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return NovelSeriesBatch(emptyList(), null)
        val items = array.mapNotNull { el ->
            val obj = el.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val id = obj.longOrZero("id")
            if (id <= 0L) return@mapNotNull null
            val caption = obj.str("display_text").ifBlank { obj.str("caption") }.normalizeNewlines()
            UserNovelSeries(
                id = id,
                title = obj.str("title"),
                caption = caption,
                coverUrl = obj.obj("cover_image_urls")?.let { urls ->
                    urls.str("medium").ifBlank { urls.str("large") }
                }.orEmpty(),
                contentCount = obj.intOrZero("content_count"),
                totalCharacterCount = obj.intOrZero("total_character_count"),
                isOriginal = obj.boolOrNull("is_original") ?: false,
                isConcluded = obj.boolOrNull("is_concluded") ?: false,
            )
        }.distinctBy { it.id }
        val next = root.str("next_url").ifBlank { null }
        return NovelSeriesBatch(items, next)
    }

    /** 解析 app-api `/v1/user/request-plans`。 */
    fun parseRequestPlans(body: String): List<UserRequestPlan> {
        val root = parseObject(body) ?: return emptyList()
        val array = root.get("request_plans")?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return array.mapNotNull { el ->
            val obj = el.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val id = obj.longOrZero("id")
            if (id <= 0L) return@mapNotNull null
            val titleObj = obj.obj("title")
            val descObj = obj.obj("description")
            val flags = obj.obj("accept_flags")
            val images = obj.obj("image_urls")
            UserRequestPlan(
                id = id,
                title = localizedText(titleObj),
                description = localizedText(descObj).normalizeNewlines(),
                standardPrice = obj.intOrZero("standard_price"),
                coverUrl = images?.str("card").orEmpty().ifBlank { images?.str("cover").orEmpty() },
                acceptIllust = flags?.boolOrNull("illust") ?: false,
                acceptManga = flags?.boolOrNull("manga") ?: false,
                acceptUgoira = flags?.boolOrNull("ugoira") ?: false,
                acceptNovel = flags?.boolOrNull("novel") ?: false,
                acceptAdult = flags?.boolOrNull("adult") ?: false,
                acceptAnonymous = flags?.boolOrNull("anonymous") ?: false,
                aiType = obj.intOrZero("ai_type"),
            )
        }.distinctBy { it.id }
    }

    /** 统一社交平台展示名。 */
    fun prettySocialPlatform(platform: String): String = when (platform.lowercase()) {
        "twitter", "x" -> "X (Twitter)"
        "instagram" -> "Instagram"
        "facebook" -> "Facebook"
        "youtube" -> "YouTube"
        "tiktok" -> "TikTok"
        "tumblr" -> "Tumblr"
        "pawoo" -> "Pawoo"
        "circlems" -> "Circle.ms"
        "booth" -> "BOOTH"
        "fanbox" -> "FANBOX"
        "github" -> "GitHub"
        "linkedin" -> "LinkedIn"
        "spotify" -> "Spotify"
        "webpage", "website" -> "Website"
        else -> platform.replaceFirstChar { it.uppercase() }
    }

    private fun parseAppWorkspace(obj: JsonObject?): UserWorkspace {
        if (obj == null) return UserWorkspace()
        return UserWorkspace(
            pc = obj.str("pc"),
            monitor = obj.str("monitor"),
            tool = obj.str("tool"),
            scanner = obj.str("scanner"),
            tablet = obj.str("tablet"),
            mouse = obj.str("mouse"),
            printer = obj.str("printer"),
            desktop = obj.str("desktop"),
            music = obj.str("music"),
            desk = obj.str("desk"),
            chair = obj.str("chair"),
            comment = obj.str("comment"),
            imageUrl = obj.str("workspace_image_url"),
        )
    }

    private fun parseWebWorkspace(obj: JsonObject?): UserWorkspace {
        if (obj == null) return UserWorkspace()
        return UserWorkspace(
            pc = obj.str("userWorkspacePc").ifBlank { obj.str("pc") },
            monitor = obj.str("userWorkspaceMonitor").ifBlank { obj.str("monitor") },
            tool = obj.str("userWorkspaceTool").ifBlank { obj.str("tool") },
            scanner = obj.str("userWorkspaceScanner").ifBlank { obj.str("scanner") },
            tablet = obj.str("userWorkspaceTablet").ifBlank { obj.str("tablet") },
            mouse = obj.str("userWorkspaceMouse").ifBlank { obj.str("mouse") },
            printer = obj.str("userWorkspacePrinter").ifBlank { obj.str("printer") },
            desktop = obj.str("userWorkspaceDesktop").ifBlank { obj.str("desktop") },
            music = obj.str("userWorkspaceMusic").ifBlank { obj.str("music") },
            desk = obj.str("userWorkspaceDesk").ifBlank { obj.str("desk") },
            chair = obj.str("userWorkspaceChair").ifBlank { obj.str("chair") },
            comment = obj.str("userWorkspaceComment").ifBlank { obj.str("comment") },
            imageUrl = obj.str("wsBigUrl").ifBlank { obj.str("wsUrl").ifBlank { obj.str("workspace_image_url") } },
        )
    }

    private fun buildSocialLinks(
        twitterAccount: String,
        twitterUrl: String,
        webpage: String,
        pawooUrl: String,
    ): List<UserSocialLink> {
        val out = ArrayList<UserSocialLink>(3)
        if (twitterUrl.isNotBlank()) {
            val label = if (twitterAccount.isNotBlank()) "@${twitterAccount.removePrefix("@")}" else "X (Twitter)"
            out += UserSocialLink("twitter", label, twitterUrl)
        }
        if (webpage.isNotBlank()) {
            out += UserSocialLink("webpage", hostLabel(webpage), webpage)
        }
        if (pawooUrl.isNotBlank()) {
            out += UserSocialLink("pawoo", "Pawoo", pawooUrl)
        }
        return out
    }

    private fun parseWebSocialLinks(social: JsonObject?, webpage: String): List<UserSocialLink> {
        val out = ArrayList<UserSocialLink>()
        val seen = LinkedHashSet<String>()
        social?.entrySet()?.forEach { (platform, el) ->
            val url = el.takeIf { it.isJsonObject }?.asJsonObject?.str("url").orEmpty()
            if (!isHttpUrl(url)) return@forEach
            val key = url.trim().trimEnd('/').lowercase()
            if (!seen.add(key)) return@forEach
            val normalizedPlatform = platform.lowercase()
            out += UserSocialLink(normalizedPlatform, prettySocialPlatform(normalizedPlatform), url)
        }
        if (isHttpUrl(webpage)) {
            val key = webpage.trim().trimEnd('/').lowercase()
            if (seen.add(key)) {
                out += UserSocialLink("webpage", hostLabel(webpage), webpage)
            }
        }
        return out
    }

    private fun parseWebMangaSeries(element: JsonElement?): List<UserMangaSeries> {
        val array = element?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return array.mapNotNull { el ->
            val obj = el.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val id = obj.longOrZero("id")
            if (id <= 0L) return@mapNotNull null
            UserMangaSeries(
                id = id,
                title = obj.str("title"),
                caption = obj.str("description").replace(htmlTagRegex, " ").normalizeNewlines(),
                coverUrl = obj.str("url"),
                workCount = obj.intOrZero("total"),
                createDate = obj.str("createDate"),
            )
        }.distinctBy { it.id }
    }

    private fun parseWebNovelSeries(element: JsonElement?): List<UserNovelSeries> {
        val array = element?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return array.mapNotNull { el ->
            val obj = el.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val id = obj.longOrZero("id")
            if (id <= 0L) return@mapNotNull null
            val coverUrls = obj.obj("cover")?.obj("urls")
            val cover = coverUrls?.let { urls ->
                listOf("480mw", "240mw", "1200x1200", "original")
                    .map { urls.str(it) }
                    .firstOrNull { it.isNotBlank() }
            }.orEmpty()
            UserNovelSeries(
                id = id,
                title = obj.str("title"),
                caption = obj.str("caption").replace(htmlTagRegex, " ").normalizeNewlines(),
                coverUrl = cover,
                contentCount = obj.intOrZero("publishedContentCount").takeIf { it > 0 }
                    ?: obj.intOrZero("displaySeriesContentCount"),
                totalCharacterCount = obj.intOrZero("publishedTotalCharacterCount"),
                isOriginal = obj.boolOrNull("isOriginal") ?: false,
                isConcluded = obj.boolOrNull("isConcluded") ?: false,
            )
        }.distinctBy { it.id }
    }

    private fun parseIdKeys(element: JsonElement?): List<Long> {
        if (element == null || !element.isJsonObject) return emptyList()
        return element.asJsonObject.keySet()
            .mapNotNull { it.toLongOrNull() }
            .filter { it > 0L }
            .sortedDescending()
    }

    private fun localizedText(obj: JsonObject?): String {
        if (obj == null) return ""
        return obj.str("translation").ifBlank { obj.str("original") }
    }

    private fun isHttpUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)
    }

    private fun hostLabel(url: String): String {
        val stripped = url.trim().substringAfter("://", url.trim())
        val host = stripped.substringBefore('/').substringBefore('?').removePrefix("www.")
        return host.ifBlank { "Website" }
    }

    private fun parseObject(body: String): JsonObject? = runCatching {
        body.takeIf { it.isNotBlank() }?.let { JsonParser.parseString(it) }
            ?.takeIf { it.isJsonObject }?.asJsonObject
    }.getOrNull()

    private fun JsonObject.privacyField(key: String): String {
        val el = get(key)?.takeUnless { it.isJsonNull } ?: return ""
        return when {
            el.isJsonObject -> el.asJsonObject.str("name")
            el.isJsonPrimitive -> el.asString.trim()
            else -> ""
        }
    }

    private fun JsonObject.str(key: String): String =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString?.trim().orEmpty()

    private fun JsonObject.intOrZero(key: String): Int {
        val el = get(key)?.takeIf { it.isJsonPrimitive } ?: return 0
        return runCatching { el.asInt }.getOrNull() ?: el.asString.toIntOrNull() ?: 0
    }

    private fun JsonObject.longOrZero(key: String): Long {
        val el = get(key)?.takeIf { it.isJsonPrimitive } ?: return 0L
        return runCatching { el.asLong }.getOrNull() ?: el.asString.toLongOrNull() ?: 0L
    }

    private fun JsonObject.boolOrNull(key: String): Boolean? {
        val p = get(key)?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive ?: return null
        return when {
            p.isBoolean -> p.asBoolean
            p.isString -> when (p.asString.lowercase()) {
                "true", "1" -> true
                "false", "0" -> false
                else -> null
            }
            p.isNumber -> p.asInt != 0
            else -> null
        }
    }

    private fun String.normalizeNewlines(): String = replace("\r\n", "\n").replace('\r', '\n').trim()
}
