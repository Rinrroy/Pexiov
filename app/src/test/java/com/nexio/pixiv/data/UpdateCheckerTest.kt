package com.nexio.pixiv.data

import java.io.ByteArrayOutputStream
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {
    private val url = "https://github.com/Rinrroy/Pexiov/releases/download/v1.6.90/Pexiov-1.6.90.apk"
    private val digest = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
    private val sample = """{"tag_name":"v1.6.90","body":"New features","draft":false,"prerelease":false,
        "assets":[{"name":"src.zip"},{"state":"uploaded","name":"Pexiov-1.6.90.apk","size":3,
        "browser_download_url":"$url","digest":"sha256:$digest"}]}"""

    @Test
    fun comparesNumericPartsAndIgnoresPreviewAndDowngrade() {
        assertTrue(UpdateChecker.isNewer("v1.10.0", "1.9.9"))
        assertTrue(UpdateChecker.isNewer("V2.0", "1.99.99"))
        assertFalse(UpdateChecker.isNewer("v1.6.81", "1.6.83"))
        assertFalse(UpdateChecker.isNewer("1.6.83.0", "1.6.83"))
        assertFalse(UpdateChecker.isNewer("v1.7.0-rc1", "1.6.83"))
        assertFalse(UpdateChecker.isNewer("999999999999999.0", "1.6.83"))
    }

    @Test
    fun releaseAndApkMustMatchTheProject() {
        val update = UpdateChecker.parseRelease(sample)
        assertEquals("1.6.90", update.version)
        assertEquals("New features", update.notes)
        assertEquals(UpdateAsset(url, 3, digest), update.asset)
        assertNull(UpdateChecker.parseRelease(sample.replace("github.com", "github.invalid")).asset)
        assertNull(UpdateChecker.parseRelease(sample.replace("Pexiov-1.6.90.apk", "Pexiov-1.6.89.apk")).asset)
        assertNull(UpdateChecker.parseRelease(sample.replace(digest, "bad")).asset)
        assertNull(UpdateChecker.parseRelease(sample.replace(":3,", ":0,")).asset)
        assertTrue(runCatching { UpdateChecker.parseRelease(sample.replace("false", "true")) }.isFailure)
    }

    @Test
    fun redirectsRemainOnGitHubOverHttps() {
        assertTrue(UpdateInstaller.allowed(url.toHttpUrl()))
        assertTrue(UpdateInstaller.allowed("https://release-assets.githubusercontent.com/download?sig=example".toHttpUrl()))
        for (invalid in listOf("http://github.com", "https://github.com.invalid", "https://github.com:444", "https://user@github.com")) {
            assertFalse(UpdateInstaller.allowed(invalid.toHttpUrl()))
        }
    }

    @Test
    fun mirrorCandidatesStayOnRegisteredHostsAndGithubReleases() {
        val candidates = UpdateMirror.candidates(url, mirrored = true)
        assertEquals(url, candidates.first())
        assertEquals(UpdateMirror.prefixes.size + 1, candidates.size)
        assertTrue(candidates.all { UpdateInstaller.allowed(it.toHttpUrl()) })
        assertEquals(listOf(url), UpdateMirror.candidates(url, mirrored = false))
        val valid = UpdateMirror.original("${UpdateMirror.prefixes.first()}$url".toHttpUrl())
        assertEquals(url, valid.toString())
        for (invalid in listOf(
            "https://gh-proxy.org/https://github.com:444/Rinrroy/Pexiov/releases/download/v1.6.90/Pexiov-1.6.90.apk",
            "https://gh-proxy.org/http://github.com/Rinrroy/Pexiov/releases/download/v1.6.90/Pexiov-1.6.90.apk",
            "https://gh-proxy.org/https://evil.example/Rinrroy/Pexiov/releases/download/v1.6.90/Pexiov-1.6.90.apk",
            "https://gh-proxy.org/https://github.com/Rinrroy/Pexiov/releases/download/v1.6.90/Pexiov-1.6.90.apk?x=1",
            "https://evil.example/https://github.com/Rinrroy/Pexiov/releases/download/v1.6.90/Pexiov-1.6.90.apk",
        )) {
            assertFalse(UpdateInstaller.allowed(invalid.toHttpUrl()))
            assertNull(UpdateMirror.original(invalid.toHttpUrl()))
        }
    }

    @Test
    fun rejectsTruncatedOversizedAndCorruptTransfers() {
        val asset = requireNotNull(UpdateChecker.parseRelease(sample).asset)
        val output = ByteArrayOutputStream()
        var received = 0L
        UpdateInstaller.copyVerified("abc".byteInputStream(), output, asset) { received = it }
        assertEquals(3L, received)
        assertEquals("abc", output.toString())
        for (invalid in listOf("", "ab", "abcx", "xyz")) {
            val result = runCatching { UpdateInstaller.copyVerified(invalid.byteInputStream(), output, asset) {} }
            assertTrue(result.exceptionOrNull() is InvalidUpdate)
        }
    }
}
