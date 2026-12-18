package com.nexio.pixiv.data

import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.zip.ZipInputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal const val UgoiraZipLimit = 64L * 1024 * 1024
private const val FrameLimit = 8 * 1024 * 1024
private const val ExpandedLimit = 96L * 1024 * 1024

/** 限制实际读取字节数，包括分块传输以及 Content-Length 缺失的响应。 */
internal class UgoiraLimitedInput(input: InputStream, private var left: Long) : FilterInputStream(input) {
    override fun read(): Int = super.read().also {
        if (it != -1) require(--left >= 0)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val count = super.read(buffer, offset, minOf(length.toLong(), left + 1).toInt())
        if (count > 0) {
            left -= count
            require(left >= 0)
        }
        return count
    }
}

/**
 * 所有帧写入同一个匿名临时文件，ZIP 文件名仅用于匹配元数据，绝不参与路径拼接。
 * 只顺序读本地文件头，不让攻击者控制中央目录分配，按实际解压结果计数并校验 CRC。
 */
internal class UgoiraArchive private constructor(
    private val file: RandomAccessFile,
    private val locations: Map<String, Location>,
) {
    private data class Location(val offset: Long, val length: Int)

    fun read(name: String): ByteArray {
        val location = locations.getValue(name)
        file.seek(location.offset)
        return ByteArray(location.length).also { file.readFully(it) }
    }

    companion object {
        suspend fun <T> use(cacheDir: File, block: suspend (RandomAccessFile) -> T): T {
            val temp = File.createTempFile("ugoira-", ".tmp", cacheDir)
            try {
                return RandomAccessFile(temp, "rw").use {
                    // Android/Linux 上去掉目录项，最后一个描述符关闭时系统自动回收，包括进程意外退出。
                    check(temp.delete())
                    block(it)
                }
            } finally {
                if (temp.exists()) temp.delete()
            }
        }

        suspend fun unpack(
            input: InputStream,
            metadata: UgoiraMetadata,
            output: RandomAccessFile,
            frameLimit: Int = FrameLimit,
            expandedLimit: Long = ExpandedLimit,
        ): UgoiraArchive {
            val expected = metadata.frames.mapTo(mutableSetOf()) { it.file }
            val locations = mutableMapOf<String, Location>()
            val buffer = ByteArray(32 * 1024)
            val context = currentCoroutineContext()
            var total = 0L
            ZipInputStream(UgoiraLimitedInput(input, UgoiraZipLimit).buffered()).use { zip ->
                while (true) {
                    context.ensureActive()
                    val entry = zip.nextEntry ?: break
                    require(!entry.isDirectory && expected.remove(entry.name))
                    require(entry.size <= frameLimit && entry.size <= expandedLimit - total)
                    val start = total
                    while (true) {
                        context.ensureActive()
                        val count = zip.read(buffer)
                        if (count == -1) break
                        total += count
                        require(total <= expandedLimit && total - start <= frameLimit)
                        output.write(buffer, 0, count)
                    }
                    require(total > start)
                    locations[entry.name] = Location(start, (total - start).toInt())
                }
            }
            require(expected.isEmpty())
            return UgoiraArchive(output, locations)
        }
    }
}
