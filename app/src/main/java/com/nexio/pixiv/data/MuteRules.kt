package com.nexio.pixiv.data

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** 使用固定的存储标记，避免混淆后枚举名或属性名变化。 */
internal enum class MuteKind(val code: String) { USER("user"), TAG("tag"), WORK("work"), NOVEL("novel") }

@ConsistentCopyVisibility
internal data class MuteEntry private constructor(val kind: MuteKind, val value: String, val label: String) {
    val key = "${kind.code}:$value"

    companion object {
        fun user(id: Long, name: String) = create(MuteKind.USER, id.toString(), name)
        fun work(id: Long, title: String) = create(MuteKind.WORK, id.toString(), title)
        fun novel(id: Long, title: String) = create(MuteKind.NOVEL, id.toString(), title)
        fun tag(name: String) = create(MuteKind.TAG, name, name)

        fun create(kind: MuteKind, raw: String, label: String): MuteEntry? {
            val value = when (kind) {
                MuteKind.TAG -> raw.trim().lowercase().ifEmpty { return null }
                else -> raw.trim().toLongOrNull()?.takeIf { it > 0 }?.toString() ?: return null
            }
            val display = if (kind == MuteKind.TAG && label.trim().lowercase() != value) raw else label
            return MuteEntry(kind, value, display.trim().ifEmpty { value })
        }
    }
}

/** 只在规则变动时重建索引。小说与插画的数字 ID 分属不同空间。 */
internal class MuteRules(val entries: List<MuteEntry> = emptyList()) {
    private val users = entries.filter { it.kind == MuteKind.USER }.mapTo(hashSetOf()) { it.value.toLong() }
    private val works = entries.filter { it.kind == MuteKind.WORK }.mapTo(hashSetOf()) { it.value.toLong() }
    private val novels = entries.filter { it.kind == MuteKind.NOVEL }.mapTo(hashSetOf()) { it.value.toLong() }
    private val tagEntries = entries.filter { it.kind == MuteKind.TAG }
    private val exactTags = tagEntries.filterNot { it.value.contains('*') }.mapTo(hashSetOf()) { it.value }
    private val wildcardTags = tagEntries.filter { it.value.contains('*') }.map { it.value to wildcardRegex(it.value) }

    fun hiddenUser(id: Long) = id in users
    fun hiddenTag(name: String): Boolean {
        if (tagEntries.isEmpty()) return false
        val normalized = name.trim().lowercase()
        if (normalized.isEmpty()) return false
        if (normalized in exactTags) return true
        return wildcardTags.any { (_, regex) -> regex.matches(normalized) }
    }
    fun hidden(id: Long, userId: Long, tags: List<String>, novel: Boolean = false) =
        id in (if (novel) novels else works) || userId in users ||
            (tagEntries.isNotEmpty() && tags.any { tag -> hiddenTag(tag) })

    fun contains(entry: MuteEntry) = when (entry.kind) {
        MuteKind.USER -> entry.value.toLong() in users
        MuteKind.WORK -> entry.value.toLong() in works
        MuteKind.NOVEL -> entry.value.toLong() in novels
        MuteKind.TAG -> entry.value in exactTags || wildcardTags.any { it.first == entry.value }
    }

    fun update(entry: MuteEntry, muted: Boolean): MuteRules {
        if (contains(entry) == muted) return this
        return MuteRules(if (muted) listOf(entry) + entries else entries.filterNot { it.key == entry.key })
    }

    fun encode(): String = JsonArray().apply {
        entries.forEach { entry ->
            add(
                JsonObject().apply {
                    addProperty("kind", entry.kind.code)
                    addProperty("value", entry.value)
                    addProperty("label", entry.label)
                },
            )
        }
    }.toString()

    companion object {
        fun decode(json: String?): MuteRules {
            if (json.isNullOrBlank()) return MuteRules()
            val array = runCatching { JsonParser.parseString(json).asJsonArray }.getOrNull() ?: return MuteRules()
            val entries = array.mapNotNull { item ->
                if (!item.isJsonObject) return@mapNotNull null
                fun field(key: String) = item.asJsonObject.get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
                val kind = MuteKind.entries.find { it.code == field("kind") } ?: return@mapNotNull null
                MuteEntry.create(kind, field("value"), field("label"))
            }.distinctBy { it.key }
            return MuteRules(entries)
        }
    }

    /** 通配符标签：`*` 匹配任意长字符（可为空），其余字符按字面量大小写不敏感匹配。 */
    private fun wildcardRegex(pattern: String): Regex {
        val body = pattern.split('*').joinToString(".*") { Regex.escape(it) }
        return Regex("^$body$")
    }
}
