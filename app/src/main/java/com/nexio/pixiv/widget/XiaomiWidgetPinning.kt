package com.nexio.pixiv.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.PrefsKeys
import kotlinx.coroutines.delay

/** 小米桌面专属小部件的两个尺寸；待确认记录按尺寸分开存（2×2 与 4×2 互不干扰）。 */
internal enum class XiaomiWidgetVariant(
    val providerClass: Class<out XiaomiRankingWidgetProvider>,
    val pendingKey: String,
    val labelRes: Int,
    val summaryRes: Int,
    val style: WidgetStyle,
) {
    COMPACT(
        XiaomiRankingCompactWidgetProvider::class.java,
        PrefsKeys.XIAOMI_PIN_COMPACT,
        R.string.widget_xiaomi_compact_name,
        R.string.xiaomi_widget_compact_desc,
        WidgetStyle.SMALL,
    ),
    WIDE(
        XiaomiRankingWideWidgetProvider::class.java,
        PrefsKeys.XIAOMI_PIN_WIDE,
        R.string.widget_xiaomi_wide_name,
        R.string.xiaomi_widget_wide_desc,
        WidgetStyle.WIDE,
    ),
    ;

    fun component(context: Context): ComponentName = ComponentName(context.applicationContext, providerClass)
}

internal enum class XiaomiPinResult {
    /** 桌面已经把新小部件加上去了。 */
    ADDED,

    /** 安装广播已发出，桌面稍后分配 id 时会由 onUpdate 确认并提示。 */
    REQUESTED,

    /** 小米拦下了（缺「创建桌面快捷方式」权限），需要先去系统设置授权。 */
    NEED_PERMISSION,

    /** 不是小米桌面 / 找不到安装接收器 / 发送失败。 */
    UNAVAILABLE,
}

/**
 * 小米桌面一键添加（参考 Melox `PlaybackWidgetPinning`）：
 * 小米没有公开的添加小部件接口，`requestPinAppWidget` 在这些桌面上也常被静默吞掉，
 * 所以直接给小米桌面的 `InstallWidgetReceiver` 发 `INSTALL_WIDGET` 私有广播。
 */
internal object XiaomiWidgetPinning {
    private const val ACTION_INSTALL = "com.miui.home.launcher.action.INSTALL_WIDGET"
    private const val ACTION_PERMISSION_EDITOR = "miui.intent.action.APP_PERM_EDITOR"
    private const val MIUI_HOME = "com.miui.home"
    private const val MIUI_RECEIVER = "com.miui.home.launcher.InstallWidgetReceiver"
    private const val MIUI_SECURITY_PKG = "com.miui.securitycenter"
    private const val MIUI_SECURITY_ACT = "com.miui.permcenter.permissions.PermissionsEditorActivity"

    /** 发完广播后等桌面分配新 widget id 的时长：HyperOS 默认「创建桌面快捷方式」为 ignore，广播会被丢掉。 */
    private const val POLL_TIMES = 15
    private const val POLL_INTERVAL_MS = 100L
    private const val PIN_TIMEOUT_MS = 60_000L
    private const val SEPARATOR = "|"

    fun isMiuiLauncher(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(MIUI_HOME, 0)
        true
    }.getOrDefault(false)

    private fun prefs(context: Context) = context.getSharedPreferences(PrefsKeys.FILE_WIDGET, Context.MODE_PRIVATE)

    private fun installIntent(context: Context, variant: XiaomiWidgetVariant): Intent {
        val component = ComponentName(context.packageName, variant.providerClass.name)
        return Intent(ACTION_INSTALL).apply {
            setClassName(MIUI_HOME, MIUI_RECEIVER)
            putExtra("miui.intent.extra.provider_component_name", component.flattenToString())
            putExtra(Intent.EXTRA_UID, Process.myUid())
            putExtra("packageName", component.packageName)
            putExtra("className", component.className)
            putExtra("install-widget", true)
            putExtra("skipConfirmDialog", true)
        }
    }

