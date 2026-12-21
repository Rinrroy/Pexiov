package com.nexio.pixiv.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.TagInfo

/**
 * 标签：白色胶囊文字按钮（NexioUI 次按钮同款），整颗可点，比纯文字好按又不占地方。
 *
 * [translation] 有值时跟在标签名后面作为小字译文；[count] 有值时后面跟作品数。
 */
@Composable
fun TagChip(
    tag: String,
    modifier: Modifier = Modifier,
    count: Int = 0,
    translation: String = "",
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    val shown = translation.trim().takeIf { it.isNotEmpty() && it != tag } ?: ""
    val pill = when {
        selected -> NexioTheme.colorScheme.primary.copy(alpha = 0.14f)
        NexioTheme.isDark -> NexioTheme.colorScheme.surfaceContainer
        else -> Color.White
    }
    Row(
        modifier = modifier
            .shadow(if (selected) 0.dp else 2.dp, shape, clip = false)
            .clip(shape)
            .background(pill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        NexioText(
            text = "#$tag",
            fontSize = 12.sp,
            color = if (selected) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (count > 0) {
            NexioText(
                text = formatCount(count),
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
        if (shown.isNotEmpty()) {
            NexioText(
                text = shown,
                fontSize = 10.sp,
                color = NexioTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 标签行：按可用宽度自动换行。每颗胶囊按自身文字取宽，长标签不会被压扁截断。
 *
 * @param translations 标签原名 -> 译文，有就显示在胶囊里。
 * @param maxRows 最多几行；0 表示不限制。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagFlow(
    tags: List<String>,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    translations: Map<String, String> = emptyMap(),
    maxRows: Int = 0,
) {
    if (tags.isEmpty()) return
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxLines = if (maxRows > 0) maxRows else Int.MAX_VALUE,
    ) {
        tags.forEach { tag ->
            TagChip(
                tag = tag,
                translation = translations[tag].orEmpty(),
                onClick = { onPick(tag) },
            )
        }
    }
}

/** 数据胶囊：一个数字 + 一行说明，用于详情页的浏览 / 收藏 / 点赞。 */
@Composable
fun StatPill(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        NexioText(
            text = value,
            style = NexioTheme.textStyles.body1,
            color = NexioTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        NexioText(
            text = label,
            style = NexioTheme.textStyles.footnote2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/** 卡片里的白色胶囊按钮：跟 NexioUI 次按钮同一套观感（白底 + 轻投影 + 深色字）。 */
@Composable
private fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    val bg = if (NexioTheme.isDark) NexioTheme.colorScheme.surfaceContainer else Color.White
    Row(
        modifier = modifier
            .shadow(3.dp, shape, clip = false)
            .clip(shape)
            .background(bg)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        NexioText(
            text = text,
            style = NexioTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            color = NexioTheme.colorScheme.onSurface.copy(alpha = 0.86f),
            maxLines = 1,
        )
    }
}

/**
 * 标签信息卡：搜某个标签时压在结果上方，仿 pixiv 标签页：封面淡底、标签名 + 译名、
 * 作品数量与上级标签、白胶囊「收藏标签 / 分享标签」，下面是摘要与「展开」。
 * 展开后给出完整 pixpedia 详述与相关标签，相关标签点一下直接去搜。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagInfoCard(
    info: TagInfo,
    modifier: Modifier = Modifier,
    /** 是否已收藏该标签。 */
    favorite: Boolean = false,
    /** 传了才显示收藏按钮。 */
    onToggleFavorite: (() -> Unit)? = null,
    /** 点相关标签 / 上级标签时回调。 */
    onPickTag: ((String) -> Unit)? = null,
) {
    if (!info.hasPixpedia) return
    val t: (String) -> String = { I18n.t(it) }
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var expanded by remember(info.tag) { mutableStateOf(false) }
    val related = (info.children + info.siblings).distinct().filter { it != info.tag }
    val hasMore = info.description.isNotBlank() || related.isNotEmpty() || info.abstract.length > 64
    val shownTranslation = info.translation.trim().takeIf { it.isNotEmpty() && it != info.tag }.orEmpty()
    val parent = info.parentTag.trim()
    val langLabel = when (info.translationLang) {
        "zh_tw" -> "繁體中文"
        "zh" -> "简体中文"
        "en" -> "English"
        else -> ""
    }
    val note = when {
        shownTranslation.isEmpty() -> ""
        langLabel.isNotEmpty() -> t("已自动翻译至") + langLabel
        else -> t("已自动翻译")
    }
    fun shareTag() {
        val link = "https://www.pixiv.net/tags/${Uri.encode(info.tag)}/artworks"
        val text = buildString {
            append("#").append(info.tag)
            if (shownTranslation.isNotEmpty()) append("（").append(shownTranslation).append("）")
            append("\n").append(link)
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching { context.startActivity(Intent.createChooser(send, t("分享标签"))) }
    }
    Card(modifier = modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (info.coverUrl.isNotEmpty()) {
                AsyncImage(
                    model = info.coverUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = if (NexioTheme.isDark) 0.10f else 0.12f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        NexioText(
                            text = "#${info.tag}",
                            style = NexioTheme.textStyles.headline2,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (shownTranslation.isNotEmpty()) {
                            NexioText(
                                text = shownTranslation,
                                style = NexioTheme.textStyles.body2,
                                color = NexioTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (info.workCount > 0) {
                                NexioText(
                                    text = "${t("作品数量")} ${formatCount(info.workCount)}",
                                    style = NexioTheme.textStyles.footnote2,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            if (info.workCount > 0 && parent.isNotEmpty()) {
                                NexioText(
                                    text = " · ",
                                    style = NexioTheme.textStyles.footnote2,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (parent.isNotEmpty()) {
                                NexioText(
                                    text = "${t("上级")} ",
                                    style = NexioTheme.textStyles.footnote2,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                                NexioText(
                                    text = "#$parent",
                                    style = NexioTheme.textStyles.footnote2,
                                    color = NexioTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(enabled = onPickTag != null) { onPickTag?.invoke(parent) }
                                        .padding(horizontal = 2.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    if (info.coverUrl.isNotEmpty()) {
                        AsyncImage(
                            model = info.coverUrl,
                            contentDescription = info.tag,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(72.dp)
                                .continuousClip(16.dp),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    onToggleFavorite?.let { toggle ->
                        PillButton(text = if (favorite) t("已收藏") else t("收藏标签"), onClick = toggle)
                    }
                    PillButton(text = t("分享标签"), onClick = { shareTag() })
                }
                HorizontalDivider()
                if (info.abstract.isNotBlank()) {
                    NexioText(
                        text = info.abstract,
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurface,
                        maxLines = if (expanded) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (hasMore) {
                        NexioText(
                            text = t(if (expanded) "收起" else "展开"),
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { expanded = !expanded }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    }
                    if (note.isNotEmpty()) {
                        NexioText(
                            text = note,
                            style = NexioTheme.textStyles.footnote2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 8.dp),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    NexioText(
                        text = "${t("Pixiv 百科")} ›",
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                uriHandler.openUri("https://dic.pixiv.net/a/${Uri.encode(info.tag)}")
                            }
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                    )
                }
                if (expanded && info.description.isNotBlank()) {
                    HorizontalDivider()
                    NexioText(
                        text = info.description,
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurface,
                    )
                }
                if (expanded && related.isNotEmpty()) {
                    HorizontalDivider()
                    NexioText(
                        text = t("相关标签"),
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        related.forEach { tag ->
                            TagChip(tag = tag, onClick = { onPickTag?.invoke(tag) })
                        }
                    }
                }
            }
        }
    }
}
