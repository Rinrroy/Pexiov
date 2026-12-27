package com.nexio.pixiv.data

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** FANBOX 数据层纯逻辑：链接识别、URL 拼接、公开接口 JSON 解析。 */
class FanboxTest {

    @Before
    fun useSimplifiedChinese() {
        I18n.applyLocale(Locale.SIMPLIFIED_CHINESE)
    }

    @Test
    fun linkParse_recognizesCreatorPostTagSearchAndOldSubdomain() {
        assertEquals(FanboxLink.Creator("fanbox"), FanboxLink.parse("https://www.fanbox.cc/@fanbox"))
        assertEquals(FanboxLink.Post("artist", "12345"), FanboxLink.parse("https://www.fanbox.cc/@artist/posts/12345"))
        assertEquals(FanboxLink.Creator("someone"), FanboxLink.parse("https://fanbox.cc/@someone/"))
        assertEquals(FanboxLink.Post("", "13142712"), FanboxLink.parse("https://www.fanbox.cc/posts/13142712"))
        assertEquals(FanboxLink.Tag("猫"), FanboxLink.parse("https://www.fanbox.cc/tags/%E7%8C%AB"))
        assertEquals(FanboxLink.Search("猫"), FanboxLink.parse("https://www.fanbox.cc/search?q=%E7%8C%AB"))
        assertEquals(FanboxLink.Creator("old"), FanboxLink.parse("https://old.fanbox.cc/"))
        assertEquals(FanboxLink.Post("old", "77"), FanboxLink.parse("https://old.fanbox.cc/posts/77"))
        assertNull(FanboxLink.parse("https://www.fanbox.cc/"))
        assertNull(FanboxLink.parse("https://www.pixiv.net/artworks/1"))
        assertNull(FanboxLink.parse("javascript:alert(1)"))
        assertNull(FanboxLink.parse(""))
        assertNull(FanboxLink.parse(null))
        assertNull(FanboxLink.parse("https://evil.fanbox.cc.example.com/@a"))
    }

    @Test
    fun urls_buildApiAddressesAndRestrictCursors() {
        assertEquals("https://api.fanbox.cc/creator.get?creatorId=fanbox", FanboxUrls.creator("fanbox"))
        assertEquals(
            "https://api.fanbox.cc/creator.listRecommended?limit=12",
            FanboxUrls.recommendedCreators(12),
        )
        assertEquals("https://api.fanbox.cc/post.getOfficial?limit=5", FanboxUrls.officialPosts(5))
        assertEquals(
            "https://api.fanbox.cc/creator.search?q=%E7%8C%AB&page=2",
            FanboxUrls.searchCreators("猫", 2),
        )
        assertEquals("https://api.fanbox.cc/tag.search?q=%E7%8C%AB", FanboxUrls.searchTags("猫"))
        assertEquals("https://api.fanbox.cc/tag.getFeatured?creatorId=abc", FanboxUrls.featuredTags("abc"))
        assertEquals("https://api.fanbox.cc/plan.listCreator?creatorId=abc", FanboxUrls.plans("abc"))
        assertEquals(
            "https://api.fanbox.cc/post.paginateCreator?creatorId=abc&sort=newest",
            FanboxUrls.creatorPostPages("abc"),
        )
        assertEquals(
            "https://api.fanbox.cc/post.listCreator?creatorId=abc&limit=10&sort=oldest&withPinned=true",
            FanboxUrls.creatorPosts("abc", limit = 10, sort = "oldest", withPinned = true),
        )
        assertEquals("https://api.fanbox.cc/post.listTagged?tag=%E7%8C%AB&limit=20", FanboxUrls.taggedPosts("猫"))
        assertEquals("https://api.fanbox.cc/post.info?postId=999", FanboxUrls.post("999"))
        assertEquals("https://www.fanbox.cc/posts/999", FanboxUrls.postWebUrl("999"))
        assertEquals("https://www.fanbox.cc/@abc", FanboxUrls.creatorWebUrl("abc"))
        assertEquals("https://www.fanbox.cc/tags/%E7%8C%AB", FanboxUrls.tagWebUrl("猫"))
        assertEquals("https://www.fanbox.cc/@abc/plans", FanboxUrls.plansWebUrl("abc"))
        assertEquals("https://www.fanbox.cc/@abc/plans/109474", FanboxUrls.planWebUrl("abc", "109474"))
        // 方案 / 资源链接不能被当成原生 FANBOX 页面（会把自己压回同一个原生页）
        assertNull(FanboxLink.parse("https://www.fanbox.cc/@abc/plans"))
        assertNull(FanboxLink.parse("https://www.fanbox.cc/@abc/plans/109474"))
        assertNull(FanboxLink.parse("https://downloads.fanbox.cc/images/post/1/a.jpeg"))
        assertNull(FanboxLink.parse("https://downloads.fanbox.cc/files/1.zip"))
        val ok = "https://api.fanbox.cc/post.listCreator?creatorId=abc&firstId=1"
        assertEquals(ok, FanboxUrls.nextCreatorPage(ok))
        assertNull(FanboxUrls.nextCreatorPage("https://evil.example.com/post.listCreator?x=1"))
        assertNull(FanboxUrls.nextCreatorPage(null))
        val tagged = "https://api.fanbox.cc/post.listTagged?tag=x&page=2"
        assertEquals(tagged, FanboxUrls.nextTagged(tagged))
        assertNull(FanboxUrls.nextTagged("https://evil.example.com/post.listTagged?x=1"))
    }

