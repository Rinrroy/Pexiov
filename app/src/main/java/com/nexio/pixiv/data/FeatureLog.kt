package com.nexio.pixiv.data

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.content.edit
import com.nexio.pixiv.BuildConfig
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors

/**
 * 功能轨迹 + 手动日志录制（移植自 NexioSchedule 的 CrashLogHelper / FeatureLog 方案）。
 *
 * - 日常：内存环形缓冲（最近 30 分钟、512 条），trace 只写内存，零磁盘 I/O；
 * - 录制：点「开始录制」后同一路 trace 增量刷盘（最多 30 分钟），手动结束 / 崩溃 / 进程被杀（下次启动补尾）
 *   都会自动结束并可以分享；未录制时不会常驻线程；
 * - 崩溃：未捕获异常写 crash_*.txt（设备信息 + 轨迹 + 堆栈 + logcat），并作为可分享的成品；
 * - 日志只保存在本机 filesDir/feature_logs，用户主动分享才会离开设备。
 */
object FeatureLog {

    private const val DIR = "feature_logs"
    private const val SHARE_DIR = "feature-logs"
    private const val MAX_CRASH_FILES = 12
    private const val MAX_STACK_CHARS = 80_000
    private const val TRACE_CAPACITY = 512

    /** 轨迹时间窗 / 单次录制时长上限：30 分钟。 */
    const val TRACE_WINDOW_MS = 30L * 60L * 1000L
    const val MAX_RECORD_MS = TRACE_WINDOW_MS

    private val lock = Any()
    private val traceTimes = LongArray(TRACE_CAPACITY)
    private val traceFeatures = arrayOfNulls<String>(TRACE_CAPACITY)
    private val traceEvents = arrayOfNulls<String>(TRACE_CAPACITY)
    private val traceDetails = arrayOfNulls<String>(TRACE_CAPACITY)
    private val traceSeqs = IntArray(TRACE_CAPACITY)
    private var traceWriteIndex = 0
    private var traceCount = 0
    private var traceSeq = 0

