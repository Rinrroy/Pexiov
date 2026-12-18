package com.nexio.pixiv.data

import com.google.gson.JsonParser
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest

/** dsh-purge 的 prompt-inject.md 文本适配。只读取用户选择的 UTF-8 文件。 */
internal object TranslationRules {
    const val MAX_CHARS = 32_768
    private const val MAX_BYTES = MAX_CHARS * 4
    const val EXAMPLE = "保留人物各自的口吻、敬称和称呼变化。相同的人名与术语使用一致的译法，保留原文的停顿与拟声词。"

    fun read(input: InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(output.size() + count <= MAX_BYTES) { "文件过大，请精简翻译规则" }
            output.write(buffer, 0, count)
        }
        val value = output.toByteArray().decodeToString(throwOnInvalidSequence = true)
        val raw = normalize(value)
        // dsh-purge /override 返回的元数据可能包含本机路径，只选取提示词字段。
        val text = if (raw.startsWith("{")) readOverride(raw) else raw
        require(text.isNotBlank()) { "文件里没有翻译规则" }
        require(text.length <= MAX_CHARS) { "规则超过 $MAX_CHARS 个字符" }
        require(text.none { it.isISOControl() && it != '\n' && it != '\t' }) { "请选择 UTF-8 纯文本文件" }
        return text
    }

    private fun readOverride(json: String): String {
        val root = try {
            JsonParser.parseString(json).asJsonObject
        } catch (_: Exception) {
            throw IllegalArgumentException("无法读取 dsh-purge 规则 JSON")
        }
        val ok = root.get("ok")
        require(ok == null || (ok.isJsonPrimitive && ok.asJsonPrimitive.isBoolean && ok.asBoolean)) {
            "插件没有返回有效规则"
        }
        for (name in listOf("content", "defaultContent")) {
            val entry = root.get(name) ?: continue
            if (entry.isJsonNull) continue
            require(entry.isJsonPrimitive && entry.asJsonPrimitive.isString) { "提示词字段必须是文本" }
            val rule = normalize(entry.asString)
            if (rule.isNotBlank()) return rule
        }
        throw IllegalArgumentException("JSON 中没有 dsh-purge 提示词")
    }

    fun normalize(value: String): String = value.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').trim()

    /** 关闭或空白时沿用原缓存名，启用时只将规则摘要放进文件名。 */
    fun cacheSuffix(rules: String): String {
        if (rules.isBlank()) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(rules.toByteArray())
        return digest.take(16).joinToString(separator = "", prefix = "_") { "%02x".format(it) }
    }
}
