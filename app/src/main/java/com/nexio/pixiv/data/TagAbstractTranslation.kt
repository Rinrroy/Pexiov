package com.nexio.pixiv.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import java.security.MessageDigest

/**
 * 简介 / 标签词条摘要这类短文本的译文缓存。
 *
 * 原文多为日文，翻成目标语言后按「语言 + 原文」摘要存下来；原文变了摘要跟着变，
 * 旧译文自然失效。翻译失败不缓存，下次再试。
 * 翻译来源走 [TextTranslate]：官方译文优先，其次谷歌翻译，最后才是已配置的 AI 引擎。
 */
internal object TagAbstractTranslation {
    private const val MAX_ENTRIES = 300
    private val memory = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** 清空词条译文缓存（内存 + 偏好）。 */
    fun clear(context: Context) {
        memory.clear()
        try {
            prefs(context).edit { clear() }
        } catch (_: Exception) {
            // 偏好写不进去就只清内存，旧条目下次覆盖。
        }
    }

    fun cached(context: Context, text: String, language: String): String? {
        if (text.isBlank()) return null
        val key = key(text, AiSettings.localModel?.let { "offline-v1:${it.id}:$language" } ?: language)
        memory[key]?.let { return it }
        val stored = runCatching { prefs(context).getString(key, null) }.getOrNull()
        if (!stored.isNullOrBlank()) memory[key] = stored
        return stored?.takeIf { it.isNotBlank() }
    }

    /** [official] 是 pixiv 官方译文（没有传 null / 空串）；有就直接用，不请求网络。 */
    suspend fun translate(
        context: Context,
        text: String,
        language: String,
        official: String? = null,
    ): String? {
        if (text.isBlank()) return null
        official?.trim()?.takeIf { it.isNotEmpty() && it != text }?.let { return it }
        cached(context, text, language)?.let { return it }
        val result = TextTranslate.translate(text, language) ?: return null
        val key = key(text, AiSettings.localModel?.let { "offline-v1:${it.id}:$language" } ?: language)
        memory[key] = result
        runCatching {
            val prefs = prefs(context)
            prefs.edit {
                putString(key, result)
                if (prefs.all.size >= MAX_ENTRIES) {
                    val oldest = prefs.all.keys.filter { it != key }.take(MAX_ENTRIES / 3)
                    oldest.forEach { remove(it) }
                }
            }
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
