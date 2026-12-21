package com.nexio.pixiv

import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nexio.pixiv.ui.NexioPixivApp

class MainActivity : ComponentActivity() {

    /** 待处理的站内链接（通知点击 / 浏览器跳转），交给 Compose 层路由。 */
    private var pendingLink by mutableStateOf<String?>(null)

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

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyWindowBackground()
    }

    /** 窗口底色跟随主题 surface，原生 View 交接时即使掉一帧也不会露白。 */
    private fun applyWindowBackground() {
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
            Configuration.UI_MODE_NIGHT_YES
        // 主题模式可以在应用里手动固定深浅，这里直接读偏好，不等 Compose 层初始化
        val prefs = getSharedPreferences(com.nexio.pixiv.data.PrefsKeys.FILE_SETTINGS, MODE_PRIVATE)
        val mode = com.nexio.pixiv.data.ThemeMode.fromId(
            prefs.getString(com.nexio.pixiv.data.PrefsKeys.THEME_MODE, null),
        )
        window.setBackgroundDrawable(ColorDrawable(if (mode.isDark(night)) Color.BLACK else Color.parseColor("#F4F4F4")))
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
        // 设置里关掉「响应外部链接」就交回浏览器，不在应用内开
        val prefs = getSharedPreferences(com.nexio.pixiv.data.PrefsKeys.FILE_SETTINGS, MODE_PRIVATE)
        if (!prefs.getBoolean(com.nexio.pixiv.data.PrefsKeys.LINK_HANDLE, true)) {
            com.nexio.pixiv.data.ExternalOpen.open(this, intent.data.toString())
            return null
        }
        return url
    }
}
