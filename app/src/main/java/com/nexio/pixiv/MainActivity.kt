package com.nexio.pixiv

import android.content.Intent
import android.graphics.Color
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
        pendingLink = linkOf(intent)
        setContent {
            NexioPixivApp(
                pendingLink = pendingLink,
                onPendingLinkHandled = { pendingLink = null },
            )
        }
    }

    /** singleTop 下再次点通知 / 点链接走这里，不重建 Activity。 */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        linkOf(intent)?.let { pendingLink = it }
    }

    private fun linkOf(intent: Intent?): String? {
        val url = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.data?.toString() ?: return null
        // 设置里关掉「响应外部链接」就交回浏览器，不在应用内开
        val prefs = getSharedPreferences(com.nexio.pixiv.data.PrefsKeys.FILE_SETTINGS, MODE_PRIVATE)
        if (!prefs.getBoolean(com.nexio.pixiv.data.PrefsKeys.LINK_HANDLE, true)) {
            runCatching { startActivity(Intent(Intent.ACTION_VIEW, intent.data)) }
            return null
        }
        return url
    }
}
