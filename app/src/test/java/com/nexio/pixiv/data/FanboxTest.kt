package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** FANBOX 数据层纯逻辑：链接识别、URL 拼接、公开接口 JSON 解析。 */
class FanboxTest {

    @Test
    fun linkParse_recognizesCreatorPostAndOldSubdomain() {
        assertEquals(FanboxLink.Creator("fanbox"), FanboxLink.parse("https://www.fanbox.cc/@fanbox"))
        assertEquals(FanboxLink.Post("artist", "12345"), FanboxLink.parse("https://www.fanbox.cc/@artist/posts/12345"))
        assertEquals(FanboxLink.Creator("someone"), FanboxLink.parse("https://fanbox.cc/@someone/"))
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
    fun urls_buildApiAddressesAndRestrictNextUrl() {
        assertEquals("https://api.fanbox.cc/creator.get?creatorId=fanbox", FanboxUrls.creator("fanbox"))
        assertEquals(
            "https://api.fanbox.cc/post.listCreator?creatorId=abc&limit=20",
            FanboxUrls.posts("abc"),
        )
        assertEquals("https://api.fanbox.cc/post.info?postId=999", FanboxUrls.post("999"))
        assertEquals("https://www.fanbox.cc/posts/999", FanboxUrls.postWebUrl("999"))
        assertEquals("https://www.fanbox.cc/@abc", FanboxUrls.creatorWebUrl("abc"))
        val ok = "https://api.fanbox.cc/post.listCreator?creatorId=abc&maxPublishedDatetime=2024-01-01"
        assertEquals(ok, FanboxUrls.nextPosts(ok))
        assertNull(FanboxUrls.nextPosts("https://evil.example.com/post.listCreator?x=1"))
        assertNull(FanboxUrls.nextPosts(null))
    }

    @Test
    fun parseCreator_readsUserFields() {
        val c = FanboxParsers.parseCreator(
            """{"body":{"creatorId":"fanbox","description":"官方账号","coverImageUrl":"https://x/cover.jpg","user":{"userId":"1","name":"FANBOX","iconUrl":"https://x/icon.jpg"}}}""",
        )
        assertNotNull(c)
        assertEquals("fanbox", c!!.creatorId)
        assertEquals("FANBOX", c.name)
        assertEquals("https://x/icon.jpg", c.iconUrl)
        assertEquals("官方账号", c.description)
        assertNull(FanboxParsers.parseCreator("{}"))
    }

    @Test
    fun parsePostList_supportsItemsObjectAndLegacyArray() {
        val post = """
            {"id":"100","title":"新作","coverImageUrl":"https://x/c.jpg","excerpt":"简介",
             "publishedDatetime":"2026-12-01T10:00:00+09:00","feeRequired":500,"isRestricted":false,
             "tags":["猫","創作"],"type":"text","creatorId":"abc",
             "user":{"name":"作者","iconUrl":"https://x/i.jpg"}}
        """.trimIndent()
        val newer = FanboxParsers.parsePostList(
            """{"body":{"items":[$post],"nextUrl":"https://api.fanbox.cc/post.listCreator?creatorId=abc&maxPublishedDatetime=2026-12-01"}}""",
        )
        assertNotNull(newer)
        assertEquals(1, newer!!.items.size)
        val item = newer.items[0]
        assertEquals("100", item.id)
        assertEquals("abc", item.creatorId)
        assertEquals("新作", item.title)
        assertEquals(500, item.feeRequired)
        assertEquals(listOf("猫", "創作"), item.tags)
        assertEquals("作者", item.authorName)
        assertTrue(newer.nextUrl!!.startsWith("https://api.fanbox.cc/post.listCreator?"))

        val legacy = FanboxParsers.parsePostList("""{"body":[$post]}""")
        assertNotNull(legacy)
        assertEquals(1, legacy!!.items.size)
        assertNull(legacy.nextUrl)

        assertNull(FanboxParsers.parsePostList("{}"))
        assertNull(FanboxParsers.parsePostList("not json"))
    }

    @Test
    fun parsePostDetail_readsBlocksImagesAndFiles() {
        val body = """
            {"body":{"id":"200","title":"限定","coverImageUrl":"https://x/c.jpg",
              "publishedDatetime":"2026-12-02T10:00:00+09:00","updatedDatetime":"2026-12-02T11:00:00+09:00",
              "creatorId":"abc","user":{"name":"作者"},"feeRequired":500,"isRestricted":true,"type":"article",
              "tags":["限定"],"excerpt":"简介",
              "body":{"blocks":[
                {"type":"p","text":"第一段"},
                {"type":"header","text":"小标题"},
                {"type":"image","imageId":"img1"},
                {"type":"file","fileId":"file1"},
                {"type":"url-embed","url":"https://example.com"}
              ],
              "imageMap":{"img1":{"id":"img1","width":1200,"height":800,"originalUrl":"https://downloads.fanbox.cc/img1.jpg"}},
              "fileMap":{"file1":{"id":"file1","name":"特典.zip","size":2048,"url":"https://downloads.fanbox.cc/file1.zip"}}}}}
        """.trimIndent()
        val d = FanboxParsers.parsePostDetail(body)
        assertNotNull(d)
        assertEquals("200", d!!.id)
        assertEquals(500, d.feeRequired)
        assertTrue(d.isRestricted)
        assertEquals(5, d.blocks.size)
        assertEquals("p", d.blocks[0].type)
        assertEquals("第一段", d.blocks[0].text)
        assertEquals("img1", d.blocks[2].imageId)
        assertEquals("https://downloads.fanbox.cc/img1.jpg", d.images["img1"]?.url)
        assertEquals(1200, d.images["img1"]?.width)
        assertEquals("特典.zip", d.files["file1"]?.name)
        assertEquals("https://downloads.fanbox.cc/file1.zip", d.files["file1"]?.url)
        assertNull(FanboxParsers.parsePostDetail("{}"))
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
