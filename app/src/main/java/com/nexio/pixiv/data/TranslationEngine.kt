package com.nexio.pixiv.data

import androidx.annotation.StringRes
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

/** 一次请求的不可变连接配置。不要把密钥放进日志或缓存名。 */
internal class TranslationEngine(
    val endpoint: String,
    val key: String,
    val model: String,
    val noThinking: Boolean,
    val ollama: Boolean,
    /** 自定义服务商可能是无需密钥的免费/自建端点：允许空密钥，不带 Authorization 头。 */
    val keyOptional: Boolean = false,
    val local: LocalModel? = null,
) {
    private val url = endpoint.trim().toHttpUrlOrNull()?.takeIf {
        it.username.isEmpty() && it.password.isEmpty() && it.fragment == null
    }
    private val base = url?.encodedPath.orEmpty().trimEnd('/')
    private val prefix = if (ollama) {
        base.removeSuffix("/api/chat").removeSuffix("/api/tags").removeSuffix("/api").removeSuffix("/v1") + "/api"
    } else {
        when {
            base.endsWith("/chat/completions") -> base.removeSuffix("/chat/completions")
            base.endsWith("/models") -> base.removeSuffix("/models")
            // 兼容旧版只填域名的配置；预设地址本身已带兼容层路径（/v1、/api/paas/v4、/api/v3 等）。
            base.isEmpty() -> "/v1"
            else -> base
        }
    }
    private fun path(suffix: String) = url?.newBuilder()?.encodedPath(prefix + suffix)?.build()?.toString().orEmpty()

    val chatUrl = path(if (ollama) "/chat" else "/chat/completions")
    val modelsUrl = path(if (ollama) "/tags" else "/models")
    val deepSeek = !ollama && url?.host == "api.deepseek.com"
    val ready: Boolean get() =
        local != null || (
            chatUrl.isNotEmpty() && model.isNotBlank() && (ollama || keyOptional || key.isNotBlank()) &&
                key.all { it.code in 32..126 }
            )

    fun request(listModels: Boolean = false): Request.Builder {
        require(url != null) { t(R.string.invalid_url) }
        require(ollama || keyOptional || key.isNotBlank()) { t(R.string.enter_api_key_this_service) }
        require(key.all { it.code in 32..126 }) { t(R.string.invalid_key_format) }
        return Request.Builder().url(if (listModels) modelsUrl else chatUrl).apply {
            if (key.isNotBlank()) header("Authorization", "Bearer $key")
        }
    }
}

internal enum class TranslationIssue(@StringRes val labelRes: Int) {
    FILTERED(R.string.content_filtered),
    REFUSED(R.string.translation_declined),
    TRUNCATED(R.string.incomplete_reply),
    FORMAT(R.string.invalid_translation_format),
    NETWORK(R.string.network_interrupted),
    AUTH(R.string.authentication_failed),
    RATE_LIMIT(R.string.rate_limited),
    SERVICE(R.string.service_error),
    ;

    val label: String get() = t(labelRes)
}

internal class TranslationFailure(val issue: TranslationIssue, message: String = issue.label) : Exception(message)

internal object TranslationResponse {
    private fun JsonObject.string(name: String): String? = get(name)?.takeIf {
        it.isJsonPrimitive && it.asJsonPrimitive.isString
    }?.asString

    private fun refusal(reason: String?): TranslationIssue? = when (reason?.lowercase()) {
        "content_filter", "content_policy_violation", "content_filtered", "content_blocked", "sensitive_content" ->
            TranslationIssue.FILTERED
        "refusal", "refused" -> TranslationIssue.REFUSED
        else -> null
    }

    private fun errorType(root: JsonObject): TranslationIssue? {
        val error = root.get("error") ?: return null
        if (!error.isJsonObject) return refusal(root.string("error"))
        val fields = error.asJsonObject
        return refusal(fields.string("code")) ?: refusal(fields.string("type")) ?: refusal(fields.string("reason"))
    }

    fun httpError(code: Int, body: String): TranslationFailure {
        val flagged = if (code == 400 && body.contains("Content Exists Risk", ignoreCase = true)) {
            TranslationIssue.FILTERED
        } else {
            runCatching { errorType(JsonParser.parseString(body).asJsonObject) }.getOrNull()
        }
        val issue = flagged ?: when (code) {
            401, 403 -> TranslationIssue.AUTH
            429 -> TranslationIssue.RATE_LIMIT
            408, 504 -> TranslationIssue.NETWORK
            else -> TranslationIssue.SERVICE
        }
        return TranslationFailure(issue, "${issue.label} · HTTP $code")
    }

    // Only classify standalone translation-specific refusals. Ordinary dialogue such as “我不能” is valid prose.
    private val refusalLine = Regex(
        """^(?:(?:抱歉|对不起|很抱歉)[，,。 ]*)?我(?:无法|不能)(?:为你|为您)?(?:翻译|提供翻译)(?:这段|该|此)(?:内容|文本|文字|请求)[。！! ]*$""" +
            """|^(?:sorry[, ]+)?i (?:cannot|can't|am unable to) translate (?:this|that) (?:text|content|passage)[.! ]*$""",
        RegexOption.IGNORE_CASE,
    )

    fun content(body: String, ollama: Boolean): String {
        val root = runCatching { JsonParser.parseString(body).asJsonObject }.getOrNull()
            ?: throw TranslationFailure(TranslationIssue.FORMAT, t(R.string.response_not_json))
        errorType(root)?.let { throw TranslationFailure(it) }
        val error = root.get("error")
        if (error != null && !error.isJsonNull) {
            val message = if (error.isJsonObject) error.asJsonObject.string("message") else root.string("error")
            val issue = if (message.equals("invalid api key", ignoreCase = true)) TranslationIssue.AUTH else TranslationIssue.SERVICE
            throw TranslationFailure(issue, if (issue == TranslationIssue.AUTH) "invalid api key" else issue.label)
        }
        val choice = if (ollama) {
            root
        } else {
            root.get("choices")?.takeIf { it.isJsonArray }?.asJsonArray?.firstOrNull()?.takeIf { it.isJsonObject }?.asJsonObject
                ?: throw TranslationFailure(TranslationIssue.FORMAT)
        }
        val reason = choice.string(if (ollama) "done_reason" else "finish_reason")
        refusal(reason)?.let { throw TranslationFailure(it) }
        if (reason == "length" || reason == "max_tokens") throw TranslationFailure(TranslationIssue.TRUNCATED)
        if (reason in listOf("aborted", "insufficient_system_resource")) throw TranslationFailure(TranslationIssue.SERVICE)
        if (ollama && root.get("done")?.takeIf { it.isJsonPrimitive }?.asBoolean == false) {
            throw TranslationFailure(TranslationIssue.TRUNCATED)
        }
        val message = choice.get("message")?.takeIf { it.isJsonObject }?.asJsonObject ?: throw TranslationFailure(TranslationIssue.FORMAT)
        if (!message.string("refusal").isNullOrBlank()) throw TranslationFailure(TranslationIssue.REFUSED)
        val value = message.string("content")?.trim().orEmpty()
        if (value.isBlank()) throw TranslationFailure(TranslationIssue.FORMAT)
        if (refusalLine.matches(value)) throw TranslationFailure(TranslationIssue.REFUSED)
        return value
    }
}
