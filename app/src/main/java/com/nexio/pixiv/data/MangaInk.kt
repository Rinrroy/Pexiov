package com.nexio.pixiv.data

import java.util.BitSet
import kotlin.math.abs
import kotlin.math.roundToInt

/** 在原图上找纯色纸面包围的笔画。与画框或气泡边缘相连的线条不属于字。 */
internal class MangaInk(
    private val pixels: IntArray,
    private val w: Int,
    private val h: Int,
    pageSpan: Int = maxOf(w, h),
) {
    private val scale = pageSpan.coerceAtLeast(1) / 1200f
    private val pad = (5 * scale).roundToInt().coerceAtLeast(1)
    private var work = IntArray(w * h)
    private val mark = ByteArray(w * h)
    private val scanned = BitSet(w * h)

    init {
        require(w > 0 && h > 0 && pixels.size == w * h)
    }

    private fun MangaBox.toPixels() = MangaBox(left * w / 1000, top * h / 1000, right * w / 1000, bottom * h / 1000)

    private fun MangaBox.normalized() = MangaBox(left * 1000 / w, top * 1000 / h, right * 1000 / w, bottom * 1000 / h)

    private fun MangaBox.expand(p: Int) = MangaBox(
        maxOf(0, left - p),
        maxOf(0, top - p),
        minOf(w, right + p),
        minOf(h, bottom + p),
    )

    private fun distance(a: Int, b: Int) = maxOf(
        abs((a and 255) - (b and 255)),
        abs((a shr 8 and 255) - (b shr 8 and 255)),
        abs((a shr 16 and 255) - (b shr 16 and 255)),
    )

    private inline fun visit(box: MangaBox, action: (Int) -> Unit) {
        for (y in box.top until box.bottom) {
            for (p in y * w + box.left until y * w + box.right) action(p)
        }
    }

    /** 整页定位结束后交出队列作输出缓冲。后续擦字只在气泡范围内分配队列，原始像素不变。 */
    fun copyForRendering(): IntArray {
        if (work.size != pixels.size) return pixels.copyOf()
        val output = work
        work = IntArray(0)
        return pixels.copyInto(output)
    }

    // 队列复用，同一块连通域中的点只入队一次。
    private fun flood(start: Int, box: MangaBox, value: Byte, next: Byte): Int {
        if (work.size < box.area) {
            work = IntArray(maxOf(box.area, work.size * 2).coerceAtMost(pixels.size))
        }
        var tail = 0
        fun add(i: Int) {
            if (mark[i] == value) {
                mark[i] = next
                work[tail++] = i
            }
        }
        add(start)
        var front = 0
        while (front < tail) {
            val p = work[front++]
            val x = p % w
            if (x > box.left) add(p - 1)
            if (x + 1 < box.right) add(p + 1)
            if (p >= (box.top + 1) * w) add(p - w)
            if (p < (box.bottom - 1) * w) add(p + w)
        }
        return tail
    }

    private fun bounds(count: Int): MangaBox {
        var l = w
        var r = 0
        var t = h
        var b = 0
        for (j in 0 until count) {
            val p = work[j]
            val x = p % w
            val y = p / w
            l = minOf(x, l)
            r = maxOf(x, r)
            t = minOf(y, t)
            b = maxOf(y, b)
        }
        return MangaBox(l, t, r + 1, b + 1)
    }

    /** 浅底通过气泡内部孔洞找字，深底再独立检查反白笔画。 */
    fun hints(): List<MangaBox> {
        val page = MangaBox(0, 0, w, h)
        scanned.clear()
        visit(page) { mark[it] = if (distance(pixels[it], -1) < 23) 1 else 0 }
        val out = mutableListOf<MangaBox>()
        var budget = w * h * 3
        visit(page) { p ->
            if (scanned[p] || mark[p].toInt() != 1 || out.size >= 96 || budget <= 0) return@visit
            val n = flood(p, page, 1, 2)
            for (j in 0 until n) scanned.set(work[j])
            if (n < maxOf(150, w * h / 900)) return@visit
            val box = bounds(n)
            if (n < box.area * .38 || box.area > w * h / 4 || minOf(box.width, box.height) < 4 * pad) return@visit
            budget -= box.area
            // 只有本气泡的纸面能围成字。别的白块不能隔断外部填充，否则会重复提取其他气泡和画面。
            visit(box) { mark[it] = 0 }
            for (j in 0 until n) mark[work[j]] = 4
            val holes = ArrayList<MangaBox>()
            // 不碰其它白色区域的标记。通过外部填充去掉与气泡外缘相连的非白色像素。
            val left = box.left
            val right = box.right - 1
            for (y in box.top until box.bottom) {
                flood(y * w + left, box, 0, 5)
                flood(y * w + right, box, 0, 5)
            }
            for (x in left..right) {
                flood(box.top * w + x, box, 0, 5)
                flood((box.bottom - 1) * w + x, box, 0, 5)
            }
            visit(box) { i ->
                if (mark[i].toInt() == 0) {
                    val size = flood(i, box, 0, 6)
                    if (size >= 3 && size < box.area * .16 && (0 until size).any { distance(pixels[work[it]], -1) > 102 }) {
                        val glyph = bounds(size)
                        if (maxOf(glyph.width, glyph.height) <= 16 * pad) holes += glyph
                    }
                }
            }
            visit(box) { i ->
                mark[i] = if (!scanned[i] && distance(pixels[i], -1) < 23) 1 else 0
            }
            if (holes.size in 2..1100) splitLetters(holes, out, 0)
        }
        out += lightInkHints(page)
        // 优先保留能安全清字的区域，先去重再交给识图服务。
        val selected = mutableListOf<MangaBox>()
        for (box in out.distinct().sortedByDescending { it.area }) {
            if (box.area > 200000 || minOf(box.width, box.height) < 5 || selected.any { it.conflicts(box) }) continue
            val patch = clean(MangaBubble(box, "", false, false), null) ?: continue
            if (minOf(patch.bounds.width, patch.bounds.height) < 2 * pad) continue
            // 彩稿气泡的白色描边会摊薄笔画占比，淡色纸面的门槛相应放宽。
            val tinted = distance(patch.paper, -1) > 40
            val minimum = if (tinted) .05f else .115f
            if (distance(patch.ink, patch.paper) >= 160 && patch.density >= minimum) selected += box
            if (selected.size == 48) break
        }
        return selected.sortedBy { it.top }
    }

    private fun splitLetters(holes: List<MangaBox>, out: MutableList<MangaBox>, depth: Int) {
        val rect = MangaBox(holes.minOf { it.left }, holes.minOf { it.top }, holes.maxOf { it.right }, holes.maxOf { it.bottom })
        if (holes.size < 2) return
        if (minOf(rect.width, rect.height) < pad * 2 || rect.area < 18 * pad * pad) return
        if (depth < 6) {
            // 连体气泡中相隔超过一个字距的两组文字分别排版。
            for (axis in 0..1) {
                fun start(b: MangaBox) = if (axis == 0) b.top else b.left
                fun end(b: MangaBox) = if (axis == 0) b.bottom else b.right
                val ordered = holes.sortedBy(::start)
                fun crossStart(b: MangaBox) = if (axis == 0) b.left else b.top
                fun crossEnd(b: MangaBox) = if (axis == 0) b.right else b.bottom
                // 此时填充已结束，直接借用队列保存后缀极值。每个孔洞/笔画至少 3 像素，
                // 两段各 size 个位置一定够用；递归发生在本层选好切点之后。
                val offset = ordered.size
                var lo = Int.MAX_VALUE
                var hi = Int.MIN_VALUE
                for (i in ordered.lastIndex downTo 1) {
                    lo = minOf(lo, crossStart(ordered[i]))
                    hi = maxOf(hi, crossEnd(ordered[i]))
                    work[i] = lo
                    work[offset + i] = hi
                }
                lo = crossStart(ordered.first())
                hi = crossEnd(ordered.first())
                var edge = end(ordered.first())
                var widest = 0
                var cut = 0
                for (i in 1 until ordered.size) {
                    val gap = start(ordered[i]) - edge
                    if (gap > widest && (gap > 3 * pad || (gap >= pad && staggered(lo, hi, work[i], work[offset + i])))) {
                        cut = i
                        widest = gap
                    }
                    lo = minOf(lo, crossStart(ordered[i]))
                    hi = maxOf(hi, crossEnd(ordered[i]))
                    edge = maxOf(edge, end(ordered[i]))
                }
                if (cut > 0) {
                    splitLetters(ordered.take(cut), out, depth + 1)
                    splitLetters(ordered.drop(cut), out, depth + 1)
                    return
                }
            }
        }
        out += rect.normalized()
    }

    // 斜向连体气泡两侧的文字投影往往相交，只有明显错开的两组长字列才拆开。
    private fun staggered(a0: Int, a1: Int, b0: Int, b1: Int): Boolean {
        val shortest = minOf(a1 - a0, b1 - b0)
        return shortest >= 6 * pad && minOf(a1, b1) - maxOf(a0, b0) < shortest * .52f
    }

    // 透明黑底会和人物轮廓、网点连在一起，改从周围有暗色留白的亮笔画出发。
    private fun lightInkHints(page: MangaBox): List<MangaBox> {
        val strokes = ArrayList<MangaBox>()
        val margin = (pad * .8f).roundToInt().coerceAtLeast(1)
        visit(page) { mark[it] = if (luma(pixels[it]) >= LIGHT_INK) 1 else 0 }
        visit(page) { start ->
            if (mark[start].toInt() != 1 || strokes.size >= 4096) return@visit
            val count = flood(start, page, 1, 2)
            if (count < 3 || count > 64 * pad * pad) return@visit
            val stroke = bounds(count)
            if (maxOf(stroke.width, stroke.height) > 8 * pad) return@visit
            var solid = 0
            for (j in 0 until count) if (luma(pixels[work[j]]) > 203) solid++
            if (solid < 2) return@visit
            val test = stroke.expand(margin)
            var dark = 0
            visit(test) { if (luma(pixels[it]) < DARK_TONE) dark++ }
            if (dark >= test.area * .55f) strokes += stroke
        }
        // 由上往下扫描，只检查仍可能相邻的笔画。横、竖排都允许断笔和列间距。
        val parent = IntArray(strokes.size) { it }
        fun root(index: Int): Int {
            var i = index
            while (i != parent[i]) {
                parent[i] = parent[parent[i]]
                i = parent[i]
            }
            return i
        }
        if (strokes.size < 3) return emptyList()
        val gap = (pad * 2.2f).roundToInt()
        // 相邻笔画的左边界最多相差一列。每列按发现顺序倒排，纵向超距就可以停止。
        val columnWidth = strokes.maxOf { it.width } + gap
        val reach = strokes.maxOf { it.height } + gap
        val heads = IntArray((w - 1) / columnWidth + 1) { -1 }
        val previous = IntArray(strokes.size)
        for (i in strokes.indices) {
            val a = strokes[i]
            val column = a.left / columnWidth
            for (c in maxOf(0, column - 1)..minOf(heads.lastIndex, column + 1)) {
                var j = heads[c]
                while (j >= 0) {
                    val b = strokes[j]
                    if (b.top + reach < a.top) break
                    if (a.top - b.bottom <= gap && maxOf(a.left - b.right, b.left - a.right) <= gap) {
                        parent[root(i)] = root(j)
                    }
                    j = previous[j]
                }
            }
            previous[i] = heads[column]
            heads[column] = i
        }
        val boxes = mutableListOf<MangaBox>()
        for (group in strokes.indices.groupBy(::root).values) {
            if (group.size !in 3..1100) continue
            splitLetters(group.map { strokes[it] }, boxes, 0)
            if (boxes.size >= 96) break
        }
        return boxes.filter { candidate ->
            val box = candidate.toPixels()
            if (minOf(box.width, box.height) < 3 * pad || maxOf(box.width, box.height) < 10 * pad) return@filter false
            val surround = box.expand(pad)
            var dark = 0
            var white = 0
            visit(surround) { if (luma(pixels[it]) < DARK_TONE) dark++ }
            visit(box) {
                val tone = luma(pixels[it])
                if (tone < DARK_TONE) dark--
                if (tone > 203) white++
            }
            dark > (surround.area - box.area) * .74f && white >= box.area * .055f
        }
    }

    /** 反白字仅修补高亮笔画和相邻的浅色毛边。深色线稿和网点不参与擦除。 */
    private fun cleanLightInk(box: MangaBox, bold: Boolean, output: IntArray?): Patch? {
        val search = box.expand(maxOf(1, pad / 2))
        val region = search.expand(3 * pad)
        var dark = 0
        var paper = 0
        visit(region) { p ->
            val level = luma(pixels[p])
            mark[p] = if (level >= LIGHT_INK) 1 else 0
            if (level < DARK_TONE) {
                dark++
                paper += level
            }
        }
        if (dark < region.area * .47f) return null
        var l = w
        var t = h
        var r = 0
        var b = 0
        var total = 0
        var peak = 0
        var ink = 0
        visit(search) { p ->
            if (mark[p].toInt() != 1) return@visit
            val size = flood(p, region, 1, 2)
            val glyph = bounds(size)
            if (glyph.left <= region.left || glyph.right >= region.right || glyph.top <= region.top ||
                glyph.bottom >= region.bottom || maxOf(glyph.width, glyph.height) > 12 * pad ||
                glyph.overlap(search) < glyph.area * .65f
            ) return@visit
            var brightest = 0
            for (j in 0 until size) {
                val color = pixels[work[j]]
                val value = luma(color)
                if (value > peak) {
                    peak = value
                    ink = color
                }
                brightest = maxOf(brightest, value)
            }
            if (brightest < 194) return@visit
            for (j in 0 until size) mark[work[j]] = 3
            total += size
            l = minOf(l, glyph.left)
            t = minOf(t, glyph.top)
            r = maxOf(r, glyph.right)
            b = maxOf(b, glyph.bottom)
        }
        val letters = MangaBox(l, t, r, b)
        if (total < 4 || total > box.area * .55f || letters.overlap(box) == 0) return null
        val density = total.toFloat() / letters.area
        if (density < .07f || density > .56f || letters.overlap(box) < box.area * .32f) return null
        val frame = letters.expand(maxOf(1, pad / 2))
        val mean = paper / dark
        if (output != null) {
            visit(frame) { p ->
                if (mark[p].toInt() == 3) {
                    for (y in p - w..p + w step w) {
                        for (i in y - 1..y + 1) {
                            if (mark[i].toInt() == 0 && luma(pixels[i]) >= DARK_TONE) mark[i] = 4
                        }
                    }
                }
            }
            visit(frame) { p ->
                if (mark[p].toInt() >= 3) output[p] = nearbyPaper(p, region, mean)
            }
        }
        return Patch(frame, ink, gray(mean), bold || density > .275f, density)
    }

    // 沿四个方向寻找笔画两侧最接近的样本，尽量延续线条和网点。
    private fun nearbyPaper(p: Int, region: MangaBox, mean: Int): Int {
        val x = p % w
        val y = p / w
        var chosen = gray(mean)
        var best = Int.MAX_VALUE
        for (axis in 0..3) {
            val dx = if (axis == 1) 0 else 1
            val dy = when (axis) {
                0 -> 0
                3 -> -1
                else -> 1
            }
            var first = -1
            var second = -1
            for (step in 1..(2 * pad + 2)) {
                if (first < 0 && x - step * dx >= region.left && y - step * dy in region.top until region.bottom) {
                    val i = p - step * (dx + dy * w)
                    if (mark[i].toInt() == 0 && luma(pixels[i]) < DARK_TONE) first = i
                }
                if (second < 0 && x + step * dx < region.right && y + step * dy in region.top until region.bottom) {
                    val i = p + step * (dx + dy * w)
                    if (mark[i].toInt() == 0 && luma(pixels[i]) < DARK_TONE) second = i
                }
                if (first < 0 || second < 0) continue
                val a = pixels[first]
                val b = pixels[second]
                val score = step * 6 + distance(a, b)
                if (score < best) {
                    best = score
                    chosen = if ((x + y) % 2 == 0) a else b
                }
                break
            }
        }
        return chosen
    }

    private fun gray(value: Int) = 0xff000000.toInt() or (value * 0x010101)

    private fun luma(color: Int) = ((color shr 16 and 255) * 77 + (color shr 8 and 255) * 150 + (color and 255) * 29) shr 8

    private companion object {
        const val DARK_TONE = 115
        const val LIGHT_INK = 154
    }

    // 同一页会多次试算框内和框外纸色。只遍历本次用过的桶，平票仍按桶号升序。
    private class PaperHistogram {
        private val counts = IntArray(4096)
        private val red = IntArray(4096)
        private val green = IntArray(4096)
        private val blue = IntArray(4096)
        private val used = IntArray(4096)
        private var size = 0

        fun reset() {
            for (i in 0 until size) {
                val bin = used[i]
                counts[bin] = 0
                red[bin] = 0
                green[bin] = 0
                blue[bin] = 0
            }
            size = 0
        }

        fun add(c: Int) {
            val bin = (c shr 12 and 0xf00) or (c shr 8 and 0xf0) or (c shr 4 and 15)
            if (counts[bin]++ == 0) used[size++] = bin
            red[bin] += (c shr 16) and 255
            green[bin] += (c shr 8) and 255
            blue[bin] += c and 255
        }

        private fun color(bin: Int): Int {
            val n = counts[bin]
            return (0xff shl 24) or ((red[bin] / n) shl 16) or ((green[bin] / n) shl 8) or (blue[bin] / n)
        }

        fun candidates(total: Int): List<Int> {
            val bins = ArrayList<Int>(3)
            for (i in 0 until size) {
                val bin = used[i]
                if (counts[bin] * 100 >= total * 12) bins += bin
            }
            bins.sortWith(compareByDescending<Int> { counts[it] }.thenBy { it })
            return bins.take(3).map(::color)
        }

        fun majority(total: Int): Int? {
            for (i in 0 until size) {
                val bin = used[i]
                if (counts[bin] >= total * .6f) return color(bin)
            }
            return null
        }
    }

    private val histogram by lazy(LazyThreadSafetyMode.NONE) { PaperHistogram() }

    /** 取框里占比最高的几种底色。彩稿气泡有渐变或白描边时，主色未必是真的纸面，交给调用方逐个试。 */
    private fun papers(box: MangaBox): List<Int> {
        val colors = histogram
        colors.reset()
        visit(box) { colors.add(pixels[it]) }
        return colors.candidates(box.area.coerceAtLeast(1))
    }

    /** 先试原坐标，再按本机字迹校准。所有试算不改像素，失败时保留底图。 */
    fun plan(rows: List<MangaBubble>): MangaPlan {
        val hints = hints()
        val placed = mutableListOf<MangaBubble>()
        val occupied = mutableListOf<MangaBox>()
        val skipped = mutableListOf<MangaBubble>()
        fun place(row: MangaBubble): Boolean {
            val patch = clean(row, null) ?: return false
            if (occupied.any { it.overlap(patch.bounds) > 0 } || placed.any { it.box.conflicts(row.box) }) return false
            placed += row
            occupied += patch.bounds
            return true
        }
        val adjusted = MangaLettering.align(rows, hints)
        rows.forEachIndexed { index, row ->
            val split = MangaLettering.splitCombined(row, hints)
            if (split.size == 2 && clean(row, null) == null && placed.size + 2 <= 64) {
                for (part in split) if (!place(part)) skipped += part
            } else if (placed.size >= 64 || (!place(adjusted[index]) && (adjusted[index] == row || !place(row)))) {
                skipped += row
            }
        }
        // 仅补有明确字迹且尚未排入译文的位置。画面纹理或小装饰不主动当作对白。
        val gaps = hints.filter { hint ->
            val area = hint.toPixels()
            maxOf(area.width, area.height) >= pad * 11 && area.area >= 52 * pad * pad &&
                placed.none { it.box.conflicts(hint) } && occupied.none { it.overlap(area) > 0 }
        }
        return MangaPlan(placed, skipped, gaps)
    }

    internal data class Patch(val bounds: MangaBox, val ink: Int, val paper: Int, val bold: Boolean, val density: Float)

    /** 仅修补字迹及其抗锯齿边缘，不把气泡当成实心矩形。坐标始终参考未修改的页面。 */
    fun clean(bubble: MangaBubble, output: IntArray?): Patch? =
        cleanBox(bubble.box.toPixels(), bubble.bold, output)

    internal fun cleanBox(box: MangaBox, bold: Boolean, output: IntArray?): Patch? {
        if (minOf(box.width, box.height) < 3) return null
        val papers = papers(box)
        if (papers.isEmpty()) return cleanLightInk(box, bold, output)
        if (luma(papers.first()) < DARK_TONE) {
            cleanLightInk(box, bold, output)?.let { return it }
        }
        for (bg in papers) {
            cleanPaper(box, bg, bold, output)?.let { return it }
        }
        return cleanBlock(box, bold, output)
    }

    /**
     * 彩稿气泡的兜底：白描边和深色字连成一片、甚至贴着气泡边框时，按框擦掉框内的非纸面像素。
     * 只有框外一圈仍是同一纸面（说明框住的确实是气泡里的字）才动手。
     */
    private fun cleanBlock(box: MangaBox, bold: Boolean, output: IntArray?): Patch? {
        val search = box.expand(pad)
        val ring = box.expand(pad * 2)
        // 框外一圈应当是均匀的纸面；用它定底色，避免把框里的白色描边当成纸。
        val colors = histogram
        colors.reset()
        var ringTotal = 0
        visit(ring) { p ->
            val x = p % w
            val y = p / w
            if (x in search.left until search.right && y in search.top until search.bottom) return@visit
            colors.add(pixels[p])
            ringTotal++
        }
        val bg = colors.majority(ringTotal) ?: return null
        if (luma(bg) < DARK_TONE) return null
        var count = 0
        var dark = 0
        var peak = 0
        var ink = 0
        var l = w
        var t = h
        var r = 0
        var b = 0
        visit(search) { p ->
            val c = pixels[p]
            val delta = distance(c, bg)
            if (delta > 42) {
                mark[p] = 1
                count++
                if (luma(c) < DARK_TONE) dark++
                if (delta > peak) {
                    peak = delta
                    ink = c
                }
                val x = p % w
                val y = p / w
                if (x < l) l = x
                if (x + 1 > r) r = x + 1
                if (y < t) t = y
                if (y + 1 > b) b = y + 1
            } else {
                mark[p] = 0
            }
        }
        if (count < 4 || count > search.area * .7f || peak < 83 || dark < maxOf(8, count / 20)) return null
        val letters = MangaBox(l, t, r, b)
        if (letters.left <= search.left || letters.top <= search.top ||
            letters.right >= search.right || letters.bottom >= search.bottom
        ) return null
        if (output != null) {
            visit(search) { p ->
                if (mark[p].toInt() != 1) return@visit
                val x = p % w
                val y = p / w
                for (yy in maxOf(search.top, y - 1)..minOf(search.bottom - 1, y + 1)) {
                    for (xx in maxOf(search.left, x - 1)..minOf(search.right - 1, x + 1)) {
                        val i = yy * w + xx
                        if (distance(pixels[i], bg) > 20) output[i] = bg
                    }
                }
            }
        }
        val density = dark.toFloat() / letters.area
        return Patch(letters, ink, bg, bold || density > .29f, density)
    }

    /** 浅底（白纸或彩稿里的淡色气泡）上擦字。带描边的彩稿字块会连同描边一起清掉。 */
    private fun cleanPaper(box: MangaBox, bg: Int, bold: Boolean, output: IntArray?): Patch? {
        val region = box.expand(pad * 6)
        val search = box.expand(pad)
        val maxGlyph = minOf(16 * pad, maxOf(box.width, box.height) + pad)
        visit(region) { p -> mark[p] = if (distance(pixels[p], bg) > 42) 1 else 0 }
        var l = w
        var t = h
        var r = 0
        var b = 0
        var contrast = 0
        var ink = 0
        var total = 0
        var strokes = 0
        visit(search) { p ->
            if (mark[p].toInt() != 1) return@visit
            val count = flood(p, region, 1, 2)
            val glyph = bounds(count)
            if (glyph.left <= region.left || glyph.top <= region.top || glyph.right >= region.right ||
                glyph.bottom >= region.bottom || glyph.overlap(search) < glyph.area * .45 ||
                glyph.width > 8 * glyph.height + pad || glyph.height > 8 * glyph.width + pad
            ) return@visit
            var peak = 0
            var darkest = 0
            var dark = 0
            for (j in 0 until count) {
                val c = pixels[work[j]]
                val delta = distance(c, bg)
                if (delta > peak) {
                    peak = delta
                    darkest = c
                }
                if (luma(c) < DARK_TONE) dark++
            }
            if (peak < 83) return@visit
            // 彩稿气泡常用「深色字 + 白描边」：描边和字连成一大块，整块擦回底色，粗细只看深色笔画。
            val block = maxOf(glyph.width, glyph.height) > maxGlyph
            if (block && dark < count * .04f) return@visit
            if (peak > contrast) {
                contrast = peak
                ink = darkest
            }
            for (j in 0 until count) mark[work[j]] = 3
            total += count
            strokes += if (block) dark else count
            l = minOf(l, glyph.left)
            r = maxOf(r, glyph.right)
            t = minOf(t, glyph.top)
            b = maxOf(b, glyph.bottom)
        }
        val letters = MangaBox(l, t, r, b)
        if (total < 4 || total > box.area * .8 || letters.overlap(box) == 0) return null
        val frame = letters.expand((pad / 2).coerceAtLeast(1))
        // 留在框内的粗线大多是画面或边框。遇到它们时保留原图。
        var obstacle = 0
        visit(letters) { if (mark[it].toInt() == 2 && distance(pixels[it], bg) > 96) obstacle++ }
        if (obstacle > letters.area * .018) return null
        if (output != null) visit(frame) { p ->
            if (mark[p].toInt() == 3) {
                for (y in p - w..p + w step w) {
                    for (i in y - 1..y + 1) if (mark[i].toInt() != 2) output[i] = bg
                }
            }
        }
        val density = strokes.toFloat() / letters.area
        return Patch(frame, ink, bg, bold || density > .29f, density)
    }
}

