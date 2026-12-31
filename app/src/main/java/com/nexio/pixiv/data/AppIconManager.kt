package com.nexio.pixiv.data

import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import androidx.core.content.edit
import com.nexio.pixiv.R

/** 桌面图标样式，id 用于持久化，alias 对应 AndroidManifest 中的 activity-alias。 */
internal enum class AppIconStyle(val id: Int, val label: Int, val alias: String) {
    SPRING(2, R.string.app_icon_spring, "LauncherDefault"),
    PINK(0, R.string.app_icon_pink, "LauncherPink"),
    OLD(1, R.string.app_icon_old, "LauncherOld"),
    ;

    companion object {
        val DEFAULT = SPRING

        fun fromId(id: Int): AppIconStyle = entries.firstOrNull { it.id == id } ?: DEFAULT

        /** 更新广播和首次启动都可能先到，只在首次升级时切换一次。 */
        fun load(prefs: SharedPreferences): AppIconStyle {
            if (!prefs.getBoolean(PrefsKeys.SPRING_ICON_APPLIED, false)) {
                prefs.edit {
                    putInt(PrefsKeys.APP_ICON, SPRING.id)
                    putBoolean(PrefsKeys.SPRING_ICON_APPLIED, true)
                }
                return SPRING
            }
            return fromId(prefs.getInt(PrefsKeys.APP_ICON, DEFAULT.id))
        }
    }
}

internal object AppIconManager {
    /** Manifest 里 alias 的类名按 namespace 解析，不随 applicationIdSuffix 变化。 */
    private const val NAMESPACE = "com.nexio.pixiv"

    fun current(): AppIconStyle = AppIconStyle.fromId(AppSettings.appIcon)

    /** 更新广播可能早于 AppSettings 初始化，直接读取图标偏好。 */
    fun ensure(context: Context) {
        val prefs = context.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
        syncLauncher(context, AppIconStyle.load(prefs))
    }

    /** 切换桌面图标成功后才写入偏好。 */
    fun apply(context: Context, style: AppIconStyle): Boolean {
        if (!syncLauncher(context, style)) return false
        AppSettings.updateAppIcon(style.id)
        return true
    }

    private fun syncLauncher(context: Context, wanted: AppIconStyle): Boolean {
        val pm = context.packageManager
        val pkg = context.packageName
        // 先确保目标入口可用，再停用其他入口，避免切换失败后桌面没有图标。
        for (entry in AppIconStyle.entries.sortedByDescending { it == wanted }) {
            val component = ComponentName(pkg, "$NAMESPACE.${entry.alias}")
            val state = runCatching {
                pm.getComponentEnabledSetting(component)
            }.getOrElse { return false }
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
            }.getOrElse { return false }
        }
        return true
    }
}
