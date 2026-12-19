package com.nexio.pixiv.ui.screens

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import java.text.BreakIterator
import java.util.Locale

private const val EM = 100f
private const val PITCH = 1.22f
private const val MAX_CHARS = 512
private const val OPENING = "（〔［｛〈《「『【〖〘〚([{‘“"
private const val CLOSING = "）〕］｝〉》」』】〗〙〛)]}’”。，、．！？：；,.!?:;…‥ー〜～・々ぁぃぅぇぉっゃゅょァィゥェォッャュョヵヶ"
private const val TURN = "（〔［｛〈《「『【〖〘〚([{）〕］｝〉》」』】〗〙〛)]}ー—–―〜～…‥：:＝="
private const val CORNER = "。、，．,."

/** 原图坐标。统一在 100 单位的字框里测量和绘制，最后按实际字号缩放画布。 */
internal fun drawMangaText(canvas: Canvas, bounds: RectF, text: String, vertical: Boolean, ink: Int, bold: Boolean, maxSize: Float) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        color = ink
        textSize = EM
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }
    val along = if (vertical) bounds.height() else bounds.width()
    val across = if (vertical) bounds.width() else bounds.height()
    val layout = layoutMangaText(text, vertical, along, across, maxSize) { paint.measureText(it) / EM } ?: return
    val saved = canvas.save()
    try {
        canvas.clipRect(bounds)
        canvas.translate(bounds.centerX(), bounds.centerY())
        canvas.scale(layout.size / EM, layout.size / EM)
        val rect = Rect()
        paint.getTextBounds("国", 0, 1, rect)
        val baseline = -rect.exactCenterY()
        layout.lines.forEachIndexed { index, line ->
            val offset = (index - layout.lines.lastIndex / 2f) * PITCH * EM
            if (vertical) {
                val glyphs = line.splitMangaGlyphs()
                glyphs.forEachIndexed { row, glyph ->
                    val y = (row - glyphs.lastIndex / 2f) * EM
                    if (glyph.isNotBlank()) canvas.drawVerticalGlyph(glyph, -offset, y, baseline, paint, rect)
                }
            } else {
                paint.getTextBounds(line, 0, line.length, rect)
                val scale = minOf(1f, along / layout.size * EM / rect.width(), EM / rect.height())
                val checkpoint = canvas.save()
                canvas.translate(0f, offset)
                canvas.scale(scale, scale)
                canvas.drawText(line, -rect.exactCenterX(), -rect.exactCenterY(), paint)
                canvas.restoreToCount(checkpoint)
            }
        }
    } finally {
        canvas.restoreToCount(saved)
    }
}

private fun Canvas.drawVerticalGlyph(glyph: String, x: Float, y: Float, baseline: Float, paint: Paint, rect: Rect) {
    val checkpoint = save()
    translate(x, y)
    val ch = glyph.first()
    if (ch in TURN) rotate(90f)
    paint.getTextBounds(glyph, 0, glyph.length, rect)
    val cell = maxOf(EM.toInt(), rect.width(), rect.height()).toFloat()
    scale(EM / cell, EM / cell)
    when (ch) {
        in CORNER -> drawText(glyph, cell * .44f - rect.right, -cell * .44f - rect.top, paint)
        in "…‥ー—–―〜～" -> drawText(glyph, -rect.exactCenterX(), -rect.exactCenterY(), paint)
        else -> {
            // 保留引号、括号和小假名在字框内的相对位置。
            val left = (-paint.measureText(glyph) / 2f).coerceIn(-cell / 2 - rect.left, cell / 2 - rect.right)
            val base = baseline.coerceIn(-cell / 2 - rect.top, cell / 2 - rect.bottom)
            drawText(glyph, left, base, paint)
        }
    }
    restoreToCount(checkpoint)
}

private fun String.splitMangaGlyphs(): List<String> {
    val iterator = BreakIterator.getCharacterInstance(Locale.ROOT)
    iterator.setText(this)
    return buildList {
        var start = 0
        while (start < this@splitMangaGlyphs.length) {
            val end = iterator.next()
            add(substring(start, end))
            start = end
        }
    }
}

internal data class MangaTextLayout(val lines: List<String>, val size: Float)

private data class MangaWord(val value: String, val width: Float, val spaceBefore: Boolean)