internal data class MangaPlan(
    val placed: List<MangaBubble>,
    val skipped: List<MangaBubble>,
    val gaps: List<MangaBox>,
) {
    val incomplete get() = gaps.isNotEmpty() || skipped.isNotEmpty()
}

internal const val MaxInkPlanPixels = 3_000_000L

internal fun inkPlanDimensions(width: Int, height: Int, maxPixels: Long = MaxInkPlanPixels): Pair<Int, Int>? {
    val pixels = width.toLong() * height
    if (width <= 0 || height <= 0 || maxPixels <= 0L || pixels <= maxPixels) return null
    val scale = kotlin.math.sqrt(maxPixels.toDouble() / pixels)
    val cap = maxPixels.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    fun fit(edge: Int) = (edge * scale).toInt().coerceIn(1, cap)
    return fit(width) to fit(height)
}

/**
 * 超大图或竖条长漫在降采样完成全页气泡定位后，直接在原尺寸页面上按单气泡局部窗口提取像素并做 1:1 精擦，
 * 既避免分配整页像素工作区，又保留原图线条与矢量排字清晰度。
 */
internal fun cleanPlacedTiles(
    pageWidth: Int,
    pageHeight: Int,
    placed: List<MangaBubble>,
    maxTilePixels: Long = MaxInkPlanPixels,
    readTile: (MangaBox) -> IntArray,
    writeTile: (MangaBox, IntArray) -> Unit,
): List<Pair<MangaInk.Patch, MangaBubble>> {
    if (pageWidth <= 0 || pageHeight <= 0 || placed.isEmpty()) return emptyList()
    // 条漫高度可能远超宽度，笔画粗细与外扩尺度跟随短边比例封顶，避免在万像素长条漫上过度外扩。
    val pageSpan = maxOf(pageWidth, pageHeight).coerceAtMost(minOf(pageWidth, pageHeight) * 2)
    val pad = (5 * (pageSpan / 1200f)).roundToInt().coerceAtLeast(1)
    val margin = pad * 7 + 4
    val patches = ArrayList<Pair<MangaInk.Patch, MangaBubble>>(placed.size)
    for (bubble in placed) {
        val fullBox = MangaBox(
            (bubble.box.left * pageWidth / 1000).coerceIn(0, pageWidth),
            (bubble.box.top * pageHeight / 1000).coerceIn(0, pageHeight),
            (bubble.box.right * pageWidth / 1000).coerceIn(0, pageWidth),
            (bubble.box.bottom * pageHeight / 1000).coerceIn(0, pageHeight),
        )
        if (minOf(fullBox.width, fullBox.height) < 3) continue
        val tile = MangaBox(
            maxOf(0, fullBox.left - margin),
            maxOf(0, fullBox.top - margin),
            minOf(pageWidth, fullBox.right + margin),
            minOf(pageHeight, fullBox.bottom + margin),
        )
        val tw = tile.width
        val th = tile.height
        if (minOf(tw, th) < 3 || tw.toLong() * th > maxTilePixels) continue
        val input = readTile(tile)
        if (input.size != tw * th) continue
        val ink = MangaInk(input, tw, th, pageSpan)
        val output = ink.copyForRendering()
        val localBox = MangaBox(
            fullBox.left - tile.left,
            fullBox.top - tile.top,
            fullBox.right - tile.left,
            fullBox.bottom - tile.top,
        )
        val patch = ink.cleanBox(localBox, bubble.bold, output) ?: continue
        writeTile(tile, output)
        val pageBounds = MangaBox(
            (tile.left + patch.bounds.left).coerceIn(0, pageWidth),
            (tile.top + patch.bounds.top).coerceIn(0, pageHeight),
            (tile.left + patch.bounds.right).coerceIn(0, pageWidth),
            (tile.top + patch.bounds.bottom).coerceIn(0, pageHeight),
        )
        if (pageBounds.width > 0 && pageBounds.height > 0) {
            patches += patch.copy(bounds = pageBounds) to bubble
        }
    }
    return patches
}
