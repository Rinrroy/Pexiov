package com.nexio.pixiv.data

/**
 * 非漫画 / 小说正文类短文本的翻译（简介、标签词条摘要、画师留言等）。
 *
 * 顺序：官方译文（pixiv 自带 `titleCaptionTranslation`、标签译文等）→ 谷歌翻译 →
 * 已配置的 AI 引擎兜底。漫画页与小说正文不走这里，仍由 [AiTranslator] 翻。
 */
internal object TextTranslate {

    suspend fun translate(text: String, language: String, official: String? = null): String? {
        if (text.isBlank()) return null
        official?.trim()?.takeIf { it.isNotEmpty() && it != text }?.let { return it }
        AiSettings.localModel?.let { model ->
            return try {
                LocalTranslation.translate(model, text)
            } catch (_: TranslationFailure) {
                null
            }
        }
        GoogleTranslate.translate(text, language)?.let { return it }
        if (!AiSettings.isReady()) return null
        val engine = AiSettings.snapshot()
        return runCatching { AiTranslator.translateText(text, engine, language) }.getOrNull()
            ?.trim()
            ?.takeIf { it.isNotBlank() && it != text }
    }
}
