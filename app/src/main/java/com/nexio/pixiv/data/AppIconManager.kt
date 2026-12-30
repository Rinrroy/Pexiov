package com.nexio.pixiv.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.nexio.pixiv.R

/** 桌面图标样式：对应 AndroidManifest 里三个同名 activity-alias。 */
internal enum class AppIconStyle(val id: Int, val label: Int, val alias: String) {
    DEFAULT(0, R.string.app_icon_default, "LauncherDefault"),
    DARK(1, R.string.app_icon_dark, "LauncherDark"),
    OLD(2, R.string.app_icon_old, "LauncherOld"),
    ;

    companion object {
        fun fromId(id: Int): AppIconStyle = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

internal object AppIconManager {
    /** Manifest 里 alias 的类名按 namespace 解析，不随 applicationIdSuffix 变化。 */
    private const val NAMESPACE = "com.nexio.pixiv"

    fun current(): AppIconStyle = AppIconStyle.fromId(AppSettings.appIcon)

    /** 启动时把 alias 启停对齐偏好（系统更新可能重置组件状态），已经一致就不动。 */
    fun ensure(context: Context) {
        val wanted = current()
        val pm = context.packageManager
        val pkg = context.packageName
        for (entry in AppIconStyle.entries) {
            val component = ComponentName(pkg, "$NAMESPACE.${entry.alias}")
            val state = runCatching {
                pm.getComponentEnabledSetting(component)
            }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            val enabled = when (state) {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> entry == AppIconStyle.DEFAULT
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                else -> false
            }
            if (enabled == (entry == wanted)) continue
            runCatching {
                pm.setComponentEnabledSetting(
                    component,
                    if (entry == wanted) {
                        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    } else {
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    },
                    PackageManager.DONT_KILL_APP,
                )
            }
        }
    }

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
            val component = ComponentName(pkg, "$NAMESPACE.${entry.alias}")
            runCatching {
                pm.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            }.onFailure { ok = false }
        }
        if (ok) AppSettings.updateAppIcon(style.id)
        return ok
    }
}
