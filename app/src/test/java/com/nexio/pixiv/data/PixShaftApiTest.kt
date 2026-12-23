package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** PixShaft 数据接口的纯规则单测：JSON 解析、字段映射、标签清洗与请求地址。 */
class PixShaftApiTest {

    private val feedJson = """
        {
          "ranking": "conversion-works",
          "items": [
            {
              "rank": 1,
              "work_id": 146430623,
              "type": "illust",
              "title": ":D",
              "url": "https://i.pximg.net/c/600x1200_90_webp/img-master/img/2026/06/25/13/13/28/146430623_p0_master1200.jpg",
              "original_url": "https://i.pximg.net/img-original/img/2026/06/25/13/13/28/146430623_p0.jpg",
              "page_count": 2,
              "width": 2700,
              "height": 5400,
              "artist_id": 56627683,
              "artist_name": "SWKL:D",
              "bookmark_count": 13332,
              "view_count": 45900,
              "is_ai": false,
              "created_at": "2026-06-25T13:13:28+09:00"
            },
            {
              "work_id": 2,
              "type": "manga",
              "title": "",
              "is_ai": true
            }
          ],
          "next_cursor": "1",
          "has_more": true
        }
    """.trimIndent()

    @Test
    fun parsesConversionFeedAndMapsToIllust() {
        val feed = PixShaftParsers.parseFeed(feedJson)
        assertEquals(2, feed.works.size)
        assertEquals("1", feed.nextCursor)
        assertTrue(feed.more)
        assertFalse(feed.generating)

        val first = feed.works[0].toIllust(1)
        assertEquals(1, first.rank)
        assertEquals(146430623L, first.id)
        assertEquals(":D", first.title)
        assertEquals("SWKL:D", first.userName)
        assertEquals(56627683L, first.userId)
        assertEquals(2700, first.width)
        assertEquals(5400, first.height)
        assertEquals(45900, first.viewCount)
        assertEquals(13332, first.bookmarkCount)
        assertEquals(0, first.type)
        assertEquals(2, first.pageCount)
        assertEquals(1, first.aiType)
        assertEquals("2026-06-25T13:13:28+09:00", first.createDate)
        // 中转给的 url 带 /c/600x1200_90_webp 前缀，Illust 的 masterUrl / coverUrl 要能还原成原图路径
        assertEquals(
            "https://i.pximg.net/img-master/img/2026/06/25/13/13/28/146430623_p0_master1200.jpg",
            first.masterUrl,
        )
        assertEquals(
            "https://i.pximg.net/c/540x540_70/img-master/img/2026/06/25/13/13/28/146430623_p0_master1200.jpg",
            first.coverUrl,
        )

        val second = feed.works[1].toIllust(2)
        assertEquals(2, second.rank)
        assertEquals(2L, second.id)
        assertEquals("", second.title)
        assertEquals(1, second.type)
        assertEquals(2, second.aiType)
        assertEquals(1, second.pageCount)
        assertEquals("", second.thumbUrl)
    }

    @Test
    fun missingFieldsFallBackToEmptyValues() {
        val feed = PixShaftParsers.parseFeed("""{"items":[{"work_id":7}]}""")
        val work = feed.works.single().toIllust(1)
        assertEquals(7L, work.id)
        assertEquals(0, work.aiType)
        assertEquals(0, work.type)
        assertEquals(1, work.pageCount)
        assertFalse(feed.more)
    }

    @Test
    fun pendingAndIncompleteMarkGenerating() {
        val feed = PixShaftParsers.parseFeed(
            """{"items":[],"next_cursor":null,"has_more":false,"pending":true,"incomplete":false}""",
        )
        assertTrue(feed.generating)
        assertTrue(feed.works.isEmpty())
        assertFalse(feed.more)
    }

    @Test
    fun malformedJsonDoesNotCrash() {
        val feed = PixShaftParsers.parseFeed("not json")
        assertTrue(feed.works.isEmpty())
        assertFalse(feed.generating)
        val artists = PixShaftParsers.parseArtists("")
        assertTrue(artists.artists.isEmpty())
    }

    @Test
    fun parsesTopicAuthorsWithSampleWorks() {
        val json = """
            {
              "items": [
                {
                  "artist_id": 163536,
                  "artist_name": "Rella",
                  "works": [
                    {"work_id": 122018635, "type": "illust", "title": "17th", "url": "https://i.pximg.net/a.jpg", "width": 1440, "height": 2024},
                    {"work_id": 100191209, "title": "海色"},
                    {"work_id": 3, "title": "三"}
                  ]
                }
              ],
              "next_cursor": null,
              "has_more": false,
              "pending": false,
              "incomplete": true
            }
        """.trimIndent()
        val result = PixShaftParsers.parseArtists(json)
        assertTrue(result.generating)
        val artist = result.artists.single()
        assertEquals(163536L, artist.id)
        assertEquals("Rella", artist.name)
        assertEquals(3, artist.samples.size)
        assertEquals(122018635L, artist.samples[0].toIllust(1).id)
        // 接口不带头像：默认空串走首字兜底；补头像用 copy(avatarUrl = …)
        assertEquals("", artist.avatar)
        assertEquals("https://example.com/a.jpg", artist.copy(avatarUrl = "https://example.com/a.jpg").avatar)
    }

