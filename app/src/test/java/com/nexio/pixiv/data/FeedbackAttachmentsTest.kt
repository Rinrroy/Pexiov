package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** 反馈附件规则（图片 / 压缩包分类、大小上限、文件名清洗）的纯 JVM 单测。 */
class FeedbackAttachmentsTest : LocalizedTest() {

    @Test
    fun kindOf_detects_images_and_archives() {
        assertEquals("image", FeedbackAttachments.kindOf("image/png", "a.png"))
        assertEquals("image", FeedbackAttachments.kindOf(null, "photo.JPG"))
        assertEquals("image", FeedbackAttachments.kindOf("image/heic", "x"))
        assertEquals("archive", FeedbackAttachments.kindOf("application/zip", "logs.zip"))
        assertEquals("archive", FeedbackAttachments.kindOf(null, "backup.7z"))
        assertEquals("archive", FeedbackAttachments.kindOf("application/octet-stream", "data.RAR"))
        assertEquals("archive", FeedbackAttachments.kindOf(null, "log.tar.gz"))
        assertEquals("file", FeedbackAttachments.kindOf("text/plain", "notes.txt"))
        assertEquals("file", FeedbackAttachments.kindOf("application/pdf", "doc.pdf"))
        assertEquals("file", FeedbackAttachments.kindOf(null, "noext"))
        assertNull(FeedbackAttachments.kindOf(null, ""))
    }

    @Test
    fun maxBytes_differs_by_kind() {
        assertEquals(6 * 1024 * 1024, FeedbackAttachments.maxBytes("image"))
        assertEquals(15 * 1024 * 1024, FeedbackAttachments.maxBytes("archive"))
        assertEquals(15 * 1024 * 1024, FeedbackAttachments.maxBytes("file"))
    }

    @Test
    fun validate_enforces_count_and_total_size() {
        val oneImage = FeedbackDraftAttachment("a.png", "image/png", "image", ByteArray(1024))
        assertNull(FeedbackAttachments.validate(emptyList(), 1, 1024))
        assertNull(FeedbackAttachments.validate(List(4) { oneImage }, 1, 1024))
        assertNotNull(FeedbackAttachments.validate(List(5) { oneImage }, 1, 1024))
        assertNotNull(FeedbackAttachments.validate(emptyList(), 1, FeedbackAttachments.MAX_TOTAL_BYTES + 1L))
        assertNotNull(
            FeedbackAttachments.validate(
                List(2) { FeedbackDraftAttachment("a.zip", "application/zip", "archive", ByteArray(8 * 1024 * 1024)) },
                1,
                5 * 1024 * 1024L,
            ),
        )
    }

    @Test
    fun safeName_keeps_safe_chars_and_trims() {
        assertEquals("截图_一.png", FeedbackAttachments.safeName("截图 一.png"))
        assertEquals("a_b-c.zip", FeedbackAttachments.safeName("  a/b-c.zip  "))
        assertEquals("attachment", FeedbackAttachments.safeName("..."))
        assertEquals(80, FeedbackAttachments.safeName("x".repeat(200)).length)
    }
}
