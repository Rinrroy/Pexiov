package com.nexio.pixiv.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request

internal data class ModelSpec(
    val id: String,
    val label: String,
    val bytes: Long,
    val sha256: String,
    val repo: String,
    val revision: String,
    val filename: String,
    val license: String,
) {
    val source get() = "https://huggingface.co/$repo"
    val urls get() = buildList {
        if (id == "tencent") add("https://www.modelscope.cn/models/Tencent-Hunyuan/Hy-MT2-1.8B-GGUF/resolve/master/$filename")
        add("$source/resolve/$revision/$filename")
        add("https://hf-mirror.com/$repo/resolve/main/$filename")
    }

    fun destination(context: Context) = File(context.noBackupFilesDir, "mt/$id.gguf")
}

internal val modelCatalog = listOf(
    ModelSpec(
        "DXTO",
        "Manga-JaZh 1.8B",
        1079996704L,
        "e1c4e5f0c2bfe71ae8f63b9f051b7179b97405c45cdf5c2ce2a127b340e88967",
        "DXTO/HY-MT2-1.8B-Manga-JaZh",
        "2c379b2814d83822bc734dbd871a9b20387b5776",
        "HY-MT2-1.8B-Manga-JaZh-Q4_0.gguf",
        "",
    ),
    ModelSpec(
        "fumetodev",
        "JP Manga 1.8B",
        1133080416L,
        "7ffb275d839a8463f4a4ab4cc1fe22107d9d83ec85464f11ed8ef648f71ef21f",
        "fumetodev/Hy-MT2-1.8B-JP-Manga-Finetune-chinese-zh-Hans-v1-GGUF",
        "e5c4591e678ad7a0e46a305a02468d6da4e90fb9",
        "manga-zh-Hans-v1-Q4_K_M.gguf",
        "Apache-2.0",
    ),
    ModelSpec(
        "tencent",
        "Hy-MT2 1.8B",
        1133080448L,
        "dc5f44fcf1fa496ee7ad725982c0c8c553a4de00259b53af84c4b89fb0c06699",
        "tencent/Hy-MT2-1.8B-GGUF",
        "6c541cd9ceb0f6ae60efb2c29fb597a498203db1",
        "Hy-MT2-1.8B-Q4_K_M.gguf",
        "Apache-2.0",
    ),
    ModelSpec(
        "SakuraLLM",
        "Sakura 1.5B",
        3560416256L,
        "eb0f76c7d52710329c4071d8fbbef5c51f9a4f047c066472e6c7063a53e45764",
        "SakuraLLM/Sakura-1.5B-Qwen2.5-v1.0-GGUF",
        "959df27e558735027e0e56b65cda800871973538",
        "sakura-1.5b-qwen2.5-v1.0-fp16.gguf",
        "CC BY-NC-SA 4.0",
    ),
)

internal class ModelFile(val spec: ModelSpec, val target: File) {
    val partial = File(target.path + ".part")
    val offset get() = partial.length()

    fun receive(input: InputStream, start: Long, progress: (Long) -> Unit) {
        if (start != 0L && start != offset) throw IOException()
        java.io.FileOutputStream(partial, start > 0).buffered().use { output ->
            val buffer = ByteArray(128 * 1024)
            var count = start
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                count += read
                if (count > spec.bytes) throw IOException()
                output.write(buffer, 0, read)
                progress(count)
            }
            if (count != spec.bytes) throw IOException()
        }
    }

    fun install(checkPaused: () -> Unit) {
        if (offset != spec.bytes) throw IOException()
        val digest = MessageDigest.getInstance("SHA-256")
        partial.inputStream().use { stream ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                checkPaused()
                val read = stream.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        if (digest.digest().joinToString("") { "%02x".format(it) } != spec.sha256) {
            partial.delete()
            throw IOException()
        }
        if (!partial.renameTo(target)) throw IOException()
    }
}

internal object ModelDownloads {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val client by lazy {
        AppHttp.base.newBuilder().cache(null).followSslRedirects(false).readTimeout(45, TimeUnit.SECONDS).build()
    }

    data class Status(
        val id: String = "",
        val busy: Boolean = false,
        val bytes: Long = 0,
        val error: Boolean = false,
        val full: Boolean = false,
    )
    var status by mutableStateOf(Status())
        private set

    @Volatile private var paused = false

    @Volatile private var call: Call? = null

    fun pause() {
        paused = true
        call?.cancel()
    }

    private fun checkPaused() {
        if (paused) throw IOException()
    }

    fun start(context: Context, spec: ModelSpec, delete: Boolean = false) {
        if (status.busy || AiSettings.localModel?.id == spec.id) return
        val app = context.applicationContext
        val file = ModelFile(spec, spec.destination(app))
        paused = false
        status = Status(spec.id, true, file.offset)
        scope.launch {
            var result = Status(spec.id)
            try {
                withContext(Dispatchers.IO) {
                    if (delete) {
                        if (file.partial.exists() && !file.partial.delete()) throw IOException()
                        if (file.target.exists() && !LocalTranslation.remove(file.target)) throw IOException()
                    } else {
                        val dir = requireNotNull(file.target.parentFile)
                        dir.mkdirs()
                        if (file.offset > spec.bytes && !file.partial.delete()) throw IOException()
                        if (dir.usableSpace < spec.bytes - file.offset + 64L * 1024 * 1024) {
                            result = result.copy(full = true)
                        } else {
                            download(file)
                        }
                    }
                }
            } catch (_: IOException) {
                result = result.copy(error = !paused)
            } finally {
                call = null
                AiSettings.refreshModels(app)
                status = result
            }
        }
    }

    private fun download(file: ModelFile) {
        val spec = file.spec
        for (url in spec.urls) {
            checkPaused()
            val start = file.offset
            if (start == spec.bytes) break
            try {
                val request = Request.Builder().url(url).header("Accept-Encoding", "identity")
                if (start > 0) request.header("Range", "bytes=$start-")
                val active = client.newCall(request.build())
                call = active
                checkPaused()
                active.execute().use { response ->
                    val offset = when (response.code) {
                        200 -> 0L
                        206 -> {
                            if (response.header("Content-Range") != "bytes $start-${spec.bytes - 1}/${spec.bytes}") throw IOException()
                            start
                        }
                        else -> throw IOException()
                    }
                    val body = response.body
                    if (body.contentLength() >= 0 && body.contentLength() != spec.bytes - offset) throw IOException()
                    var last = offset
                    file.receive(body.byteStream(), offset) { bytes ->
                        checkPaused()
                        if (bytes - last >= 2_000_000) {
                            status = Status(spec.id, true, bytes)
                            last = bytes
                        }
                    }
                }
                break
            } catch (_: IOException) {
                checkPaused()
            }
        }
        if (file.offset != spec.bytes) throw IOException()
        status = Status(spec.id, true, spec.bytes)
        file.install(::checkPaused)
    }
}
