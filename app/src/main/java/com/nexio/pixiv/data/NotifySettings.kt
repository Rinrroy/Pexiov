package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.time.LocalTime

/**
 * 通知管理页的开关与后台检查策略（存在 pixiv_notify）。
 *
 * 界面用 Compose 状态，后台闹钟进程里没有 Compose，直接读偏好文件判定；
 * 每个开关改完都会让 [FollowNotify.sync] 重排一次闹钟。
 */
object NotifySettings {
    /** 后台检查频率可选值（分钟）。 */
    val INTERVAL_OPTIONS = listOf(30, 60, 120, 240)
    const val DEFAULT_INTERVAL = 120

    /** 夜间静默时段：23:00–07:00。 */
    private val QUIET_START = LocalTime.of(23, 0)
    private val QUIET_END = LocalTime.of(7, 0)

    var followArtists by mutableStateOf(false)
        private set
    var seriesUpdates by mutableStateOf(false)
        private set
    var pixivisionUpdates by mutableStateOf(false)
        private set
    var downloadNotify by mutableStateOf(true)
        private set
    var appUpdates by mutableStateOf(false)
        private set
    var wifiOnly by mutableStateOf(false)
        private set
    var quietHours by mutableStateOf(false)
        private set
    var intervalMinutes by mutableIntStateOf(DEFAULT_INTERVAL)
        private set

    /** 至少开着一个后台检查项才排闹钟。 */
    val backgroundEnabled: Boolean
        get() = followArtists || seriesUpdates || pixivisionUpdates || appUpdates

    fun load(context: Context) {
        val prefs = prefs(context)
        followArtists = prefs.getBoolean(PrefsKeys.FOLLOW_NOTIFY, false)
        seriesUpdates = prefs.getBoolean(PrefsKeys.SERIES_NOTIFY, false)
        pixivisionUpdates = prefs.getBoolean(PrefsKeys.PIXIVISION_NOTIFY, false)
        downloadNotify = prefs.getBoolean(PrefsKeys.DOWNLOAD_NOTIFY, true)
        appUpdates = prefs.getBoolean(PrefsKeys.UPDATE_NOTIFY, false)
        wifiOnly = prefs.getBoolean(PrefsKeys.NOTIFY_WIFI_ONLY, false)
        quietHours = prefs.getBoolean(PrefsKeys.NOTIFY_QUIET_HOURS, false)
        intervalMinutes = normalizeInterval(prefs.getInt(PrefsKeys.NOTIFY_INTERVAL, DEFAULT_INTERVAL))
    }

    fun setFollowArtists(context: Context, value: Boolean) {
        followArtists = value
        putBoolean(context, PrefsKeys.FOLLOW_NOTIFY, value)
        FollowNotify.sync(context.applicationContext)
    }

    fun setSeriesUpdates(context: Context, value: Boolean) {
        seriesUpdates = value
        putBoolean(context, PrefsKeys.SERIES_NOTIFY, value)
        FollowNotify.sync(context.applicationContext)
    }

    fun setPixivisionUpdates(context: Context, value: Boolean) {
        pixivisionUpdates = value
        putBoolean(context, PrefsKeys.PIXIVISION_NOTIFY, value)
        FollowNotify.sync(context.applicationContext)
    }

    fun setDownloadNotify(context: Context, value: Boolean) {
        downloadNotify = value
        putBoolean(context, PrefsKeys.DOWNLOAD_NOTIFY, value)
        DownloadQueue.refreshNotification()
    }

    fun setAppUpdates(context: Context, value: Boolean) {
        appUpdates = value
        putBoolean(context, PrefsKeys.UPDATE_NOTIFY, value)
        FollowNotify.sync(context.applicationContext)
    }

    fun setWifiOnly(context: Context, value: Boolean) {
        wifiOnly = value
        putBoolean(context, PrefsKeys.NOTIFY_WIFI_ONLY, value)
        FollowNotify.sync(context.applicationContext)
    }

    fun setQuietHours(context: Context, value: Boolean) {
        quietHours = value
        putBoolean(context, PrefsKeys.NOTIFY_QUIET_HOURS, value)
        FollowNotify.sync(context.applicationContext)
    }

    fun setIntervalMinutes(context: Context, minutes: Int) {
        val normalized = normalizeInterval(minutes)
        intervalMinutes = normalized
        prefs(context).edit { putInt(PrefsKeys.NOTIFY_INTERVAL, normalized) }
        FollowNotify.sync(context.applicationContext)
    }

    // ── 后台进程用：直接读偏好文件 ──────────────────────────────

    fun isBackgroundEnabledInPrefs(context: Context): Boolean {
        val prefs = prefs(context)
        return prefs.getBoolean(PrefsKeys.FOLLOW_NOTIFY, false) ||
            prefs.getBoolean(PrefsKeys.SERIES_NOTIFY, false) ||
            prefs.getBoolean(PrefsKeys.PIXIVISION_NOTIFY, false) ||
            prefs.getBoolean(PrefsKeys.UPDATE_NOTIFY, false)
    }

    fun intervalInPrefs(context: Context): Int =
        normalizeInterval(prefs(context).getInt(PrefsKeys.NOTIFY_INTERVAL, DEFAULT_INTERVAL))

    fun wifiOnlyInPrefs(context: Context): Boolean =
        prefs(context).getBoolean(PrefsKeys.NOTIFY_WIFI_ONLY, false)

    fun quietHoursInPrefs(context: Context): Boolean =
        prefs(context).getBoolean(PrefsKeys.NOTIFY_QUIET_HOURS, false)

    fun downloadEnabledInPrefs(context: Context): Boolean =
        prefs(context).getBoolean(PrefsKeys.DOWNLOAD_NOTIFY, true)

    /** 静默时段内返回 true（跨零点：23:00–24:00 与 00:00–07:00）。 */
    fun isQuietNow(context: Context): Boolean =
        quietHoursInPrefs(context) && inQuietWindow(LocalTime.now())

    /** 开了「仅在 Wi-Fi 下检查」且当前不在 Wi-Fi 上时返回 true。 */
    fun isWifiOnlyBlocked(context: Context): Boolean {
        if (!wifiOnlyInPrefs(context)) return false
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return true
        val capabilities = manager.getNetworkCapabilities(network) ?: return true
        return !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    internal fun normalizeInterval(minutes: Int): Int =
        if (minutes in INTERVAL_OPTIONS) minutes else DEFAULT_INTERVAL

    internal fun inQuietWindow(time: LocalTime): Boolean =
        !time.isBefore(QUIET_START) || time.isBefore(QUIET_END)

    private fun putBoolean(context: Context, key: String, value: Boolean) {
        prefs(context).edit { putBoolean(key, value) }
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PrefsKeys.FILE_NOTIFY, Context.MODE_PRIVATE)
}
