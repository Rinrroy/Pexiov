package com.nexio.pixiv.data

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [CollectionApi.parseCollectionWorks] 的纯 JVM 单测：只给已渲染瓦片补页数，不扩大可见范围。 */
class CollectionPageCountTest {
    private fun workTile(kind: String, id: String) = JsonObject().apply {
        addProperty("id", "tile-$kind-$id")
        addProperty("type", "Work")
        addProperty("workType", kind)
        addProperty("workId", id)
        addProperty("status", "Active")
    }

    private fun textTile() = JsonObject().apply {
        addProperty("id", "tile-text")
        addProperty("type", "Text")
        addProperty("text", "分隔文字")
    }

    /** 真实结构：thumbnail 下有 illust / novel 两个按作品 id 分桶的对象。 */
    private fun thumbnails() = JsonObject().apply {
        add("illust", JsonObject())
        add("novel", JsonObject())
    }

    private fun JsonObject.illust(
        id: String,
        pageCount: Any? = null,
        title: String = "作品$id",
        userName: String = "画师$id",
        url: String = "https://img.test/$id.jpg",
    ) {
        val entry = JsonObject().apply {
            addProperty("title", title)
            addProperty("userName", userName)
            addProperty("url", url)
            when (pageCount) {
                is Number -> addProperty("pageCount", pageCount)
                is String -> addProperty("pageCount", pageCount)
            }
        }
        getAsJsonObject("illust").add(id, entry)
    }

    private fun JsonObject.novel(id: String, title: String = "小说$id") {
        val entry = JsonObject().apply {
            addProperty("title", title)
            addProperty("userName", "作者")
            addProperty("url", "https://img.test/novel-$id.jpg")
            addProperty("textCount", 6116)
            addProperty("wordCount", 3000)
        }
        getAsJsonObject("novel").add(id, entry)
    }

    /** 拼最小 SSR 页面：__NEXT_DATA__ 的 serverSerializedPreloadedState 是嵌套 JSON 字符串。 */
    private fun page(tiles: List<JsonObject>, thumbnails: JsonObject?, dom: String = ""): String {
        val pageProps = JsonObject().apply {
            add(
                "collection",
                JsonObject().apply {
                    add("tiles", JsonArray().apply { tiles.forEach { add(it) } })
                },
            )
            if (thumbnails != null) {
                addProperty(
                    "serverSerializedPreloadedState",
                    JsonObject().apply { add("thumbnail", thumbnails) }.toString(),
                )
            }
        }
        val nextData = JsonObject().apply {
            add("props", JsonObject().apply { add("pageProps", pageProps) })
        }
        return "<html><body>$dom<script id=\"__NEXT_DATA__\" type=\"application/json\">$nextData</script></body></html>"
    }

    private fun domWork(kind: String, id: String, title: String, user: String, suffix: String): String {
        val image = "https://dom.test/$id.jpg"
        return """<div class="cell"><a data-ga4-entity-id="$kind/$id" href="/$kind/$id">""" +
            """<img src="$image" alt="$title - $user$suffix" /></a></div>"""
    }

    private fun domIllust(id: String, title: String = "标题$id", user: String = "画师$id") =
        domWork("illust", id, title, user, "的插画")

    private fun domNovel(id: String, title: String = "小说$id", user: String = "作者$id") =
        domWork("novel", id, title, user, "的小说")

    @Test
    fun visibleWorksGetSsrPageCountsInDomOrder() {
        val th = thumbnails().apply {
            illust("101", pageCount = 5, title = "长条漫画", userName = "画师甲")
            illust("202", pageCount = 1)
            novel("303", title = "小说标题")
            illust("404", pageCount = 12)
        }
        val dom = domIllust("101") + domIllust("202") + domNovel("303") + domIllust("404")
        val html = page(
            tiles = listOf(
                workTile("illust", "101"),
                textTile(),
                workTile("illust", "202"),
                workTile("novel", "303"),
                workTile("illust", "404"),
            ),
            thumbnails = th,
            dom = dom,
        )
        val works = CollectionApi.parseCollectionWorks(html)
        assertEquals(listOf(101L, 202L, 303L, 404L), works.map { it.id })
        assertEquals(listOf("illust", "illust", "novel", "illust"), works.map { it.kind })
        assertEquals(listOf(5, 1, 1, 12), works.map { it.pageCount })
        assertEquals("标题101", works[0].title)
        assertEquals("画师101", works[0].userName)
        assertEquals("https://dom.test/101.jpg", works[0].imageUrl)
    }

    @Test
    fun ssrOnlyWorkThatIsNotRenderedIsNeverAdded() {
        val th = thumbnails().apply {
            illust("86688261", pageCount = 52)
            illust("999", pageCount = 99)
        }
        val html = page(
            tiles = listOf(workTile("illust", "999"), workTile("illust", "86688261")),
            thumbnails = th,
            dom = domIllust("86688261"),
        )
        val works = CollectionApi.parseCollectionWorks(html)
        assertEquals(listOf(86688261L), works.map { it.id })
        assertEquals(listOf(52), works.map { it.pageCount })
    }

