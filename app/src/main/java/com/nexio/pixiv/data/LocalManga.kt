package com.nexio.pixiv.data

import android.graphics.BitmapFactory
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.japanese.JapaneseTextRecognizerOptions
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Coordinates use the same 1000 × 1000 page space as MangaLettering. */
internal data class OcrLine(val block: Int, val box: MangaBox, val text: String)

internal object LocalManga {
    // OCR may split vertical columns in one bubble into separate blocks.
    fun group(lines: List<OcrLine>, hints: List<MangaBox>, repairOnly: Boolean): List<MangaBubble> {
        val groups = linkedMapOf<Int, MutableList<OcrLine>>()
        for (line in lines) {
            val best = hints.indices.maxByOrNull { hints[it].overlap(line.box) }
            val match = best?.takeIf { hints[it].overlap(line.box) * 3 >= line.box.area && line.box.area > 0 }
            if (repairOnly && match == null) continue
            groups.getOrPut(match ?: (-1 - line.block)) { mutableListOf() }.add(line)
        }
        return groups.values.mapNotNull { group ->
            // A hint can cover just a fragment of a vertical line. OCR supplies the full extent.
            val box = MangaBox(
                group.minOf { it.box.left },
                group.minOf { it.box.top },
                group.maxOf { it.box.right },
                group.maxOf { it.box.bottom },
            )
            if (box.width < 5 || box.height < 5 || box.area > 200000) return@mapNotNull null
            val vertical = group.count { it.box.height > it.box.width } * 2 > group.size
            val ordered = if (vertical) {
                group.sortedWith(compareByDescending<OcrLine> { it.box.right }.thenBy { it.box.top })
            } else {
                group.sortedWith(compareBy<OcrLine> { it.box.top }.thenBy { it.box.left })
            }
            val text = ordered.joinToString("") { it.text.trim() }
            if (text.none { it in 'ぁ'..'ヿ' || it in '一'..'鿿' }) return@mapNotNull null
            MangaBubble(box, text, vertical, false, fromOcr = true)
        }.take(64)
    }

    // Called by the single local manga worker on Dispatchers.IO.
    private fun recognize(bytes: ByteArray): List<OcrLine> {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) throw TranslationFailure(TranslationIssue.FORMAT)
        opts.inSampleSize = AiTranslator.hintSampleSize(opts.outWidth, opts.outHeight)
        opts.inJustDecodeBounds = false
        val image = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: throw TranslationFailure(TranslationIssue.FORMAT)
        try {
            val client = TextRecognition.getClient(JapaneseTextRecognizerOptions.Builder().build())
            try {
                val result = Tasks.await(client.process(InputImage.fromBitmap(image, 0)))
                fun x(px: Int) = (px * 1000L / image.width).toInt().coerceIn(0, 1000)
                fun y(px: Int) = (px * 1000L / image.height).toInt().coerceIn(0, 1000)
                return result.textBlocks.flatMapIndexed { index, block ->
                    block.lines.mapNotNull { line ->
                        val rect = line.boundingBox ?: return@mapNotNull null
                        OcrLine(index, MangaBox(x(rect.left), y(rect.top), x(rect.right), y(rect.bottom)), line.text)
                    }
                }
            } finally {
                client.close()
            }
        } finally {
            image.recycle()
        }
    }

    suspend fun translate(bytes: ByteArray, hints: List<MangaBox>, model: LocalModel, repairOnly: Boolean): String {
        val bubbles = group(recognize(bytes), hints, repairOnly)
        val translated = bubbles.map { row ->
            currentCoroutineContext().ensureActive()
            val value = LocalTranslation.translate(model, row.text)
            if (value.length > 512) throw TranslationFailure(TranslationIssue.FORMAT)
            row.copy(text = value)
        }
        return MangaLettering.encode(MangaLettering.merge(emptyList(), translated))
    }
}
