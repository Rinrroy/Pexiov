package com.nexio.pixiv.data

import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleasePageTest {
    private val digest = "2ed18d127ebb8e9bd9f13efccf460e9eeb53b540fa006cde759860b9e14e6c99"
    private val page = """<div data-test-selector="body-content" class="markdown-body"><h2>更新说明</h2>
        <p>新功能 &amp; 修复</p><p><code>Pexiov-1.6.84.apk</code> · versionCode <code>254</code> · 4,117,019 字节</p>
        <p>SHA-256 <code>$digest</code></p></div><div>outside</div>"""
    private val listPage = """<div data-test-selector="body-content" class="markdown-body"><h2>更新内容</h2>
        <p>界面全面改版</p><h3>安装包</h3><ul>
        <li>文件：<code>Pexiov-1.7.0.apk</code></li>
        <li>大小：8,489,803 字节</li>
        <li>SHA-256：<code>$digest</code></li>
        <li>版本：1.7.0（versionCode 308）</li></ul></div>"""

    @Test
    fun listStyleReleaseNotesAlsoResolveTheApk() {
        val update = ReleasePage.parse("v1.7.0", listPage)
        assertEquals(UpdateAsset("${ReleasePage.BASE}/download/v1.7.0/Pexiov-1.7.0.apk", 8489803, digest), update.asset)
        assertTrue(ReleasePage.parse("v1.7.0", listPage.replace("8,489,803", "8.5 MB")).asset == null)
    }

    @Test
    fun redirectMustBelongToThisProjectAndBeStable() {
        val valid = "${ReleasePage.BASE}/tag/v1.6.84"
        assertEquals("v1.6.84", ReleasePage.tag(valid))
        assertEquals("v1.6.84", ReleasePage.tag("/Rinrroy/Pexiov/releases/tag/v1.6.84"))
        for (invalid in listOf(
            null,
            "$valid-rc1",
            "$valid?next=a",
            "$valid/extra",
            valid.replace("Rinrroy", "other"),
            valid.replace("https:", "http:"),
        )) {
            assertNull(ReleasePage.tag(invalid))
        }
    }

    @Test
    fun webReleaseCanUpdateWithoutCallingTheRateLimitedApi() = runBlocking {
        var calls = 0
        val update = UpdateChecker.resolve("1.6.83", { "v1.6.84" }, { ReleasePage.parse(it, page) }) {
            calls++
            throw UpdateRateLimit()
        }
        assertEquals(0, calls)
        assertEquals(UpdateAsset("${ReleasePage.BASE}/download/v1.6.84/Pexiov-1.6.84.apk", 4117019, digest), update.asset)
        assertTrue("新功能 & 修复" in update.notes && "outside" !in update.notes)
    }

    @Test
    fun currentVersionNeedsOnlyOneRequest() = runBlocking {
        val update = UpdateChecker.resolve("1.6.84", { "v1.6.84" }, { throw AssertionError() }, { throw AssertionError() })
        assertEquals("v1.6.84", update.tag)
        assertNull(update.asset)
    }

    @Test
    fun rejectWrongFileMissingDigestInvalidSizeAndAmbiguity() {
        for (invalid in listOf(
            page.replace(digest, "bad"),
            page.replace("1.6.84", "1.6.83"),
            page.replace("4,117,019", "0"),
            page.replace("4,117,019", "9876543210"),
            page.replace("</div>", page),
        )) {
            assertNull(ReleasePage.parse("v1.6.84", invalid).asset)
        }
    }

    @Test
    fun fallsBackToApiOrPreservesWebVersionWithoutUnsafeDownload() = runBlocking {
        val good = ReleasePage.parse("v1.6.84", page)
        val broken = good.copy(asset = null)
        assertEquals(good, UpdateChecker.resolve("1.6.83", { throw IOException() }, { broken }, { good }))
        assertEquals(good, UpdateChecker.resolve("1.6.83", { good.tag }, { broken }, { good }))
        assertEquals(broken, UpdateChecker.resolve("1.6.83", { good.tag }, { broken }, { throw UpdateRateLimit() }))
        assertEquals(broken, UpdateChecker.resolve("1.6.83", { good.tag }, { broken }, { UpdateInfo("v1.6.81", "", null) }))
    }
}
