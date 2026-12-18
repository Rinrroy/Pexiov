package com.nexio.pixiv.data

import com.google.gson.JsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request

internal data class UgoiraFrame(val file: String, val delayMs: Int)

internal data class UgoiraMetadata(val zip: HttpUrl, val frames: List<UgoiraFrame>) {
    companion object {
        private val frameName = Regex("[a-zA-Z0-9_-]{1,80}\\.(jpg|jpeg|png|webp)", RegexOption.IGNORE_CASE)

        fun parse(json: String): UgoiraMetadata {
            val root = requireNotNull(AppJson.gson.fromJson(json, JsonObject::class.java))
            require(root.get("error")?.asBoolean != true)
            val body = requireNotNull(root.getAsJsonObject("ugoira_metadata") ?: root.getAsJsonObject("body"))
            val zip = sequenceOf(body.getAsJsonObject("zip_urls")?.get("medium"), body.get("src"), body.get("originalSrc"))
                .filterNotNull()
                .filter { it.isJsonPrimitive }
                .mapNotNull { it.asString.toHttpUrlOrNull() }
                .firstOrNull {
                    it.isHttps && it.host == "i.pximg.net" && it.port == 443 &&
                        it.username.isEmpty() && it.password.isEmpty() && it.encodedPath.endsWith(".zip")
                }
            val entries = requireNotNull(body.getAsJsonArray("frames"))
            require(entries.size() in 1..2000)
            return UgoiraMetadata(
                zip = requireNotNull(zip),
                frames = entries.map {
                    val entry = it.asJsonObject
                    val file = requireNotNull(entry.get("file")?.asString)
                    require(frameName.matches(file))
                    val delay = requireNotNull(entry.get("delay")?.asString?.toIntOrNull())
                    require(delay > 0)
                    UgoiraFrame(file, delay)
                },
            )
        }
    }
}

internal object UgoiraRequests {
    fun metadata(id: Long, token: String?): Request {
        require(id > 0)
        val builder = Request.Builder().header("Accept-Language", "zh-CN")
        if (token.isNullOrBlank()) {
            builder.url("https://www.pixiv.net/ajax/illust/$id/ugoira_meta")
                .header("Referer", "https://www.pixiv.net/artworks/$id")
                .header("User-Agent", UserAgents.DESKTOP)
        } else {
            builder.url("https://app-api.pixiv.net/v1/ugoira/metadata?illust_id=$id")
                .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
                .header("Authorization", "Bearer $token")
        }
        return builder.build()
    }

    // 从空请求构建图片请求，永远不继承 App API 的请求头。
    fun archive(metadata: UgoiraMetadata): Request = Request.Builder()
        .url(metadata.zip)
        .header("User-Agent", UserAgents.DESKTOP)
        .header("Referer", "https://www.pixiv.net/")
        .header("Accept-Encoding", "identity")
        .build()
}

/** 用累计截止时间定位帧，预解码、调度及渲染耗时都计入播放时间。 */
internal class UgoiraTimeline(frames: List<UgoiraFrame>) {
    private val ends = LongArray(frames.size)
    private val duration: Long

    init {
        var time = 0L
        frames.forEachIndexed { index, frame ->
            time += frame.delayMs
            ends[index] = time
        }
        duration = time
    }

    fun indexAt(elapsedMs: Long): Int {
        val match = ends.binarySearch(elapsedMs % duration)
        return if (match >= 0) match + 1 else match.inv()
    }

    fun remainingMs(elapsedMs: Long): Long = ends[indexAt(elapsedMs)] - elapsedMs % duration
}

/** 先限制原始尺寸，再按 2 的幂采样。向上取整，避免奇数尺寸越界。 */
internal fun ugoiraSampleSize(width: Int, height: Int): Int {
    require(width in 1..8192 && height in 1..8192 && width.toLong() * height <= 16_777_216)
    var sample = 1
    while (true) {
        val w = (width + sample - 1) / sample
        val h = (height + sample - 1) / sample
        if (maxOf(w, h) <= 1600 && w * h <= 1_572_864) return sample
        sample *= 2
    }
}
