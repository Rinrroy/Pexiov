package com.nexio.pixiv.data

import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request

/**
 * 谷歌翻译免费接口（`translate_a/single`，gtx 客户端）：不用密钥，负责简介、标签词条摘要、
 * 画师留言这类短文本的翻译。漫画页与小说正文仍走 [AiTranslator]。
 */
internal object GoogleTranslate {
    private const val ENDPOINT = "https://translate.googleapis.com/translate_a/single"
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) Pexiov"
    private const val CHUNK_SIZE = 1600
    private val languageTagRegex = Regex("[A-Za-z]{2}(-[A-Za-z]{2,4})?")

    /** 应用里的目标语言名 → 谷歌语言码；认不出的语言名回落简体中文。 */
    fun languageCode(language: String): String {
        val name = language.trim()
        return when (name) {
            "简体中文" -> "zh-CN"
            "繁體中文" -> "zh-TW"
            "English" -> "en"
            "日本語" -> "ja"
            else -> if (name.matches(languageTagRegex)) name else "zh-CN"
        }
    }

    /** 翻译整段文本；按行切成不超过 [CHUNK_SIZE] 的块依次请求，任一块失败返回 null。 */
    suspend fun translate(text: String, language: String): String? = withContext(Dispatchers.IO) {
        val source = text.trim()
        if (source.isEmpty()) return@withContext null
        val target = languageCode(language)
        val translated = StringBuilder()
        for (part in chunk(source)) {
            val piece = requestPart(part, target) ?: return@withContext null
            if (translated.isNotEmpty()) translated.append('\n')
            translated.append(piece)
        }
        translated.toString().trim().takeIf { it.isNotEmpty() && it != source }
    }

    /** 按行分块，单块不超过 [CHUNK_SIZE]；超长单行硬切。 */
    internal fun chunk(text: String): List<String> {
        if (text.length <= CHUNK_SIZE) return listOf(text)
        val out = mutableListOf<String>()
        val buffer = StringBuilder()
        for (raw in text.split('\n')) {
            var line = raw
            while (line.length > CHUNK_SIZE) {
                if (buffer.isNotEmpty()) {
                    out += buffer.toString()
                    buffer.clear()
                }
                out += line.take(CHUNK_SIZE)
                line = line.drop(CHUNK_SIZE)
            }
            if (buffer.isNotEmpty() && buffer.length + 1 + line.length > CHUNK_SIZE) {
                out += buffer.toString()
                buffer.clear()
            }
            if (buffer.isNotEmpty()) buffer.append('\n')
            buffer.append(line)
        }
        if (buffer.isNotEmpty()) out += buffer.toString()
        return out.ifEmpty { listOf(text) }
    }

    private fun requestPart(part: String, target: String): String? = runCatching {
        val url = ENDPOINT.toHttpUrl().newBuilder()
            .addQueryParameter("client", "gtx")
            .addQueryParameter("sl", "auto")
            .addQueryParameter("tl", target)
            .addQueryParameter("dt", "t")
            .build()
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .post(FormBody.Builder().add("q", part).build())
            .build()
        AppHttp.base.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            parse(response.body?.string().orEmpty())
        }
    }.getOrNull()

    /** 解析 gtx 响应：`[[["译文","原文",null,...], ...], ...]`，把各段译文拼起来。 */
    internal fun parse(body: String): String? = runCatching {
        val root = JsonParser.parseString(body).takeIf { it.isJsonArray }?.asJsonArray ?: return null
        if (root.size() == 0) return null
        val segments = root.get(0).takeIf { it.isJsonArray }?.asJsonArray ?: return null
        val out = StringBuilder()
        for (element in segments) {
            val row = element.takeIf { it.isJsonArray }?.asJsonArray ?: continue
            if (row.size() == 0) continue
            out.append(row.get(0).takeIf { it.isJsonPrimitive }?.asString.orEmpty())
        }
        out.toString().trim().takeIf { it.isNotEmpty() }
    }.getOrNull()
}
