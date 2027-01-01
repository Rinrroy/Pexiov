package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class R18RecommendTest {
    @Test
    fun top_illust_merges_recommend_and_tag_recommend_in_order() {
        val body = """
            {"error":false,"body":{"page":{
              "recommend":{"ids":["101","102"],"details":{}},
              "recommendByTag":[{"tag":"オリジナル","ids":["102","103"],"details":{}}]
            },"thumbnails":{"illust":[
              {"id":"101","title":"a","illustType":0,"xRestrict":1,"url":"https://i/101.jpg","tags":["tag1"],
               "userId":"11","userName":"ua","width":100,"height":200,"pageCount":2,"createDate":"2026-01-01T00:00:00+09:00","aiType":1},
              {"id":"102","title":"b","illustType":1,"xRestrict":1,"url":"https://i/102.jpg","tags":[],
               "userId":"12","userName":"ub","width":300,"height":400,"pageCount":1,"createDate":"","aiType":1},
              {"id":"103","title":"c","illustType":0,"xRestrict":1,"url":"https://i/103.jpg","tags":[],
               "userId":"13","userName":"uc","width":1,"height":1,"pageCount":1,"createDate":"","aiType":1}
            ]}}}
        """.trimIndent()
        val out = R18Recommend.parseTopIllust(body)
        assertEquals(listOf(101L, 102L, 103L), out.map { it.id })
        val first = out.first()
        assertEquals("a", first.title)
        assertEquals(11L, first.userId)
        assertEquals(listOf("tag1"), first.tags)
        assertEquals(2, first.pageCount)
        assertEquals("https://i/101.jpg", first.thumbUrl)
        assertEquals(1, first.xRestrict)
        assertEquals(1, out[1].type)
    }

    @Test
    fun top_illust_falls_back_to_ranking_when_recommend_is_empty() {
        val body = """
            {"error":false,"body":{"page":{
              "recommend":{"ids":[],"details":[]},
              "recommendByTag":[],
              "ranking":{"date":"20261230","items":[{"rank":"1","id":"201"},{"rank":"2","id":"202"},{"rank":"3","id":"203"}]}
            },"thumbnails":{"illust":[
              {"id":"201","title":"r1","illustType":0,"xRestrict":1,"url":"https://i/201.jpg","tags":["R-18"],
               "userId":"11","userName":"ua","width":100,"height":200,"pageCount":1,"createDate":"","aiType":1},
              {"id":"202","title":"r2","illustType":1,"xRestrict":1,"url":"https://i/202.jpg","tags":[],
               "userId":"12","userName":"ub","width":300,"height":400,"pageCount":1,"createDate":"","aiType":1}
            ]}}}
        """.trimIndent()
        val out = R18Recommend.parseTopIllust(body)
        assertEquals(listOf(201L, 202L), out.map { it.id })
        assertEquals(1, out.first().xRestrict)
        assertEquals(1, out.first().rank)
    }

    @Test
    fun top_illust_keeps_recommend_only_and_leaves_ranking_out_when_recommend_exists() {
        val body = """
            {"error":false,"body":{"page":{
              "recommend":{"ids":["101"],"details":{}},
              "recommendByTag":[{"tag":"tag","ids":["101","102"],"details":{}}],
              "ranking":{"items":[{"rank":"1","id":"102"},{"rank":"2","id":"103"}]}
            },"thumbnails":{"illust":[
              {"id":"101","title":"a","illustType":0,"xRestrict":1,"url":"u1","tags":[],"userId":"1","userName":"n","width":1,"height":1,"pageCount":1,"createDate":"","aiType":1},
              {"id":"102","title":"b","illustType":0,"xRestrict":1,"url":"u2","tags":[],"userId":"1","userName":"n","width":1,"height":1,"pageCount":1,"createDate":"","aiType":1},
              {"id":"103","title":"c","illustType":1,"xRestrict":1,"url":"u3","tags":[],"userId":"1","userName":"n","width":1,"height":1,"pageCount":1,"createDate":"","aiType":1}
            ]}}}
        """.trimIndent()
        // 推荐区有内容时只保留「为你推荐 + 按标签推荐」，排行条目（103）不混进来
        assertEquals(listOf(101L, 102L), R18Recommend.parseTopIllust(body).map { it.id })
    }

    @Test
    fun top_manga_uses_ranking_ids() {
        val body = """
            {"error":false,"body":{"page":{"recommend":{"ids":[]},
              "ranking":{"date":"20261230","items":[{"rank":"1","id":"201"},{"rank":"2","id":"202"}]}},
              "thumbnails":{"illust":[
                {"id":"202","title":"m2","illustType":1,"xRestrict":1,"url":"u2","tags":[],"userId":"1","userName":"n","width":1,"height":1,"pageCount":1,"createDate":"","aiType":1},
                {"id":"201","title":"m1","illustType":1,"xRestrict":1,"url":"u1","tags":[],"userId":"1","userName":"n","width":1,"height":1,"pageCount":1,"createDate":"","aiType":1}
              ]}}}
        """.trimIndent()
        assertEquals(listOf(201L, 202L), R18Recommend.parseTopManga(body).map { it.id })
    }

    @Test
    fun top_novel_uses_ranking_and_gender_ranking_ids() {
        val body = """
            {"error":false,"body":{"page":{
              "recommend":{"ids":["999"]},
              "ranking":{"items":[{"rank":"1","id":"301"}]},
              "genderRanking":{"male":{"items":[{"rank":"1","id":"302"}]},"female":{"items":[{"rank":"1","id":"301"}]}}
            },
              "thumbnails":{"novel":[
                {"id":"301","title":"n1","xRestrict":1,"url":"https://i/n1.jpg","tags":["x"],"userId":"7","userName":"u",
                 "textCount":1234,"bookmarkCount":56,"readingTime":120,"description":"a<br />b","createDate":"2026-01-02","aiType":1},
                {"id":"302","title":"n2","xRestrict":1,"url":"https://i/n2.jpg","tags":[],"userId":"8","userName":"v",
                 "textCount":10,"bookmarkCount":1,"readingTime":30,"description":"","createDate":"","aiType":1},
                {"id":"999","title":"sfw","xRestrict":0,"url":"u","tags":[],"userId":"1","userName":"x",
                 "textCount":1,"bookmarkCount":1,"readingTime":1,"description":"","createDate":"","aiType":1}
              ]}}}
        """.trimIndent()
        val out = R18Recommend.parseTopNovel(body)
        assertEquals(listOf(301L, 302L), out.map { it.id })
        assertEquals("ab", out.first().description)
        assertEquals(1, out.first().xRestrict)
        assertEquals(1234, out.first().textCount)
        assertEquals(56, out.first().bookmarkCount)
        assertEquals(120, out.first().readingTime)
    }

    @Test
    fun error_payload_returns_empty() {
        assertTrue(R18Recommend.parseTopIllust("""{"error":true,"message":"x"}""").isEmpty())
        assertTrue(R18Recommend.parseTopNovel("not json").isEmpty())
    }
}