    // 懒创建：不录制就永远不会有这条常驻线程
    private val flushExecutor by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        Executors.newSingleThreadExecutor { r ->
            Thread(r, "feature-log-flush").apply { isDaemon = true }
        }
    }

    @Volatile
    private var lastFlushedSeq = 0

    @Volatile
    private var lastFlushAt = 0L

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var installed = false
    private var defaultHandler: Thread.UncaughtExceptionHandler? = null

    @Volatile
    var isRecording = false
        private set

    @Volatile
    var recordingStartedAt = 0L
        private set

    @Volatile
    var hasReadyRecording = false
        private set

    @Volatile
    var readyRecordingPath: String? = null
        private set

    @Volatile
    var readyReason = ""
        private set

    @Volatile
    var lastFeature = ""
        private set

    @Volatile
    var lastEvent = ""
        private set

    private val recoveryLock = Any()

    @Volatile
    private var recovered = false
    private val sessionStartedAt = System.currentTimeMillis()
    private val sessionId = UUID.randomUUID().toString().take(8)

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PrefsKeys.FILE_FEATURE_LOG, Context.MODE_PRIVATE)

    /**
     * 冷启动入口：只注册崩溃兜底，不在启动路径上碰磁盘（恢复上次被中断的录制丢到后台线程）。
     */
    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        appContext = app
        runCatching {
            defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    val wasRecording = isRecording
                    if (isRecording) stopRecording(app, "crash")
                    writeCrashFile(app, thread, throwable, wasRecording)
                }
                val prev = defaultHandler
                if (prev != null) prev.uncaughtException(thread, throwable) else Runtime.getRuntime().exit(2)
            }
        }
        Thread {
            runCatching { ensureRecovered(app) }
        }.apply {
            isDaemon = true
            name = "feature-log-boot"
        }.start()
    }

    /** 幂等恢复：读 [hasReadyRecording] 之前调用一次，保证后台线程没跑完也能拿到正确状态。 */
    fun ensureRecovered(context: Context) {
        if (recovered) return
        synchronized(recoveryLock) {
            if (recovered) return
            runCatching { recoverInterruptedRecording(context.applicationContext) }
            recovered = true
        }
    }

    /** 记录一条功能轨迹：只写内存环；录制中按 2 秒节流增量刷盘。 */
    fun trace(feature: String, event: String, detail: String = "") {
        lastFeature = feature
        lastEvent = event
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val i = traceWriteIndex
            traceTimes[i] = now
            traceFeatures[i] = feature
            traceEvents[i] = event
            traceDetails[i] = detail
            traceSeq += 1
            traceSeqs[i] = traceSeq
            traceWriteIndex = (i + 1) % TRACE_CAPACITY
            if (traceCount < TRACE_CAPACITY) traceCount++
        }
        if (isRecording && now - lastFlushAt >= 2000L) {
            lastFlushAt = now
            scheduleFlush()
        }
    }

    /** 仅录制中生效的详细流程日志；未录制时直接返回。 */
    fun traceFlow(feature: String, event: String, detail: String = "") {
        if (!isRecording) return
        trace(feature, event, detail)
    }

    fun startRecording(context: Context): Boolean {
        if (isRecording) return false
        val app = context.applicationContext
        appContext = app
        val dir = File(app.filesDir, DIR).apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
        val file = File(dir, "recording_$stamp.txt")
        val started = System.currentTimeMillis()
        recordingStartedAt = started
        lastFlushedSeq = 0
        lastFlushAt = 0L
        val wrote = runCatching {
            file.writeText(
                buildString {
                    appendLine("=== Pexiov 功能日志录制 ===")
                    appendLine("startedAt=${formatTime(started)}")
                    appendLine("maxRecordMin=${MAX_RECORD_MS / 60000}")
                    appendLine(deviceInfo(app))
                    appendLine("=== traces ===")
                },
            )
        }.isSuccess
        if (!wrote) return false
        // 只保留最新一份录制
        runCatching {
            dir.listFiles()
                ?.filter { it.isFile && it.name.startsWith("recording_") && it.absolutePath != file.absolutePath }
                ?.forEach { it.delete() }
        }
        prefs(app).edit {
            putBoolean(PrefsKeys.FEATURE_RECORDING_ACTIVE, true)
            putString(PrefsKeys.FEATURE_RECORDING_FILE, file.absolutePath)
            putLong(PrefsKeys.FEATURE_RECORDING_STARTED, started)
            remove(PrefsKeys.FEATURE_READY_FILE)
        }
        readyRecordingPath = file.absolutePath
        hasReadyRecording = false
        readyReason = "recording"
        isRecording = true
        trace("日志录制", "start", "file=${file.name}")
        scheduleFlush()
        return true
    }

    /** 结束录制：manual / crash / timeout_30min。结束后 [hasReadyRecording] = true，可分享。 */
    fun stopRecording(context: Context, reason: String = "manual"): Boolean {
        val app = context.applicationContext
        appContext = app
        val active = prefs(app).getBoolean(PrefsKeys.FEATURE_RECORDING_ACTIVE, false)
        if (!isRecording && !active) return false
        val path = prefs(app).getString(PrefsKeys.FEATURE_RECORDING_FILE, null) ?: readyRecordingPath
        flushTracesNow(path, final = true, endReason = reason)
        isRecording = false
        hasReadyRecording = true
        readyReason = reason
        readyRecordingPath = path
        prefs(app).edit {
            putBoolean(PrefsKeys.FEATURE_RECORDING_ACTIVE, false)
            if (path != null) putString(PrefsKeys.FEATURE_READY_FILE, path) else remove(PrefsKeys.FEATURE_READY_FILE)
            putString(PrefsKeys.FEATURE_READY_REASON, reason)
        }
        return path != null && File(path).exists()
    }

    fun recordingCountdown(seconds: Long): String {
        val duration = String.format(I18n.locale, "%d:%02d", seconds / 60, seconds % 60)
        return I18n.t(R.string.recording_left, duration)
    }

    fun recordingElapsedMs(): Long {
        if (!isRecording) return 0L
        return (System.currentTimeMillis() - recordingStartedAt).coerceAtMost(MAX_RECORD_MS)
    }

    fun recordingRemainingMs(): Long {
        if (!isRecording) return 0L
        return (MAX_RECORD_MS - recordingElapsedMs()).coerceAtLeast(0L)
    }

    /** 到 30 分钟自动结束。 */
    fun ensureRecordingNotExpired() {
        if (isRecording && recordingRemainingMs() <= 0L) {
            val ctx = appContext ?: return
            stopRecording(ctx, "timeout_30min")
        }
    }

    /** 分享成品录制（系统分享面板），没有成品时返回 false。 */
    fun shareReadyRecording(context: Context): Boolean {
        ensureRecovered(context)
        ensureRecordingNotExpired()
        val app = context.applicationContext
        val path = readyRecordingPath ?: prefs(app).getString(PrefsKeys.FEATURE_READY_FILE, null)
        if (path.isNullOrBlank() || !File(path).exists()) return false
        val base = runCatching { File(path).readText() }.getOrNull() ?: return false
        val body = buildString {
            append(base)
            appendLine()
            appendLine("=== readyReason=$readyReason ===")
            appendLine(deviceInfo(app))
            if (!base.contains("=== feature trace")) {
                appendLine()
                appendLine("=== live trace snapshot ===")
                appendLine(formatTrace())
            }
        }
        return runCatching {
            val dir = File(app.cacheDir, SHARE_DIR).apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val out = File(dir, "pexiov_log_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())}.txt")
            out.writeText(body)
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.updates", out)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, t(R.string.pexiov_activity_log))
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                putExtra(Intent.EXTRA_TEXT, if (body.length > 20_000) body.take(20_000) + "\n" + t(R.string.full_log_attached) else body)
            }
            app.startActivity(
                Intent.createChooser(send, t(R.string.share_activity_log)).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) },
            )
            true
        }.getOrDefault(false)
    }

    /** 最近 30 分钟的功能轨迹（纯文本，一行一条）。 */
    fun formatTrace(windowMs: Long = TRACE_WINDOW_MS): String {
        val cutoff = System.currentTimeMillis() - windowMs
        val lines = ArrayList<String>(64)
        synchronized(lock) {
            val n = traceCount
            val start = (traceWriteIndex - n + TRACE_CAPACITY) % TRACE_CAPACITY
            for (k in 0 until n) {
                val i = (start + k) % TRACE_CAPACITY
                val t = traceTimes[i]
                if (t < cutoff) continue
                val feature = traceFeatures[i] ?: continue
                val event = traceEvents[i].orEmpty()
                val detail = traceDetails[i].orEmpty()
                lines += if (detail.isEmpty()) {
                    "${formatTime(t)} [$feature] $event"
                } else {
                    "${formatTime(t)} [$feature] $event | $detail"
                }
            }
        }
        return if (lines.isEmpty()) "(最近 ${windowMs / 60000} 分钟没有轨迹)" else lines.joinToString("\n")
    }

    private fun recoverInterruptedRecording(context: Context) {
        val prefs = prefs(context)
        val active = prefs.getBoolean(PrefsKeys.FEATURE_RECORDING_ACTIVE, false)
        val path = prefs.getString(PrefsKeys.FEATURE_RECORDING_FILE, null)
        val ready = prefs.getString(PrefsKeys.FEATURE_READY_FILE, null)
        if (!ready.isNullOrBlank() && File(ready).exists()) {
            hasReadyRecording = true
            readyRecordingPath = ready
            readyReason = prefs.getString(PrefsKeys.FEATURE_READY_REASON, "previous").orEmpty()
        }
        if (active && !path.isNullOrBlank()) {
            // 上次进程被杀：给已刷盘的轨迹补个结束标记，分享按钮可点亮
            runCatching {
                File(path).appendText("\n=== auto_ended=process_killed at ${formatTime(System.currentTimeMillis())} ===\n")
            }
            isRecording = false
            hasReadyRecording = true
            readyRecordingPath = path
            readyReason = "process_killed"
            prefs.edit {
                putBoolean(PrefsKeys.FEATURE_RECORDING_ACTIVE, false)
                putString(PrefsKeys.FEATURE_READY_FILE, path)
                putString(PrefsKeys.FEATURE_READY_REASON, "process_killed")
            }
        }
    }

    private fun scheduleFlush() {
        val ctx = appContext ?: return
        val path = prefs(ctx).getString(PrefsKeys.FEATURE_RECORDING_FILE, null) ?: return
        flushExecutor.execute { runCatching { flushTracesNow(path, final = false, endReason = null) } }
    }

    private fun flushTracesNow(path: String?, final: Boolean, endReason: String?) {
        if (path.isNullOrBlank()) return
        val file = File(path)
        val from = lastFlushedSeq
        val snapshot = ArrayList<String>(64)
        var maxSeq = from
        synchronized(lock) {
            val n = traceCount
            val start = (traceWriteIndex - n + TRACE_CAPACITY) % TRACE_CAPACITY
            for (k in 0 until n) {
                val i = (start + k) % TRACE_CAPACITY
                val seq = traceSeqs[i]
                if (seq <= from) continue
                val feature = traceFeatures[i] ?: continue
                val event = traceEvents[i].orEmpty()
                val detail = traceDetails[i].orEmpty()
                snapshot += if (detail.isEmpty()) {
                    "${formatTime(traceTimes[i])} [$feature] $event"
                } else {
                    "${formatTime(traceTimes[i])} [$feature] $event | $detail"
                }
                if (seq > maxSeq) maxSeq = seq
            }
        }
        if (snapshot.isNotEmpty()) {
            runCatching { file.appendText(snapshot.joinToString("\n", postfix = "\n")) }
        }
        if (maxSeq > from) lastFlushedSeq = maxSeq
        if (final) {
            val reason = endReason ?: "manual"
            runCatching {
                file.appendText(
                    buildString {
                        appendLine()
                        appendLine("=== ended reason=$reason at ${formatTime(System.currentTimeMillis())} ===")
                        appendLine("lastFeature=$lastFeature lastEvent=$lastEvent")
                    },
                )
            }
        }
    }

    private fun writeCrashFile(context: Context, thread: Thread, throwable: Throwable, wasRecording: Boolean) {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.ROOT).format(Date())
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        var stack = sw.toString()
        if (stack.length > MAX_STACK_CHARS) stack = stack.take(MAX_STACK_CHARS) + "\n…truncated"
        val body = buildString {
            appendLine("=== Pexiov 崩溃报告 ===")
            appendLine("time=${formatTime(System.currentTimeMillis())}")
            appendLine("thread=${thread.name}")
            appendLine("throwable=${throwable::class.java.name}")
            appendLine("message=${throwable.message}")
            appendLine("lastFeature=$lastFeature lastEvent=$lastEvent wasRecording=$wasRecording")
            appendLine()
            appendLine(deviceInfo(context))
            appendLine()
            appendLine("=== feature trace (30 min) ===")
            appendLine(formatTrace())
            appendLine()
            appendLine("=== stack ===")
            appendLine(stack)
            appendLine()
            appendLine("=== logcat @ crash ===")
            appendLine(tryDumpLogcat(limit = 120))
        }
        val crashFile = File(dir, "crash_$stamp.txt")
        runCatching { crashFile.writeText(body) }
        runCatching {
            dir.listFiles()
                ?.filter { it.isFile && it.name.startsWith("crash_") && !it.name.endsWith("_mem.txt") }
                ?.sortedByDescending { it.name }
                ?.drop(MAX_CRASH_FILES)
                ?.forEach { it.delete() }
        }
        hasReadyRecording = true
        readyReason = "crash"
        readyRecordingPath = crashFile.absolutePath
        runCatching {
            prefs(context).edit {
                putString(PrefsKeys.FEATURE_READY_REASON, readyReason)
                putString(PrefsKeys.FEATURE_READY_FILE, crashFile.absolutePath)
            }
        }
    }

    private fun deviceInfo(context: Context): String = buildString {
        val pkg = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull()
        val rt = Runtime.getRuntime()
        val heapUsed = (rt.totalMemory() - rt.freeMemory()) / (1024f * 1024f)
        val heapMax = rt.maxMemory() / (1024f * 1024f)
        appendLine("app=${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("android=${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        appendLine("device=${Build.MANUFACTURER} ${Build.MODEL}")
        appendLine("abis=${Build.SUPPORTED_ABIS.joinToString(",")}")
        appendLine("locale=${Locale.getDefault().toLanguageTag()}")
        appendLine("sessionId=$sessionId uptimeMin=${(System.currentTimeMillis() - sessionStartedAt) / 60000}")
        appendLine("heap=${"%.1f".format(Locale.ROOT, heapUsed)}/${"%.1f".format(Locale.ROOT, heapMax)}MB")
        appendLine("package=${pkg?.packageName.orEmpty()}")
    }

    /** 抓一段 logcat（失败或超时就给空串，不影响崩溃上报）。 */
    private fun tryDumpLogcat(limit: Int = 200): String = runCatching {
        val process = ProcessBuilder("logcat", "-d", "-v", "time", "-t", limit.toString())
            .redirectErrorStream(true)
            .start()
        val done = process.waitFor(1200, java.util.concurrent.TimeUnit.MILLISECONDS)
        if (!done) {
            process.destroy()
            return@runCatching "(logcat timeout)"
        }
        val text = process.inputStream.bufferedReader().readText()
        if (text.length > 60_000) text.take(60_000) + "\n…truncated" else text
    }.getOrElse { "(logcat unavailable: ${it.javaClass.simpleName})" }

    private fun formatTime(millis: Long): String =
        SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.ROOT).format(Date(millis))
}
