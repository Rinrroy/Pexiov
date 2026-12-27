package com.nexio.pixiv.ui.screens

import com.nexio.pixiv.R
import com.nexio.pixiv.data.ExternalOpen
import com.nexio.pixiv.data.FanboxPost
import com.nexio.pixiv.data.I18n.t
import java.net.URI
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal fun fanboxDateLabel(raw: String): String {
    if (raw.isBlank()) return ""
    return runCatching {
        OffsetDateTime.parse(raw).atZoneSameInstant(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    }.getOrDefault(raw.take(10))
}

internal fun fanboxFeeLabel(feeRequired: Int, restricted: Boolean): String = when {
    feeRequired > 0 -> "¥$feeRequired · " + t(R.string.members_only)
    restricted -> t(R.string.members_only)
    else -> t(R.string.free)
}

internal fun fanboxFeeLabel(post: FanboxPost): String = fanboxFeeLabel(post.feeRequired, post.isRestricted)

/** 官网创作者分类的显示名（fanbox.cc 的 creator.category.names）。 */
internal fun fanboxCategoryLabel(category: String): String = when (category) {
    "illustrations" -> t(R.string.illustration)
    "manga" -> t(R.string.manga)
    "novels" -> t(R.string.novel)
    "vtuber" -> t(R.string.vtuber)
    "youtuber_or_streamer" -> t(R.string.tuber_streamer)
    "three_d" -> "3D"
    "games" -> t(R.string.games)
    "software_or_hardware" -> t(R.string.software_hardware)
    "music" -> t(R.string.music)
    "audibles" -> t(R.string.audio_works)
    "singer_or_voice_actor" -> t(R.string.voice_actors_singers)
    "merch_or_handmade" -> t(R.string.handmade_merchandise)
    "cosplay" -> "cosplay"
    "movies_or_anime" -> t(R.string.films_animation)
    "art_or_painting_or_photography" -> t(R.string.painting_photography_art)
    "other" -> t(R.string.other)
    else -> ""
}

/** 外部浏览器打开（不变回应用内原生页）：会员/订阅、资源文件、外链等；找不到浏览器时提示一句。 */
internal fun openFanboxBrowser(context: android.content.Context, url: String) {
    if (!ExternalOpen.openBrowser(context, url)) {
        android.widget.Toast.makeText(context, t(R.string.no_browser_found), android.widget.Toast.LENGTH_SHORT).show()
    }
}

/** 是要翻的文字才算：太短、纯数字符号或纯链接跳过。 */
internal fun fanboxTranslatable(text: String): Boolean {
    val t = text.trim()
    if (t.length < 2) return false
    if (t.startsWith("http://") || t.startsWith("https://")) return false
    return t.any { it.isLetter() }
}

internal fun fanboxHostLabel(url: String): String =
    runCatching { URI(url).host }.getOrNull()?.removePrefix("www.")?.takeIf { it.isNotBlank() } ?: url
