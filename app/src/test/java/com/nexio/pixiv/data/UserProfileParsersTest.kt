package com.nexio.pixiv.data

import com.nexio.pixiv.ui.UserTab
import com.nexio.pixiv.ui.pickInitialUserTab
import com.nexio.pixiv.ui.resolveUserTabs
import com.nexio.pixiv.ui.screens.RowPosition
import com.nexio.pixiv.ui.screens.formatBirthday
import com.nexio.pixiv.ui.screens.rowPositionOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 画师主页资料 / 目录 / 系列 / 约稿解析与分类逻辑的纯 JVM 单测。 */
class UserProfileParsersTest {

    @Test
    fun parseAppUserDetail_parses_full_profile_and_workspace() {
        val body = """
            {
              "user": {
                "id": 12345,
                "name": "画师甲",
                "account": "artist_a",
                "profile_image_urls": { "medium": "https://i.pximg.net/avatar_m.jpg" },
                "comment": "第一行\r\nhttps://example.com",
                "is_followed": true,
                "is_accept_request": true
              },
              "profile": {
                "webpage": "https://example.com/site",
                "gender": "female",
                "birth": "1998-05-12",
                "birth_day": "05-12",
                "birth_year": 1998,
                "region": "Japan",
                "country_code": "JP",
                "job": "Illustrator",
                "total_follow_users": 120,
                "total_mypixiv_users": 9,
                "total_illusts": 42,
                "total_manga": 7,
                "total_novels": 3,
                "total_illust_bookmarks_public": 88,
                "total_illust_series": 2,
                "total_novel_series": 1,
                "background_image_url": "https://i.pximg.net/bg.jpg",
                "twitter_account": "artist_x",
                "twitter_url": "https://twitter.com/artist_x",
                "pawoo_url": "https://pawoo.net/@artist_a",
                "is_premium": true
              },
              "workspace": {
                "pc": "Mac Studio",
                "monitor": "EIZO",
                "tool": "CLIP STUDIO PAINT",
                "scanner": "",
                "tablet": "Wacom Cintiq",
                "mouse": "MX Master",
                "printer": "",
                "desktop": "Coffee",
                "music": "Lo-Fi",
                "desk": "Standing Desk",
                "chair": "Aeron",
                "comment": "Night owl",
                "workspace_image_url": "https://i.pximg.net/ws.jpg"
              }
            }
        """.trimIndent()
        val detail = checkNotNull(UserProfileParsers.parseAppUserDetail(body))
        assertEquals(12345L, detail.userId)
        assertEquals("画师甲", detail.name)
        assertEquals("artist_a", detail.account)
        assertEquals("https://i.pximg.net/avatar_m.jpg", detail.avatarUrl)
        assertEquals("第一行\nhttps://example.com", detail.comment)
        assertTrue(detail.isFollowed)
        assertTrue(detail.followedKnown)
        assertTrue(detail.isAcceptRequest)
        assertTrue(detail.isPremium)
        assertEquals(120, detail.following)
        assertEquals(9, detail.mypixivCount)
        assertEquals(42, detail.illustCount)
        assertEquals(7, detail.mangaCount)
        assertEquals(3, detail.novelCount)
        assertEquals(52, detail.totalWorks)
        assertEquals(88, detail.publicBookmarkCount)
        assertEquals(2, detail.mangaSeriesCount)
        assertEquals(1, detail.novelSeriesCount)
        assertEquals("https://i.pximg.net/bg.jpg", detail.backgroundImageUrl)
        assertEquals("female", detail.gender)
        assertEquals("Japan", detail.region)
        assertEquals("1998-05-12", detail.birth)
        assertEquals("Illustrator", detail.job)
        assertEquals(3, detail.socialLinks.size)
        assertEquals("@artist_x", detail.socialLinks[0].label)
        assertEquals("example.com", detail.socialLinks[1].label)
        assertEquals("Pawoo", detail.socialLinks[2].label)
        assertFalse(detail.workspace.isEmpty)
        assertEquals("Mac Studio", detail.workspace.pc)
        assertEquals("CLIP STUDIO PAINT", detail.workspace.tool)
        assertEquals("https://i.pximg.net/ws.jpg", detail.workspace.imageUrl)
        assertNull(UserProfileParsers.parseAppUserDetail("{}"))
        assertNull(UserProfileParsers.parseAppUserDetail("not json"))
    }

