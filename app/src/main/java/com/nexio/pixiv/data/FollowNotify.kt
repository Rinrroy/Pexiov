package com.nexio.pixiv.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.nexio.pixiv.MainActivity
import com.nexio.pixiv.R
import com.nexio.pixiv.notify.FollowCheckReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.Request

/**
 * 关注画师新作提醒。
 *
 * pixiv 没有对外开放的推送通道，所以这里走「定时拉一次关注时间线 + 本地比对」：
 * 一次唤醒只发一个请求，没新作就只写一行时间戳；有新作才发系统通知。
 * 闹钟用不精确型，交给系统按 Doze 批量合并，不会准点把机器叫醒。
 */
object FollowNotify {
    /** 广播动作：闹钟到点。 */
    const val ACTION_CHECK = "com.nexio.pixiv.action.CHECK_FOLLOW"

    private const val CHANNEL_ID = "follow_new_works"
    private const val CHANNEL_NAME = "关注新作"
    private const val INTERVAL_MS = 30 * 60 * 1000L
    private const val FIRST_DELAY_MS = 3 * 60 * 1000L

    /** 已提醒过的 id 只留最新这些，prefs 不会越长越大。 */
    private const val KEEP_SEEN = 300

    var enabled by mutableStateOf(false)
        private set

    fun load(context: Context) {
        enabled = prefs(context).getBoolean(PrefsKeys.FOLLOW_NOTIFY, false)
    }

    fun setEnabled(context: Context, value: Boolean) {
        enabled = value
        prefs(context).edit().putBoolean(PrefsKeys.FOLLOW_NOTIFY, value).apply()
        if (value) {
            ensureChannel(context)
            schedule(context)
        } else {
            cancel(context)
        }
    }

    fun isEnabledInPrefs(context: Context): Boolean =
        prefs(context).getBoolean(PrefsKeys.FOLLOW_NOTIFY, false)

    /** 排下一次检查；重复调用会覆盖同一个 PendingIntent，不会叠闹钟。 */
    fun schedule(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val now = SystemClock.elapsedRealtime()
        runCatching {
            manager.setInexactRepeating(
                AlarmManager.ELAPSED_REALTIME,
                now + FIRST_DELAY_MS,
                INTERVAL_MS,
                pending(context),
            )
        }
    }

    fun cancel(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        runCatching { manager.cancel(pending(context)) }
    }

    private fun pending(context: Context): PendingIntent {
        val intent = Intent(context, FollowCheckReceiver::class.java).setAction(ACTION_CHECK)
        return PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    /** 跑一次检查（阻塞，调用方负责放到后台线程）。 */
    fun check(context: Context) {
        if (!isEnabledInPrefs(context)) return
        val items = runCatching { fetch(context) }.getOrDefault(emptyList())
        if (items.isEmpty()) {
            markChecked(context)
            return
        }

        val seen = prefs(context).getStringSet(PrefsKeys.FOLLOW_SEEN, emptySet()).orEmpty()
        val fresh = items.filter { it.id.toString() !in seen }
        // 第一次跑：只记基线，不一次性弹一堆旧作品
        val baselineOnly = seen.isEmpty()
        val merged = (fresh.map { it.id.toString() } + seen).take(KEEP_SEEN).toSet()
        prefs(context).edit()
            .putStringSet(PrefsKeys.FOLLOW_SEEN, merged)
            .putLong(PrefsKeys.FOLLOW_LAST_CHECK, System.currentTimeMillis())
            .apply()
        if (baselineOnly || fresh.isEmpty()) return
        notify(context, fresh)
    }

    private fun fetch(context: Context): List<Illust> = runBlocking(Dispatchers.IO) {
        AuthManager.init(context)
        val token = AuthManager.accessToken() ?: return@runBlocking emptyList()
        val request = Request.Builder()
            .url("https://app-api.pixiv.net/v2/illust/follow?restrict=all")
            .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
            .header("Accept-Language", "zh-CN")
            .header("Authorization", "Bearer $token")
            .build()
        val body = AppHttp.client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@use ""
            response.body?.string().orEmpty()
        }
        PixivParsers.parseAppRanking(body).filter { visibleUnderPrefs(context, it) }
    }

    /** 后台进程里没有 Compose 状态，直接照偏好文件判定 R-18 / AI。 */
    private fun visibleUnderPrefs(context: Context, illust: Illust): Boolean {
        val prefs = context.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
        if (illust.aiType == 2 && !prefs.getBoolean(PrefsKeys.SHOW_AI, true)) return false
        val rating = when {
            illust.xRestrict > 0 -> illust.xRestrict
            illust.tags.any { it.equals("R-18G", ignoreCase = true) } -> 2
            illust.tags.any { it.equals("R-18", ignoreCase = true) } -> 1
            else -> 0
        }
        if (rating >= 1 && !prefs.getBoolean(PrefsKeys.R18_ENABLED, false)) return false
        if (rating >= 2 && !prefs.getBoolean(PrefsKeys.R18G_ENABLED, false)) return false
        return true
    }

    private fun markChecked(context: Context) {
        prefs(context).edit()
            .putLong(PrefsKeys.FOLLOW_LAST_CHECK, System.currentTimeMillis())
            .apply()
    }

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "关注的画师有新作品时提醒" },
        )
    }

    private fun notify(context: Context, fresh: List<Illust>) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val first = fresh.first()
        val title = if (fresh.size == 1) {
            "${first.userName} 有新作"
        } else {
            "关注的新作 ${fresh.size} 件"
        }
        val detail = fresh.take(5).joinToString("\n") { "${it.userName}：${it.title}" }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.pixiv.net/artworks/${first.id}"))
            .setClass(context, MainActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
        val tap = PendingIntent.getActivity(
            context,
            first.id.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText("${first.userName}：${first.title}")
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setAutoCancel(true)
            .setContentIntent(tap)
            .setOnlyAlertOnce(true)
            .build()
        runCatching { manager.notify(1001, notification) }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PrefsKeys.FILE_NOTIFY, Context.MODE_PRIVATE)
}
