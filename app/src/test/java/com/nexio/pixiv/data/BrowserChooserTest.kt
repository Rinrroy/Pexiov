package com.nexio.pixiv.data

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import androidx.core.net.toUri
import com.nexio.pixiv.WebViewActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class BrowserChooserTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val link = "https://www.pixiv.net/artworks/123?lang=zh#page"

    private fun register(url: String, pkg: String) {
        val intent = Intent(Intent.ACTION_VIEW, url.toUri()).addCategory(Intent.CATEGORY_BROWSABLE)
        val handler = ResolveInfo().apply {
            isDefault = true
            activityInfo = ActivityInfo().apply {
                packageName = pkg
                name = "$pkg.Main"
                exported = true
            }
        }
        shadowOf(app.packageManager).addResolveInfoForIntent(intent, handler)
    }

    @Test
    fun associatedLinkOffersEveryBrowserAndPreservesOriginalUrl() {
        val browsers = setOf("example.browser.one", "example.browser.two", "example.browser.three", "example.browser.four")
        browsers.forEach { register(ExternalOpen.BROWSER_PROBE_URL, it) }
        register(link, app.packageName)
        register(link, "example.deep.link")
        assertTrue(ExternalOpen.openBrowser(app, link))
        val chooser = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val excluded = chooser.getParcelableArrayExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, ComponentName::class.java).orEmpty()
        assertTrue(excluded.any { it.packageName == app.packageName })
        val first = checkNotNull(chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java))
        val others = chooser.getParcelableArrayExtra(Intent.EXTRA_ALTERNATE_INTENTS, Intent::class.java).orEmpty()
        val choices = listOf(first) + others
        assertEquals(browsers, choices.map { it.`package` }.toSet())
        assertEquals(browsers.size, choices.size)
        choices.forEach {
            assertEquals(link, it.dataString)
            assertEquals(Intent.ACTION_VIEW, it.action)
            assertTrue(it.hasCategory(Intent.CATEGORY_BROWSABLE))
        }
    }

    @Test
    fun withoutBrowserLoginFailsButOrdinaryLinkUsesWebView() {
        register(link, app.packageName)
        assertFalse(ExternalOpen.openBrowser(app, link))
        assertNull(shadowOf(app).nextStartedActivity)
        assertTrue(ExternalOpen.open(app, link))
        val fallback = shadowOf(app).nextStartedActivity
        assertEquals(WebViewActivity::class.java.name, fallback.component?.className)
        assertEquals(link, fallback.getStringExtra(WebViewActivity.EXTRA_URL))
    }
}