    @Test
    fun parseWebUserDetail_handles_privacy_objects_social_and_empty_arrays() {
        val body = """
            {
              "error": false,
              "body": {
                "userId": "12345",
                "name": "画师甲",
                "image": "https://i.pximg.net/avatar_50.jpg",
                "imageBig": "https://i.pximg.net/avatar_170.jpg",
                "premium": true,
                "official": true,
                "isFollowed": true,
                "followedBack": true,
                "isMypixiv": true,
                "acceptRequest": true,
                "following": 120,
                "mypixivCount": 9,
                "background": { "url": "https://i.pximg.net/web_bg.jpg", "isPrivate": false },
                "comment": "Web bio",
                "webpage": "https://example.com/site/",
                "social": {
                  "twitter": { "url": "https://twitter.com/artist_x/" },
                  "youtube": { "url": "https://youtube.com/@artist_a" }
                },
                "region": { "name": "日本", "privacyLevel": "0" },
                "gender": { "name": "女性", "privacyLevel": "0" },
                "birthDay": { "name": "5月12日", "privacyLevel": "0" },
                "birthYear": { "name": "1998", "privacyLevel": "0" },
                "job": { "name": "イラストレーター", "privacyLevel": "0" },
                "workspace": {
                  "userWorkspacePc": "Windows PC",
                  "userWorkspaceTool": "SAI",
                  "wsBigUrl": "https://i.pximg.net/ws_big.jpg"
                }
              }
            }
        """.trimIndent()
        val web = checkNotNull(UserProfileParsers.parseWebUserDetail(body))
        assertEquals("https://i.pximg.net/avatar_170.jpg", web.avatarUrl)
        assertTrue(web.isOfficial)
        assertTrue(web.followedBack)
        assertTrue(web.isMypixiv)
        assertTrue(web.isAcceptRequest)
        assertEquals("日本", web.region)
        assertEquals("女性", web.gender)
        assertEquals("5月12日", web.birthDay)
        assertEquals(1998, web.birthYear)
        assertEquals("イラストレーター", web.job)
        assertEquals(3, web.socialLinks.size)
        assertEquals("YouTube", web.socialLinks[1].label)
        assertEquals("Windows PC", web.workspace.pc)
        assertEquals("https://i.pximg.net/ws_big.jpg", web.workspace.imageUrl)

        val emptySocialBody = """
            {"body":{"userId":"99","name":"Plain","image":"https://a","social":[],"workspace":[],"background":null}}
        """.trimIndent()
        val plain = checkNotNull(UserProfileParsers.parseWebUserDetail(emptySocialBody))
        assertEquals(99L, plain.userId)
        assertFalse(plain.followedKnown)
        assertTrue(plain.socialLinks.isEmpty())
        assertTrue(plain.workspace.isEmpty)

        val unsafeLinksBody = """
            {
              "body": {
                "userId": "100",
                "name": "Unsafe",
                "image": "https://a",
                "webpage": "javascript:alert(1)",
                "social": {
                  "twitter": { "url": "intent://evil" },
                  "youtube": { "url": "https://youtube.com/@ok" }
                }
              }
            }
        """.trimIndent()
        val safe = checkNotNull(UserProfileParsers.parseWebUserDetail(unsafeLinksBody))
        assertEquals("", safe.webpage)
        assertEquals(1, safe.socialLinks.size)
        assertEquals("https://youtube.com/@ok", safe.socialLinks[0].url)
    }

