package com.nexio.pixiv.data

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 阅读器纸面主题。SYSTEM 跟随应用深浅色。 */
enum class ReaderPaper(val id: String) {
    SYSTEM("system"),
    PAPER("paper"),
    IVORY("ivory"),
    SAGE("sage"),
    DARK("dark"),
    ;

    companion object {
        fun fromId(id: String?): ReaderPaper = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

/** 正文字体：系统默认 / 衬线 / 无衬线。 */
enum class ReaderFont(val id: String) {
    SYSTEM("system"),
    SERIF("serif"),
    SANS("sans"),
    ;

    companion object {
        fun fromId(id: String?): ReaderFont = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

/** 翻页动画：滑动 / 仿真 / 段落接续 / 覆盖。 */
enum class ReaderPageAnimation(val id: String) {
    SLIDE("slide"),
    SIMULATION("simulation"),
    PARAGRAPH_WAVE("wave"),
    COVER("cover"),
    ;

    companion object {
        fun fromId(id: String?): ReaderPageAnimation = entries.firstOrNull { it.id == id } ?: SLIDE
    }
}

/** 阅读器排版，全部持久化，下次打开沿用。 */
data class ReaderStyle(
    val fontSize: Int = 17,
    /** 行高倍率，lineHeight = fontSize × 倍率。 */
    val lineSpacing: Float = 1.9f,
    val weight: Int = 400,
    val font: ReaderFont = ReaderFont.SYSTEM,
    val paper: ReaderPaper = ReaderPaper.SYSTEM,
    /** true = 翻页；false = 连续滚动。 */
    val paged: Boolean = true,
    /** 翻页模式下的翻页动画。 */
    val pageAnimation: ReaderPageAnimation = ReaderPageAnimation.SLIDE,
    val horizontalMargin: Int = 22,
    val verticalMargin: Int = 16,
    val paragraphSpacing: Int = 12,
    val indent: Boolean = true,
    val showRuby: Boolean = true,
    val keepScreenOn: Boolean = true,
    /** 音量键翻页（只在翻页模式下生效）。 */
    val volumeKeyPaging: Boolean = false,
) {
    companion object {
        const val MIN_FONT = 12
        const val MAX_FONT = 26
        val LINE_SPACINGS = listOf(1.6f, 1.9f, 2.2f)
        val PARAGRAPH_SPACINGS = listOf(6, 12, 20)
        val WEIGHTS = listOf(300, 400, 500, 700)
        const val MIN_H_MARGIN = 10
        const val MAX_H_MARGIN = 40
        const val MIN_V_MARGIN = 4
        const val MAX_V_MARGIN = 36
    }
}

/** 每个 Activity 独立持有；转场期间可能有多个阅读器同时在组合中。 */
internal class ReaderVolumeKeys {
    private class Reader(val active: () -> Boolean, val turn: (Int) -> Unit)

    private val readers = mutableListOf<Reader>()
    private val consumed = mutableSetOf<Int>()

    fun register(active: () -> Boolean, turn: (Int) -> Unit): () -> Unit {
        val reader = Reader(active, turn)
        readers.add(reader)
        return { readers.remove(reader) }
    }

    // 一次按压只翻一页。即使中途退栈，也由首次按下时的归属决定重复事件与抬起事件。
    fun down(delta: Int, repeatCount: Int, style: ReaderStyle): Boolean {
        if (repeatCount > 0) return delta in consumed
        consumed.remove(delta)
        if (!style.paged || !style.volumeKeyPaging) return false
        val reader = readers.lastOrNull { it.active() } ?: return false
        consumed.add(delta)
        reader.turn(delta)
        return true
    }

    fun up(delta: Int): Boolean = consumed.remove(delta)
}

/** 阅读器排版偏好的持久化（存 app_settings，键名见 [PrefsKeys]）。 */
object NovelReaderSettings {
    private var prefs: SharedPreferences? = null
    var style by mutableStateOf(ReaderStyle())
        private set

    /** 上次在阅读器里选的翻译显示模式；null = 还没选过（打开有译文的书时仍自动切到看译文）。 */
    var translationMode by mutableStateOf<NovelTranslationMode?>(null)
        private set

    fun init(prefs: SharedPreferences) {
        this.prefs = prefs
        style = read(prefs)
        translationMode = NovelTranslationMode.fromId(prefs.getString(PrefsKeys.READER_TRANSLATION, null))
    }

    /** 记下「看原文 / 看译文 / 双语对照」的选择，下次打开任何小说都沿用。 */
    fun updateTranslationMode(mode: NovelTranslationMode) {
        translationMode = mode
        prefs?.edit()?.putString(PrefsKeys.READER_TRANSLATION, mode.id)?.apply()
    }

    /** 纯读：给单测与 init 用。 */
    internal fun read(prefs: SharedPreferences): ReaderStyle = ReaderStyle(
        fontSize = prefs.getInt(PrefsKeys.READER_FONT_SIZE, 17).coerceIn(ReaderStyle.MIN_FONT, ReaderStyle.MAX_FONT),
        lineSpacing = prefs.getFloat(PrefsKeys.READER_LINE_SPACING, 1.9f)
            .takeIf { it in 1.0f..3.0f } ?: 1.9f,
        weight = prefs.getInt(PrefsKeys.READER_WEIGHT, 400).takeIf { it in ReaderStyle.WEIGHTS } ?: 400,
        font = ReaderFont.fromId(prefs.getString(PrefsKeys.READER_FONT, null)),
        paper = ReaderPaper.fromId(prefs.getString(PrefsKeys.READER_PAPER, null)),
        paged = prefs.getBoolean(PrefsKeys.READER_PAGED, true),
        pageAnimation = ReaderPageAnimation.fromId(prefs.getString(PrefsKeys.READER_PAGE_ANIM, null)),
        horizontalMargin = prefs.getInt(PrefsKeys.READER_H_MARGIN, 22)
            .coerceIn(ReaderStyle.MIN_H_MARGIN, ReaderStyle.MAX_H_MARGIN),
        verticalMargin = prefs.getInt(PrefsKeys.READER_V_MARGIN, 16)
            .coerceIn(ReaderStyle.MIN_V_MARGIN, ReaderStyle.MAX_V_MARGIN),
        paragraphSpacing = prefs.getInt(PrefsKeys.READER_PARAGRAPH_GAP, 12).coerceIn(0, 40),
        indent = prefs.getBoolean(PrefsKeys.READER_INDENT, true),
        showRuby = prefs.getBoolean(PrefsKeys.READER_RUBY, true),
        keepScreenOn = prefs.getBoolean(PrefsKeys.READER_KEEP_ON, true),
        volumeKeyPaging = prefs.getBoolean(PrefsKeys.READER_VOLUME_KEY, false),
    )

    fun update(transform: (ReaderStyle) -> ReaderStyle) {
        val next = transform(style).let { sanitize(it) }
        if (next == style) return
        style = next
        val editor = prefs?.edit() ?: return
        editor.putInt(PrefsKeys.READER_FONT_SIZE, next.fontSize)
        editor.putFloat(PrefsKeys.READER_LINE_SPACING, next.lineSpacing)
        editor.putInt(PrefsKeys.READER_WEIGHT, next.weight)
        editor.putString(PrefsKeys.READER_FONT, next.font.id)
        editor.putString(PrefsKeys.READER_PAPER, next.paper.id)
        editor.putBoolean(PrefsKeys.READER_PAGED, next.paged)
        editor.putString(PrefsKeys.READER_PAGE_ANIM, next.pageAnimation.id)
        editor.putInt(PrefsKeys.READER_H_MARGIN, next.horizontalMargin)
        editor.putInt(PrefsKeys.READER_V_MARGIN, next.verticalMargin)
        editor.putInt(PrefsKeys.READER_PARAGRAPH_GAP, next.paragraphSpacing)
        editor.putBoolean(PrefsKeys.READER_INDENT, next.indent)
        editor.putBoolean(PrefsKeys.READER_RUBY, next.showRuby)
        editor.putBoolean(PrefsKeys.READER_KEEP_ON, next.keepScreenOn)
        editor.putBoolean(PrefsKeys.READER_VOLUME_KEY, next.volumeKeyPaging)
        editor.apply()
    }

    fun reset() = update { ReaderStyle() }

    private fun sanitize(value: ReaderStyle): ReaderStyle = value.copy(
        fontSize = value.fontSize.coerceIn(ReaderStyle.MIN_FONT, ReaderStyle.MAX_FONT),
        lineSpacing = value.lineSpacing.coerceIn(1.4f, 2.6f),
        weight = value.weight.takeIf { it in ReaderStyle.WEIGHTS } ?: 400,
        horizontalMargin = value.horizontalMargin.coerceIn(ReaderStyle.MIN_H_MARGIN, ReaderStyle.MAX_H_MARGIN),
        verticalMargin = value.verticalMargin.coerceIn(ReaderStyle.MIN_V_MARGIN, ReaderStyle.MAX_V_MARGIN),
        paragraphSpacing = value.paragraphSpacing.coerceIn(0, 40),
    )
}
