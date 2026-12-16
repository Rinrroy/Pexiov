package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * AI 翻译的配置与调用（OpenAI 兼容的 /v1/chat/completions）。
 *
 * 与 NexioSchedule 的云端接入同一套思路：地址 / 密钥 / 模型都放本地 prefs，由用户自己填，
 * 应用不内置任何 key，也不经第三方中转。换服务商只要改 endpoint，只要它兼容 chat/completions。
 */
object AiSettings {
    private lateinit var prefs: SharedPreferences

    /** 默认目标语言是简体中文（原文多为日文）。 */
    var enabled by mutableStateOf(false)
    var endpoint by mutableStateOf(DEFAULT_ENDPOINT)
    var apiKey by mutableStateOf("")
    var model by mutableStateOf(DEFAULT_MODEL)
    var targetLang by mutableStateOf("简体中文")

    const val DEFAULT_ENDPOINT = "https://api.openai.com/v1/chat/completions"
    const val DEFAULT_MODEL = "gpt-4o-mini"

    private const val KEY_ENABLED = "ai_translate_enabled"
    private const val KEY_ENDPOINT = "ai_translate_endpoint"
    private const val KEY_API_KEY = "ai_translate_key"
    private const val KEY_MODEL = "ai_translate_model"
    private const val KEY_TARGET = "ai_translate_target"

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
        enabled = prefs.getBoolean(KEY_ENABLED, false)
        endpoint = prefs.getString(KEY_ENDPOINT, DEFAULT_ENDPOINT).orEmpty().ifBlank { DEFAULT_ENDPOINT }
        apiKey = prefs.getString(KEY_API_KEY, "").orEmpty()
        model = prefs.getString(KEY_MODEL, DEFAULT_MODEL).orEmpty().ifBlank { DEFAULT_MODEL }
        targetLang = prefs.getString(KEY_TARGET, "简体中文").orEmpty().ifBlank { "简体中文" }
    }

    /**
     * 规范化成完整的 chat/completions 地址：
     * 用户常常只填 `http://host:port/v1` 或者 base 地址，直接拼上后缀才不会 404。
     */
    fun chatUrl(): String {
        val base = endpoint.trim().trimEnd('/')
        if (base.isEmpty()) return DEFAULT_ENDPOINT
        return when {
            base.contains("/chat/completions") -> base
            base.endsWith("/v1") -> "$base/chat/completions"
            else -> "$base/v1/chat/completions"
        }
    }

    /** 模型列表地址（`/models`）。 */
    fun modelsUrl(): String = chatUrl().substringBefore("/chat/completions") + "/models"

    /** 配置补齐了吗（地址 + key + 模型）。 */
    fun isReady(): Boolean = enabled && endpoint.isNotBlank() && apiKey.isNotBlank() && model.isNotBlank()

    fun update(
        enabled: Boolean = this.enabled,
        endpoint: String = this.endpoint,
        apiKey: String = this.apiKey,
        model: String = this.model,
        targetLang: String = this.targetLang,
    ) {
        this.enabled = enabled
        this.endpoint = endpoint.ifBlank { DEFAULT_ENDPOINT }
        this.apiKey = apiKey
        this.model = model.ifBlank { DEFAULT_MODEL }
        this.targetLang = targetLang.ifBlank { "简体中文" }
        prefs.edit()
            .putBoolean(KEY_ENABLED, this.enabled)
            .putString(KEY_ENDPOINT, this.endpoint)
            .putString(KEY_API_KEY, this.apiKey)
            .putString(KEY_MODEL, this.model)
            .putString(KEY_TARGET, this.targetLang)
            .apply()
    }
}

/** 调 AI 翻译小说正文：按段落分批，保留段落结构，结果与原文行数对齐。 */
object AiTranslator {

    private val JSON = "application/json; charset=utf-8".toMediaType()

