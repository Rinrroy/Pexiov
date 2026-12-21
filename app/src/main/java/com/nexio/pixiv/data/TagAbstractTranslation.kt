package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import java.security.MessageDigest

/**
 * 标签词条简介的译文缓存。
 *
 * 原文是日文，配了 AI 翻译时翻成界面语言并按「语言 + 原文」摘要存下来；
 * 原文变了摘要跟着变，旧译文自然失效。翻译失败不缓存，下次再试。
 */
internal object TagAbstractTranslation {
    private const val MAX_ENTRIES = 300
    private val memory = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** 清空词条译文缓存（内存 + 偏好）。 */
    fun clear(context: Context) {
        memory.clear()
        try {
            prefs(context).edit().clear().apply()
        } catch (_: Exception) {
            // 偏好写不进去就只清内存，旧条目下次覆盖。
        }
    }

    fun cached(context: Context, text: String, language: String): String? {
        if (text.isBlank()) return null
        val key = key(text, language)
        memory[key]?.let { return it }
        val stored = runCatching { prefs(context).getString(key, null) }.getOrNull()
        if (!stored.isNullOrBlank()) memory[key] = stored
        return stored?.takeIf { it.isNotBlank() }
    }

    suspend fun translate(context: Context, text: String, language: String): String? {
        if (text.isBlank()) return null
        cached(context, text, language)?.let { return it }
        if (!AiSettings.isReady()) return null
        val engine = AiSettings.snapshot()
        val result = runCatching { AiTranslator.translateText(text, engine, language) }.getOrNull()
            ?.trim()
            ?.takeIf { it.isNotBlank() && it != text }
            ?: return null
        val key = key(text, language)
        memory[key] = result
        runCatching {
            val prefs = prefs(context)
            val editor = prefs.edit().putString(key, result)
            if (prefs.all.size >= MAX_ENTRIES) {
                val oldest = prefs.all.keys.filter { it != key }.take(MAX_ENTRIES / 3)
                oldest.forEach { editor.remove(it) }
            }
            editor.apply()
        }
        return result
    }

    private fun key(text: String, language: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest("$language\n$text".toByteArray())
        return "t_" + digest.joinToString("") { "%02x".format(it) }.take(40)
    }

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PrefsKeys.FILE_TAG_TRANSLATION, Context.MODE_PRIVATE)
}
