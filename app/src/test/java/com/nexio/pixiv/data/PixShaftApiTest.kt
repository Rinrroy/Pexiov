package com.nexio.pixiv.data

import com.google.gson.JsonParser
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
    fun topicUpdatesBodySendsTagsArrayAndLimit() {
        val body = PixShaftApi.topicUpdatesBody(listOf("初音ミク", "雪ミク"))
        val obj = JsonParser.parseString(body).asJsonObject
        val tags = obj.getAsJsonArray("tags").map { it.asString }
        assertEquals(listOf("初音ミク", "雪ミク"), tags)
        assertEquals(PixShaftApi.PAGE_SIZE, obj.get("limit").asInt)
        val many = PixShaftApi.topicUpdatesBody((1..15).map { "t$it" })
        val capped = JsonParser.parseString(many).asJsonObject.getAsJsonArray("tags")
        assertEquals(12, capped.size())
    }
}
