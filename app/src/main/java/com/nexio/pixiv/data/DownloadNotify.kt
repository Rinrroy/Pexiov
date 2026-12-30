package com.nexio.pixiv.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.nexio.pixiv.MainActivity
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t

/** 本轮只统计实际排过队的页。失败页挡住同作品后续页时也要结束进度通知。 */
internal class DownloadRound {
    private val keys = hashSetOf<String>()
    var runnable = false
        private set

    fun update(state: DownloadState): List<DownloadPage> {
        runnable = false
        state.runnablePages().forEach {
            keys.add(it.key)
            runnable = true
        }
        val round = state.pages.filter { it.key in keys }
        if (!runnable) keys.clear()
        return round
    }
}

/**
 * 下载通知：后台下载时挂一条常驻进度，全部下完 / 失败后再各说一声。
 *
 * 跟着 [DownloadQueue] 的队列状态走：进度按页数算，不跟着字节刷新，
 * 免得通知栏一秒钟抖好几次。
 */
internal object DownloadNotify {
    private const val CHANNEL_PROGRESS = "download_progress"
    private const val CHANNEL_RESULT = "download_result"
    private const val ID_PROGRESS = 2001
    private const val ID_DONE = 2002
    private const val ID_FAILURE = 2003

    private val round = DownloadRound()

    private var channelLocale: java.util.Locale? = null

    /** 队列状态变化时调用（下载开始、每页结束、暂停、重试、清空）。 */
    @Synchronized
    fun sync(context: Context, state: DownloadState) {
        val app = context.applicationContext
        val manager = app.getSystemService(NotificationManager::class.java) ?: return
        val pages = round.update(state)

        val enabled = NotifySettings.downloadEnabledInPrefs(app) && canNotify(app)
        if (!enabled) {
            runCatching {
                manager.cancel(ID_PROGRESS)
                manager.cancel(ID_DONE)
                manager.cancel(ID_FAILURE)
            }
            return
        }
        if (round.runnable) {
            val done = pages.count { it.saved }
            val total = pages.size
            ensureChannels(app)
            val notification = NotificationCompat.Builder(app, CHANNEL_PROGRESS)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(if (state.paused) t(R.string.download_paused) else t(R.string.download_in_progress))
                .setContentText(t(R.string.download_saved_progress, done, total))
                .setProgress(total, done, false)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .setContentIntent(openDownloads(app))
                .build()
            runCatching { manager.notify(ID_PROGRESS, notification) }
        } else {
            runCatching { manager.cancel(ID_PROGRESS) }
            val newlyFailed = pages.filter { it.failure != null }
            val newlySaved = pages.filter { it.saved }
            if (newlyFailed.isNotEmpty()) notifyFailure(app, manager, newlyFailed)
            if (newlySaved.isNotEmpty()) notifyDone(app, manager, newlySaved)
        }
    }

    /** 关掉开关时把还挂着的进度条一起撤掉。 */
    @Synchronized
    fun cancel(context: Context) {
        val manager = context.applicationContext.getSystemService(NotificationManager::class.java) ?: return
        runCatching {
            manager.cancel(ID_PROGRESS)
            manager.cancel(ID_DONE)
            manager.cancel(ID_FAILURE)
        }
    }

    private fun notifyDone(context: Context, manager: NotificationManager, pages: List<DownloadPage>) {
        ensureChannels(context)
        val first = pages.first()
        val title = if (pages.size == 1) t(R.string.download_complete) else I18n.quantity(R.plurals.all_images_saved, pages.size)
        val text = if (pages.size == 1) first.title else t(R.string.latest, first.title)
        val notification = NotificationCompat.Builder(context, CHANNEL_RESULT)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openDownloads(context))
            .build()
        runCatching { manager.notify(ID_DONE, notification) }
    }

    private fun notifyFailure(context: Context, manager: NotificationManager, pages: List<DownloadPage>) {
        ensureChannels(context)
        val first = pages.first()
        val title = if (pages.size == 1) t(R.string.one_image_failed_save) else I18n.quantity(R.plurals.images_failed_save, pages.size)
        val text = t(R.string.download_failed_detail, first.title, first.failure?.let(::downloadLabel) ?: t(R.string.download_failed))
        val notification = NotificationCompat.Builder(context, CHANNEL_RESULT)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openDownloads(context))
            .build()
        runCatching { manager.notify(ID_FAILURE, notification) }
    }

    private fun openDownloads(context: Context): PendingIntent {
        val intent = Intent(Intent.ACTION_VIEW, "pexiov://downloads".toUri())
            .setClass(context, MainActivity::class.java)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP,
            )
        return PendingIntent.getActivity(
            context,
            ID_PROGRESS,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun canNotify(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun ensureChannels(context: Context) {
        // 同一语言只注册一次，切换语言后用原渠道 ID 更新名称和说明。
        val locale = I18n.locale
        if (channelLocale == locale) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val progress = NotificationChannel(CHANNEL_PROGRESS, t(R.string.download_progress), NotificationManager.IMPORTANCE_LOW)
            .apply {
                description = t(R.string.download_progress_channel)
                setSound(null, null)
                enableVibration(false)
            }
        val result = NotificationChannel(CHANNEL_RESULT, t(R.string.download_results), NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = t(R.string.download_notification_description) }
        manager.createNotificationChannels(listOf(progress, result))
        channelLocale = locale
    }
}
