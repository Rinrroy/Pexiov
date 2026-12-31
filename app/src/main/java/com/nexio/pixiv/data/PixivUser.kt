package com.nexio.pixiv.data

import androidx.compose.runtime.Immutable

/** 用户预览卡里的一张作品缩略图，带分级（0 全年龄 / 1 R-18 / 2 R-18G），供界面按设置过滤。 */
@Immutable
data class UserPreviewThumb(
    val url: String,
    val rating: Int = 0,
    /** 插画/漫画页数；小说封面或接口未提供时为 1，不显示页数角标。 */
    val pageCount: Int = 1,
)

/** 搜索到的画师 / 关注 / 好P友 / 相关画师列表项。 */
@Immutable
data class PixivUser(
    val userId: Long,
    val name: String,
    val avatarUrl: String = "",
    /** 作品预览缩略图（用户搜索 / 推荐用户的 `user_previews[].illusts`，最多 3 张）。 */
    val previews: List<UserPreviewThumb> = emptyList(),
    /** 接口给的关注状态（`user_previews[].user.is_followed`）；没带就是 null，界面再单独去查。 */
    val isFollowed: Boolean? = null,
    /** 画师账号名（`@account`），缺省为空。 */
    val account: String = "",
) {
    val profileUrl: String get() = "https://www.pixiv.net/users/$userId"
}

/** 画师主页的社交外链条目。 */
@Immutable
data class UserSocialLink(
    val platform: String,
    val label: String,
    val url: String,
)

/** 画师创作环境 / 工作台（app-api `workspace` 与网页 `body.workspace` 合并）。 */
@Immutable
data class UserWorkspace(
    val pc: String = "",
    val monitor: String = "",
    val tool: String = "",
    val scanner: String = "",
    val tablet: String = "",
    val mouse: String = "",
    val printer: String = "",
    val desktop: String = "",
    val music: String = "",
    val desk: String = "",
    val chair: String = "",
    val comment: String = "",
    val imageUrl: String = "",
) {
    val isEmpty: Boolean
        get() = pc.isBlank() && monitor.isBlank() && tool.isBlank() && scanner.isBlank() &&
            tablet.isBlank() && mouse.isBlank() && printer.isBlank() && desktop.isBlank() &&
            music.isBlank() && desk.isBlank() && chair.isBlank() && comment.isBlank() &&
            imageUrl.isBlank()

    fun merge(other: UserWorkspace): UserWorkspace = UserWorkspace(
        pc = pc.ifBlank { other.pc },
        monitor = monitor.ifBlank { other.monitor },
        tool = tool.ifBlank { other.tool },
        scanner = scanner.ifBlank { other.scanner },
        tablet = tablet.ifBlank { other.tablet },
        mouse = mouse.ifBlank { other.mouse },
        printer = printer.ifBlank { other.printer },
        desktop = desktop.ifBlank { other.desktop },
        music = music.ifBlank { other.music },
        desk = desk.ifBlank { other.desk },
        chair = chair.ifBlank { other.chair },
        comment = comment.ifBlank { other.comment },
        imageUrl = imageUrl.ifBlank { other.imageUrl },
    )
}

/** 画师的漫画系列总览项。 */
@Immutable
data class UserMangaSeries(
    val id: Long,
    val title: String,
    val caption: String = "",
    val coverUrl: String = "",
    val workCount: Int = 0,
    val createDate: String = "",
) {
    val ref: SeriesRef get() = SeriesRef(id, title, novel = false)
}

/** 画师的小说系列总览项。 */
@Immutable
data class UserNovelSeries(
    val id: Long,
    val title: String,
    val caption: String = "",
    val coverUrl: String = "",
    val contentCount: Int = 0,
    val totalCharacterCount: Int = 0,
    val isOriginal: Boolean = false,
    val isConcluded: Boolean = false,
) {
    val ref: SeriesRef get() = SeriesRef(id, title, novel = true)

    /** 预计阅读时长（分钟，按每分钟 500 字估算，与 pixiv 网页一致）。 */
    val estimatedMinutes: Int
        get() = if (totalCharacterCount <= 0) 0 else (totalCharacterCount / 500).coerceAtLeast(1)
}

/** 画师的约稿方案（app-api `/v1/user/request-plans`）。 */
@Immutable
data class UserRequestPlan(
    val id: Long,
    val title: String,
    val description: String = "",
    val standardPrice: Int = 0,
    val coverUrl: String = "",
    val acceptIllust: Boolean = false,
    val acceptManga: Boolean = false,
    val acceptUgoira: Boolean = false,
    val acceptNovel: Boolean = false,
    val acceptAdult: Boolean = false,
    val acceptAnonymous: Boolean = false,
    val aiType: Int = 0,
)

/** 分页漫画系列批次。 */
@Immutable
data class MangaSeriesBatch(
    val items: List<UserMangaSeries>,
    val nextUrl: String?,
)

/** 分页小说系列批次。 */
@Immutable
data class NovelSeriesBatch(
    val items: List<UserNovelSeries>,
    val nextUrl: String?,
)

/** 网页 `ajax/user/{id}/profile/all` 解析出的作品与系列索引（新→旧）。 */
@Immutable
data class UserProfileCatalog(
    val illustIds: List<Long> = emptyList(),
    val mangaIds: List<Long> = emptyList(),
    val novelIds: List<Long> = emptyList(),
    val mangaSeries: List<UserMangaSeries> = emptyList(),
    val novelSeries: List<UserNovelSeries> = emptyList(),
) {
    val totalWorks: Int get() = illustIds.size + mangaIds.size + novelIds.size
}

