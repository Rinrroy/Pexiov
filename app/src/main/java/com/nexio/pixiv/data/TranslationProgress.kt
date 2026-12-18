package com.nexio.pixiv.data

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal data class TranslationProgress(
    val lines: List<String?>,
    val issues: Map<Int, TranslationIssue> = emptyMap(),
) {
    val done = lines.count { it != null }
    val complete = lines.isNotEmpty() && done == lines.size
    val remaining = lines.size - done
}

/** Only translate missing, contiguous paragraphs. The source index never depends on completion order. */
internal object TranslationRunner {
    private fun pending(source: List<String>, saved: TranslationProgress, only: Int?): List<IntRange> {
        if (only != null) {
            require(only in source.indices)
            return if (saved.lines[only] == null) listOf(only..only) else emptyList()
        }
        val result = mutableListOf<IntRange>()
        var start = 0
        while (start < source.size) {
            if (saved.lines[start] != null) {
                start++
                continue
            }
            var end = start + 1
            var length = source[start].length
            while (end < source.size && saved.lines[end] == null && length + source[end].length <= 900) {
                length += source[end++].length
            }
            result += start until end
            start = end
        }
        return result
    }

    suspend fun run(
        source: List<String>,
        initial: TranslationProgress,
        only: Int? = null,
        workers: Int = 3,
        checkpoint: suspend (TranslationProgress) -> Unit,
        translate: suspend (List<String>) -> List<String>,
    ): TranslationProgress = coroutineScope {
        require(initial.lines.size == source.size && workers > 0)
        val batches = pending(source, initial, only)
        var next = 0
        var progress = initial
        val lock = Mutex()
        List(minOf(workers, batches.size)) {
            async {
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val range = lock.withLock { batches.getOrNull(next++) } ?: break
                    var failure: TranslationIssue? = null
                    val pieces = try {
                        translate(source.subList(range.first, range.last + 1)).also {
                            if (it.size != range.last - range.first + 1) throw TranslationFailure(TranslationIssue.FORMAT)
                        }
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (error: TranslationFailure) {
                        failure = error.issue
                        null
                    } catch (_: IOException) {
                        failure = TranslationIssue.NETWORK
                        null
                    }
                    currentCoroutineContext().ensureActive()
                    lock.withLock {
                        val lines = progress.lines.toMutableList()
                        val issues = progress.issues.toMutableMap()
                        for (index in range) {
                            val line = pieces?.get(index - range.first)?.takeIf { it.isNotBlank() }
                            lines[index] = line
                            if (line == null) issues[index] = failure ?: TranslationIssue.FORMAT else issues.remove(index)
                        }
                        if (failure == TranslationIssue.AUTH || failure == TranslationIssue.RATE_LIMIT ||
                            failure == TranslationIssue.SERVICE || failure == TranslationIssue.NETWORK
                        ) {
                            // 未发出的批次留空，不把未请求的段落误报为拒译。
                            next = batches.size
                        }
                        progress = TranslationProgress(lines, issues)
                        checkpoint(progress)
                    }
                }
            }
        }.awaitAll()
        progress
    }
}
