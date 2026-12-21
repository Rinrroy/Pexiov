package com.nexio.pixiv.ui.components

import android.content.Intent
import android.graphics.BlurMaskFilter
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.TagAbstractTranslation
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

/**
 * 带光晕的白色胶囊按钮：外圈一圈模糊柔光 + 向下投影，表面白到浅灰渐变并带高光描边，
 * 按压时轻微缩小。用于标签词条卡里的「收藏标签 / 分享标签」。
 */
@Composable
private fun GlowPill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
) {
    val shape = RoundedCornerShape(50)
    val dark = NexioTheme.isDark
    val primary = NexioTheme.colorScheme.primary
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.7f, stiffness = 700f),
        label = "glowPill",
    )
    val halo = if (dark) Color.White.copy(alpha = 0.34f) else Color.White
    val drop = if (dark) Color.Black.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.18f)
    val top = when {
        active -> primary.copy(alpha = 0.94f)
        dark -> Color(0xFF3A3A40)
        else -> Color.White
    }
    val bottom = when {
        active -> primary.copy(alpha = 0.80f)
        dark -> Color(0xFF242428)
        else -> Color(0xFFEDEDF1)
    }
    val rimTop = if (active) Color.White.copy(alpha = 0.60f) else Color.White
    val rimBottom = if (active) Color.White.copy(alpha = 0.10f) else Color(0xFFD9D9DF)
    val label = when {
        active -> Color.White
        dark -> Color.White.copy(alpha = 0.92f)
        else -> Color(0xFF1B1B1D).copy(alpha = 0.86f)
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .drawBehind {
                val radius = size.height / 2f
                val canvas = drawContext.canvas.nativeCanvas
                // 外层光晕：白色模糊圆角矩形，像液态玻璃按钮的发光边缘
                val haloPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.argb(
                        (halo.alpha * 255).toInt(),
                        (halo.red * 255).toInt(),
                        (halo.green * 255).toInt(),
                        (halo.blue * 255).toInt(),
                    )
                    maskFilter = BlurMaskFilter(15.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                }
                canvas.drawRoundRect(
                    -5.dp.toPx(),
                    -5.dp.toPx(),
                    size.width + 5.dp.toPx(),
                    size.height + 6.dp.toPx(),
                    radius + 2.dp.toPx(),
                    radius + 2.dp.toPx(),
                    haloPaint,
                )
                // 向下投影：让白胶囊在浅色底上也能浮起来
                val dropPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.argb(
                        (drop.alpha * 255).toInt(),
                        (drop.red * 255).toInt(),
                        (drop.green * 255).toInt(),
                        (drop.blue * 255).toInt(),
                    )
                    maskFilter = BlurMaskFilter(11.dp.toPx(), BlurMaskFilter.Blur.NORMAL)
                }
                canvas.drawRoundRect(
                    0f,
                    4.dp.toPx(),
                    size.width,
                    size.height + 6.dp.toPx(),
                    radius,
                    radius,
                    dropPaint,
                )
            }
            .clip(shape)
            .background(Brush.verticalGradient(listOf(top, bottom)))
            .border(1.dp, Brush.verticalGradient(listOf(rimTop, rimBottom)), shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        NexioText(
            text = text,
            style = NexioTheme.textStyles.footnote1,
            fontWeight = FontWeight.Medium,
            color = label,
            maxLines = 1,
        )
    }
}

/**
 * 标签信息卡：搜某个标签时压在结果上方，仿 pixiv 标签页：封面淡底、标签名 + 译名、
 * 作品数量与光晕白胶囊「收藏标签 / 分享标签」，下面是词条摘要（配了 AI 翻译会自动译成界面语言）。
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
    /** 点相关标签时回调。 */
    onPickTag: ((String) -> Unit)? = null,
) {
    if (!info.hasPixpedia) return
    val t: (String) -> String = { I18n.t(it) }
    val context = LocalContext.current
    var expanded by remember(info.tag) { mutableStateOf(false) }
    val related = (info.children + info.siblings).distinct().filter { it != info.tag }
    val shownTranslation = info.translation.trim().takeIf { it.isNotEmpty() && it != info.tag }.orEmpty()

    // 词条摘要是日文原文，配了 AI 翻译就翻成界面语言并缓存；没配或失败就原样显示。
    val aiReady = AiSettings.isReady()
    val language = AiSettings.targetLang
    var translated by remember(info.tag, info.abstract, language) {
        mutableStateOf(TagAbstractTranslation.cached(context, info.abstract, language))
    }
    LaunchedEffect(info.tag, info.abstract, language, aiReady) {
        if (translated != null || !aiReady || info.abstract.isBlank()) return@LaunchedEffect
        val result = TagAbstractTranslation.translate(context, info.abstract, language)
        if (!result.isNullOrBlank()) translated = result
    }
    val abstractText = translated ?: info.abstract
    val autoNote = if (translated != null) t("已自动翻译至") + language else ""
    val hasMore = info.description.isNotBlank() || related.isNotEmpty() || abstractText.length > 72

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

    val surface = NexioTheme.colorScheme.surfaceContainer
    Card(modifier = modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (info.coverUrl.isNotEmpty()) {
                AsyncImage(
                    model = info.coverUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = if (NexioTheme.isDark) 0.22f else 0.30f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(236.dp),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(236.dp)
                        .background(
                            Brush.verticalGradient(
                                0f to surface.copy(alpha = 0.10f),
                                0.55f to surface.copy(alpha = 0.62f),
                                1f to surface,
                            ),
                        ),
                )
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                    if (info.workCount > 0) {
                        NexioText(
                            text = "${t("作品数量")} ${formatCount(info.workCount)}",
                            style = NexioTheme.textStyles.footnote2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    onToggleFavorite?.let { toggle ->
                        GlowPill(
                            text = if (favorite) t("已收藏") else t("收藏标签"),
                            onClick = toggle,
                            active = favorite,
                        )
                    }
                    GlowPill(text = t("分享标签"), onClick = { shareTag() })
                }
                HorizontalDivider()
                if (abstractText.isNotBlank()) {
                    NexioText(
                        text = abstractText,
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurface,
                        maxLines = if (expanded) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (hasMore || autoNote.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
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
                        if (autoNote.isNotEmpty()) {
                            NexioText(
                                text = autoNote,
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = if (hasMore) 8.dp else 0.dp),
                            )
                        }
                    }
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
