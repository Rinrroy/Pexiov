package com.nexio.pixiv

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.graphics.drawable.toDrawable
import androidx.core.graphics.toColorInt
import com.nexio.pixiv.data.NovelBookmarks
import com.nexio.pixiv.data.NovelFavorites
import com.nexio.pixiv.data.NovelReaderSettings
import com.nexio.pixiv.data.ReaderVolumeKeys
import com.nexio.pixiv.data.themeModeFromPrefs
import com.nexio.pixiv.ui.NexioPixivApp

class MainActivity : ComponentActivity() {

    /** 待处理的站内链接（通知点击 / 浏览器跳转），交给 Compose 层路由。 */
    private var pendingLink by mutableStateOf<String?>(null)

    internal val readerVolumeKeys = ReaderVolumeKeys()

    private fun pageDelta(keyCode: Int): Int? = when (keyCode) {
        KeyEvent.KEYCODE_VOLUME_DOWN -> 1
        KeyEvent.KEYCODE_VOLUME_UP -> -1
        else -> null
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val delta = pageDelta(keyCode)
        if (delta != null && readerVolumeKeys.down(delta, event.repeatCount, NovelReaderSettings.style)) return true
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent): Boolean {
        val delta = pageDelta(keyCode)
        if (delta != null && readerVolumeKeys.up(delta)) return true
        return super.onKeyUp(keyCode, event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // 手势条不要底色遮罩，只保留系统给的留白高度
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        window.isNavigationBarContrastEnforced = false
        super.onCreate(savedInstanceState)
        applyWindowBackground()
        pendingLink = linkOf(intent)
        setContent {
            NexioPixivApp(
                pendingLink = pendingLink,
                onPendingLinkHandled = { pendingLink = null },
            )
        }
    }

    override fun onStop() {
        super.onStop()
        // 返回前把最后一份快照交给 SharedPreferences，磁盘写入仍由 apply 异步完成。
        NovelFavorites.flush()
        NovelBookmarks.flush()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyWindowBackground()
    }

    /** 窗口底色跟随主题 surface，原生 View 交接时即使掉一帧也不会露白。 */
    private fun applyWindowBackground() {
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
        val mode = themeModeFromPrefs(this)
        window.setBackgroundDrawable(
            (if (mode.isDark(night)) Color.BLACK else "#F4F4F4".toColorInt()).toDrawable(),
        )
    }

    /** singleTop 下再次点通知 / 点链接走这里，不重建 Activity。 */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        linkOf(intent)?.let { pendingLink = it }
    }

    private fun linkOf(intent: Intent?): String? {
        val data = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.data ?: return null
        val url = data.toString()
        // 应用内通知用的自定义链接（pexiov://series/…、pexiov://downloads）不走外链开关
        if (data.scheme == "pexiov") return url
        // 浏览器登录回调 pixiv://account/login?code=…：始终交回应用内换令牌，不受「响应外部链接」开关影响
        if (data.scheme == "pixiv" && data.host == "account") return url
        // 设置里关掉「响应外部链接」就交回浏览器，不在应用内开
        val prefs = getSharedPreferences(com.nexio.pixiv.data.PrefsKeys.FILE_SETTINGS, MODE_PRIVATE)
        if (!prefs.getBoolean(com.nexio.pixiv.data.PrefsKeys.LINK_HANDLE, true)) {
            com.nexio.pixiv.data.ExternalOpen.open(this, intent.data.toString())
            return null
        }
        return url
    }
}
