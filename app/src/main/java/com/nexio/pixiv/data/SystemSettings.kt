package com.nexio.pixiv.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.core.net.toUri
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t

/**
 * 跳到系统的「本应用 → 默认打开」页。
 *
 * HyperOS / ColorOS 用 action 跳转会被重定向到应用信息页，所以先按系统设置里的
 * 具体 Activity 直接拉起，失败再逐级退回 action 方式。
 */
object SystemSettings {

    fun openAppLinkSettings(context: Context) {
        val uri = "package:${context.packageName}".toUri()
        val candidates = listOf(
            Intent().setComponent(
                ComponentName(
                    "com.android.settings",
                    "com.android.settings.applications.InstalledAppOpenByDefaultActivity",
                ),
            ).setData(uri),
            Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, uri),
            Intent("android.settings.MANAGE_APP_LINKS_SETTINGS", uri),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri),
        )
        candidates.forEach { intent ->
            val ok = runCatching {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrDefault(false)
            if (ok) return
        }
        runCatching {
            Toast.makeText(context, t(R.string.link_settings_unavailable), Toast.LENGTH_LONG).show()
        }
    }
}
