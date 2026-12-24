package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnouncementsClientTest {

    @Test
    fun parseReadsEnabledRecordsAndSkipsBrokenOnes() {
        val body = """
            {"records":[
              {"id":"AN-1","title":"维护通知","content":"今晚 12 点维护\n预计 30 分钟","updated_at":"2026-12-24T15:00:00Z"},
              {"id":"AN-2","title":"  ","content":"只有正文也行"},
              {"id":"","title":"没有 id","content":"跳过"},
              {"id":"AN-1","title":"重复 id","content":"去重"},
              {"id":"AN-3","title":"","content":""},
              "bad"
            ]}
        """.trimIndent()
        val list = AnnouncementsClient.parse(body)
        assertEquals(2, list.size)
        assertEquals("AN-1", list[0].id)
        assertEquals("维护通知", list[0].title)
        assertTrue(list[0].content.contains("维护"))
        assertEquals("AN-2", list[1].id)
        assertEquals("只有正文也行", list[1].content)
    }

    @Test
    fun parseReturnsEmptyOnBadOrEmptyBody() {
        assertTrue(AnnouncementsClient.parse("").isEmpty())
        assertTrue(AnnouncementsClient.parse("not json").isEmpty())
        assertTrue(AnnouncementsClient.parse("""{"records":[]}""").isEmpty())
        assertTrue(AnnouncementsClient.parse("""{"records":null}""").isEmpty())
    }
}
