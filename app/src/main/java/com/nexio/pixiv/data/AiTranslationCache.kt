package com.nexio.pixiv.data

import android.content.Context
import java.io.File

/**
 * 译文缓存：每篇小说 + 目标语言 + 翻译规则存一个纯文本文件，一行一段。
 * 下次进同一本书直接读出来，不用再等模型。
 */
object AiTranslationCache {

    private fun file(context: Context, novelId: Long, lang: String, rules: String): File {
        val dir = File(context.filesDir, "ai-translations").apply { mkdirs() }
        val safeLang = lang.hashCode().toString(16)
        return File(dir, "${novelId}_$safeLang${TranslationRules.cacheSuffix(rules)}.txt")
    }

    fun load(context: Context, novelId: Long, lang: String, rules: String): List<String>? {
        val target = file(context, novelId, lang, rules)
        if (!target.isFile) return null
        return runCatching {
            target.readLines().filter { it.isNotBlank() }
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    fun save(context: Context, novelId: Long, lang: String, paragraphs: List<String>, rules: String): Boolean =
        runCatching {
            file(context, novelId, lang, rules).writeText(paragraphs.joinToString("\n"))
            true
        }.getOrDefault(false)

    fun has(context: Context, novelId: Long, lang: String, rules: String): Boolean =
        file(context, novelId, lang, rules).isFile

    /** 缓存占用统计：篇数 + 字节数（设置页「清理缓存」用）。 */
    fun stats(context: Context): Pair<Int, Long> {
        val dir = File(context.filesDir, "ai-translations")
        val files = dir.listFiles()?.filter { it.isFile } ?: return 0 to 0L
        return files.size to files.sumOf { it.length() }
    }

    /** 清空全部译文缓存，返回删掉的篇数。 */
    fun clear(context: Context): Int {
        val dir = File(context.filesDir, "ai-translations")
        val files = dir.listFiles()?.filter { it.isFile } ?: return 0
        var deleted = 0
        files.forEach { if (it.delete()) deleted++ }
        return deleted
    }
}
