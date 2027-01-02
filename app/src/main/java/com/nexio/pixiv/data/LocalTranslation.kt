package com.nexio.pixiv.data

import android.content.Context
import android.os.Build
import java.io.File
import java.util.function.BooleanSupplier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class LocalModel(val id: String, val label: String, val file: File) {
    fun prompt(text: String): String {
        if (id == "SakuraLLM") {
            return "<|im_start|>system\n你是一个轻小说翻译模型，可以流畅通顺地将日文翻译成简体中文，并联系上下文正确使用人称代词，不擅自添加原文中没有的代词。" +
                "<|im_end|>\n<|im_start|>user\n将下面的日文文本翻译成中文：" + text + "<|im_end|>\n<|im_start|>assistant\n"
        }
        val instruction = if (id == "fumetodev") {
            "Translate the following text from Japanese into Simplified Chinese as natural, concise manga dialogue. " +
                "Preserve specific nouns, exact meaning, speaker intent, tone, punctuation, and sound effects. " +
                "Output only the translated result without any explanation:"
        } else {
            "将以下文本翻译为简体中文，注意只需要输出翻译后的结果，不要额外解释："
        }
        return "<｜hy_begin▁of▁sentence｜><｜hy_User｜>$instruction\n\n$text<｜hy_Assistant｜>"
    }
}

internal object LocalTranslation {
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var idle: Job? = null
    private val loaded by lazy {
        try {
            System.loadLibrary("offline_mt")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        }
    }

    val supported get() = Build.SUPPORTED_ABIS.contains("arm64-v8a") && android.os.Process.is64Bit()

    fun installed(context: Context): List<LocalModel> {
        if (!supported) return emptyList()
        return modelCatalog.mapNotNull { spec ->
            val file = spec.destination(context)
            if (file.length() == spec.bytes) LocalModel(spec.id, spec.label, file) else null
        }
    }

    suspend fun remove(file: File) = lock.withLock {
        if (idle != null) {
            idle?.cancel()
            idle = null
            release()
        }
        file.delete()
    }

    private external fun generate(file: ByteArray, prompt: ByteArray, active: BooleanSupplier): ByteArray?
    private external fun release()

    suspend fun translate(model: LocalModel, text: String): String = withContext(Dispatchers.IO) {
        val context = currentCoroutineContext()
        val output = StringBuilder()
        for (line in text.lines()) {
            if (output.isNotEmpty()) output.append('\n')
            for (part in line.chunked(320)) {
                context.ensureActive()
                if (part.isBlank()) continue
                val response = lock.withLock {
                    if (!loaded) throw TranslationFailure(TranslationIssue.SERVICE)
                    idle?.cancel()
                    try {
                        generate(model.file.path.toByteArray(), model.prompt(part).toByteArray()) { context.isActive }
                    } finally {
                        idle = scope.launch {
                            delay(60_000)
                            lock.withLock { if (isActive) release() }
                        }
                    }
                }
                context.ensureActive()
                val value = response?.decodeToString()?.trim()?.takeIf { it.isNotEmpty() && '\uFFFD' !in it }
                    ?: throw TranslationFailure(TranslationIssue.FORMAT)
                output.append(value)
            }
        }
        output.toString().trim()
    }
}
