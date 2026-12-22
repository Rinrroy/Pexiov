package com.nexio.pixiv.ui.components

/** 可分离盒式模糊。输入输出大小相同且不重叠，边缘复制最近像素。 */
internal fun boxBlurPass(
    src: IntArray,
    dst: IntArray,
    w: Int,
    h: Int,
    radius: Int,
    horizontal: Boolean,
) {
    val div = radius * 2 + 1
    val lines = if (horizontal) h else w
    val len = if (horizontal) w else h
    val lineStride = if (horizontal) 1 else w
    val lineStartStep = if (horizontal) w else 1

    for (line in 0 until lines) {
        val base = line * lineStartStep
        var a = 0
        var r = 0
        var g = 0
        var b = 0
        for (k in -radius..radius) {
            val p = src[base + k.coerceIn(0, len - 1) * lineStride]
            a += (p ushr 24) and 0xFF
            r += (p ushr 16) and 0xFF
            g += (p ushr 8) and 0xFF
            b += p and 0xFF
        }
        for (x in 0 until len) {
            dst[base + x * lineStride] =
                ((a / div) shl 24) or ((r / div) shl 16) or ((g / div) shl 8) or (b / div)
            val out = src[base + (x - radius).coerceIn(0, len - 1) * lineStride]
            val inc = src[base + (x + radius + 1).coerceIn(0, len - 1) * lineStride]
            a += ((inc ushr 24) and 0xFF) - ((out ushr 24) and 0xFF)
            r += ((inc ushr 16) and 0xFF) - ((out ushr 16) and 0xFF)
            g += ((inc ushr 8) and 0xFF) - ((out ushr 8) and 0xFF)
            b += (inc and 0xFF) - (out and 0xFF)
        }
    }
}