    @Test
    fun novelNeverBorrowsSameIdIllustPageCount() {
        val th = thumbnails().apply {
            illust("500", pageCount = 99)
            novel("500")
        }
        val html = page(listOf(workTile("novel", "500")), th, dom = domNovel("500"))
        val works = CollectionApi.parseCollectionWorks(html)
        assertEquals(1, works.size)
        assertEquals("novel", works[0].kind)
        assertEquals(1, works[0].pageCount)
    }

    @Test
    fun missingOrInvalidPageCountFallsBackToOne() {
        val th = thumbnails().apply {
            illust("1")
            illust("2", pageCount = 0)
            illust("3", pageCount = 4.5)
            illust("4", pageCount = "7")
            illust("5", pageCount = -3)
        }
        val dom = (1..6).joinToString("") { domIllust(it.toString(), "标题$it", "画师$it") }
        val html = page(
            tiles = (1..6).map { workTile("illust", it.toString()) },
            thumbnails = th,
            dom = dom,
        )
        val works = CollectionApi.parseCollectionWorks(html)
        assertEquals(listOf(1, 1, 1, 7, 1, 1), works.map { it.pageCount })
        assertEquals("标题6", works[5].title)
        assertEquals("画师6", works[5].userName)
    }

    @Test
    fun duplicateVisibleIdKeepsFirstDomTileAndItsOrder() {
        val th = thumbnails().apply {
            illust("101", pageCount = 2)
            novel("202")
            illust("303", pageCount = 4)
        }
        val dom = domIllust("101") + domNovel("202") + domIllust("101") + domIllust("303")
        val html = page(
            tiles = listOf(
                workTile("illust", "101"),
                workTile("novel", "202"),
                workTile("illust", "101"),
                workTile("illust", "303"),
            ),
            thumbnails = th,
            dom = dom,
        )
        val works = CollectionApi.parseCollectionWorks(html)
        assertEquals(listOf(101L, 202L, 303L), works.map { it.id })
        assertEquals(listOf(2, 1, 4), works.map { it.pageCount })
    }

    @Test
    fun oldHtmlWithoutSsrCountsAsSinglePage() {
        val html = "<html><body>" +
            domIllust("11", "旧标题A", "画师A") +
            """<div><a data-ga4-entity-id="novel/22" href="/novel/show.php?id=22"></a></div>""" +
            domIllust("33", "旧标题C", "画师C") +
            "</body></html>"
        val works = CollectionApi.parseCollectionWorks(html)
        assertEquals(listOf(11L, 33L), works.map { it.id })
        assertEquals(listOf("illust", "illust"), works.map { it.kind })
        assertEquals(listOf(1, 1), works.map { it.pageCount })
        assertEquals("旧标题A", works[0].title)
        assertEquals("画师A", works[0].userName)
        assertEquals("https://dom.test/33.jpg", works[1].imageUrl)
        assertTrue(works.none { it.kind == "novel" })
    }

    @Test
    fun malformedNextDataFallsBackToHtmlCountsOne() {
        val html = "<html><body>" + domIllust("44", "标题D", "画师D") +
            "<script id=\"__NEXT_DATA__\" type=\"application/json\">{not json</script></body></html>"
        val works = CollectionApi.parseCollectionWorks(html)
        assertEquals(listOf(44L), works.map { it.id })
        assertEquals(1, works[0].pageCount)
    }

    @Test
    fun missingSerializedStateFallsBackToOne() {
        val html = page(
            tiles = listOf(workTile("illust", "66"), workTile("novel", "77")),
            thumbnails = null,
            dom = domIllust("66", "标题F", "画师F"),
        )
        val works = CollectionApi.parseCollectionWorks(html)
        assertEquals(listOf(66L), works.map { it.id })
        assertEquals(1, works[0].pageCount)
        assertEquals("标题F", works[0].title)
    }

    @Test
    fun corruptedSerializedStateFallsBackToOne() {
        val nextData = """{"props":{"pageProps":{"serverSerializedPreloadedState":"{broken"}}}"""
        val html = "<html><body>" + domIllust("77") +
            "<script id=\"__NEXT_DATA__\" type=\"application/json\">$nextData</script></body></html>"
        val works = CollectionApi.parseCollectionWorks(html)
        assertEquals(listOf(77L), works.map { it.id })
        assertEquals(1, works[0].pageCount)
    }

    @Test
    fun collectionWorkKeepsSourceCompatibleDefaultPageCount() {
        val work = CollectionWork(id = 1L, kind = "illust", title = "t", userName = "u", imageUrl = "i")
        assertEquals(1, work.pageCount)
        assertEquals(3, work.copy(pageCount = 3).pageCount)
    }
}