    /**
     * 把 [text] 翻成 [AiSettings.targetLang]。
     * 长文按空行切块后分批请求，每批尽量控制在 [maxCharsPerBatch] 以内；
     * 每批之间用 `\u0000` 占位保持段落数不变。
     */
    suspend fun translateNovel(
        text: String,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            check(AiSettings.isReady()) { "AI 翻译还没配置" }
            val blocks = splitBlocks(text)
            check(blocks.isNotEmpty()) { "没有可翻译的正文" }
            val batches = batch(blocks)
            val pieces = ArrayList<String>(batches.size)
            batches.forEachIndexed { index, chunk ->
                pieces += translateChunk(chunk.joinToString("\n\u0000\n"))
                onProgress(index + 1, batches.size)
            }
            pieces.joinToString("\n\u0000\n")
        }
    }

    private fun splitBlocks(text: String): List<String> =
        text.split("\n").map { it.trimEnd() }.filter { it.isNotBlank() }

    private fun batch(blocks: List<String>, maxCharsPerBatch: Int = 1800): List<List<String>> {
        val result = ArrayList<List<String>>()
        var current = ArrayList<String>()
        var size = 0
        for (block in blocks) {
            if (size + block.length > maxCharsPerBatch && current.isNotEmpty()) {
                result += current
                current = ArrayList()
                size = 0
            }
            current += block
            size += block.length
        }
        if (current.isNotEmpty()) result += current
        return result
    }

    private fun translateChunk(chunk: String): String {
        val client = AppHttp.newBuilder()
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
        val prompt = buildString {
            append("把下面的小说片段翻译成")
            append(AiSettings.targetLang)
            append("。要求：\n")
            append("1. 只输出译文，不要解释、不要加标题；\n")
            append("2. 段落之间用一个 \\u0000 分隔符原样保留（我用来对齐段落）；\n")
            append("3. 人名、专有名词保持原有写法。\n\n")
            append(chunk)
        }
        val payload = buildJson(prompt)
        val request = Request.Builder()
            .url(AiSettings.chatUrl())
            .header("Authorization", "Bearer ${AiSettings.apiKey}")
            .header("Content-Type", "application/json")
            .post(payload.toRequestBody(JSON))
            .build()
        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                error("翻译失败 HTTP ${response.code}：${body.take(160)}")
            }
            return extractContent(body)
        }
    }

    /**
     * 请求体交给 Gson 序列化。
     * 手写字符串拼 JSON 时，prompt 里的 `\u0000`（段落分隔符）没被转义，服务端会直接报
     * 「请求体不是合法的 JSON 对象」—— 这是之前翻译失败的真正原因。
     */
    internal fun buildJson(prompt: String, model: String = AiSettings.model): String {
        val root = com.google.gson.JsonObject()
        root.addProperty("model", model)
        root.addProperty("temperature", 0.3)
        val messages = com.google.gson.JsonArray()
        messages.add(
            com.google.gson.JsonObject().apply {
                addProperty("role", "user")
                addProperty("content", prompt)
            },
        )
        root.add("messages", messages)
        return AppJson.gson.toJson(root)
    }

    /** 拉取可用模型（OpenAI 兼容的 `/models`），给设置页手动选。 */
    suspend fun fetchModels(): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            check(AiSettings.apiKey.isNotBlank()) { "先填 API Key" }
            val request = Request.Builder()
                .url(AiSettings.modelsUrl())
                .header("Authorization", "Bearer ${AiSettings.apiKey}")
                .build()
            AppHttp.newBuilder()
                .readTimeout(30, TimeUnit.SECONDS)
                .build()
                .newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    check(response.isSuccessful) { "HTTP ${response.code}：${body.take(120)}" }
                    parseModels(body)
                }
        }
    }

    /** 解析 `/models` 响应里的 `data[].id`。 */
    internal fun parseModels(body: String): List<String> {
        val root = runCatching { com.google.gson.JsonParser.parseString(body).asJsonObject }.getOrNull()
            ?: error("响应不是 JSON")
        val data = root.getAsJsonArray("data") ?: return emptyList()
        return data.mapNotNull { element ->
            element.asJsonObject?.get("id")?.takeIf { !it.isJsonNull }?.asString
        }.filter { it.isNotBlank() }.sorted()
    }

    /** 从 chat/completions 响应里取 `choices[0].message.content`。 */
    internal fun extractContent(body: String): String {
        val root = runCatching { com.google.gson.JsonParser.parseString(body).asJsonObject }.getOrNull()
            ?: error("响应不是 JSON")
        root.getAsJsonArray("choices")?.firstOrNull()?.asJsonObject
            ?.getAsJsonObject("message")?.get("content")?.takeIf { !it.isJsonNull }?.asString
            ?.let { return it.trim() }
        val message = root.get("error")?.asJsonObject?.get("message")?.asString
        error(message ?: "响应里没有译文")
    }
}
