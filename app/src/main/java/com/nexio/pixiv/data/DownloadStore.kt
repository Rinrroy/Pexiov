package com.nexio.pixiv.data

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/** 不走下载、只把已有文件（小说 txt 等）传上谷歌云盘的条目：url 前缀 + 文件 content uri。 */
internal const val DriveUploadUrlPrefix = "drive-upload:"

/** 页码从 0 开始。文件名和目录在入队时确定，重启、重试都不受后来更改的偏好影响。 */
internal data class DownloadPage(
    val id: Long,
    val index: Int,
    val title: String,
    val url: String,
    val base: String,
    val dir: String,
    val saved: Boolean = false,
    val failure: String? = null,
    val pendingUri: String? = null,
    /** 保存成功后相册/下载目录里的 content uri（谷歌云盘上传就读它）。 */
    val localUri: String? = null,
    /** 已要求保存后传一份到谷歌云盘。 */
    val driveRequested: Boolean = false,
    val driveDone: Boolean = false,
    /** 云盘上传失败原因；null 且 driveRequested && !driveDone 表示还等着传。 */
    val driveFailure: String? = null,
) {
    val key = when {
        url.startsWith(UgoiraGifUrlPrefix) -> if (id > 0) "${id}_gif" else "${url}_gif"
        url.startsWith(DriveUploadUrlPrefix) -> url
        id > 0 -> "${id}_p$index"
        else -> "${url}_p$index"
    }
    val waiting get() = !saved && failure == null
    val uploadPending get() = driveRequested && !driveDone && driveFailure == null

    /** 只为上传云盘而登记、不需要下载的条目（小说 txt 等）。 */
    val driveOnly get() = url.startsWith(DriveUploadUrlPrefix)
}

/** 进行中只属于当前进程。磁盘上它仍是待下载，恢复时先核对 [DownloadPage.pendingUri]。 */
internal data class DownloadState(val pages: List<DownloadPage> = emptyList(), val paused: Boolean = false) {
    fun enqueue(requests: List<DownloadPage>): DownloadState {
        val known = pages.mapTo(hashSetOf()) { it.key }
        val added = requests.filter { it.index >= 0 && it.url.isNotBlank() && known.add(it.key) }
        return if (added.isEmpty()) this else copy(pages = pages + added)
    }

    fun retry(key: String?) = copy(
        pages = pages.map { page ->
            if ((key == null || page.key == key) && (page.failure != null || page.driveFailure != null)) {
                page.copy(failure = null, driveFailure = null)
            } else {
                page
            }
        },
    )

    /** 只重传云盘（相册里的原图还在，不用重新下载）。 */
    fun retryDrive(key: String?) = copy(
        pages = pages.map { page ->
            if (page.driveFailure != null && (key == null || page.key == key)) page.copy(driveFailure = null) else page
        },
    )

    /** 清理已保存记录；云盘上传还没完（待传或失败待重试）的先留着。 */
    fun clearCompleted() = copy(pages = pages.filterNot { it.saved && (!it.driveRequested || it.driveDone) })

    fun replace(page: DownloadPage) = copy(pages = pages.map { if (it.key == page.key) page else it })
}

/** 手写稳定的字段名，避免升级或混淆后无法恢复。临时文件与目标同目录，刷盘后原子替换。 */
internal class DownloadStore(private val file: File) {
    fun load(): DownloadState {
        if (!file.exists()) return DownloadState()
        val root = file.bufferedReader().use { JsonParser.parseReader(it).asJsonObject }
        require(root.get("version").asInt == 1)
        val pages = root.getAsJsonArray("pages").map { item ->
            val row = item.asJsonObject
            DownloadPage(
                id = row.get("id").asLong,
                index = row.get("index").asInt,
                title = row.get("title").asString,
                url = row.get("url").asString,
                base = row.get("base").asString,
                dir = row.get("dir").asString,
                saved = row.get("saved").asBoolean,
                failure = row.get("failure")?.asString,
                pendingUri = row.get("pending")?.asString,
                localUri = row.get("local_uri")?.takeIf { it.isJsonPrimitive }?.asString,
                driveRequested = row.get("drive_requested")?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false,
                driveDone = row.get("drive_done")?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false,
                driveFailure = row.get("drive_failure")?.takeIf { it.isJsonPrimitive }?.asString,
            )
        }
        return DownloadState(paused = root.get("paused").asBoolean).enqueue(pages)
    }

    fun save(state: DownloadState) {
        val rows = JsonArray(state.pages.size)
        state.pages.forEach { page ->
            rows.add(
                JsonObject().apply {
                    addProperty("id", page.id)
                    addProperty("index", page.index)
                    addProperty("title", page.title)
                    addProperty("url", page.url)
                    addProperty("base", page.base)
                    addProperty("dir", page.dir)
                    addProperty("saved", page.saved)
                    page.failure?.let { addProperty("failure", it) }
                    page.pendingUri?.let { addProperty("pending", it) }
                    page.localUri?.let { addProperty("local_uri", it) }
                    if (page.driveRequested) addProperty("drive_requested", true)
                    if (page.driveDone) addProperty("drive_done", true)
                    page.driveFailure?.let { addProperty("drive_failure", it) }
                },
            )
        }
        val root = JsonObject().apply {
            addProperty("version", 1)
            addProperty("paused", state.paused)
            add("pages", rows)
        }
        val temp = File(file.path + ".tmp")
        try {
            temp.outputStream().use { output ->
                output.write(root.toString().toByteArray())
                output.fd.sync()
            }
            Files.move(temp.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }
}
