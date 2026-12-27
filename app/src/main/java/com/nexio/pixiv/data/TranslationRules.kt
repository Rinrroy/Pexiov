package com.nexio.pixiv.data

import com.google.gson.JsonParser
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.MessageDigest

/** dsh-purge 的 prompt-inject.md 文本适配。只读取用户选择的 UTF-8 文件。 */
internal object TranslationRules {
    const val MAX_CHARS = 32_768
    private const val MAX_BYTES = MAX_CHARS * 4
    val EXAMPLE get() = t(R.string.translation_rule_example)

    fun read(input: InputStream): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            require(output.size() + count <= MAX_BYTES) { t(R.string.translation_rules_too_large) }
            output.write(buffer, 0, count)
        }
        val value = output.toByteArray().decodeToString(throwOnInvalidSequence = true)
        val raw = normalize(value)
        // dsh-purge /override 返回的元数据可能包含本机路径，只选取提示词字段。
        val text = if (raw.startsWith("{")) readOverride(raw) else raw
        require(text.isNotBlank()) { t(R.string.translation_rules_empty) }
        require(text.length <= MAX_CHARS) { t(R.string.rules_exceed_characters, MAX_CHARS) }
        require(text.none { it.isISOControl() && it != '\n' && it != '\t' }) { t(R.string.choose_utf_8_plain_text) }
        return text
    }

    private fun readOverride(json: String): String {
        val root = try {
            JsonParser.parseString(json).asJsonObject
        } catch (_: Exception) {
            throw IllegalArgumentException(t(R.string.couldnt_read_dsh_purge_rule))
        }
        val ok = root.get("ok")
        require(ok == null || (ok.isJsonPrimitive && ok.asJsonPrimitive.isBoolean && ok.asBoolean)) {
            t(R.string.plugin_returned_no_valid_rules)
        }
        for (name in listOf("content", "defaultContent")) {
            val entry = root.get(name) ?: continue
            if (entry.isJsonNull) continue
            require(entry.isJsonPrimitive && entry.asJsonPrimitive.isString) { t(R.string.prompt_must_be_text) }
            val rule = normalize(entry.asString)
            if (rule.isNotBlank()) return rule
        }
        throw IllegalArgumentException(t(R.string.no_dsh_purge_prompt_json))
    }

    fun normalize(value: String): String = value.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').trim()

    /** 关闭或空白时沿用原缓存名，启用时只将规则摘要放进文件名。 */
    fun cacheSuffix(rules: String): String {
        if (rules.isBlank()) return ""
        val digest = MessageDigest.getInstance("SHA-256").digest(rules.toByteArray())
        return digest.take(16).joinToString(separator = "", prefix = "_") { "%02x".format(it) }
    }
}