    @Test
    fun merge_combines_app_and_web_and_deduplicates_social_links() {
        val app = UserProfile(
            userId = 7L,
            name = "AppName",
            avatarUrl = "https://i.pximg.net/small.jpg",
            comment = "App bio",
            isFollowed = true,
            followedKnown = true,
            following = 50,
            illustCount = 20,
            mangaCount = 5,
            account = "app_handle",
            isAcceptRequest = true,
            socialLinks = listOf(
                UserSocialLink("twitter", "@app_handle", "https://twitter.com/app_handle"),
                UserSocialLink("webpage", "example.com", "https://example.com/"),
            ),
            workspace = UserWorkspace(pc = "Mac Studio"),
        )
        val web = UserProfile(
            userId = 7L,
            name = "WebName",
            avatarUrl = "https://i.pximg.net/big.jpg",
            comment = "Web bio",
            isFollowed = false,
            followedKnown = true,
            following = 48,
            isOfficial = true,
            followedBack = true,
            isMypixiv = true,
            backgroundImageUrl = "https://i.pximg.net/bg.jpg",
            socialLinks = listOf(
                UserSocialLink("twitter", "X (Twitter)", "https://twitter.com/app_handle/"),
                UserSocialLink("instagram", "Instagram", "https://instagram.com/app_handle"),
            ),
            workspace = UserWorkspace(pc = "Old PC", tablet = "Wacom"),
        )
        val merged = checkNotNull(UserProfile.merge(app, web))
        assertEquals("https://i.pximg.net/big.jpg", merged.avatarUrl)
        assertEquals("app_handle", merged.account)
        assertTrue(merged.isFollowed)
        assertTrue(merged.isOfficial)
        assertTrue(merged.followedBack)
        assertTrue(merged.isMypixiv)
        assertTrue(merged.isAcceptRequest)
        assertEquals("https://i.pximg.net/bg.jpg", merged.backgroundImageUrl)
        assertEquals(3, merged.socialLinks.size)
        assertEquals("@app_handle", merged.socialLinks[0].label)
        assertEquals("Instagram", merged.socialLinks[2].label)
        assertEquals("Mac Studio", merged.workspace.pc)
        assertEquals("Wacom", merged.workspace.tablet)
    }

    @Test
    fun parseProfileCatalog_parses_ids_and_series_and_empty_arrays() {
        val body = """
            {
              "error": false,
              "body": {
                "illusts": { "10": null, "30": null, "20": null },
                "manga": { "5": null },
                "novels": [],
                "mangaSeries": [
                  { "id": "79357", "title": "漫画系列A", "description": "简介<b>A</b>", "total": 21,
                    "url": "https://i.pximg.net/ms.jpg", "createDate": "2026-01-01T00:00:00+09:00" }
                ],
                "novelSeries": [
                  { "id": "1222375", "title": "小说系列B", "caption": "简介B",
                    "publishedContentCount": 12, "publishedTotalCharacterCount": 15000,
                    "isConcluded": true, "isOriginal": true,
                    "cover": { "urls": { "480mw": "https://i.pximg.net/ns.jpg" } } }
                ]
              }
            }
        """.trimIndent()
        val catalog = checkNotNull(UserProfileParsers.parseProfileCatalog(body))
        assertEquals(listOf(30L, 20L, 10L), catalog.illustIds)
        assertEquals(listOf(5L), catalog.mangaIds)
        assertTrue(catalog.novelIds.isEmpty())
        assertEquals(4, catalog.totalWorks)
        assertEquals(1, catalog.mangaSeries.size)
        assertEquals(79357L, catalog.mangaSeries[0].id)
        assertEquals(21, catalog.mangaSeries[0].workCount)
        assertEquals("简介 A", catalog.mangaSeries[0].caption)
        assertEquals(1, catalog.novelSeries.size)
        assertEquals(1222375L, catalog.novelSeries[0].id)
        assertEquals(12, catalog.novelSeries[0].contentCount)
        assertEquals(15000, catalog.novelSeries[0].totalCharacterCount)
        assertEquals(30, catalog.novelSeries[0].estimatedMinutes)
        assertTrue(catalog.novelSeries[0].isConcluded)
        assertTrue(catalog.novelSeries[0].isOriginal)
        assertEquals("https://i.pximg.net/ns.jpg", catalog.novelSeries[0].coverUrl)
    }

