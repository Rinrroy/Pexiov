package com.nexio.pixiv.data

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UgoiraTest {
    @get:Rule val folder = TemporaryFolder()

    private val src = "https://i.pximg.net/img-zip-ugoira/img/2026/01/01/00/00/00/123_ugoira600x600.zip"
    private val frames = """[{"file":"000001.jpg","delay":17},{"file":"000000.jpg","delay":93}]"""
    private val app = """{"ugoira_metadata":{"zip_urls":{"medium":"$src"},"frames":$frames}}"""
    private val web = """{"error":false,"body":{"src":"$src","originalSrc":"${src.replace("600", "1920")}","frames":$frames}}"""

    @Test
    fun parsesBothInterfacesAndPreservesPlaybackOrder() {
        val parsed = UgoiraMetadata.parse(app)
        assertEquals(parsed, UgoiraMetadata.parse(web))
        assertEquals(src, parsed.zip.toString())
        assertEquals(listOf(UgoiraFrame("000001.jpg", 17), UgoiraFrame("000000.jpg", 93)), parsed.frames)
        assertEquals(src, UgoiraMetadata.parse(web.replace("\"src\":\"$src\",", "").replace("1920", "600")).zip.toString())
    }

    @Test
    fun tokenOnlyGoesToAppMetadata() {
        val request = UgoiraRequests.metadata(123, "sample")
        assertEquals("https://app-api.pixiv.net/v1/ugoira/metadata?illust_id=123", request.url.toString())
        assertEquals("Bearer sample", request.header("Authorization"))
        val fallback = UgoiraRequests.metadata(123, null)
        assertEquals("https://www.pixiv.net/ajax/illust/123/ugoira_meta", fallback.url.toString())
        assertNull(fallback.header("Authorization"))
        val zip = UgoiraRequests.archive(UgoiraMetadata.parse(app))
        assertEquals(src, zip.url.toString())
        assertEquals("https://www.pixiv.net/", zip.header("Referer"))
        assertNull(zip.header("Authorization"))
        assertNull(zip.header("Cookie"))
    }

    @Test
    fun rejectsForeignHostsBadPathsAndInvalidFrames() {
        for (origin in listOf(
            "http://i.pximg.net",
            "https://i.pximg.net.evil.example",
            "https://a@i.pximg.net",
            "https://i.pximg.net:8443",
        )) {
            assertThrows(IllegalArgumentException::class.java) {
                UgoiraMetadata.parse(app.replace("https://i.pximg.net", origin))
            }
        }
        for (file in listOf("../a.jpg", "/a.jpg", "..\\\\a.jpg", "a/b.jpg", "x.svg", "a.jpg.exe")) {
            assertThrows(IllegalArgumentException::class.java) { UgoiraMetadata.parse(app.replace("000001.jpg", file)) }
        }
        for (delay in listOf("0", "-1", "3.5", "4294967301")) {
            assertThrows(IllegalArgumentException::class.java) { UgoiraMetadata.parse(app.replace("17", delay)) }
        }
        assertThrows(IllegalArgumentException::class.java) { UgoiraMetadata.parse(web.replace("false", "true")) }
        assertThrows(IllegalArgumentException::class.java) { UgoiraMetadata.parse(app.replace(frames, "[]")) }
        val many = List(2001) { """{"file":"a.jpg","delay":1}""" }.joinToString(",", "[", "]")
        assertThrows(IllegalArgumentException::class.java) { UgoiraMetadata.parse(app.replace(frames, many)) }
    }

    @Test
    fun timelineHandlesBoundariesSkippedFramesAndLongLoops() {
        val timeline = UgoiraTimeline(UgoiraMetadata.parse(app).frames)
        assertEquals(0, timeline.indexAt(0))
        assertEquals(17L, timeline.remainingMs(0))
        assertEquals(1L, timeline.remainingMs(16))
        assertEquals(1, timeline.indexAt(17))
        assertEquals(93L, timeline.remainingMs(17))
        assertEquals(1, timeline.indexAt(109))
        assertEquals(0, timeline.indexAt(110))
        assertEquals(1, timeline.indexAt(110_000_000_050L))
        assertEquals(60L, timeline.remainingMs(110_000_000_050L))
        val single = UgoiraTimeline(listOf(UgoiraFrame("single.png", 50)))
        assertEquals(0, single.indexAt(150))
        assertEquals(50L, single.remainingMs(150))
    }

    @Test
    fun bitmapDimensionsAreCheckedBeforeAllocation() {
        assertEquals(1, ugoiraSampleSize(600, 540))
        assertEquals(2, ugoiraSampleSize(1600, 1600))
        assertEquals(4, ugoiraSampleSize(3201, 1200))
        assertEquals(4, ugoiraSampleSize(4096, 4096))
        assertThrows(IllegalArgumentException::class.java) { ugoiraSampleSize(0, 900) }
        assertThrows(IllegalArgumentException::class.java) { ugoiraSampleSize(8192, 8192) }
        assertThrows(IllegalArgumentException::class.java) { ugoiraSampleSize(Int.MAX_VALUE, Int.MAX_VALUE) }
    }

    @Test
    fun actualNetworkBytesAreLimitedEvenWhenLengthIsUnknown() {
        val bytes = byteArrayOf(1, 2, 3, 4)
        assertArrayEquals(bytes, UgoiraLimitedInput(bytes.inputStream(), 4).readBytes())
        assertThrows(IllegalArgumentException::class.java) { UgoiraLimitedInput(bytes.inputStream(), 3).readBytes() }
        val single = UgoiraLimitedInput(bytes.inputStream(), 1)
        assertEquals(1, single.read())
        assertThrows(IllegalArgumentException::class.java) { single.read() }
    }

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { output ->
            for ((name, data) in entries) {
                output.putNextEntry(ZipEntry(name))
                output.write(data)
                output.closeEntry()
            }
        }
        return bytes.toByteArray()
    }

    private fun UgoiraArchive.read(name: String) = read(name) { bytes, length -> bytes.copyOf(length) }

    @Test
    fun cyclicPlaybackKeepsHitsWhenOneLoopExceedsBudget() {
        val cache = UgoiraFrameCache<Int>(48) { it }
        var misses = 0
        repeat(3) {
            repeat(12) { index ->
                val name = "$index.jpg"
                if (cache.get(name) == null) {
                    cache.put(name, 6)
                    misses++
                }
            }
        }
        assertEquals(12 + 4 + 4, misses)
        cache.clear()
        assertNull(cache.get("0.jpg"))
        cache.put("too large", 49)
        assertNull(cache.get("too large"))
        cache.put("first", 24)
        cache.put("first", 24)
        cache.put("second", 24)
        assertEquals(24, cache.get("second"))
    }

    @Test
    fun borrowingBuffersKeepsOverlappingReadsIndependentAndLimitsShorterFrames() = runBlocking {
        UgoiraArchive.use(folder.root) { file ->
            val archive = UgoiraArchive.unpack(zip(first, second).inputStream(), UgoiraMetadata.parse(app), file)
            archive.read(first.first) { bytes, length ->
                assertArrayEquals(second.second, archive.read(second.first))
                assertArrayEquals(first.second, bytes.copyOf(length))
            }
            assertThrows(IllegalStateException::class.java) {
                archive.read(first.first) { _, _ -> error("停止") }
            }
            assertArrayEquals(second.second, archive.read(second.first))
        }
    }

    private val first = "000000.jpg" to byteArrayOf(1, 2, 3)
    private val second = "000001.jpg" to byteArrayOf(4, 5)

    @Test
    fun archiveIsAnonymousAndReadsByName() = runBlocking {
        val metadata = UgoiraMetadata.parse(app)
        UgoiraArchive.use(folder.root) { file ->
            assertTrue(folder.root.listFiles()!!.isEmpty())
            val archive = UgoiraArchive.unpack(zip(first, second).inputStream(), metadata, file)
            assertArrayEquals(second.second, archive.read(metadata.frames.first().file))
            assertArrayEquals(first.second, archive.read(metadata.frames.last().file))
            assertArrayEquals(second.second, archive.read(second.first))
        }
        assertTrue(folder.root.listFiles()!!.isEmpty())
    }

    @Test
    fun readsAcrossChunksAndReleasesArchiveWhenPlaybackFails() {
        val large = ByteArray(96 * 1024 + 7) { (it * 37).toByte() }
        val data = zip(first.first to large, second)
        val stopped = IllegalStateException("播放中断")
        val failure = assertThrows(IllegalStateException::class.java) {
            runBlocking {
                UgoiraArchive.use(folder.root) { file ->
                    val archive = UgoiraArchive.unpack(data.inputStream(), UgoiraMetadata.parse(app), file)
                    assertTrue(folder.root.listFiles()!!.isEmpty())
                    assertArrayEquals(second.second, archive.read(second.first))
                    assertArrayEquals(large, archive.read(first.first))
                    assertArrayEquals(second.second, archive.read(second.first))
                    throw stopped
                }
            }
        }
        assertEquals(stopped, failure)
        assertTrue(folder.root.listFiles()!!.isEmpty())
    }

    @Test
    fun rejectsUnexpectedMissingAndEmptyEntriesAndClosesFileOnError() {
        for (bytes in listOf(
            zip(first),
            zip(first, second, "../escape.jpg" to byteArrayOf(1)),
            zip(first, second.first to byteArrayOf()),
        )) {
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking {
                    UgoiraArchive.use(folder.root) { file ->
                        UgoiraArchive.unpack(bytes.inputStream(), UgoiraMetadata.parse(app), file)
                    }
                }
            }
            assertFalse(folder.root.resolve("escape.jpg").exists())
            assertTrue(folder.root.listFiles()!!.isEmpty())
        }
    }

    @Test
    fun enforcesPerFrameAndTotalLimitsOnStreamedDeflateEntries() {
        val archive = zip(first, second)
        for ((frameLimit, totalLimit) in listOf(2 to 10L, 3 to 4L)) {
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking {
                    UgoiraArchive.use(folder.root) { file ->
                        UgoiraArchive.unpack(archive.inputStream(), UgoiraMetadata.parse(app), file, frameLimit, totalLimit)
                    }
                }
            }
            assertTrue(folder.root.listFiles()!!.isEmpty())
        }
    }
}
