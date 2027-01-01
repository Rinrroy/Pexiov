package com.nexio.pixiv.data

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.work.WorkManager
import com.nexio.pixiv.BuildConfig
import com.nexio.pixiv.MainActivity
import com.nexio.pixiv.R
import com.nexio.pixiv.notify.FollowCheckReceiver
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * 后台提醒的总调度：一次唤醒按开关和冷却期分头检查。
 *
 * pixiv 没有对外开放的推送通道，所以走「定时拉一次 + 本地比对」：
 * - 关注画师：拉关注时间线，比对已见作品 id；
 * - 追更连载：刷新追更架，比对每个系列的最新篇 id（冷却 1 小时）；
 * - Pixivision：抓首页卡片，比对已见特辑 id（冷却 6 小时）；
 * - 应用更新：查 GitHub 最新发布，比当前版本（冷却 6 小时）。
 * 闹钟用不精确型，交给系统按 Doze 批量合并；夜间静默和仅 Wi-Fi 在这里统一拦。
 */
object FollowNotify {
    /** 广播动作：闹钟到点。 */
    const val ACTION_CHECK = "com.nexio.pixiv.action.CHECK_FOLLOW"

    private const val CHANNEL_FOLLOW = "follow_new_works"
    private const val CHANNEL_SERIES = "series_updates"
    private const val CHANNEL_PIXIVISION = "pixivision_updates"
    private const val CHANNEL_UPDATE = "app_updates"
    private const val FIRST_DELAY_MS = 3 * 60 * 1000L

    /** 已提醒过的 id 只留最新这些，prefs 不会越长越大。 */
    private const val KEEP_SEEN = 300

    private const val SERIES_COOLDOWN_MS = 60 * 60 * 1000L
    private const val PIXIVISION_COOLDOWN_MS = 6 * 60 * 60 * 1000L
    private const val UPDATE_COOLDOWN_MS = 6 * 60 * 60 * 1000L

    private const val ID_FOLLOW = 1001
    private const val ID_SERIES = 1002
    private const val ID_PIXIVISION = 1003
    private const val ID_UPDATE = 1004

    /** 按当前偏好重排闹钟：任一项后台提醒开着就排，全关就取消。 */
    fun sync(context: Context) {
        val app = context.applicationContext
        if (NotifySettings.isBackgroundEnabledInPrefs(app)) schedule(app) else cancel(app)
    }

