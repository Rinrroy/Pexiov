package com.nexio.pixiv.data

import com.google.gson.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class NovelProgressTest {
    private val lines = listOf("第一段", "第二段", "第三段")
    private val anchor = requireNotNull(NovelProgress.capture(lines, 1, 25, 100))
    private val entry = HistoryEntry(
        "23",
        HistoryKind.Novel,
        "海边",
        "封面",
        10L,
        authorId = 45L,
        tags = listOf("海", "山"),
    )

    @Test
    fun restoresRelativeOffsetAfterLayoutChanges() {
        val restored = requireNotNull(NovelProgress.decode(anchor.encode()))
        assertEquals(anchor, restored)
        assertEquals(1, restored.resolve(lines))
        assertEquals(50, restored.offsetFor(lines[1], 200))
        assertEquals(0, restored.offsetFor(lines[1], 0))
        assertEquals(0, restored.offsetFor("不同内容", 200))
    }

    @Test
    fun findsOriginalAfterInsertionOrDeletion() {
        assertEquals(2, anchor.resolve(listOf("新序章") + lines))
        assertEquals(0, anchor.resolve(lines.drop(1)))
        assertEquals(0, anchor.resolve(listOf("修订后仅剩一段")))
        assertEquals(1, anchor.resolve(listOf("第一段", "改写", "第三段")))
        assertNull(anchor.resolve(emptyList()))
    }

    @Test
    fun prefersNearestRepeatedParagraph() {
        val old = listOf("一", "二", "三", "四", "重复")
        val progress = requireNotNull(NovelProgress.capture(old, 4, 1, 20))
        assertEquals(4, progress.resolve(old + "重复"))
        assertEquals(5, progress.resolve(listOf("重复") + old))
        assertEquals(3, progress.resolve(listOf("重复", "二", "三", "重复", "五")))
    }

    @Test
    fun rejectsInvalidLayoutAndClampsOffsets() {
        assertNull(NovelProgress.capture(emptyList(), 0, 0, 1))
        assertNull(NovelProgress.capture(lines, -1, 0, 1))
        assertNull(NovelProgress.capture(lines, lines.size, 0, 1))
        assertNull(NovelProgress.capture(lines, 1, 0, 0))
        val above = requireNotNull(NovelProgress.capture(lines, 1, -3, 10))
        val below = requireNotNull(NovelProgress.capture(lines, 1, 200, 10))
        assertEquals(0, above.offsetFor(lines[1], 10))
        assertEquals(9, below.offsetFor(lines[1], 10))
        assertEquals(0, below.offsetFor(lines[1], 1))
    }

    @Test
    fun ignoresCorruptPositionsWithoutLosingHistory() {
        assertNull(NovelProgress.decode(null))
        assertNull(NovelProgress.decode(JsonObject()))
        for ((key, value) in listOf("paragraph" to -1, "count" to 1, "offset" to 100, "height" to 0)) {
            assertNull(NovelProgress.decode(anchor.encode().apply { addProperty(key, value) }))
        }
        val raw = """[{"kind":"novel","id":23,"ts":10,"position":{"paragraph":"bad"}}]"""
        val row = HistoryRecords.decode(raw).single()
        assertEquals("23", row.id)
        assertNull(row.progress)
    }

    @Test
    fun acceptsLegacyHistoryAndSkipsBadRows() {
        val old = """[
            {"id":"23","kind":"Artwork","title":"旧作","cover":"图","ts":7},
            null, {"id":-1,"kind":"Novel","ts":42}, {"kind":"Unknown"},
            {"id":"45","kind":"User","title":"作者","ts":8}
        ]"""
        val rows = HistoryRecords.decode(old)
        assertEquals(listOf(HistoryKind.User, HistoryKind.Artwork), rows.map { it.kind })
        assertEquals("旧作", rows.last().title)
        assertNull(rows.last().novelPreview())
        assertTrue(HistoryRecords.decode("broken").isEmpty())
    }

    @Test
    fun artworkAndNovelDoNotShareProgressOrPreview() {
        val artwork = entry.copy(kind = HistoryKind.Artwork, ts = 8, authorId = 0, tags = emptyList())
        val opened = HistoryRecords.opened(listOf(artwork), entry)
        val saved = HistoryRecords.save(opened, entry, anchor)
        val restored = HistoryRecords.decode(HistoryRecords.encode(saved))
        assertEquals(listOf(entry.copy(progress = anchor), artwork), restored)
        val novel = requireNotNull(restored.first().novelPreview())
        assertEquals(23L, novel.id)
        assertEquals(entry.authorId, novel.userId)
        assertEquals(entry.tags, novel.tags)
        assertTrue(novel.content.isEmpty())
        assertNull(entry.copy(id = "bad").novelPreview())
    }

    @Test
    fun reopeningKeepsPositionAndRejectsLateWrites() {
        val saved = HistoryRecords.save(listOf(entry), entry, anchor)
        val newer = entry.copy(ts = 20, title = "新版")
        val reopened = HistoryRecords.opened(saved, newer)
        assertEquals(newer.copy(progress = anchor), reopened.single())
        assertSame(reopened, HistoryRecords.save(reopened, entry, null))
        assertSame(reopened, HistoryRecords.save(reopened, newer, anchor))
        val restarted = HistoryRecords.save(reopened, newer, null)
        assertEquals(newer, restarted.single())
        assertSame(restarted, HistoryRecords.save(restarted, entry, anchor))
        assertTrue(HistoryRecords.save(emptyList(), newer, anchor).isEmpty())
    }

    @Test
    fun resumingDoesNotReorderHistoryAndEvictionIsBounded() {
        val old = (1..200).map { entry.copy(id = it.toString(), ts = it.toLong()) }.reversed()
        val opened = HistoryRecords.opened(old, entry.copy(id = "201", ts = 201L))
        assertEquals(200, opened.size)
        assertEquals("2", opened.last().id)
        val saved = HistoryRecords.save(opened, opened.last(), anchor)
        assertEquals(opened.map { it.id }, saved.map { it.id })
        assertEquals(anchor, saved.last().progress)
        assertSame(saved, HistoryRecords.save(saved, old.last(), anchor))
    }

    @Test
    fun combinesMatchingSeriesWithoutMixingDifferentOnes() {
        val preview = requireNotNull(entry.novelPreview()).copy(seriesId = 9, seriesTitle = "海岸", seriesOrder = 2)
        val detail = requireNotNull(NovelParsers.parseDetail("""{"body":{"id":23,"content":"正文"}}"""))
        val merged = detail.withPreview(preview)
        assertEquals(SeriesRef(9, "海岸", novel = true), merged.seriesRef)
        assertEquals(2, merged.seriesOrder)
        assertEquals(preview.userId, merged.userId)
        assertEquals(preview.tags, merged.tags)
        assertEquals("正文", merged.content)
        val moved = detail.copy(seriesId = 12).withPreview(preview)
        assertNull(moved.seriesTitle)
        assertNull(moved.seriesOrder)
        assertEquals(SeriesRef(12, "", novel = true), moved.seriesRef)
        assertTrue(runCatching { detail.withPreview(preview.copy(id = 44)) }.isFailure)
    }
}
