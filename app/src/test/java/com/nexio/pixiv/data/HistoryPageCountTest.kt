package com.nexio.pixiv.data

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryPageCountTest {
    private fun artwork(
        id: String = "100",
        pageCount: Int = 1,
        ts: Long = 10L,
        progress: NovelProgress? = null,
    ) = HistoryEntry(
        id = id,
        kind = HistoryKind.Artwork,
        title = "多页作品",
        cover = "封面",
        ts = ts,
        progress = progress,
        authorId = 42L,
        tags = listOf("漫画"),
        pageCount = pageCount,
    )

    private fun encodeRow(entry: HistoryEntry): JsonObject =
        JsonParser.parseString(HistoryRecords.encode(listOf(entry))).asJsonArray[0].asJsonObject

    private fun roundTrip(entry: HistoryEntry): HistoryEntry =
        HistoryRecords.decode(HistoryRecords.encode(listOf(entry))).single()

    private fun decodeArtworkWithPages(pagesJson: String): HistoryEntry =
        HistoryRecords.decode("""[{"id":"100","kind":"Artwork","title":"作品","ts":7,"pages":$pagesJson}]""").single()

    @Test
    fun artworkMultiPageSurvivesEncodeAndDecode() {
        val entry = artwork(pageCount = 12)
        val row = encodeRow(entry)
        assertEquals(12, row.get("pages").asInt)
        assertEquals(entry, roundTrip(entry))
        assertEquals(12, roundTrip(entry).pageCount)
    }

    @Test
    fun legacyArtworkWithoutPagesDefaultsToSinglePage() {
        val raw = """[{"id":"100","kind":"Artwork","title":"旧作","cover":"图","ts":7,"author":42,"tags":["旧"]}]"""
        val row = HistoryRecords.decode(raw).single()
        assertEquals("100", row.id)
        assertEquals("旧作", row.title)
        assertEquals(HistoryKind.Artwork, row.kind)
        assertEquals(1, row.pageCount)
        // 缺省单页不再写入 pages，旧格式保持原样。
        assertFalse(encodeRow(row).has("pages"))
        // 末尾新增的 pageCount 带默认值，旧的五参数构造调用不受影响。
        assertEquals(1, HistoryEntry("100", HistoryKind.Artwork, "旧作", "图", 7L).pageCount)
    }

    @Test
    fun singlePageAndNonPositiveCountsFallBackToSinglePage() {
        for (raw in listOf(1, 0, -1, -999, Int.MIN_VALUE)) {
            val entry = artwork(pageCount = raw)
            assertFalse("pageCount=$raw 不应落盘 pages", encodeRow(entry).has("pages"))
            val restored = roundTrip(entry)
            assertEquals("pageCount=$raw 应回退到单页", 1, restored.pageCount)
            assertEquals(entry.id, restored.id)
            assertEquals(entry.title, restored.title)
        }
    }

    @Test
    fun invalidPersistedPagesFallBackToSinglePageWithoutDroppingHistory() {
        val invalid = listOf("\"abc\"", "\"\"", "null", "true", "{}", "[]", "0", "-3")
        for (pages in invalid) {
            val row = decodeArtworkWithPages(pages)
            assertEquals("pages=$pages 不应丢掉整条历史", "100", row.id)
            assertEquals("pages=$pages 应回退到单页", 1, row.pageCount)
        }
        // 超大值收口到安全范围，不出现负数或溢出成巨大角标。
        val huge = decodeArtworkWithPages("999999999999999999999")
        assertTrue(huge.pageCount in 1..9999)
        assertEquals(9999, roundTrip(artwork(pageCount = 50_000)).pageCount)
    }

    @Test
    fun onlyArtworkKindKeepsPageCount() {
        for (kind in HistoryKind.entries) {
            val entry = HistoryEntry(
                id = "23",
                kind = kind,
                title = "标题",
                cover = "封面",
                ts = 7L,
                pageCount = 9,
            )
            val row = encodeRow(entry)
            if (kind == HistoryKind.Artwork) {
                assertEquals("多页插画应持久化 pages", 9, row.get("pages").asInt)
            } else {
                assertFalse("kind=$kind 不应持久化 pages", row.has("pages"))
            }
        }
        for (kind in listOf(HistoryKind.User, HistoryKind.Novel)) {
            val legacy = """[{"id":"23","kind":"${kind.name}","title":"标题","ts":7,"pages":9}]"""
            val row = HistoryRecords.decode(legacy).single()
            assertEquals("kind=$kind 即使数据里带 pages 也按单页", 1, row.pageCount)
        }
        val user = HistoryEntry("45", HistoryKind.User, "作者", "头像", 8L, pageCount = 9)
        assertEquals(1, roundTrip(user).pageCount)
    }

    @Test
    fun novelProgressRoundTripDoesNotRegress() {
        val lines = listOf("第一段", "第二段", "第三段")
        val anchor = requireNotNull(NovelProgress.capture(lines, 1, 25, 100))
        val novel = HistoryEntry(
            "23",
            HistoryKind.Novel,
            "海边",
            "封面",
            10L,
            authorId = 45L,
            tags = listOf("海", "山"),
        )
        assertEquals(1, novel.pageCount)
        assertFalse(encodeRow(novel).has("pages"))
        assertNull(HistoryRecords.decode("""[{"id":"23","kind":"novel","ts":10,"pages":9}]""").single().progress)

        val saved = HistoryRecords.save(listOf(novel), novel, anchor)
        assertEquals(anchor, saved.single().progress)
        assertEquals(1, saved.single().pageCount)
        assertFalse(encodeRow(saved.single()).has("pages"))

        val restored = HistoryRecords.decode(HistoryRecords.encode(saved)).single()
        assertEquals(saved.single(), restored)
        assertEquals(anchor, restored.progress)
        assertEquals(1, restored.pageCount)
        assertEquals("海边", requireNotNull(restored.novelPreview()).title)

        // 损坏的 position 不应因新增 pages 字段而连带丢整条记录或页数默认值。
        val corrupt = HistoryRecords.decode(
            """[{"id":"23","kind":"novel","ts":10,"position":{"paragraph":"bad"},"pages":9}]""",
        ).single()
        assertEquals("23", corrupt.id)
        assertNull(corrupt.progress)
        assertEquals(1, corrupt.pageCount)
    }

    @Test
    fun openedKeepsProgressAndNewestKnownArtworkPageCount() {
        val anchor = requireNotNull(NovelProgress.capture(listOf("一", "二"), 0, 0, 10))
        val old = artwork(pageCount = 5, ts = 1, progress = anchor)

        // 旧记录已有多页数，本次用缺省 1 重开时保留旧值，同时更新标题/时间并沿用旧进度。
        val reopenDefault = HistoryRecords.opened(listOf(old), artwork(pageCount = 1, ts = 20).copy(title = "新标题"))
        assertEquals(1, reopenDefault.size)
        assertEquals("新标题", reopenDefault.single().title)
        assertEquals(20L, reopenDefault.single().ts)
        assertEquals(5, reopenDefault.single().pageCount)
        assertEquals(anchor, reopenDefault.single().progress)

        // 旧数据缺省 1，新详情补齐多页时更新。
        assertEquals(8, HistoryRecords.opened(listOf(artwork(pageCount = 1, ts = 1)), artwork(pageCount = 8, ts = 20)).single().pageCount)
        // 页数不会变小：3P 作品重开时传入更小值仍保留 8。
        assertEquals(8, HistoryRecords.opened(listOf(artwork(pageCount = 8, ts = 1)), artwork(pageCount = 3, ts = 20)).single().pageCount)
        // 非法页数按安全值参与合并。
        assertEquals(1, HistoryRecords.opened(emptyList(), artwork(pageCount = -4, ts = 20)).single().pageCount)
        assertEquals(6, HistoryRecords.opened(listOf(artwork(pageCount = 6, ts = 1)), artwork(pageCount = 0, ts = 20)).single().pageCount)

        // 不同作品/类型互不串页数，新记录排最前。
        val other = artwork(id = "101", pageCount = 1, ts = 2)
        val opened = HistoryRecords.opened(
            listOf(artwork(id = "100", pageCount = 5, ts = 1), other),
            artwork(id = "101", pageCount = 2, ts = 30),
        )
        assertEquals(listOf("101", "100"), opened.map { it.id })
        assertEquals(listOf(2, 5), opened.map { it.pageCount })

        // 非插画 kind 合并后仍是 1；且不改变 NovelProgress.save 的行为。
        val novel = HistoryEntry("23", HistoryKind.Novel, "海边", "封面", 10L, pageCount = 9)
        val openedNovel = HistoryRecords.opened(listOf(novel), novel.copy(title = "新版", ts = 20))
        assertEquals(1, openedNovel.single().pageCount)
        val saved = HistoryRecords.save(openedNovel, openedNovel.single(), anchor)
        assertEquals(anchor, saved.single().progress)
        assertEquals(1, saved.single().pageCount)
    }

    @Test
    fun mixedHistoryRoundTripKeepsPerEntryPageCount() {
        val entries = listOf(
            artwork(id = "100", pageCount = 6, ts = 30),
            artwork(id = "102", pageCount = 1, ts = 25),
            HistoryEntry("23", HistoryKind.Novel, "小说", "封面", 20L),
            HistoryEntry("45", HistoryKind.User, "作者", "头像", 15L),
            artwork(id = "101", pageCount = 2, ts = 10),
        )
        val restored = HistoryRecords.decode(HistoryRecords.encode(entries)).associateBy { it.kind to it.id }
        assertEquals(5, restored.size)
        assertEquals(6, restored.getValue(HistoryKind.Artwork to "100").pageCount)
        assertEquals(1, restored.getValue(HistoryKind.Artwork to "102").pageCount)
        assertEquals(1, restored.getValue(HistoryKind.Novel to "23").pageCount)
        assertEquals(1, restored.getValue(HistoryKind.User to "45").pageCount)
        assertEquals(2, restored.getValue(HistoryKind.Artwork to "101").pageCount)
    }
}
