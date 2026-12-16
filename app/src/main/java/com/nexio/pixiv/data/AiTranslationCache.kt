package com.nexio.pixiv.data

import android.content.Context
import java.io.File

/**
 * 译文缓存：每篇小说 + 目标语言存一个纯文本文件，一行一段。
 * 下次进同一本书直接读出来，不用再等模型。
 */
object AiTranslationCache {

    private fun file(context: Context, novelId: Long, lang: String): File {
        val dir = File(context.filesDir, "ai-translations").apply { mkdirs() }
        val safeLang = lang.hashCode().toString(16)
        return File(dir, "${novelId}_$safeLang.txt")
    }

    fun load(context: Context, novelId: Long, lang: String): List<String>? {
        val target = file(context, novelId, lang)
        if (!target.isFile) return null
        return runCatching {
            target.readLines().filter { it.isNotBlank() }
        }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    fun save(context: Context, novelId: Long, lang: String, paragraphs: List<String>): Boolean =
        runCatching {
            file(context, novelId, lang).writeText(paragraphs.joinToString("\n"))
            true
        }.getOrDefault(false)

    fun has(context: Context, novelId: Long, lang: String): Boolean =
        file(context, novelId, lang).isFile
}
