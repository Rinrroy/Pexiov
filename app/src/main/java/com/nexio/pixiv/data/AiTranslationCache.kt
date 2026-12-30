package com.nexio.pixiv.data

import android.content.Context
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.concurrent.locks.ReentrantReadWriteLock
import java.util.zip.CRC32
import java.util.zip.CheckedInputStream
import java.util.zip.CheckedOutputStream
import kotlin.concurrent.read
import kotlin.concurrent.write

// 统计和清理独占目录。相同目标及其旧版缓存共用条带锁，不同作品可以并行读写。
private val directoryLock = ReentrantReadWriteLock()
private val cacheLocks = Array(32) { Any() }

object AiTranslationCache {
    private fun directory(context: Context) = File(context.filesDir, "ai-translations")

    internal fun open(context: Context, novelId: Long, lang: String, rules: String, source: List<String>): TranslationStore =
        open(directory(context), novelId, lang, rules, source)

    internal fun open(dir: File, novelId: Long, lang: String, rules: String, source: List<String>): TranslationStore {
        // 前缀保留段落边界。故意不包含引擎，切换服务后可继续填补缺段。
        val digest = MessageDigest.getInstance("SHA-256")
        fun add(value: String) {
            digest.update("${value.length}:".toByteArray())
            digest.update(value.toByteArray())
        }
        add(lang)
        add(rules)
        source.forEach(::add)
        val key = digest.digest().joinToString("") { "%02x".format(it) }
        val legacy = "${novelId}_${lang.hashCode().toString(16)}${TranslationRules.cacheSuffix(rules)}.txt"
        return TranslationStore(File(dir, "${novelId}_$key.v2"), File(dir, legacy), source.size)
    }

    /** 缓存占用统计：篇数 + 字节数（设置页「清理缓存」用）。 */
    fun stats(context: Context): Pair<Int, Long> = directoryLock.write {
        val files = directory(context).listFiles().orEmpty().filter { it.isFile && it.extension != "tmp" }
        files.size to files.sumOf { it.length() }
    }

    /** 清空全部译文缓存，返回删掉的篇数。 */
    fun clear(context: Context): Int = directoryLock.write {
        directory(context).listFiles().orEmpty().count { it.isFile && it.delete() && it.extension != "tmp" }
    }

    /** 按类别清空：小说（文件名不以 - 开头）或漫画（以 - 开头），返回删掉的篇数。 */
    fun clear(context: Context, manga: Boolean): Int = directoryLock.write {
        var removed = 0
        directory(context).listFiles().orEmpty().forEach { file ->
            if (file.isFile && file.extension != "tmp" && file.name.startsWith("-") == manga && file.delete()) {
                removed++
            }
        }
        removed
    }
}

internal class TranslationStore(private val target: File, private val legacy: File, private val size: Int) {
    private val lock = cacheLocks[legacy.hashCode().and(Int.MAX_VALUE) % cacheLocks.size]
    private var lastWrite: Pair<BasicFileAttributes, TranslationProgress>? = null

    private inline fun <T> locked(block: () -> T): T = directoryLock.read { synchronized(lock, block) }

    private fun attributes() = runCatching {
        Files.readAttributes(target.toPath(), BasicFileAttributes::class.java)
    }.getOrNull()

    // 只在连续保存时复用上一次成功替换的快照。其他阅读页原子换文件后须重新合并。
    private fun previous(): TranslationProgress? {
        val (before, progress) = lastWrite ?: return load()
        val now = attributes()
        if (now != null && before.fileKey() != null && before.fileKey() == now.fileKey() &&
            before.size() == now.size() && before.lastModifiedTime() == now.lastModifiedTime()
        ) {
            return progress
        }
        lastWrite = null
        return load()
    }

    fun load(): TranslationProgress? = locked {
        runCatching {
            if (target.exists()) return readProgress()
            // 旧版没有原文摘要。校验后一次性改名绑定当前原文，避免同段数的修订版再次命中。
            val bound = File(target.path + ".txt")
            val text = if (bound.exists()) bound else legacy
            if (!text.isFile || size == 0) return null
            val lines = Files.newBufferedReader(text.toPath()).use { reader ->
                List(size) { requireNotNull(reader.readLine()).also { require(it.isNotBlank()) } }
                    .also { require(reader.readLine() == null) }
            }
            if (text == legacy) Files.move(legacy.toPath(), bound.toPath(), ATOMIC_MOVE)
            TranslationProgress(lines)
        }.getOrNull()
    }

    fun save(progress: TranslationProgress, replacePage: Int? = null): Boolean = locked {
        runCatching {
            require(size > 0 && progress.lines.size == size)
            require(progress.lines.none { it != null && it.isBlank() })
            require(progress.issues.keys.all { it in progress.lines.indices && progress.lines[it] == null })
            val saved = previous()
            val lines = progress.lines.mapIndexed { i, line ->
                if (i == replacePage && line != null) line else saved?.lines?.get(i) ?: line
            }
            val issues = (saved?.issues.orEmpty() + progress.issues).filterKeys { lines[it] == null }
            val merged = TranslationProgress(lines, issues)
            if (merged != saved) {
                writeProgress(merged)
                lastWrite = attributes()?.let { it to merged }
            }
            true
        }.getOrDefault(false)
    }

    // 文件头校验缓存键。每段按 UTF-8 字节数存储，-1 表示待译，后跟可选的失败原因。
    private fun readProgress(): TranslationProgress {
        val crc = CRC32()
        DataInputStream(CheckedInputStream(target.inputStream().buffered(), crc)).use { input ->
            require(input.readUTF() == target.name)
            val issues = mutableMapOf<Int, TranslationIssue>()
            val lines = List(size) { i ->
                val length = input.readInt()
                if (length == -1) {
                    val name = input.readUTF()
                    if (name.isNotEmpty()) issues[i] = TranslationIssue.valueOf(name)
                    null
                } else {
                    require(length in 1..input.available())
                    ByteArray(length).also { input.readFully(it) }.decodeToString(throwOnInvalidSequence = true)
                        .also { require(it.isNotBlank()) }
                }
            }
            require(crc.value == input.readLong() && input.read() == -1)
            return TranslationProgress(lines, issues)
        }
    }

    private fun writeProgress(progress: TranslationProgress) {
        target.parentFile?.mkdirs()
        val tmp = File(target.path + ".tmp")
        try {
            tmp.outputStream().use { file ->
                val crc = CRC32()
                val output = DataOutputStream(CheckedOutputStream(file.buffered(), crc))
                output.writeUTF(target.name)
                progress.lines.forEachIndexed { i, line ->
                    if (line == null) {
                        output.writeInt(-1)
                        output.writeUTF(progress.issues[i]?.name.orEmpty())
                    } else {
                        val bytes = line.toByteArray()
                        output.writeInt(bytes.size)
                        output.write(bytes)
                    }
                }
                output.writeLong(crc.value)
                output.flush()
                file.fd.sync()
            }
            Files.move(tmp.toPath(), target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            tmp.delete()
        }
    }
}
