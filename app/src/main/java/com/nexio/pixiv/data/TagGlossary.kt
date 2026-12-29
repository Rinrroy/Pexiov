package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** `rpc/cps.php` 返回的一条标签联想：原标签 + 译文（prefix 候选没有译文）。 */
internal data class TagCandidate(
    val tagName: String,
    val translation: String = "",
    val type: String = "",
)

/** 一条标签对照：原标签（pixiv 上真正用于投稿的写法）与界面语言下的译文。 */
internal data class TagGlossaryEntry(
    val original: String,
    val translation: String,
)

/**
 * 标签原文 ↔ 译文对照表。
 *
 * 来源：详情接口每条标签的官方译文、标签信息（ajax/search/tags）、标签联想（rpc/cps.php）。
 * 用途：屏蔽管理手动输入标签时，输入译文也能找到它指向的原标签（pixiv 的作品 tags 存的都是原文，
 * 只屏蔽译文永远匹配不上）。
 */
internal object TagGlossary {
    private const val MAX_ENTRIES = 3000
    private lateinit var prefs: SharedPreferences
    private val entries = LinkedHashMap<String, TagGlossaryEntry>()

    /** 对照表增删版本，UI 读它触发重组。 */
    var version by mutableIntStateOf(0)
        private set

    @Synchronized
    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = context.applicationContext.getSharedPreferences(PrefsKeys.FILE_TAG_GLOSSARY, Context.MODE_PRIVATE)
        parse(prefs.getString(PrefsKeys.TAG_GLOSSARY_ENTRIES, null)).forEach { entry ->
            entries[entry.original.lowercase()] = entry
        }
        version++
    }

    /** 纯解析：JSON 对象 `{原标签: 译文}`；坏数据返回空表，不抛异常。 */
    fun parse(raw: String?): List<TagGlossaryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        val root = runCatching { JsonParser.parseString(raw).asJsonObject }.getOrNull() ?: return emptyList()
        return root.entrySet().mapNotNull { (key, value) ->
            val original = key.trim()
            val translation = value.takeIf { it.isJsonPrimitive }?.asString.orEmpty().trim()
            if (original.isEmpty() || translation.isEmpty() || original.equals(translation, ignoreCase = true)) {
                null
            } else {
                TagGlossaryEntry(original, translation)
            }
        }
    }

    @Synchronized
    fun record(pairs: Map<String, String>) {
        if (!::prefs.isInitialized || pairs.isEmpty()) return
        if (putAll(pairs)) persist()
    }

    @Synchronized
    fun recordIllusts(works: List<Illust>) {
        if (!::prefs.isInitialized || works.isEmpty()) return
        var changed = false
        works.forEach { work -> if (work.tagTranslations.isNotEmpty()) changed = putAll(work.tagTranslations) || changed }
        if (changed) persist()
    }

    @Synchronized
    fun recordCandidates(candidates: List<TagCandidate>) {
        if (!::prefs.isInitialized || candidates.isEmpty()) return
        val pairs = candidates.associate { it.tagName to it.translation }
        if (putAll(pairs)) persist()
    }

    /**
     * 把一组标签对照合并到表里：有效的新增或更新，相同原标签后写覆盖前写，空值或与译文相同的跳过。
     * 只返回是否有变更，不持久化；由调用者统一裁剪与写入，避免逐条重复分配映射与超限检查。
     */
    internal fun applyGlossaryPairs(
        entries: LinkedHashMap<String, TagGlossaryEntry>,
        pairs: Map<String, String>,
    ): Boolean {
        var changed = false
        pairs.forEach { (rawOriginal, rawTranslation) ->
            val original = rawOriginal.trim()
            val translation = rawTranslation.trim()
            if (original.isEmpty() || translation.isEmpty() || original.equals(translation, ignoreCase = true)) {
                return@forEach
            }
            val key = original.lowercase()
            val existing = entries[key]
            if (existing == null || existing.translation != translation || existing.original != original) {
                entries[key] = TagGlossaryEntry(original, translation)
                changed = true
            }
        }
        return changed
    }

    private fun putAll(pairs: Map<String, String>): Boolean {
        val changed = applyGlossaryPairs(entries, pairs)
        if (changed && entries.size > MAX_ENTRIES) {
            val iterator = entries.keys.iterator()
            var excess = entries.size - MAX_ENTRIES
            while (excess > 0 && iterator.hasNext()) {
                iterator.next()
                iterator.remove()
                excess--
            }
        }
        return changed
    }

    private fun persist() {
        val json = JsonObject()
        entries.values.forEach { entry -> json.addProperty(entry.original, entry.translation) }
        prefs.edit { putString(PrefsKeys.TAG_GLOSSARY_ENTRIES, json.toString()) }
        version++
    }

    /** 输入原文时找它的规范写法与译文（大小写不敏感）。 */
    @Synchronized
    fun findByOriginal(input: String): TagGlossaryEntry? = entries[normalize(input)?.lowercase() ?: return null]

    /** 输入译文时找出所有指向的原标签（可能不止一个，例如「虚拟主播」对应多个日文原标签）。 */
    @Synchronized
    fun findByTranslation(input: String): List<TagGlossaryEntry> {
        val key = normalize(input) ?: return emptyList()
        return entries.values.filter { it.translation.equals(key, ignoreCase = true) }
    }

    /** 原标签在界面语言下的译文；不知道就返回 null。 */
    @Synchronized
    fun translationOf(original: String): String? {
        val key = normalize(original) ?: return null
        return entries[key.lowercase()]?.translation
    }

    /** 统一清理输入：去首尾空白、去掉开头的 #（半角/全角）。 */
    fun normalize(input: String): String? = input.trim().trimStart('#', '＃').trim().ifEmpty { null }
}
