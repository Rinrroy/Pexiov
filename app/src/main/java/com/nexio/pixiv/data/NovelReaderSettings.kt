package com.nexio.pixiv.data

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlin.math.roundToInt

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

/** 翻页方式：平移 / 仿真 / 段落接续 / 覆盖 / 上下滚动。 */
enum class ReaderPageAnimation(val id: String) {
    SLIDE("slide"),
    SIMULATION("simulation"),
    PARAGRAPH_WAVE("wave"),
    COVER("cover"),
    SCROLL("scroll"),
    ;

    companion object {
        fun fromId(id: String?): ReaderPageAnimation = entries.firstOrNull { it.id == id } ?: SLIDE
    }
}

/** 五档倍率：小 / 较小 / 适中 / 较大 / 大，实际值 = 适中基准 × [scale]。 */
enum class ReaderLevel(val id: String, val scale: Float) {
    SMALL("small", 0.6f),
    SMALLER("smaller", 0.8f),
    MEDIUM("medium", 1f),
    LARGER("larger", 1.2f),
    LARGE("large", 1.4f),
    ;

    companion object {
        fun fromId(id: String?): ReaderLevel = entries.firstOrNull { it.id == id } ?: MEDIUM
    }
}

/** 阅读器排版，全部持久化，下次打开沿用。 */
data class ReaderStyle(
    val fontSize: Int = 19,
    /** 行距档位，默认「适中」= 2.2×；lineHeight = fontSize × 倍率。 */
    val lineSpacingLevel: ReaderLevel = ReaderLevel.MEDIUM,
    val weight: Int = 400,
    val font: ReaderFont = ReaderFont.SYSTEM,
    val paper: ReaderPaper = ReaderPaper.SYSTEM,
    /** 翻页方式；上下滚动不算分页。 */
    val pageAnimation: ReaderPageAnimation = ReaderPageAnimation.SLIDE,
    /** 左右 / 上下边距档位，默认都是「适中」。 */
    val horizontalMarginLevel: ReaderLevel = ReaderLevel.MEDIUM,
    val verticalMarginLevel: ReaderLevel = ReaderLevel.MEDIUM,
    /** 段距档位，默认「适中」= 1.9×；段落间距 = fontSize × 倍率。 */
    val paragraphSpacingLevel: ReaderLevel = ReaderLevel.MEDIUM,
    val indent: Boolean = true,
    val showRuby: Boolean = true,
    val keepScreenOn: Boolean = true,
    /** 音量键翻页（只在翻页模式下生效）。 */
    val volumeKeyPaging: Boolean = false,
) {
    /** true = 分页；false = 连续滚动（上下滚动是翻页方式的一种）。 */
    val paged: Boolean
        get() = pageAnimation != ReaderPageAnimation.SCROLL

    /** 行高倍率：适中 2.2×，按档位倍率缩放。 */
    val lineSpacing: Float
        get() = LINE_SPACING_MEDIUM * lineSpacingLevel.scale

    /** 段距倍率（相对字号）：适中 1.9×，按档位倍率缩放。 */
    val paragraphSpacing: Float
        get() = PARAGRAPH_SPACING_MEDIUM * paragraphSpacingLevel.scale

    /** 左右边距 dp：适中 24dp，按档位倍率缩放。 */
    val horizontalMargin: Int
        get() = (SIDE_MARGIN_MEDIUM * horizontalMarginLevel.scale).roundToInt()

    /** 上边距 dp：适中 20dp，按档位倍率缩放。 */
    val verticalMarginTop: Int
        get() = (TOP_MARGIN_MEDIUM * verticalMarginLevel.scale).roundToInt()

    /** 下边距 dp：适中 40dp，按档位倍率缩放。 */
    val verticalMarginBottom: Int
        get() = (BOTTOM_MARGIN_MEDIUM * verticalMarginLevel.scale).roundToInt()

    companion object {
        const val MIN_FONT = 12
        const val MAX_FONT = 26
        val WEIGHTS = listOf(300, 400, 500, 700)
        const val LINE_SPACING_MEDIUM = 2.2f
        const val PARAGRAPH_SPACING_MEDIUM = 1.9f
        const val SIDE_MARGIN_MEDIUM = 24
        const val TOP_MARGIN_MEDIUM = 20
        const val BOTTOM_MARGIN_MEDIUM = 40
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
        prefs?.edit { putString(PrefsKeys.READER_TRANSLATION, mode.id) }
    }

    /** 纯读：给单测与 init 用。 */
    internal fun read(prefs: SharedPreferences): ReaderStyle = ReaderStyle(
        fontSize = prefs.getInt(PrefsKeys.READER_FONT_SIZE, 19).coerceIn(ReaderStyle.MIN_FONT, ReaderStyle.MAX_FONT),
        lineSpacingLevel = ReaderLevel.fromId(
            prefs.getString(PrefsKeys.READER_LINE_SPACING_LEVEL, null),
        ),
        weight = prefs.getInt(PrefsKeys.READER_WEIGHT, 400).takeIf { it in ReaderStyle.WEIGHTS } ?: 400,
        font = ReaderFont.fromId(prefs.getString(PrefsKeys.READER_FONT, null)),
        paper = ReaderPaper.fromId(prefs.getString(PrefsKeys.READER_PAPER, null)),
        // 旧版单独保存「左右翻页 / 上下滚动」开关；滚动开关关掉时统一记成上下滚动翻页方式。
        pageAnimation = run {
            val paged = prefs.getBoolean(PrefsKeys.READER_PAGED, true)
            val animation = ReaderPageAnimation.fromId(prefs.getString(PrefsKeys.READER_PAGE_ANIM, null))
            if (paged) animation else ReaderPageAnimation.SCROLL
        },
        horizontalMarginLevel = ReaderLevel.fromId(
            prefs.getString(PrefsKeys.READER_H_MARGIN_LEVEL, null),
        ),
        verticalMarginLevel = ReaderLevel.fromId(
            prefs.getString(PrefsKeys.READER_V_MARGIN_LEVEL, null),
        ),
        paragraphSpacingLevel = ReaderLevel.fromId(
            prefs.getString(PrefsKeys.READER_PARAGRAPH_GAP_LEVEL, null),
        ),
        indent = prefs.getBoolean(PrefsKeys.READER_INDENT, true),
        showRuby = prefs.getBoolean(PrefsKeys.READER_RUBY, true),
        keepScreenOn = prefs.getBoolean(PrefsKeys.READER_KEEP_ON, true),
        volumeKeyPaging = prefs.getBoolean(PrefsKeys.READER_VOLUME_KEY, false),
    )

    fun update(transform: (ReaderStyle) -> ReaderStyle) {
        val next = transform(style).let { sanitize(it) }
        if (next == style) return
        style = next
        prefs?.edit {
            putInt(PrefsKeys.READER_FONT_SIZE, next.fontSize)
            putString(PrefsKeys.READER_LINE_SPACING_LEVEL, next.lineSpacingLevel.id)
            putInt(PrefsKeys.READER_WEIGHT, next.weight)
            putString(PrefsKeys.READER_FONT, next.font.id)
            putString(PrefsKeys.READER_PAPER, next.paper.id)
            putBoolean(PrefsKeys.READER_PAGED, next.paged)
            putString(PrefsKeys.READER_PAGE_ANIM, next.pageAnimation.id)
            putString(PrefsKeys.READER_H_MARGIN_LEVEL, next.horizontalMarginLevel.id)
            putString(PrefsKeys.READER_V_MARGIN_LEVEL, next.verticalMarginLevel.id)
            putString(PrefsKeys.READER_PARAGRAPH_GAP_LEVEL, next.paragraphSpacingLevel.id)
            putBoolean(PrefsKeys.READER_INDENT, next.indent)
            putBoolean(PrefsKeys.READER_RUBY, next.showRuby)
            putBoolean(PrefsKeys.READER_KEEP_ON, next.keepScreenOn)
            putBoolean(PrefsKeys.READER_VOLUME_KEY, next.volumeKeyPaging)
        }
    }

    fun reset() = update { ReaderStyle() }

    private fun sanitize(value: ReaderStyle): ReaderStyle = value.copy(
        fontSize = value.fontSize.coerceIn(ReaderStyle.MIN_FONT, ReaderStyle.MAX_FONT),
        weight = value.weight.takeIf { it in ReaderStyle.WEIGHTS } ?: 400,
    )
}
