package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [appendCollectionPage] 的纯 JVM 单测：旧列表去重、保留同批顺序与重复项。 */
class CollectionPaginationTest {
    @Test
    fun validEmptyCollectionsDifferFromFailedResponses() {
        assertEquals(emptyList<CollectionItem>(), CollectionApi.parse("""{"body":{"thumbnails":{"collection":[]}}}"""))
        for (invalid in listOf("", "not json", "{}", """{"error":true,"body":{}}""")) {
            assertTrue(runCatching { CollectionApi.parse(invalid) }.isFailure)
        }
    }

    private fun item(id: String) = CollectionItem(
        id = id,
        title = "珍藏册 $id",
        userId = 1L,
        userName = "画师",
        userAvatar = "",
        coverUrl = "",
        tags = emptyList(),
        viewCount = 0,
        xRestrict = 0,
        publishedAt = "",
    )

    @Test
    fun append_filters_only_ids_from_existing_list_and_keeps_order() {
        val existing = listOf(item("a"), item("b"))
        val incoming = listOf(item("b"), item("c"), item("a"), item("c"), item("d"))
        val merged = appendCollectionPage(existing, incoming)
        assertEquals(listOf("a", "b", "c", "c", "d"), merged.map { it.id })
        assertEquals(existing + listOf(incoming[1], incoming[3], incoming[4]), merged)
    }

    @Test
    fun append_keeps_existing_list_when_incoming_is_empty_or_fully_duplicated() {
        val existing = listOf(item("a"))
        assertEquals(existing, appendCollectionPage(existing, emptyList()))
        assertEquals(existing, appendCollectionPage(existing, listOf(item("a"))))
        assertEquals(listOf("c", "c"), appendCollectionPage(emptyList(), listOf(item("c"), item("c"))).map { it.id })
    }
}