    @Test
    fun parseCreator_readsUserFieldsAndCategory() {
        val c = FanboxParsers.parseCreator(
            """
            {"body":{"creatorId":"itsukiyu","description":"官方账号","coverImageUrl":"https://x/cover.jpg",
             "category":"illustrations","hasAdultContent":false,"isStopped":false,
             "profileLinks":["https://twitter.com/itsukiyu"],
             "user":{"userId":"439106","name":"いつきゆう","iconUrl":"https://x/icon.jpg"}}}
            """.trimIndent(),
        )
        assertNotNull(c)
        assertEquals("itsukiyu", c!!.creatorId)
        assertEquals("いつきゆう", c.name)
        assertEquals("https://x/icon.jpg", c.iconUrl)
        assertEquals("官方账号", c.description)
        assertEquals("illustrations", c.category)
        assertEquals(listOf("https://twitter.com/itsukiyu"), c.profileLinks)
        assertNull(FanboxParsers.parseCreator("{}"))
    }

    @Test
    fun parseCreatorSearchAndRecommended_readLists() {
        val creator = """
            {"creatorId":"nekotama09","description":"简介","coverImageUrl":"https://x/c.jpg",
             "hasAdultContent":true,"isStopped":false,
             "user":{"name":"猫玉09","iconUrl":"https://x/i.jpg"}}
        """.trimIndent()
        val search = FanboxParsers.parseCreatorSearch(
            """{"body":{"creators":[$creator],"count":1000,"nextPage":2}}""",
        )
        assertNotNull(search)
        assertEquals(1, search!!.items.size)
        assertEquals("nekotama09", search.items[0].creatorId)
        assertEquals("猫玉09", search.items[0].name)
        assertTrue(search.items[0].hasAdultContent)
        assertEquals(1000, search.count)
        assertEquals(2, search.nextPage)

        val rec = FanboxParsers.parseRecommendedCreators("""{"body":{"creators":[$creator]}}""")
        assertEquals(1, rec.size)
        assertEquals("nekotama09", rec[0].creatorId)
        assertTrue(FanboxParsers.parseRecommendedCreators("{}").isEmpty())
    }

