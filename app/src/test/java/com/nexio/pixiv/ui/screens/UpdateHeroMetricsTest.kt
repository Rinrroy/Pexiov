package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.ui.data.changelogData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 更新页版本号与翻转进度纯函数的回归单测。 */
class UpdateHeroMetricsTest {

    @Test
    fun versionCoreStripsPrefixAndBuildSuffix() {
        assertEquals("1.6.116", versionCore("v1.6.116"))
        assertEquals("1.6.116", versionCore("1.6.116-beta+42"))
        assertNull(versionCore("nightly"))
        assertNull(versionCore(""))
    }

    @Test
    fun displayVersionAddsPrefixOnlyForDigits() {
        assertEquals("v1.6.116", displayVersion("1.6.116"))
        assertEquals("v1.6.116", displayVersion("1.6.116T12:00:00"))
        assertEquals("nightly", displayVersion("nightly"))
        assertEquals("1.6.116", heroVersionText("v1.6.116"))
    }

    @Test
    fun growProgressClampsAndSmooths() {
        assertEquals(0f, heroGrowProgress(0f), 0.0001f)
        assertEquals(0f, heroGrowProgress(HeroGrowStart), 0.0001f)
        assertEquals(1f, heroGrowProgress(HeroGrowEnd), 0.0001f)
        assertEquals(1f, heroGrowProgress(1f), 0.0001f)
    }

    @Test
    fun uncheckedAndFailedNeverLookUpToDate() {
        assertEquals(UpdateStatus.Unchecked, updateStatus(false, false, false, false))
        assertEquals(UpdateStatus.Failed, updateStatus(false, false, true, true))
        assertEquals(UpdateStatus.Current, updateStatus(false, false, false, true))
        assertEquals(UpdateStatus.Available, updateStatus(false, true, true, false))
        assertEquals(UpdateStatus.Checking, updateStatus(true, true, false, true))
    }

    @Test
    fun releaseNotesNeverFallBackToAnotherVersion() {
        assertNull(changelogFor("v999999.0.0"))
        assertNull(changelogFor("nightly"))
        val latest = changelogData.first()
        assertEquals(latest, changelogFor("${versionCore(latest.version)}+123"))
    }
}
