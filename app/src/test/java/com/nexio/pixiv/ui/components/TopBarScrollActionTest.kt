package com.nexio.pixiv.ui.components

import android.app.Application
import androidx.compose.ui.Modifier
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class TopBarScrollActionTest {
    @Test
    fun enabledByDefaultAndDisablingPersistsWithoutLeavingAClickTarget() {
        val app = RuntimeEnvironment.getApplication()
        AuthManager.init(app)
        AppSettings.init(app)
        var calls = 0
        val action: () -> Unit = { calls++ }
        topBarScrollAction(action)?.invoke()
        assertEquals(1, calls)

        AppSettings.updateTopBarScrollToTop(false)
        AppSettings.init(app)
        assertNull(topBarScrollAction(action))
        assertSame(Modifier, Modifier.topBarClickToTop("Top", action))

        AppSettings.updateTopBarScrollToTop(true)
        topBarScrollAction(action)?.invoke()
        assertEquals(2, calls)
    }
}
