package com.nexio.pixiv.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.nexio.pixiv.R

/** 桌面图标样式：对应 AndroidManifest 里三个同名 activity-alias。 */
internal enum class AppIconStyle(val id: Int, val label: Int, val alias: String) {
    DEFAULT(0, R.string.app_icon_default, "LauncherDefault"),
    DARK(1, R.string.app_icon_dark, "LauncherDark"),
    MINT(2, R.string.app_icon_mint, "LauncherMint"),
    ;

    companion object {
        fun fromId(id: Int): AppIconStyle = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

internal object AppIconManager {
    fun current(): AppIconStyle = AppIconStyle.fromId(AppSettings.appIcon)

    /** 切换桌面图标：只启用选中的 alias，其余禁用；成功才写入偏好。 */
    fun apply(context: Context, style: AppIconStyle): Boolean {
        val pm = context.packageManager
        val pkg = context.packageName
        var ok = true
        for (entry in AppIconStyle.entries) {
            val state = if (entry == style) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            val component = ComponentName(pkg, "$pkg.${entry.alias}")
            runCatching {
                pm.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            }.onFailure { ok = false }
        }
        if (ok) AppSettings.updateAppIcon(style.id)
        return ok
    }
}
