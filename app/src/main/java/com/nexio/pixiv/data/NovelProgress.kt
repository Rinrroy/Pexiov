package com.nexio.pixiv.data

import com.google.gson.JsonObject
import kotlin.math.abs
import kotlin.math.roundToInt

/** 用原文定位，段内偏移按实际段高折算，兼容横竖屏和译文重新排版。不保存正文。 */
@ConsistentCopyVisibility
data class NovelProgress internal constructor(
    val paragraph: Int,
    val count: Int,
    private val fingerprint: Int,
    private val offset: Int,
    private val height: Int,
) {
    internal fun resolve(lines: List<String>): Int? {
        if (lines.isEmpty()) return null
        if (lines.getOrNull(paragraph)?.hashCode() == fingerprint) return paragraph
        // 修订时可能在前面插入或删掉若干段。若原段消失，回到最接近的有效段首。
        return lines.indices.asSequence().filter { lines[it].hashCode() == fingerprint }
            .minByOrNull { abs(it - paragraph) } ?: paragraph.coerceIn(lines.indices)
    }

    internal fun offsetFor(line: String, newHeight: Int): Int {
        if (line.hashCode() != fingerprint || newHeight <= 0) return 0
        return (offset.toDouble() / height * newHeight).roundToInt().coerceIn(0, newHeight - 1)
    }

    internal fun encode() = JsonObject().apply {
        addProperty("paragraph", paragraph)
        addProperty("count", count)
        addProperty("hash", fingerprint)
        addProperty("offset", offset)
        addProperty("height", height)
    }

    companion object {
        internal fun capture(lines: List<String>, index: Int, offset: Int, height: Int): NovelProgress? {
            if (index !in lines.indices || height <= 0) return null
            return NovelProgress(index, lines.size, lines[index].hashCode(), offset.coerceIn(0, height - 1), height)
        }

        internal fun decode(value: JsonObject?): NovelProgress? {
            if (value == null) return null
            return runCatching {
                NovelProgress(
                    value.get("paragraph").asInt,
                    value.get("count").asInt,
                    value.get("hash").asInt,
                    value.get("offset").asInt,
                    value.get("height").asInt,
                ).takeIf { it.paragraph in 0 until it.count && it.offset in 0 until it.height }
            }.getOrNull()
        }
    }
}
