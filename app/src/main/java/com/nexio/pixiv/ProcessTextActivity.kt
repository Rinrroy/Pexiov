package com.nexio.pixiv

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.net.toUri
import com.nexio.pixiv.data.PixivLink
import com.nexio.pixiv.data.PrefsKeys

/**
 * 划词菜单入口：选中 pixiv 链接或一串 PID 时，系统菜单里出「用 Pexiov 打开」。
 *
 * 只是个转接：解析出站内地址就丢给 [MainActivity]，认不出就安静退出。
 * 设置里关掉这个开关后，直接 finish，不做任何事。
 */
class ProcessTextActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(PrefsKeys.FILE_SETTINGS, MODE_PRIVATE)
        if (!prefs.getBoolean(PrefsKeys.LINK_PROCESS_TEXT, true)) {
            finish()
            return
        }
        val raw = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
        val url = normalize(raw)
        if (url == null) {
            finish()
            return
        }
        runCatching {
            startActivity(
                Intent(Intent.ACTION_VIEW, url.toUri()).setClass(this, MainActivity::class.java),
            )
        }
        finish()
    }

    /** 认链接，也认纯数字 PID（复制作品号就能开）。 */
    private fun normalize(raw: String): String? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        if (text.matches(Regex("\\d{5,12}"))) return "https://www.pixiv.net/artworks/$text"
        return text.takeIf { PixivLink.parse(it) != PixivLink.Unknown }
    }
}
