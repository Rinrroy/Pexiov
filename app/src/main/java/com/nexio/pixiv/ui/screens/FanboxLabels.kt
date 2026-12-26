package com.nexio.pixiv.ui.screens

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
    feeRequired > 0 -> "¥$feeRequired · " + t("会员限定")
    restricted -> t("会员限定")
    else -> t("免费")
}

internal fun fanboxFeeLabel(post: FanboxPost): String = fanboxFeeLabel(post.feeRequired, post.isRestricted)

/** 官网创作者分类的中文名（fanbox.cc 的 creator.category.names）。 */
internal fun fanboxCategoryLabel(category: String): String = when (category) {
    "illustrations" -> "插画"
    "manga" -> "漫画"
    "novels" -> "小说"
    "vtuber" -> "虚拟主播"
    "youtuber_or_streamer" -> "YouTuber / 主播"
    "three_d" -> "3D"
    "games" -> "游戏"
    "software_or_hardware" -> "软件 / 硬件"
    "music" -> "音乐"
    "audibles" -> "音频作品"
    "singer_or_voice_actor" -> "声优 / 歌手"
    "merch_or_handmade" -> "手工 / 周边"
    "cosplay" -> "cosplay"
    "movies_or_anime" -> "电影 / 动画"
    "art_or_painting_or_photography" -> "绘画 / 摄影 / 艺术"
    "other" -> "其他"
    else -> ""
}

/** 外部浏览器打开（不变回应用内原生页）：会员/订阅、资源文件、外链等；找不到浏览器时提示一句。 */
internal fun openFanboxBrowser(context: android.content.Context, url: String) {
    if (!ExternalOpen.openBrowser(context, url)) {
        android.widget.Toast.makeText(context, t("没找到可用的浏览器喵"), android.widget.Toast.LENGTH_SHORT).show()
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