/** 画师关系列表类型：TA 关注的画师 / 好P友 / 相关画师。 */
enum class UserRelationKind {
    FOLLOWING,
    MYPIXIV,
    RELATED,
}

/** 画师主页资料（由 app-api `/v2/user/detail` 与网页 `ajax/user/{id}?full=1` 合并）。 */
@Immutable
data class UserProfile(
    val userId: Long,
    val name: String,
    val avatarUrl: String,
    val comment: String,
    val isFollowed: Boolean,
    val following: Int,
    val illustCount: Int = 0,
    val account: String = "",
    val backgroundImageUrl: String = "",
    val followedKnown: Boolean = false,
    val followedBack: Boolean = false,
    val isMypixiv: Boolean = false,
    val isPremium: Boolean = false,
    val isOfficial: Boolean = false,
    val isAcceptRequest: Boolean = false,
    val mypixivCount: Int = 0,
    val mangaCount: Int = 0,
    val novelCount: Int = 0,
    val mangaSeriesCount: Int = 0,
    val novelSeriesCount: Int = 0,
    val publicBookmarkCount: Int = 0,
    val gender: String = "",
    val region: String = "",
    val countryCode: String = "",
    val birthDay: String = "",
    val birthYear: Int = 0,
    val birth: String = "",
    val job: String = "",
    val webpage: String = "",
    val twitterAccount: String = "",
    val twitterUrl: String = "",
    val pawooUrl: String = "",
    val socialLinks: List<UserSocialLink> = emptyList(),
    val workspace: UserWorkspace = UserWorkspace(),
) {
    val profileUrl: String get() = "https://www.pixiv.net/users/$userId"

    val totalWorks: Int get() = illustCount + mangaCount + novelCount

    companion object {
        /**
         * 合并 app-api 与网页详情：
         * - 作品数、关注数、约稿态、account 以 app-api 为准，缺省时回落网页；
         * - 头像优先网页 `imageBig`（更高清），徽章（official / followedBack / isMypixiv）与多平台外链由网页补齐；
         * - 工作台和个人资料逐字段互补。
         */
        fun merge(app: UserProfile?, web: UserProfile?): UserProfile? = when {
            app == null -> web
            web == null -> app
            else -> UserProfile(
                userId = app.userId.takeIf { it > 0L } ?: web.userId,
                name = app.name.ifBlank { web.name },
                avatarUrl = web.avatarUrl.ifBlank { app.avatarUrl },
                comment = app.comment.ifBlank { web.comment },
                isFollowed = if (app.followedKnown) app.isFollowed else web.isFollowed,
                following = app.following.takeIf { it > 0 } ?: web.following,
                illustCount = maxOf(app.illustCount, web.illustCount),
                account = app.account.ifBlank { web.account },
                backgroundImageUrl = app.backgroundImageUrl.ifBlank { web.backgroundImageUrl },
                followedKnown = app.followedKnown || web.followedKnown,
                followedBack = app.followedBack || web.followedBack,
                isMypixiv = app.isMypixiv || web.isMypixiv,
                isPremium = app.isPremium || web.isPremium,
                isOfficial = app.isOfficial || web.isOfficial,
                isAcceptRequest = app.isAcceptRequest || web.isAcceptRequest,
                mypixivCount = maxOf(app.mypixivCount, web.mypixivCount),
                mangaCount = maxOf(app.mangaCount, web.mangaCount),
                novelCount = maxOf(app.novelCount, web.novelCount),
                mangaSeriesCount = maxOf(app.mangaSeriesCount, web.mangaSeriesCount),
                novelSeriesCount = maxOf(app.novelSeriesCount, web.novelSeriesCount),
                publicBookmarkCount = maxOf(app.publicBookmarkCount, web.publicBookmarkCount),
                gender = app.gender.ifBlank { web.gender },
                region = app.region.ifBlank { web.region },
                countryCode = app.countryCode.ifBlank { web.countryCode },
                birthDay = app.birthDay.ifBlank { web.birthDay },
                birthYear = app.birthYear.takeIf { it > 0 } ?: web.birthYear,
                birth = app.birth.ifBlank { web.birth },
                job = app.job.ifBlank { web.job },
                webpage = app.webpage.ifBlank { web.webpage },
                twitterAccount = app.twitterAccount.ifBlank { web.twitterAccount },
                twitterUrl = app.twitterUrl.ifBlank { web.twitterUrl },
                pawooUrl = app.pawooUrl.ifBlank { web.pawooUrl },
                socialLinks = mergeSocialLinks(app.socialLinks, web.socialLinks),
                workspace = app.workspace.merge(web.workspace),
            )
        }

        private fun mergeSocialLinks(
            primary: List<UserSocialLink>,
            secondary: List<UserSocialLink>,
        ): List<UserSocialLink> {
            val seenUrls = LinkedHashSet<String>()
            val out = ArrayList<UserSocialLink>(primary.size + secondary.size)
            for (link in primary + secondary) {
                val key = link.url.trim().trimEnd('/').lowercase()
                if (key.isEmpty() || !seenUrls.add(key)) continue
                out += link
            }
            return out
        }
    }
}

/** 推荐用户 / 关注 / 好P友 / 相关画师的一批：用户列表 + 翻页游标 `next_url`。 */
@Immutable
data class UserBatch(
    val users: List<PixivUser>,
    val nextUrl: String?,
)
