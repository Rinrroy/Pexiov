package com.nexio.pixiv.data

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlin.math.roundToInt

/** 相对于整张原图，左上为原点，横纵轴各 1000 格。 */
internal data class MangaBox(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
    val area get() = width * height

    fun overlap(other: MangaBox): Int =
        (minOf(right, other.right) - maxOf(left, other.left)).coerceAtLeast(0) *
            (minOf(bottom, other.bottom) - maxOf(top, other.top)).coerceAtLeast(0)

    fun conflicts(other: MangaBox) = overlap(other) > minOf(area, other.area) * .45f

    fun json() = JsonArray().apply {
        add(left)
        add(top)
        add(right)
        add(bottom)
    }
}

internal data class MangaBubble(
    val box: MangaBox,
    val text: String,
    val vertical: Boolean,
    val bold: Boolean,
    val fromOcr: Boolean = false,
)

internal object MangaLettering {
    const val VERSION = "manga-lettering-v2"

    private val fence = Regex("""(?is)```(?:json)?\s*(.*?)\s*```""")

    /** 接口数据逐项校验。空数组是有效的无字页，整批都无法定位则保留可重试的错误。 */
    fun decode(raw: String, hints: List<MangaBox> = emptyList()): List<MangaBubble> {
        if (raw.length > 65536) invalid()
        val json = raw.trim().removePrefix("\uFEFF")
        val root = runCatching { JsonParser.parseString(json) }.getOrNull()
            ?: fence.find(json)?.let { runCatching { JsonParser.parseString(it.groupValues[1]) }.getOrNull() }
            ?: invalid()
        val array = when {
            root.isJsonArray -> root.asJsonArray
            root.isJsonObject && root.asJsonObject.has("text") -> JsonArray().apply { add(root) }
            root.isJsonObject -> root.asJsonObject["bubbles"]?.takeIf { it.isJsonArray }?.asJsonArray ?: invalid()
            else -> invalid()
        }
        if (array.size() > 128) invalid()
        val rows = array.mapNotNull { if (it.isJsonObject) readBubble(it.asJsonObject, hints) else null }
        if (rows.isEmpty() && array.size() != 0) invalid()
        // 同时出现合并大框和多个精确小框时，优先使用与本机一致的框。
        val chosen = mutableListOf<MangaBubble>()
        for (row in rows.sortedByDescending { it.box in hints }) {
            if (chosen.none { it.box.conflicts(row.box) }) chosen += row
        }
        if (chosen.size > 64) invalid()
        return chosen.sortedBy { rows.indexOf(it) }
    }