/** 宽度以 em 为单位。先保留自然断点，再合并前后禁则标点，极长的连续串才强制分割。 */
private fun String.mangaWords(vertical: Boolean, measure: (String) -> Float): List<MangaWord> {
    val breaks = if (vertical) null else BreakIterator.getLineInstance(Locale.JAPANESE).apply { setText(this@mangaWords) }
    val words = mutableListOf<MangaWord>()
    val buffer = StringBuilder()
    var cells = 0
    var space = false
    var position = 0
    fun flush() {
        if (buffer.isEmpty()) return
        val value = buffer.toString()
        if (cells > 16) {
            // 没有自然断点的长串仍可按字素匀行，避免末行仅剩零头。
            value.splitMangaGlyphs().forEachIndexed { index, glyph ->
                words += MangaWord(glyph, if (vertical) 1f else measure(glyph), index == 0 && space)
            }
        } else {
            words += MangaWord(value, if (vertical) cells.toFloat() else measure(value), space)
        }
        buffer.clear()
        cells = 0
        space = false
    }
    var gap = false
    for (glyph in splitMangaGlyphs()) {
        if (glyph.isBlank()) {
            gap = true
        } else {
            val natural = gap || breaks == null || breaks.isBoundary(position)
            val allowed = buffer.isNotEmpty() && buffer.last() !in OPENING && glyph.first() !in CLOSING
            if (natural && allowed) {
                flush()
                space = gap
            }
            buffer.append(glyph)
            cells++
            gap = false
        }
        position += glyph.length
    }
    flush()
    return words
}

internal fun layoutMangaText(
    text: String,
    vertical: Boolean,
    along: Float,
    across: Float,
    maxSize: Float,
    measure: (String) -> Float,
): MangaTextLayout? {
    if (!along.isFinite() || !across.isFinite() || !maxSize.isFinite() || minOf(along, across, maxSize) <= 0f) return null
    val limited = if (text.length <= MAX_CHARS) text else text.take(MAX_CHARS - 1).trimEnd { it.isHighSurrogate() } + "…"
    val content = if (vertical) limited.replace('“', '「').replace('”', '」') else limited
    val paragraphs = content.lineSequence().filter { it.isNotBlank() }.map { it.mangaWords(vertical, measure) }.toList()
    if (paragraphs.isEmpty()) return null
    val space = if (vertical) 1f else measure(" ")

    // 贪心排版给出固定字号下的最少行数，二分确定最大可用字号。
    fun fits(size: Float): Boolean {
        val limit = along / size
        var count = paragraphs.size
        for (words in paragraphs) {
            var width = 0f
            for (word in words) {
                if (word.width > limit) return false
                val gap = if (width > 0 && word.spaceBefore) space else 0f
                if (width + gap + word.width > limit) {
                    count++
                    width = word.width
                } else {
                    width += gap + word.width
                }
            }
        }
        return (1f + (count - 1) * PITCH) * size <= across
    }

    val widest = paragraphs.maxOf { words -> words.maxOf { it.width } }.coerceAtLeast(.1f)
    var high = minOf(maxSize, across, along / widest)
    var low = 0f
    repeat(16) {
        val size = low + (high - low) / 2
        if (fits(size)) low = size else high = size
    }
    if (low <= 0f) return null
    return MangaTextLayout(paragraphs.flatMap { it.balancedLines(along / low, space) }, low)
}

// 同样行数下最小化各行剩余宽度的平方，避免最后一行只剩一字。
private fun List<MangaWord>.balancedLines(limit: Float, space: Float): List<String> {
    val cost = DoubleArray(size + 1) { Double.POSITIVE_INFINITY }
    val next = IntArray(size) { it + 1 }
    cost[size] = 0.0
    for (start in indices.reversed()) {
        var width = 0f
        for (end in start until size) {
            if (end > start && this[end].spaceBefore) width += space
            width += this[end].width
            if (width > limit) break
            val slack = 1.0 - width / limit
            val score = cost[end + 1] + size + slack * slack
            if (score <= cost[start]) {
                cost[start] = score
                next[start] = end + 1
            }
        }
    }
    val lines = mutableListOf<String>()
    var start = 0
    while (start < size) {
        val end = next[start]
        lines += buildString {
            for (i in start until end) {
                val word = this@balancedLines[i]
                if (i > start && word.spaceBefore) append(' ')
                append(word.value)
            }
        }
        start = end
    }
    return lines
}