    /**
     * 发安装广播并等桌面把新 id 分配出来。
     * 广播没有回调，所以只能轮询 `AppWidgetManager`：正常 1 秒内就会多出一个 widget id；
     * 等了 [POLL_TIMES] 次都没有，说明广播被拦（多半是缺小米「创建桌面快捷方式」权限）。
     */
    suspend fun request(context: Context, variant: XiaomiWidgetVariant): XiaomiPinResult {
        val app = context.applicationContext
        if (!isMiuiLauncher(app)) return XiaomiPinResult.UNAVAILABLE
        val intent = installIntent(app, variant)
        val receiver = runCatching { app.packageManager.queryBroadcastReceivers(intent, 0) }
            .getOrDefault(emptyList())
            .map { it.activityInfo }
            .firstOrNull { it != null && it.exported && it.enabled }
            ?: return XiaomiPinResult.UNAVAILABLE
        val permission = receiver.permission
        if (permission != null && app.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
            return XiaomiPinResult.NEED_PERMISSION
        }

        val manager = AppWidgetManager.getInstance(app)
        val component = variant.component(app)
        val before = manager.getAppWidgetIds(component).toSet()
        val pending = (System.currentTimeMillis() + PIN_TIMEOUT_MS).toString() + SEPARATOR + before.joinToString(",")
        prefs(app).edit().putString(variant.pendingKey, pending).apply()
        if (!runCatching { app.sendBroadcast(intent) }.isSuccess) {
            prefs(app).edit().remove(variant.pendingKey).apply()
            return XiaomiPinResult.UNAVAILABLE
        }
        repeat(POLL_TIMES) {
            delay(POLL_INTERVAL_MS)
            if (manager.getAppWidgetIds(component).any { it !in before }) {
                // onUpdate 可能已经先一步确认并弹过提示；pending 还在才由这里弹，避免重复
                val stillPending = prefs(app).getString(variant.pendingKey, null) != null
                prefs(app).edit().remove(variant.pendingKey).apply()
                if (stillPending) {
                    Toast.makeText(app, I18n.t(R.string.widget_xiaomi_add_success), Toast.LENGTH_SHORT).show()
                }
                return XiaomiPinResult.ADDED
            }
        }
        return XiaomiPinResult.NEED_PERMISSION
    }

    /**
     * 桌面晚一点才把新小部件加上来时由 onUpdate 兜底确认：
     * 发送前记下的原有 widget id 不包含新 id 就说明这次添加成功了（60 秒内有效，过期作废）。
     */
    fun confirm(context: Context, provider: Class<out XiaomiRankingWidgetProvider>, widgetIds: IntArray) {
        val app = context.applicationContext
        val variant = XiaomiWidgetVariant.entries.firstOrNull { it.providerClass == provider } ?: return
        val raw = prefs(app).getString(variant.pendingKey, null) ?: return
        val parts = raw.split(SEPARATOR, limit = 2)
        val expireAt = parts[0].toLongOrNull()
        if (expireAt == null || System.currentTimeMillis() > expireAt) {
            prefs(app).edit().remove(variant.pendingKey).apply()
            return
        }
        val before = parts.getOrNull(1).orEmpty().split(',').mapNotNull { it.toIntOrNull() }.toSet()
        if (widgetIds.any { it !in before }) {
            prefs(app).edit().remove(variant.pendingKey).apply()
            Toast.makeText(app, I18n.t(R.string.widget_xiaomi_add_success), Toast.LENGTH_SHORT).show()
        }
    }

    /** 缺权限时打开小米的权限编辑页（找不到就退到应用详情页）。 */
    fun permissionSettingsIntent(context: Context): Intent {
        val app = context.applicationContext
        val miui = Intent(ACTION_PERMISSION_EDITOR).apply {
            setClassName(MIUI_SECURITY_PKG, MIUI_SECURITY_ACT)
            putExtra("extra_pkgname", app.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val fallback = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", app.packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val resolved = app.packageManager.resolveActivity(miui, PackageManager.MATCH_DEFAULT_ONLY)
        return if (resolved != null) miui else fallback
    }
}