    private fun readBubble(row: JsonObject, hints: List<MangaBox>): MangaBubble? {
        val text = row["text"]?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }
            ?.asString?.trim()?.takeIf { it.isNotBlank() && it.length <= 512 && '\u0000' !in it } ?: return null
        val id = row["id"]?.takeIf { it.isJsonPrimitive }?.asString?.toIntOrNull()
        val box = if (id != null && id in 1..hints.size) {
            hints[id - 1]
        } else {
            val values = row["box"]?.takeIf { it.isJsonArray && it.asJsonArray.size() == 4 }?.asJsonArray ?: return null
            val coords = values.map { v ->
                if (!v.isJsonPrimitive) return null
                v.asString.toDoubleOrNull()?.takeIf { it in 0.0..1000.0 } ?: return null
            }
            val scale = if (coords.max() <= 1.0) 1000 else 1
            val (l, t, r, b) = coords.map { (it * scale).roundToInt() }
            MangaBox(l, t, r, b)
        }
        if (box.width < 5 || box.height < 5 || box.area > 200000) return null
        val vertical = when (row["dir"]?.takeIf { it.isJsonPrimitive }?.asString?.lowercase()) {
            "v", "vertical" -> true
            "h", "horizontal" -> false
            else -> box.height > box.width
        }
        val bold = row["bold"]?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false
        return MangaBubble(box, text, vertical, bold, row["ocr"]?.toString() == "true")
    }

    /** 已经成功嵌入的框优先，补译只添加缺失区域。 */
    fun merge(kept: List<MangaBubble>, additions: List<MangaBubble>): List<MangaBubble> {
        val out = kept.toMutableList()
        for (row in additions) {
            if (out.size >= 64) break
            if (out.none { it.box.conflicts(row.box) }) out += row
        }
        return out
    }

    /**
     * 把识图服务给的框吸附到本机字迹上：一对一贪心配对，越贴合越优先。
     * 吸附后若与别的框冲突，只退回起冲突的那一条，不因为一处冲突放弃整页纠偏。
     */
    fun align(bubbles: List<MangaBubble>, hints: List<MangaBox>): List<MangaBubble> {
        if (bubbles.isEmpty() || hints.isEmpty()) return bubbles
        data class Pairing(val row: Int, val hint: Int, val score: Float)
        val pairings = mutableListOf<Pairing>()
        bubbles.forEachIndexed { i, bubble ->
            if (bubble.fromOcr) return@forEachIndexed
            val b = bubble.box
            hints.forEachIndexed { j, hint ->
                val overlap = hint.overlap(b)
                if (overlap <= 0) return@forEachIndexed
                val cover = overlap.toFloat() / minOf(hint.area, b.area)
                if (cover < .3f || hint.area > 5 * b.area || b.area > 6 * hint.area) return@forEachIndexed
                pairings += Pairing(i, j, cover)
            }
        }
        if (pairings.isEmpty()) return bubbles
        val rows = HashMap<Int, Int>()
        val used = HashSet<Int>()
        for (pairing in pairings.sortedWith(compareByDescending<Pairing> { it.score }.thenBy { it.row })) {
            if (pairing.row in rows || pairing.hint in used) continue
            rows[pairing.row] = pairing.hint
            used += pairing.hint
        }
        val adjusted = bubbles.mapIndexed { i, bubble ->
            rows[i]?.let { bubble.copy(box = hints[it]) } ?: bubble
        }.toMutableList()
        for (i in adjusted.indices) {
            val clash = adjusted.indices.any { j -> j != i && adjusted[j].box.conflicts(adjusted[i].box) }
            if (!clash) continue
            val original = bubbles[i]
            if (adjusted.indices.none { j -> j != i && adjusted[j].box.conflicts(original.box) }) adjusted[i] = original
        }
        val stillClash = adjusted.indices.any { i -> adjusted.indices.any { j -> j > i && adjusted[j].box.conflicts(adjusted[i].box) } }
        return if (stillClash) bubbles else adjusted
    }

    /** 旧缓存或识图服务把错开的对白合成大框时，按阅读顺序和标点拆回原位置。 */
    fun splitCombined(row: MangaBubble, hints: List<MangaBox>): List<MangaBubble> {
        if (row.fromOcr) return emptyList()
        val parts = hints.filter { it.overlap(row.box) >= it.area * .68 }
        if (parts.size != 2 || parts.sumOf { it.area } < row.box.area * .23) return emptyList()
        val (a, b) = parts.sortedBy { if (row.vertical) -it.right else it.top }
        val first = if (b.bottom <= a.top) b else a
        val second = if (first === a) b else a
        val value = row.text.trim()
        val target = value.length * (first.area.toDouble() / (first.area + second.area))
        val cuts = (1 until value.length).filter { i ->
            !value[i].isLowSurrogate() && value[i] !in "，。！？、；：,.?!…」』" &&
                value[i - 1] !in "「『（" && value.substring(0, i).isNotBlank() && value.substring(i).isNotBlank()
        }
        val cut = cuts.minByOrNull { i ->
            val boundary = value[i - 1].isWhitespace() || value[i - 1] in "，。！？、；：,.?!…」』"
            kotlin.math.abs(i - target) - if (boundary) value.length * .22 else 0.0
        } ?: return emptyList()
        return listOf(row.copy(box = first, text = value.take(cut).trim()), row.copy(box = second, text = value.drop(cut).trim()))
    }

    fun encode(bubbles: List<MangaBubble>): String = JsonArray().apply {
        for (bubble in bubbles) {
            add(
                JsonObject().apply {
                    add("box", bubble.box.json())
                    addProperty("text", bubble.text)
                    addProperty("dir", if (bubble.vertical) "v" else "h")
                    addProperty("bold", bubble.bold)
                    if (bubble.fromOcr) addProperty("ocr", true)
                },
            )
        }
    }.toString()

    private fun invalid(): Nothing = throw TranslationFailure(TranslationIssue.FORMAT)
}