    /** 排下一次检查；重复调用会覆盖同一个 PendingIntent，不会叠闹钟。 */
    fun schedule(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val intervalMs = NotifySettings.intervalInPrefs(context) * 60 * 1000L
        val now = SystemClock.elapsedRealtime()
        runCatching {
            manager.setInexactRepeating(
                AlarmManager.ELAPSED_REALTIME,
                now + FIRST_DELAY_MS,
                intervalMs,
                pending(context),
            )
        }
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(ACTION_CHECK)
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

    internal suspend fun check(context: Context, retry: Boolean): FollowCheckResult {
        val app = context.applicationContext
        if (!NotifySettings.isBackgroundEnabledInPrefs(app) || NotifySettings.isQuietNow(app) ||
            NotifySettings.isWifiOnlyBlocked(app)
        ) {
            return FollowCheckResult.Skipped
        }
        // WorkManager 可以在界面启动前单独唤起进程。
        val prefs = prefs(app)
        var result = FollowCheckResult.Skipped
        suspend fun run(
            enabledKey: String,
            lastKey: String,
            cooldown: Long,
            task: suspend (Context, SharedPreferences) -> FollowCheckResult,
        ) {
            if (!prefs.getBoolean(enabledKey, false)) return
            val outcome = runFollowCheck(
                lastSuccess = prefs.getLong(lastKey, 0L),
                cooldownMs = cooldown,
                recordSuccess = { prefs.edit { putLong(lastKey, it) } },
            ) { task(app, prefs) }
            result = result.merge(outcome)
        }
        // 关注时间线平时由闹钟控制频率；其他项失败重试时不重复拉取已成功的时间线。
        val followCooldown = if (retry) NotifySettings.intervalInPrefs(app) * 60_000L else 0L
        AuthManager.init(app)
        run(PrefsKeys.FOLLOW_NOTIFY, PrefsKeys.followLastCheck(FollowFeed.owner), followCooldown, ::checkFollow)
        run(PrefsKeys.SERIES_NOTIFY, PrefsKeys.seriesLastCheck(SeriesApi.owner), SERIES_COOLDOWN_MS, ::checkSeries)
        run(PrefsKeys.PIXIVISION_NOTIFY, PrefsKeys.PIXIVISION_LAST_CHECK, PIXIVISION_COOLDOWN_MS, ::checkPixivision)
        run(PrefsKeys.UPDATE_NOTIFY, PrefsKeys.UPDATE_LAST_CHECK, UPDATE_COOLDOWN_MS, ::checkUpdate)
        return result
    }

    // ── 关注画师新作 ──────────────────────────────────────────

    private suspend fun checkFollow(context: Context, prefs: SharedPreferences): FollowCheckResult {
        AuthManager.init(context)
        MuteStore.init(context)
        val owner = FollowFeed.owner.takeIf { it > 0 } ?: return FollowCheckResult.Skipped
        val items = FollowFeed.load(owner).entries.map { it.work }.filter { visibleUnderPrefs(context, it) }
        currentCoroutineContext().ensureActive()
        if (owner != FollowFeed.owner) return FollowCheckResult.Skipped
        if (items.isEmpty()) return FollowCheckResult.Completed
        // 旧版全局集合没有 UID，首次检查为当前账号重新建立基线。
        val key = PrefsKeys.followSeen(owner)
        val seen = JsonPrefs.readStrings(prefs, key)
        val fresh = items.filter { it.id.toString() !in seen }
        // 第一次跑：只记基线，不一次性弹一堆旧作品
        val baselineOnly = seen.isEmpty()
        val merged = (items.map { it.id.toString() } + seen).distinct().take(KEEP_SEEN)
        if (baselineOnly || fresh.isEmpty()) {
            JsonPrefs.writeStrings(prefs, key, merged)
            return FollowCheckResult.Completed
        }
        val first = fresh.first()
        val title = if (fresh.size == 1) {
            I18n.t(R.string.posted_something_new, first.userName)
        } else {
            I18n.quantity(R.plurals.followed_artist_new_works, fresh.size)
        }
        val detail = fresh.take(5).joinToString("\n") { "${it.userName}：${it.title}" }
        post(
            context = context,
            channelId = CHANNEL_FOLLOW,
            channelName = I18n.t(R.string.new_from_artists_follow),
            channelDescription = I18n.t(R.string.alerts_when_artists_follow_post),
            id = ID_FOLLOW,
            title = title,
            text = "${first.userName}：${first.title}",
            detail = detail,
            tap = tap(context, first.id.toInt(), "https://www.pixiv.net/artworks/${first.id}"),
        )
        JsonPrefs.writeStrings(prefs, key, merged)
        return FollowCheckResult.Completed
    }

    /** 后台进程里没有 Compose 状态，直接照偏好文件判定 R-18 / AI。 */
    private fun visibleUnderPrefs(context: Context, illust: Illust): Boolean {
        val prefs = context.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
        if (MuteStore.hidden(illust.id, illust.userId, illust.tags)) return false
        if (illust.aiType == 2 && !prefs.getBoolean(PrefsKeys.SHOW_AI, true)) return false
        val rating = when {
            illust.xRestrict > 0 -> illust.xRestrict
            illust.tags.any { it.equals("R-18G", ignoreCase = true) } -> 2
            illust.tags.any { it.equals("R-18", ignoreCase = true) } -> 1
            else -> 0
        }
        val range = ContentFilter.allowedRange(
            r18Enabled = prefs.getBoolean(PrefsKeys.R18_ENABLED, false),
            r18gEnabled = prefs.getBoolean(PrefsKeys.R18G_ENABLED, false),
            scopeId = prefs.getInt(PrefsKeys.R18_SCOPE, R18Scope.DEFAULT.id),
        )
        return rating in range
    }

    // ── 追更小说 / 漫画连载 ──────────────────────────────────

    private suspend fun checkSeries(context: Context, prefs: SharedPreferences): FollowCheckResult {
        AuthManager.init(context)
        MuteStore.init(context)
        AppSettings.init(context)
        if (!AppSettings.effectiveLocalSeries) return FollowCheckResult.Skipped
        SeriesStore.init(context)
        val owner = SeriesApi.owner
        val refreshed = mutableSetOf<String>()
        val result = SeriesStore.checkUpdates { refreshed += it }
        currentCoroutineContext().ensureActive()
        if (refreshed.isEmpty()) return result
        if (owner != SeriesApi.owner) return FollowCheckResult.Skipped
        val filter = SeriesFilter.current()
        val entries = SeriesLibrary.shelf(SeriesStore.state.value.values, owner, filter)
        val stored = prefs.getStringSet(PrefsKeys.SERIES_SEEN, emptySet()).orEmpty()
        val seen = stored.mapNotNull { line ->
            val key = line.substringBefore('=', "")
            val id = line.substringAfter('=', "").toLongOrNull() ?: return@mapNotNull null
            key.takeIf { it.isNotEmpty() }?.let { it to id }
        }.toMap()
        val fresh = mutableListOf<Pair<SeriesEntry, SeriesLatest>>()
        val updated = stored.filterNotTo(mutableSetOf()) { it.startsWith("$owner/") }
        entries.forEach { entry ->
            val old = seen[entry.key]
            // 部分失败时保留原基线，成功项本轮就通知，重试时不会再弹。
            if (entry.key !in refreshed) {
                if (old != null) updated += "${entry.key}=$old"
                return@forEach
            }
            val latest = entry.latest ?: return@forEach
            updated += "${entry.key}=${latest.id}"
            if (old != null && old > 0 && old != latest.id) fresh += entry to latest
        }
        if (fresh.isEmpty()) {
            prefs.edit { putStringSet(PrefsKeys.SERIES_SEEN, updated) }
            return result
        }
        val first = fresh.first()
        val title = if (fresh.size == 1) {
            I18n.t(R.string.has_new_chapter, first.first.ref.title.ifBlank { I18n.t(R.string.followed_series) })
        } else {
            I18n.quantity(R.plurals.followed_series_updated, fresh.size)
        }
        val detail = fresh.take(5).joinToString("\n") { (entry, latest) ->
            "《${entry.ref.title}》：${latest.title}"
        }
        post(
            context = context,
            channelId = CHANNEL_SERIES,
            channelName = I18n.t(R.string.series_update_notification),
            channelDescription = I18n.t(R.string.series_notification_description),
            id = ID_SERIES,
            title = title,
            text = first.second.title,
            detail = detail,
            tap = tap(context, ID_SERIES, "pexiov://series/${first.first.ref.key}"),
        )
        prefs.edit { putStringSet(PrefsKeys.SERIES_SEEN, updated) }
        return result
    }

    // ── Pixivision 特辑 ──────────────────────────────────────

    private suspend fun checkPixivision(context: Context, prefs: SharedPreferences): FollowCheckResult {
        val items = PixivisionApi.list(12)
        currentCoroutineContext().ensureActive()
        // 首页没有卡片意味着网络请求或页面解析失败。
        if (items.isEmpty()) return FollowCheckResult.Failed
        val seen = if (prefs.contains(PrefsKeys.PIXIVISION_RECENT)) {
            JsonPrefs.readStrings(prefs, PrefsKeys.PIXIVISION_RECENT)
        } else {
            prefs.getStringSet(PrefsKeys.PIXIVISION_SEEN, emptySet()).orEmpty().toList()
        }
        val fresh = items.filter { it.id.toString() !in seen }
        val merged = (items.map { it.id.toString() } + seen).distinct().take(KEEP_SEEN)
        if (seen.isEmpty() || fresh.isEmpty()) {
            JsonPrefs.writeStrings(prefs, PrefsKeys.PIXIVISION_RECENT, merged)
            return FollowCheckResult.Completed
        }
        val first = fresh.first()
        val title = if (fresh.size == 1) {
            I18n.t(R.string.new_pixivision_feature)
        } else {
            I18n.quantity(R.plurals.new_features_count, fresh.size)
        }
        val detail = fresh.take(5).joinToString("\n") { it.title }
        post(
            context = context,
            channelId = CHANNEL_PIXIVISION,
            channelName = I18n.t(R.string.pixivision_features),
            channelDescription = I18n.t(R.string.pixivision_channel_summary),
            id = ID_PIXIVISION,
            title = title,
            text = first.title,
            detail = detail,
            tap = tap(context, ID_PIXIVISION, first.url),
        )
        JsonPrefs.writeStrings(prefs, PrefsKeys.PIXIVISION_RECENT, merged)
        return FollowCheckResult.Completed
    }

    // ── 应用更新 ─────────────────────────────────────────────

    private suspend fun checkUpdate(context: Context, prefs: SharedPreferences): FollowCheckResult {
        val info = UpdateChecker.latest().getOrThrow()
        currentCoroutineContext().ensureActive()
        if (!UpdateChecker.isNewer(info.tag, BuildConfig.VERSION_NAME)) return FollowCheckResult.Completed
        if (prefs.getString(PrefsKeys.UPDATE_NOTIFIED_TAG, null) == info.tag) return FollowCheckResult.Completed
        post(
            context = context,
            channelId = CHANNEL_UPDATE,
            channelName = I18n.t(R.string.app_updates),
            channelDescription = I18n.t(R.string.alerts_when_new_version_found),
            id = ID_UPDATE,
            title = I18n.t(R.string.new_version_available, info.version),
            text = I18n.t(R.string.tap_open_release_page),
            detail = info.notes.take(300).ifBlank { I18n.t(R.string.tap_open_release_page) },
            tap = tap(context, ID_UPDATE, info.pageUrl),
        )
        prefs.edit { putString(PrefsKeys.UPDATE_NOTIFIED_TAG, info.tag) }
        return FollowCheckResult.Completed
    }

    // ── 通知发送 ─────────────────────────────────────────────

    private fun tap(context: Context, requestCode: Int, link: String): PendingIntent {
        val intent = Intent(Intent.ACTION_VIEW, link.toUri())
            .setClass(context, MainActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun post(
        context: Context,
        channelId: String,
        channelName: String,
        channelDescription: String,
        id: Int,
        title: String,
        text: String,
        detail: String,
        tap: PendingIntent,
    ) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(channelId, channelName, NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = channelDescription },
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(tap)
            .build()
        manager.notify(id, notification)
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PrefsKeys.FILE_NOTIFY, Context.MODE_PRIVATE)
}
