package com.nexio.pixiv.data

/** 小说阅读器翻译显示模式：看原文 / 看译文 / 双语对照。 */
enum class NovelTranslationMode(val id: String) {
    OFF("off"),
    TRANSLATED("translated"),
    BILINGUAL("bilingual"),
    ;

    companion object {
        /** 读回持久化的模式；没记录过（或值不认识）返回 null，由阅读器走「有译文自动看译文」的默认。 */
        fun fromId(id: String?): NovelTranslationMode? = entries.firstOrNull { it.id == id }
    }
}

/**
 * 只有含至少一个非修饰 Unicode 字母（Lu/Ll/Lt/Lo）的文本才送去翻译。
 *
 * 纯符号分隔行（`***`、`――――`、`ーーーー`、`◇`、`◆◇◆`、`……`、`───`、纯标点/表情/数字）
 * 既不翻译，也不参与双语配对，避免被模型改写后重复显示。
 */
internal fun isTranslatableProse(text: String): Boolean {
    var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        when (Character.getType(cp)) {
            Character.UPPERCASE_LETTER.toInt(),
            Character.LOWERCASE_LETTER.toInt(),
            Character.TITLECASE_LETTER.toInt(),
            Character.OTHER_LETTER.toInt(),
            -> return true
        }
        i += Character.charCount(cp)
    }
    return false
}

/** 忽略首尾/多余空白与大小写后比较原文与译文，等价时双语模式不再重复显示。 */
internal fun isEquivalentTranslation(source: String, translated: String): Boolean {
    fun normalize(s: String): String = buildString(s.length) {
        var prevSpace = false
        for (ch in s.trim()) {
            if (ch.isWhitespace() || ch == '\u3000') {
                if (!prevSpace) {
                    append(' ')
                    prevSpace = true
                }
            } else {
                append(ch.lowercaseChar())
                prevSpace = false
            }
        }
    }
    val a = normalize(source)
    val b = normalize(translated)
    return a.isEmpty() || b.isEmpty() || a == b
}

/** 正文标题区：主标题（译文）+ 双语模式下的原标题对照。 */
internal data class ReaderHeadingTitle(
    val primary: String,
    val originalSubtitle: String? = null,
)

internal fun resolveReaderHeadingTitle(
    originalTitle: String,
    translatedTitle: String?,
    mode: NovelTranslationMode,
): ReaderHeadingTitle {
    val distinct = translatedTitle?.takeIf {
        it.isNotBlank() && isTranslatableProse(originalTitle) && !isEquivalentTranslation(originalTitle, it)
    }
    return when (mode) {
        NovelTranslationMode.OFF -> ReaderHeadingTitle(primary = originalTitle)
        NovelTranslationMode.TRANSLATED -> ReaderHeadingTitle(primary = distinct ?: originalTitle)
        NovelTranslationMode.BILINGUAL -> if (distinct != null) {
            ReaderHeadingTitle(primary = distinct, originalSubtitle = originalTitle)
        } else {
            ReaderHeadingTitle(primary = originalTitle)
        }
    }
}

/**
 * 一行（章节标题或段落）的显示形态。
 *
 * - [source]：原文；
 * - [text]：主文字（译文或在没有译文时的原文）；
 * - [paired]：true = 双语成对，原文单独作为灰色附条（带左竖线）显示在译文上方。
 */
internal data class NovelLineDisplay(
    val source: String,
    val text: String,
    val paired: Boolean,
)

internal fun displayNovelLine(
    source: String,
    translated: String?,
    mode: NovelTranslationMode,
): NovelLineDisplay {
    val distinct = translated?.takeIf {
        it.isNotBlank() && isTranslatableProse(source) && !isEquivalentTranslation(source, it)
    }
    return when (mode) {
        NovelTranslationMode.OFF -> NovelLineDisplay(source, source, paired = false)
        NovelTranslationMode.TRANSLATED ->
            if (distinct != null) NovelLineDisplay(source, distinct, paired = false) else NovelLineDisplay(source, source, paired = false)

        NovelTranslationMode.BILINGUAL ->
            if (distinct != null) NovelLineDisplay(source, distinct, paired = true) else NovelLineDisplay(source, source, paired = false)
    }
}

/**
 * 按显示模式给每行生成显示形态。
 *
 * - 原文：原样显示；
 * - 译文：仅当原文可译、译文非空且与原文不等价时替换，否则保留原文（纯符号行不会被改写）；
 * - 双语：成对对照（原文灰条 + 译文正文），纯符号行和等价译文只保留原文。
 */
internal fun displayNovelLines(
    lines: List<String>,
    translations: List<String?>,
    mode: NovelTranslationMode,
): List<NovelLineDisplay> = lines.mapIndexed { index, original ->
    displayNovelLine(original, translations.getOrNull(index), mode)
}
