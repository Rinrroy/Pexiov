package com.nexio.pixiv.data

import android.os.Build
import androidx.core.content.edit
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.BuildConfig
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * 匿名使用统计：只记事件名和少量分类属性（搜索类型、作品类型等），
 * 不记搜索词、不记账号、不记具体作品或作者。
 *
 * 与反馈系统共用一个后端（pexiov.top 的 /api/analytics/events）：
 * - 事件先在本地攒批（最多 [MAX_PENDING] 条，落盘防丢），够 [FLUSH_THRESHOLD] 条或到点自动上传；
 * - 每批最多 [MAX_BATCH] 条，服务端按事件 id 幂等去重，失败后 60 秒再试；
 * - 关掉「匿名使用统计」后立刻停止记录并清空待发送队列。
 */
object Analytics {
    private const val BASE_URL = "https://pexiov.top/api/analytics/events"
    private const val MAX_PENDING = 200
    private const val MAX_BATCH = 50
    private const val FLUSH_THRESHOLD = 20
    private const val FLUSH_DELAY_MS = 20_000L
    private const val RETRY_DELAY_MS = 60_000L
    private val JSON = "application/json; charset=utf-8".toMediaType()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val pending = ArrayList<JsonObject>()
    private var loaded = false
    private var flushJob: Job? = null

    /** 记一条事件；[props] 只放分类值（字符串 / 数字 / 布尔），不要放搜索词、账号等用户内容。 */
    fun log(name: String, props: Map<String, Any> = emptyMap(), immediate: Boolean = false) {
        if (!AppSettings.analyticsEnabled || !PrivacyConsent.consented) return
        scope.launch {
            mutex.withLock {
                loadLocked()
                pending.add(eventOf(name, props))
                while (pending.size > MAX_PENDING) pending.removeAt(0)
                persistLocked()
                scheduleFlushLocked(if (immediate || pending.size >= FLUSH_THRESHOLD) 0L else FLUSH_DELAY_MS)
            }
        }
    }

    /** 用户关掉统计时调用：丢弃还没发出去的事件。 */
    fun clear() {
        scope.launch {
            mutex.withLock {
                loadLocked()
                pending.clear()
                persistLocked()
                flushJob?.cancel()
                flushJob = null
            }
        }
    }

    private fun eventOf(name: String, props: Map<String, Any>): JsonObject = JsonObject().apply {
        addProperty("id", UUID.randomUUID().toString().replace("-", "").take(16))
        addProperty("name", name)
        addProperty("t", System.currentTimeMillis() / 1000)
        if (props.isNotEmpty()) {
            val p = JsonObject()
            props.forEach { (key, value) ->
                when (value) {
                    is Boolean -> p.addProperty(key, value)
                    is Number -> p.addProperty(key, value.toLong())
                    else -> p.addProperty(key, value.toString().take(48))
                }
            }
            add("p", p)
        }
    }

    private fun loadLocked() {
        if (loaded) return
        loaded = true
        val raw = AppSettings.prefs().getString(PrefsKeys.ANALYTICS_PENDING, null) ?: return
        val parsed = runCatching { JsonParser.parseString(raw) }.getOrNull()
        val array = parsed?.takeIf { it.isJsonArray }?.asJsonArray ?: return
        array.forEach { element ->
            if (pending.size < MAX_PENDING) {
                element.takeIf { it.isJsonObject }?.asJsonObject?.let { pending.add(it) }
            }
        }
    }

    private fun persistLocked() {
        val array = JsonArray()
        pending.forEach { array.add(it) }
        AppSettings.prefs().edit { putString(PrefsKeys.ANALYTICS_PENDING, array.toString()) }
    }

    private fun scheduleFlushLocked(delayMs: Long) {
        if (flushJob?.isActive == true) return
        flushJob = scope.launch {
            delay(delayMs)
            flushOnce()
        }
    }

    private suspend fun flushOnce() {
        val batch = mutex.withLock {
            loadLocked()
            if (!AppSettings.analyticsEnabled || !PrivacyConsent.consented) {
                // 已关闭统计或撤回同意：丢掉积压，不再上传
                pending.clear()
                persistLocked()
                flushJob = null
                return
            }
            pending.take(MAX_BATCH).map { it.deepCopy() }
        }
        if (batch.isEmpty()) {
            mutex.withLock { flushJob = null }
            return
        }
        val sent = post(batch)
        mutex.withLock {
            if (sent) {
                val ids = batch.mapNotNull { it.get("id")?.takeIf { p -> p.isJsonPrimitive }?.asString }.toHashSet()
                pending.removeAll { it.get("id")?.takeIf { p -> p.isJsonPrimitive }?.asString in ids }
                persistLocked()
            }
            flushJob = null
            if (pending.isNotEmpty() && AppSettings.analyticsEnabled && PrivacyConsent.consented) {
                scheduleFlushLocked(
                    when {
                        !sent -> RETRY_DELAY_MS
                        pending.size >= FLUSH_THRESHOLD -> 0L
                        else -> FLUSH_DELAY_MS
                    },
                )
            }
        }
    }

    /** 上传一批事件；2xx 即算送达（含服务端判定重复）。 */
    private fun post(batch: List<JsonObject>): Boolean = runCatching {
        val payload = JsonObject().apply {
            addProperty("device_id", FeedbackClient.deviceId())
            addProperty("app_version", BuildConfig.VERSION_NAME)
            addProperty("platform", "Android")
            addProperty("os_version", Build.VERSION.RELEASE.orEmpty())
            addProperty("device_model", Build.MODEL.orEmpty())
            addProperty("locale", I18n.locale.toLanguageTag())
            add("events", JsonArray().apply { batch.forEach { add(it) } })
        }
        val request = Request.Builder()
            .url(BASE_URL)
            .post(AppJson.gson.toJson(payload).toRequestBody(JSON))
            .build()
        AppHttp.client.newCall(request).execute().use { it.isSuccessful }
    }.getOrDefault(false)
}
