package com.nexio.pixiv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeTabTest {
    @Test
    fun allNavigationTargetsRoundTripById() {
        assertEquals(listOf("recommend", "ranking", "feed", "profile"), HomeTab.entries.map { it.id })
        HomeTab.entries.forEach { assertEquals(it, HomeTab.fromId(it.id)) }
        assertEquals(HomeTab.PROFILE, HomeTab.fromId("favorites"))
        assertEquals(HomeTab.RECOMMEND, HomeTab.fromId(null))
        assertEquals(HomeTab.RECOMMEND, HomeTab.fromId("removed"))
    }

    @Test
    fun firstRunSurvivesLanguageChangesAndRestarts() {
        assertEquals(GuideState.PENDING, GuideState.resolve(null, false))
        assertEquals(GuideState.PENDING, GuideState.resolve("PENDING", true))
        assertEquals(GuideState.PENDING, GuideState.resolve("unknown", true))
        assertEquals(GuideState.COMPLETE, GuideState.resolve("COMPLETE", false))
    }

    @Test
    fun existingProfilesDoNotAcquireConsentByUpgrading() {
        assertEquals(GuideState.EXISTING, GuideState.resolve(null, true))
        assertEquals(GuideState.EXISTING, GuideState.resolve("EXISTING", false))
    }

    @Test
    fun upgradingToCurrentGuideVersionRequiresOnboardingAgain() {
        val current = GuideState.CURRENT_GUIDE_VERSION
        assertEquals(GuideState.PENDING, GuideState.forLaunch("COMPLETE", 0, 20, 20, 30, true))
        assertEquals(GuideState.PENDING, GuideState.forLaunch("EXISTING", 0, 20, 20, 30, true))
        assertEquals(GuideState.PENDING, GuideState.forLaunch(null, 0, 20, 20, 30, true))
        assertEquals(GuideState.COMPLETE, GuideState.forLaunch("COMPLETE", current, 20, 20, 30, true))
        assertEquals(GuideState.EXISTING, GuideState.forLaunch("EXISTING", current, 20, 20, 30, true))
        assertEquals(GuideState.PENDING, GuideState.forLaunch("PENDING", current, 20, 20, 30, true))
        assertEquals(GuideState.PENDING, GuideState.forLaunch(null, current, 0, 20, 20, true))
    }

    @Test
    fun freshInstallDoesNotInheritRestoredConsentOrSkipAfterSetup() {
        assertEquals(GuideState.PENDING, GuideState.forInstall(null, 0, 20, 20, true))
        assertEquals(GuideState.PENDING, GuideState.forInstall("COMPLETE", 5, 20, 20, true))
        assertEquals(GuideState.PENDING, GuideState.forInstall("COMPLETE", 0, 20, 20, true))
        assertEquals(GuideState.COMPLETE, GuideState.forInstall("COMPLETE", 20, 20, 20, true))
        assertEquals(GuideState.PENDING, GuideState.forInstall("PENDING", 20, 20, 30, true))
        assertEquals(GuideState.EXISTING, GuideState.forInstall(null, 0, 20, 30, true))
        assertEquals(GuideState.COMPLETE, GuideState.forInstall("COMPLETE", 0, 20, 30, true))
    }
}
