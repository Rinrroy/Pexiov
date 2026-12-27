package com.nexio.pixiv.ui.components

import com.nexio.pixiv.data.FeedbackKind
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.LocalizedTest
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedbackStageTest : LocalizedTest() {
    @Test
    fun serverStatusesCollapseIntoFiveStages() {
        assertEquals(FeedbackStage.Received, FeedbackStage.of("pending"))
        assertEquals(FeedbackStage.Received, FeedbackStage.of("reviewing"))
        assertEquals(FeedbackStage.Planned, FeedbackStage.of("planned"))
        assertEquals(FeedbackStage.InProgress, FeedbackStage.of("in_progress"))
        assertEquals(FeedbackStage.PendingRelease, FeedbackStage.of("done"))
        assertEquals(FeedbackStage.PendingRelease, FeedbackStage.of("pending_release"))
        assertEquals(FeedbackStage.Released, FeedbackStage.of("released"))
        assertEquals(FeedbackStage.Closed, FeedbackStage.of("rejected"))
        assertEquals(FeedbackStage.Closed, FeedbackStage.of("duplicate"))
        assertEquals(FeedbackStage.Received, FeedbackStage.of("something-new"))
        assertEquals(5, FeedbackStage.steps.size)
    }

    @Test
    fun inProgressWordingDependsOnKind() {
        val previous = I18n.locale
        I18n.applyLocale(Locale.SIMPLIFIED_CHINESE)
        try {
            assertEquals("修复中", feedbackStatusLabel("in_progress", FeedbackKind.Bug))
            assertEquals("开发中", feedbackStatusLabel("in_progress", FeedbackKind.Feature))
            assertEquals("开发完成待发版", feedbackStatusLabel("pending_release", FeedbackKind.Feature))
            assertEquals("待处理", feedbackStatusLabel("pending", FeedbackKind.Bug))
            assertEquals("已发版", feedbackStatusLabel("released", FeedbackKind.Bug))
        } finally {
            I18n.applyLocale(previous)
        }
    }
}
