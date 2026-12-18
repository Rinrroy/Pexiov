package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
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

    /** 不思考：给推理模型带 `enable_thinking=false`，翻译只输出结果、少等一大段推理。 */
    var noThinking by mutableStateOf(true)
    var rulesEnabled by mutableStateOf(false)
        private set
    var rules by mutableStateOf("")
        private set

    val activeRules: String get() = if (rulesEnabled) rules else ""

    fun saveRules(enabled: Boolean, text: String) {
        val normalized = TranslationRules.normalize(text)
        require(normalized.length <= TranslationRules.MAX_CHARS)
        rules = normalized
        rulesEnabled = enabled && rules.isNotBlank()
        prefs.edit()
            .putBoolean(PrefsKeys.TRANSLATION_RULES_ENABLED, rulesEnabled)
            .putString(PrefsKeys.TRANSLATION_RULES, rules)
            .apply()
    }

    const val DEFAULT_ENDPOINT = "https://api.openai.com/v1/chat/completions"
    const val DEFAULT_MODEL = "gpt-4o-mini"

    private const val KEY_ENABLED = "ai_translate_enabled"
    private const val KEY_ENDPOINT = "ai_translate_endpoint"
    private const val KEY_API_KEY = "ai_translate_key"
    private const val KEY_MODEL = "ai_translate_model"
    private const val KEY_TARGET = "ai_translate_target"
    private const val KEY_NO_THINKING = "ai_translate_no_thinking"

    fun init(context: Context) {
        prefs = context.getSharedPreferences(PrefsKeys.FILE_SETTINGS, Context.MODE_PRIVATE)
        enabled = prefs.getBoolean(KEY_ENABLED, false)
        endpoint = prefs.getString(KEY_ENDPOINT, DEFAULT_ENDPOINT).orEmpty().ifBlank { DEFAULT_ENDPOINT }
        val storedKey = prefs.getString(KEY_API_KEY, "").orEmpty()
        apiKey = SecurePrefs.decrypt(storedKey)
        // 老版本把 Key 明文放在 prefs 里，读到就顺手加密写回，用户不用重填
        if (storedKey.isNotEmpty() && !SecurePrefs.isEncrypted(storedKey)) {
            prefs.edit().putString(KEY_API_KEY, SecurePrefs.encrypt(storedKey)).apply()
        }
        model = prefs.getString(KEY_MODEL, DEFAULT_MODEL).orEmpty().ifBlank { DEFAULT_MODEL }
        targetLang = prefs.getString(KEY_TARGET, "简体中文").orEmpty().ifBlank { "简体中文" }
        noThinking = prefs.getBoolean(KEY_NO_THINKING, true)
        rules = prefs.getString(PrefsKeys.TRANSLATION_RULES, "").orEmpty()
        rulesEnabled = prefs.getBoolean(PrefsKeys.TRANSLATION_RULES_ENABLED, false) && rules.isNotBlank()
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
        noThinking: Boolean = this.noThinking,
    ) {
        this.enabled = enabled
        this.endpoint = endpoint.ifBlank { DEFAULT_ENDPOINT }
        this.apiKey = apiKey
        this.model = model.ifBlank { DEFAULT_MODEL }
        this.targetLang = targetLang.ifBlank { "简体中文" }
        this.noThinking = noThinking
        prefs.edit()
            .putBoolean(KEY_ENABLED, this.enabled)
            .putString(KEY_ENDPOINT, this.endpoint)
            .putString(KEY_API_KEY, SecurePrefs.encrypt(this.apiKey))
            .putString(KEY_MODEL, this.model)
            .putString(KEY_TARGET, this.targetLang)
            .putBoolean(KEY_NO_THINKING, this.noThinking)
            .apply()
    }
}

/** 调 AI 翻译小说正文：按段落分批，保留段落结构，结果与原文行数对齐。 */
object AiTranslator {

    private val JSON = "application/json; charset=utf-8".toMediaType()

    /** 纯文本分隔符：模型很乐意原样保留这种标记，比 \\u0000 稳。 */
    private const val MARKER = "[[P]]"

    /** 批次并发数：翻译几乎全是 I/O 等待，3 路比 2 路明显快，又不至于把接口顶到限流。 */
    private const val CONCURRENCY = 3

