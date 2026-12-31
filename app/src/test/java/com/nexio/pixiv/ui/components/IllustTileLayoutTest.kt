package com.nexio.pixiv.ui.components

import android.app.Application
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.theme.NexioPixivTheme
import java.time.Duration
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34], qualifiers = "mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IllustTileLayoutTest {
    @Test
    fun wideCoverInFiveColumnsKeepsPageCountBelowHeart() {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        try {
            val context = activity.get()
            I18n.init(context.application)
            AppSettings.init(context)
            AppSettings.updateGridColumns(5)
            val work = Illust(0, 1, "title", "author", 12, emptyList(), 2000, 1000, 0, "", pageCount = 12)
            val view = ComposeView(context)
            context.setContentView(view)
            view.setContent {
                NexioPixivTheme(isDark = false) {
                    val scope = rememberCoroutineScope()
                    val favorites = remember { FavoritesStore(context, scope) }
                    Box(Modifier.fillMaxSize()) {
                        IllustTile(work, Modifier.width(60.dp), favorites = favorites)
                    }
                }
            }
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
            val owner = (view.getChildAt(0) as RootForTest).semanticsOwner
            val nodes = owner.getAllSemanticsNodes(mergingEnabled = false)
            val pages = nodes.first { it.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text == "12P" }
            val heart = nodes.first {
                it.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() == I18n.t(R.string.like)
            }
            assertTrue(pages.boundsInRoot.height > 0 && heart.boundsInRoot.height > 0)
            assertTrue(pages.boundsInRoot.top >= heart.boundsInRoot.bottom)
        } finally {
            activity.pause().stop().destroy()
        }
    }
}
