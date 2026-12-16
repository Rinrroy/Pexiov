package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** [NovelParsers] 的纯 JVM 单测：字段口径、`<br />` 清洗、正文取 `content`。 */
class NovelTest {

    @Test
    fun parseSearch_reads_list_fields() {
        val body = """
            {"body":{"novel":{"data":[
              {"id":"29900720","title":"可怕的发情期！","userName":"作者","userId":"111",
               "description":"第一行<br />第二行","tags":["纯爱","猫耳"],"textCount":5613,
               "bookmarkCount":7,"url":"https://i.pximg.net/c/600x600/novel-cover-master/a_master1200.jpg",
               "createDate":"2026-12-16T12:40:41+09:00","isOriginal":true}
            ]}}}
        """.trimIndent()
        val items = NovelParsers.parseSearch(body)
        assertEquals(1, items.size)
        val novel = items[0]
        assertEquals(29900720L, novel.id)
        assertEquals("可怕的发情期！", novel.title)
        assertEquals("第一行\n第二行", novel.description)
        assertEquals(listOf("纯爱", "猫耳"), novel.tags)
        assertEquals(5613, novel.textCount)
        assertEquals("5613 字", novel.charLabel)
        assertTrue(novel.isOriginal)
    }

    @Test
    fun parseDetail_reads_content_and_series() {
        val body = """
            {"body":{"id":"29900720","title":"可怕的发情期！","userName":"作者","userId":"111",
              "description":"说明<br />文字","content":"正文第一段\n\n正文第二段",
              "characterCount":5613,"readingTime":841,"bookmarkCount":7,"viewCount":1234,
              "url":"https://i.pximg.net/c/600x600/novel-cover-master/a_master1200.jpg",
              "tags":{"tags":[{"tag":"纯爱"},{"tag":"猫耳"}]},
              "seriesNavData":{"seriesId":16767031,"title":"系列名","order":4}}}
        """.trimIndent()
        val novel = NovelParsers.parseDetail(body)
        requireNotNull(novel)
        assertEquals("正文第一段\n\n正文第二段", novel.content)
        assertEquals(5613, novel.characterCount)
        assertEquals(14, novel.readMinutes)
        assertEquals(listOf("纯爱", "猫耳"), novel.tags)
        assertEquals(16767031L, novel.seriesId)
        assertEquals("系列名", novel.seriesTitle)
        assertEquals(4, novel.seriesOrder)
        assertEquals("说明\n文字", novel.description)
    }

    @Test
    fun parseDetail_returns_null_for_empty_body() {
        assertNull(NovelParsers.parseDetail("{}"))
        assertNull(NovelParsers.parseDetail("not json"))
        assertTrue(NovelParsers.parseSearch("{}").isEmpty())
    }
}