    /**
     * 把 [text] 翻成 [AiSettings.targetLang]，返回**逐段**译文。
     *
     * 段落之间用 [MARKER] 占位（纯文本，模型会原样保留），回来按它切分；
     * 批次并发 [CONCURRENCY] 路，长文不必一条一条排队等。
     * [onProgress] 的 done/total 以**段落**计（不是批次数），调用方可以直接写「已完成 N/M 段」。
     * 取消（协程被 cancel）时把 CancellationException 原样抛出，不能包成失败结果。
     */
    suspend fun translateNovel(
        text: String,
        rules: String = AiSettings.activeRules,
        targetLang: String = AiSettings.targetLang,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): Result<List<String>> = withContext(Dispatchers.IO) {
        try {
            check(AiSettings.isReady()) { "AI 翻译还没配置" }
            val config = TranslationRequest(
                AiSettings.chatUrl(),
                AiSettings.apiKey,
                AiSettings.model,
                AiSettings.noThinking,
                targetLang,
                rules,
            )
            val blocks = splitBlocks(text)
            check(blocks.isNotEmpty()) { "没有可翻译的正文" }
            val batches = batch(blocks)
            val totalBlocks = blocks.size
            val doneBlocks = java.util.concurrent.atomic.AtomicInteger(0)
            val semaphore = Semaphore(CONCURRENCY)
            val paragraphs = coroutineScope {
                val jobs = batches.mapIndexed { index, chunk ->
                    async {
                        semaphore.withPermit {
                            ensureActive()
                            val pieces = translateBatch(chunk, config)
                            val done = doneBlocks.addAndGet(chunk.size)
                            onProgress(done, totalBlocks)
                            index to pieces
                        }
                    }
                }
                jobs.awaitAll().sortedBy { it.first }.flatMap { it.second }
            }
            Result.success(paragraphs)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    private fun splitBlocks(text: String): List<String> =
        text.split("\n").map { it.trimEnd() }.filter { it.isNotBlank() }

    private fun batch(blocks: List<String>, maxCharsPerBatch: Int = 900): List<List<String>> {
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

    // 整篇翻译使用同一份配置，避免切换接口时把旧规则或密钥发给新地址。
    private class TranslationRequest(
        val url: String,
        val key: String,
        val model: String,
        val noThinking: Boolean,
        val language: String,
        val rules: String,
    )

    private suspend fun translateBatch(blocks: List<String>, config: TranslationRequest): List<String> {
        val chunk = blocks.joinToString("\n$MARKER\n")
        val client = AppHttp.base.newBuilder()
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
        val prompt = buildString {
            append("你是专业小说翻译。把下面的原文翻译成")
            append(config.language)
            append("。\n要求：\n")
            append("1. 只输出译文本身，不要解释、不要前言后语、不要代码块或引号；\n")
            append("2. 原文用 $MARKER 分隔段落，译文也要逐段对应，段与段之间只放一个 $MARKER（独占一行），不要多也不要少；\n")
            append("3. 每段开头不要加空格或缩进，段落内部也不要插入多余空白；\n")
            append("4. 人名、地名、专有名词用常见译法，必要时保留原文；\n")
            append("5. 语气贴近原文，不扩写、不删减、不合并段落。\n\n原文：\n")
            append(chunk)
        }
        var payload = buildJson(prompt, config.model, config.noThinking, config.rules)
        fun post(body: String): Pair<Int, String> {
            val request = Request.Builder()
                .url(config.url)
                .header("Authorization", "Bearer ${config.key}")
                .header("Content-Type", "application/json")
                .post(body.toRequestBody(JSON))
                .build()
            client.newCall(request).execute().use { response ->
                return response.code to response.body?.string().orEmpty()
            }
        }

        var attempt = 0
        var lastError: String? = null
        while (attempt < 2) {
            // 取消后别再发下一批请求（已发出的那一个只能等它返回）
            currentCoroutineContext().ensureActive()
            val (code, body) = try {
                post(payload)
            } catch (io: java.io.IOException) {
                // 连接被中途掐断（Software caused connection abort）时重试一次
                lastError = io.message
                attempt++
                if (attempt >= 2) error("翻译中断：${io.message}")
                continue
            }
            if (code in 200..299) {
                return parseTranslation(extractContent(body), blocks.size, config.rules)
            }
            // 有的服务端不认 enable_thinking：去掉该字段再试一次
            if (code == 400 && body.contains("enable_thinking") && payload.contains("enable_thinking")) {
                payload = buildJson(prompt, config.model, noThinking = false, rules = config.rules)
                attempt++
                lastError = body.take(160)
                continue
            }
            error("翻译失败 HTTP $code：${body.take(160)}")
        }
        error(lastError ?: "翻译失败")
    }

    /** 按 MARKER 切回段落；顺手清掉模型可能吐出的 \\u0000 字面量。 */
    internal fun splitTranslation(content: String): List<String> =
        content.split(MARKER)
            .map { piece ->
                piece.replace("\u0000", "").replace("\\u0000", "").trim()
            }
            .filter { it.isNotBlank() }

    internal fun parseTranslation(content: String, expected: Int, rules: String): List<String> {
        val pieces = splitTranslation(content)
        if (rules.isBlank()) return pieces
        check(pieces.size == expected && content.split(MARKER).size == expected) {
            "译文段落数不匹配，请检查自定义规则"
        }
        // 缓存按行存放，段内换行不能改变下一次打开时的段落数量。
        return pieces.map { it.lineSequence().joinToString(" ") { line -> line.trim() } }
    }

    /**
     * 请求体交给 Gson 序列化。
     * 手写字符串拼 JSON 时，prompt 里的 `\u0000`（段落分隔符）没被转义，服务端会直接报
     * 「请求体不是合法的 JSON 对象」—— 这是之前翻译失败的真正原因。
     */
    internal fun buildJson(
        prompt: String,
        model: String = AiSettings.model,
        noThinking: Boolean = AiSettings.noThinking,
        rules: String = "",
    ): String {
        val root = com.google.gson.JsonObject()
        root.addProperty("model", model)
        root.addProperty("temperature", 0.3)
        // 推理模型默认会先“思考”一大段，翻译只要结果；服务端不认这个字段时会自动去掉重试
        if (noThinking) root.addProperty("enable_thinking", false)
        val messages = com.google.gson.JsonArray()
        if (rules.isNotBlank()) {
            messages.add(
                com.google.gson.JsonObject().apply {
                    addProperty("role", "system")
                    addProperty("content", "以下为小说翻译规则，须保留目标语言、段落顺序和 $MARKER 分隔符。\n$rules")
                },
            )
        }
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
            AppHttp.base.newBuilder()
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