    @Test
    fun parsePostList_supportsPostsItemsAndLegacyArray() {
        val post = """
            {"id":"13142712","title":"新作","feeRequired":500,"publishedDatetime":"2026-12-22T21:01:41+09:00",
             "updatedDatetime":"2026-12-22T21:01:41+09:00","tags":["猫","創作"],"isLiked":false,
             "likeCount":17,"commentCount":2,"isRestricted":false,"creatorId":"itsukiyu",
             "hasAdultContent":false,"cover":{"type":"cover_image","url":"https://x/cover.jpg"},
             "excerpt":"简介","isPinned":true,"user":{"name":"作者","iconUrl":"https://x/i.jpg"}}
        """.trimIndent()
        val creatorList = FanboxParsers.parsePostList("""{"body":{"posts":[$post]}}""")
        assertNotNull(creatorList)
        assertEquals(1, creatorList!!.items.size)
        val item = creatorList.items[0]
        assertEquals("13142712", item.id)
        assertEquals("itsukiyu", item.creatorId)
        assertEquals("新作", item.title)
        assertEquals("https://x/cover.jpg", item.coverImageUrl)
        assertEquals(500, item.feeRequired)
        assertEquals(17, item.likeCount)
        assertEquals(2, item.commentCount)
        assertEquals(listOf("猫", "創作"), item.tags)
        assertEquals("作者", item.authorName)
        assertTrue(item.isPinned)

        val tagged = FanboxParsers.parsePostList(
            """{"body":{"items":[$post],"nextUrl":"https://api.fanbox.cc/post.listTagged?tag=x&page=1","count":2186}}""",
        )
        assertNotNull(tagged)
        assertEquals(2186, tagged!!.count)
        assertTrue(tagged.nextUrl!!.startsWith("https://api.fanbox.cc/post.listTagged?"))

        val legacy = FanboxParsers.parsePostList("""{"body":[$post]}""")
        assertNotNull(legacy)
        assertEquals(1, legacy!!.items.size)
        assertNull(legacy.nextUrl)

        assertNull(FanboxParsers.parsePostList("{}"))
        assertNull(FanboxParsers.parsePostList("not json"))
    }

    @Test
    fun parsePostDetail_readsBodyPostBlocksImagesEmbedsAndNeighbors() {
        val body = """
            {"body":{"post":{"id":"200","title":"限定","coverImageUrl":"https://x/c.jpg",
              "publishedDatetime":"2026-12-02T10:00:00+09:00","updatedDatetime":"2026-12-02T11:00:00+09:00",
              "creatorId":"abc","user":{"name":"作者","iconUrl":"https://x/icon.jpg"},
              "feeRequired":500,"isRestricted":true,"type":"article","likeCount":17,"commentCount":0,
              "tags":["限定"],"excerpt":"简介","isPinned":false,
              "prevPost":{"id":"199","title":"前篇","publishedDatetime":"2026-12-01T10:00:00+09:00"},
              "nextPost":{"id":"201","title":"后篇","publishedDatetime":"2026-12-03T10:00:00+09:00"},
              "body":{"blocks":[
                {"type":"p","text":"第一段"},
                {"type":"header","text":"小标题"},
                {"type":"image","imageId":"img1"},
                {"type":"file","fileId":"file1"},
                {"type":"url_embed","urlEmbedId":"embed1"},
                {"type":"url_embed","urlEmbedId":"embed2"}
              ],
              "imageMap":{"img1":{"id":"img1","width":1200,"height":800,
                "originalUrl":"https://downloads.fanbox.cc/img1.jpg","thumbnailUrl":"https://x/t.jpg"}},
              "fileMap":{"file1":{"id":"file1","name":"特典.zip","size":2048,
                "url":"https://downloads.fanbox.cc/file1.zip"}},
              "urlEmbedMap":{
                "embed1":{"id":"embed1","type":"fanbox.post",
                  "postInfo":{"id":"13103400","title":"引用投稿"}},
                "embed2":{"id":"embed2","type":"html.card",
                  "html":"<div><a href=\"https://example.com/a?x=1&amp;y=2\">card</a></div>"}
              }}}}}
        """.trimIndent()
        val d = FanboxParsers.parsePostDetail(body)
        assertNotNull(d)
        assertEquals("200", d!!.id)
        assertEquals("作者", d.authorName)
        assertEquals("https://x/icon.jpg", d.authorIconUrl)
        assertEquals(500, d.feeRequired)
        assertTrue(d.isRestricted)
        assertEquals(17, d.likeCount)
        assertEquals(6, d.blocks.size)
        assertEquals("p", d.blocks[0].type)
        assertEquals("第一段", d.blocks[0].text)
        assertEquals("img1", d.blocks[2].imageId)
        assertEquals("https://downloads.fanbox.cc/img1.jpg", d.images["img1"]?.url)
        assertEquals(1200, d.images["img1"]?.width)
        assertEquals("特典.zip", d.files["file1"]?.name)
        assertEquals("https://downloads.fanbox.cc/file1.zip", d.files["file1"]?.url)
        assertEquals("embed1", d.blocks[4].urlEmbedId)
        assertEquals("fanbox.post", d.embeds["embed1"]?.type)
        assertEquals("13103400", d.embeds["embed1"]?.postId)
        assertEquals("引用投稿", d.embeds["embed1"]?.postTitle)
        assertEquals("https://example.com/a?x=1&y=2", d.embeds["embed2"]?.url)
        assertEquals("199", d.prevPost?.id)
        assertEquals("后篇", d.nextPost?.title)
        assertNull(FanboxParsers.parsePostDetail("{}"))
    }

