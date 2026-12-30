package com.nexio.pixiv.data

import java.io.EOFException
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardOpenOption.READ
import java.nio.file.StandardOpenOption.WRITE
import java.util.concurrent.ArrayBlockingQueue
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
    private val file: FileChannel,
    private val locations: Map<String, Location>,
) {
    private data class Location(val offset: Long, val length: Int)

    // 最多四路预取。只回收普通帧的缓冲区，偶发大帧不长期占用堆。
    private val buffers = ArrayBlockingQueue<ByteBuffer>(4)

    fun clearBuffers() = buffers.clear()

    /** 仅在回调期间借用数组，有效数据为前 length 字节。 */
    fun <T> read(name: String, consume: (bytes: ByteArray, length: Int) -> T): T {
        val location = locations.getValue(name)
        val data = buffers.poll()?.takeIf { it.capacity() >= location.length } ?: ByteBuffer.allocate(location.length)
        try {
            data.clear().limit(location.length)
            while (data.hasRemaining()) {
                if (file.read(data, location.offset + data.position()) < 0) throw EOFException()
            }
            return consume(data.array(), location.length)
        } finally {
            if (data.capacity() <= 1024 * 1024) buffers.offer(data)
        }
    }

    companion object {
        suspend fun <T> use(cacheDir: File, block: suspend (FileChannel) -> T): T {
            val temp = Files.createTempFile(cacheDir.toPath(), "ugoira-", ".tmp")
            var unlinked = false
            try {
                // FileChannel 在 Windows 也允许共享删除。先移除目录项，再写帧，关闭通道时回收。
                return FileChannel.open(temp, READ, WRITE).use {
                    Files.delete(temp)
                    unlinked = true
                    block(it)
                }
            } finally {
                if (!unlinked) Files.deleteIfExists(temp)
            }
        }

        suspend fun unpack(
            input: InputStream,
            metadata: UgoiraMetadata,
            output: FileChannel,
            frameLimit: Int = FrameLimit,
            expandedLimit: Long = ExpandedLimit,
        ): UgoiraArchive {
            val expected = metadata.frames.mapTo(mutableSetOf()) { it.file }
            val locations = mutableMapOf<String, Location>()
            val buffer = ByteArray(32 * 1024)
            // 写满每块再继续；通道由外层 use 持有，解压后还要按偏移读帧。
            val sink = Channels.newOutputStream(output)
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
                        sink.write(buffer, 0, count)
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