    @Test
    fun parseAppSeriesAndRequestPlans_parse_fields_and_next_url() {
        val mangaBody = """
            {
              "illust_series_details": [
                { "id": 101, "title": "M1", "caption": "cap", "series_work_count": 8,
                  "create_date": "2026-04-12T10:00:00+09:00",
                  "cover_image_urls": { "medium": "https://i.pximg.net/m1.jpg" } }
              ],
              "next_url": "https://app-api.pixiv.net/v1/user/illust-series?user_id=1&offset=30"
            }
        """.trimIndent()
        val manga = UserProfileParsers.parseMangaSeriesBatch(mangaBody)
        assertEquals(1, manga.items.size)
        assertEquals(101L, manga.items[0].id)
        assertEquals(8, manga.items[0].workCount)
        assertEquals("https://app-api.pixiv.net/v1/user/illust-series?user_id=1&offset=30", manga.nextUrl)

        val novelBody = """
            {
              "novel_series_details": [
                { "id": 202, "title": "N1", "caption": "raw", "display_text": "shown",
                  "content_count": 5, "total_character_count": 4200, "is_original": true, "is_concluded": false }
              ],
              "next_url": null
            }
        """.trimIndent()
        val novel = UserProfileParsers.parseNovelSeriesBatch(novelBody)
        assertEquals(1, novel.items.size)
        assertEquals("shown", novel.items[0].caption)
        assertEquals(8, novel.items[0].estimatedMinutes)
        assertNull(novel.nextUrl)

        val plansBody = """
            {
              "request_plans": [
                {
                  "id": 303,
                  "standard_price": 15000,
                  "ai_type": 1,
                  "title": { "original": "原题", "translation": "译题" },
                  "description": { "original": "原说明", "translation": "" },
                  "image_urls": { "card": "", "cover": "https://i.pximg.net/cover.jpg" },
                  "accept_flags": { "illust": true, "manga": false, "ugoira": true, "novel": false, "adult": true, "anonymous": true }
                }
              ]
            }
        """.trimIndent()
        val plans = UserProfileParsers.parseRequestPlans(plansBody)
        assertEquals(1, plans.size)
        assertEquals("译题", plans[0].title)
        assertEquals("原说明", plans[0].description)
        assertEquals(15000, plans[0].standardPrice)
        assertEquals("https://i.pximg.net/cover.jpg", plans[0].coverUrl)
        assertTrue(plans[0].acceptIllust && plans[0].acceptUgoira && plans[0].acceptAdult && plans[0].acceptAnonymous)
        assertFalse(plans[0].acceptManga || plans[0].acceptNovel)
    }

    @Test
    fun resolveUserTabs_and_initial_tab_match_artist_content() {
        val full = resolveUserTabs(10, 5, 2, 4, 1, isAcceptRequest = true, profileReady = true)
        assertEquals(
            listOf(
                UserTab.ILLUST,
                UserTab.MANGA,
                UserTab.MANGA_SERIES,
                UserTab.NOVEL,
                UserTab.NOVEL_SERIES,
                UserTab.BOOKMARKS,
                UserTab.REQUESTS,
                UserTab.PROFILE,
            ),
            full,
        )
        assertEquals(UserTab.ILLUST, pickInitialUserTab(full, 10, isLoggedIn = true))

        val novelistOnly = resolveUserTabs(0, 0, 0, 6, 2, isAcceptRequest = false, profileReady = true)
        assertEquals(listOf(UserTab.NOVEL, UserTab.NOVEL_SERIES, UserTab.BOOKMARKS, UserTab.PROFILE), novelistOnly)
        assertEquals(UserTab.NOVEL, pickInitialUserTab(novelistOnly, 0, isLoggedIn = true))

        val mangaOnly = resolveUserTabs(0, 3, 1, 0, 0, isAcceptRequest = false, profileReady = true)
        assertEquals(listOf(UserTab.MANGA, UserTab.MANGA_SERIES, UserTab.BOOKMARKS, UserTab.PROFILE), mangaOnly)
        assertEquals(UserTab.MANGA, pickInitialUserTab(mangaOnly, 0, isLoggedIn = false))

        val readerOnly = resolveUserTabs(0, 0, 0, 0, 0, isAcceptRequest = false, profileReady = true)
        assertEquals(listOf(UserTab.BOOKMARKS, UserTab.PROFILE), readerOnly)
        assertEquals(UserTab.BOOKMARKS, pickInitialUserTab(readerOnly, 25, isLoggedIn = true))
        assertEquals(UserTab.PROFILE, pickInitialUserTab(readerOnly, 25, isLoggedIn = false))

        val loading = resolveUserTabs(0, 0, 0, 0, 0, isAcceptRequest = false, profileReady = false)
        assertEquals(listOf(UserTab.ILLUST, UserTab.BOOKMARKS, UserTab.PROFILE), loading)
    }

    @Test
    fun helpers_formatBirthday_and_rowPositionOf() {
        val withBirth = UserProfile(1L, "A", "", "", false, 0, birth = "1998-05-12", birthDay = "05-12", birthYear = 1998)
        assertEquals("1998-05-12", formatBirthday(withBirth))
        val partsOnly = UserProfile(1L, "A", "", "", false, 0, birthDay = "05-12", birthYear = 1998)
        assertEquals("1998 · 05-12", formatBirthday(partsOnly))
        assertEquals(RowPosition.Single, rowPositionOf(0, 1))
        assertEquals(RowPosition.First, rowPositionOf(0, 3))
        assertEquals(RowPosition.Middle, rowPositionOf(1, 3))
        assertEquals(RowPosition.Last, rowPositionOf(2, 3))
    }
}