    @Test
    fun parsePlansTagsAndPages() {
        val plans = FanboxParsers.parsePlans(
            """
            {"body":{"plans":[{"id":"109474","title":"ねこちゃんプラン","fee":300,
              "description":"说明","coverImageUrl":"https://x/p.jpg"}]}}
            """.trimIndent(),
        )
        assertEquals(1, plans.size)
        assertEquals("ねこちゃんプラン", plans[0].title)
        assertEquals(300, plans[0].fee)

        val tags = FanboxParsers.parseFeaturedTags(
            """{"body":{"featuredTags":[{"tag":"ふーちゃん日記","count":4,"coverImageUrl":"https://x/t.jpg"}]}}""",
        )
        assertEquals(1, tags.size)
        assertEquals("ふーちゃん日記", tags[0].tag)
        assertEquals(4, tags[0].count)

        val counts = FanboxParsers.parseTagCounts(
            """{"body":[{"value":"猫","count":2186},{"value":"猫耳","count":519}]}""",
        )
        assertEquals(2, counts.size)
        assertEquals("猫", counts[0].value)
        assertEquals(2186, counts[0].count)
        assertTrue(FanboxParsers.parseTagCounts("{}").isEmpty())

        val pages = FanboxParsers.parseCreatorPostPages(
            """
            {"body":{"pageUrls":[
              "https://api.fanbox.cc/post.listCreator?creatorId=abc&firstId=1",
              "https://evil.example.com/post.listCreator?creatorId=abc",
              "https://api.fanbox.cc/post.listCreator?creatorId=abc&firstId=2"
            ]}}
            """.trimIndent(),
        )
        assertEquals(2, pages.size)
        assertTrue(pages.all { it.startsWith("https://api.fanbox.cc/post.listCreator?") })
        assertFalse(pages.contains("https://evil.example.com/post.listCreator?creatorId=abc"))
    }

    @Test
    fun creatorsByIds_buildsArrayParamsAndParsesBodyArray() {
        assertEquals(
            "https://api.fanbox.cc/creator.listByIds?creatorUserIds%5B%5D=1&creatorUserIds%5B%5D=2",
            FanboxUrls.creatorsByIds(listOf(1L, 2L)),
        )
        val list = FanboxParsers.parseCreatorsByIds(
            """
            {"body":[{"creatorId":"itsukiyu","user":{"name":"いつきゆう","iconUrl":"https://x/i.jpg"},
              "category":"illustrations","description":"简介"}]}
            """.trimIndent(),
        )
        assertEquals(1, list.size)
        assertEquals("itsukiyu", list[0].creatorId)
        assertEquals("いつきゆう", list[0].name)
        assertEquals("illustrations", list[0].category)
        assertTrue(FanboxParsers.parseCreatorsByIds("{}").isEmpty())
    }

    @Test
    fun errors_mapHttpAndNetworkFailures() {
        assertEquals(
            "FANBOX 拦了这次请求喵（HTTP 403），换个代理节点试试？",
            FanboxErrors.of(IllegalStateException("FANBOX HTTP 403")),
        )
        assertTrue(FanboxErrors.of(IllegalStateException("FANBOX HTTP 503")).contains("HTTP 503"))
        assertEquals(
            "连不上 FANBOX 喵，代理是不是没启动？",
            FanboxErrors.of(java.net.ConnectException("Failed to connect to api.fanbox.cc/1.2.3.4:443")),
        )
        assertEquals("找不到这个 FANBOX 创作者喵", FanboxErrors.of(IllegalStateException("找不到这个 FANBOX 创作者喵")))
        assertTrue(FanboxErrors.of(null).isNotBlank())
    }
}