    @Test
    fun tagsParseSplitsStripsHashAndDedupes() {
        assertEquals(listOf("初音ミク", "雪ミク"), PixShaftTags.parse("  #初音ミク  雪ミク "))
        assertEquals(listOf("猫", "女の子"), PixShaftTags.parse("#猫, #女の子，猫"))
        assertTrue(PixShaftTags.parse(" , ，  ").isEmpty())
    }

    @Test
    fun tagsParseCapsCountAndLength() {
        val many = (1..15).joinToString(" ") { "t$it" }
        assertEquals(12, PixShaftTags.parse(many).size)
        val long = "x".repeat(80)
        assertEquals(PixShaftApi.MAX_TAG_LENGTH, PixShaftTags.parse(long).single().length)
    }

    @Test
    fun conversionUrlCarriesScopeLimitAndCursor() {
        val first = PixShaftApi.conversionUrl()
        assertTrue(first.startsWith("https://103.236.70.241:23533/api/pixshaft/v1/rankings/conversion-works?"))
        assertTrue(first.contains("scope=all"))
        assertTrue(first.contains("limit=20"))
        assertFalse(first.contains("cursor="))

        val next = PixShaftApi.conversionUrl(scope = "gem", cursor = "3")
        assertTrue(next.contains("scope=gem"))
        assertTrue(next.contains("cursor=3"))
    }

    @Test
    fun topicAuthorsUrlEncodesTag() {
        val url = PixShaftApi.topicAuthorsUrl("初音ミク")
        assertTrue(url.startsWith("https://103.236.70.241:23533/api/pixshaft/v1/corpus/topic-authors?"))
        assertTrue(url.contains("tag=%E5%88%9D%E9%9F%B3%E3%83%9F%E3%82%AF"))
        assertTrue(url.contains("limit=12"))
    }

    @Test
    fun parsesConsistentArtistRankFeed() {
        val json = """
            {
              "ranking": "consistent-artists",
              "items": [
                {
                  "rank": 1,
                  "artist_id": 67836452,
                  "artist_name": "溺　英恵",
                  "work_count": 26,
                  "p50_bookmarks": 64340,
                  "p25_bookmarks": 53979,
                  "hit_rate": 1,
                  "consistency_score": 0.775813
                }
              ],
              "next_cursor": "1",
              "has_more": true
            }
        """.trimIndent()
        val feed = PixShaftParsers.parseArtistRanks(json)
        val artist = feed.artists.single()
        assertEquals(1, artist.rank)
        assertEquals(67836452L, artist.artistId)
        assertEquals("溺　英恵", artist.artistName)
        assertEquals(26, artist.workCount)
        assertEquals(64340, artist.p50Bookmarks)
        assertEquals(53979, artist.p25Bookmarks)
        assertEquals(1.0, artist.hitRate!!, 0.0001)
        assertEquals("1", feed.nextCursor)
        assertTrue(feed.more)
    }

    @Test
    fun malformedArtistRankJsonDoesNotCrash() {
        val feed = PixShaftParsers.parseArtistRanks("oops")
        assertTrue(feed.artists.isEmpty())
        assertFalse(feed.more)
    }

    @Test
    fun wallpapersUrlCarriesScreenAndCursor() {
        val url = PixShaftApi.wallpapersUrl(screen = "phone")
        assertTrue(url.startsWith("https://103.236.70.241:23533/api/pixshaft/v1/rankings/wallpapers?"))
        assertTrue(url.contains("screen=phone"))
        assertTrue(url.contains("limit=20"))
        assertFalse(url.contains("cursor="))
        assertTrue(PixShaftApi.wallpapersUrl(screen = "desktop", cursor = "2").contains("screen=desktop"))
    }

    @Test
    fun consistentArtistsUrlCarriesSortTypeAndMinWorks() {
        val url = PixShaftApi.consistentArtistsUrl(sort = "hit_rate", type = "novel", minWorks = "30")
        assertTrue(url.startsWith("https://103.236.70.241:23533/api/pixshaft/v1/rankings/consistent-artists?"))
        assertTrue(url.contains("sort=hit_rate"))
        assertTrue(url.contains("type=novel"))
        assertTrue(url.contains("min_works=30"))
        assertTrue(PixShaftApi.consistentArtistsUrl(cursor = "4").contains("cursor=4"))
    }

    @Test
    fun singleAndGalleryUrlsCarryScopeAndTier() {
        val single = PixShaftApi.singleWorksUrl(scope = "recent", cursor = "1")
        assertTrue(single.startsWith("https://103.236.70.241:23533/api/pixshaft/v1/rankings/single-works?"))
        assertTrue(single.contains("scope=recent"))
        assertTrue(single.contains("cursor=1"))

        val gallery = PixShaftApi.galleryWorksUrl(tier = "story")
        assertTrue(gallery.startsWith("https://103.236.70.241:23533/api/pixshaft/v1/rankings/gallery-works?"))
        assertTrue(gallery.contains("tier=story"))
    }
}
