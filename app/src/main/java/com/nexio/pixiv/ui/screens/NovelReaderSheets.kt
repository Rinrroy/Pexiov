package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.basiccomponent.BasicComponentDefaults
import com.haooz.nexioui.blurbottomsheet.BlurBottomSheet
import com.haooz.nexioui.blurbottomsheet.LocalSheetContentBackdrop
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.CardDefaults
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Check
import com.haooz.nexioui.icon.extended.Close
import com.haooz.nexioui.icon.extended.Reset
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.slider.Slider
import com.haooz.nexioui.switchpreference.SwitchPreference
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.NovelBlock
import com.nexio.pixiv.data.NovelChapterEntry
import com.nexio.pixiv.data.NovelTranslationMode
import com.nexio.pixiv.data.ReaderBookmark
import com.nexio.pixiv.data.ReaderFont
import com.nexio.pixiv.data.ReaderPageAnimation
import com.nexio.pixiv.data.ReaderPaper
import com.nexio.pixiv.data.ReaderStyle
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 底部弹层内容的最大高度：竖屏取屏高 [portraitFraction]，手机横屏取 [landscapeFraction]。
 * 横屏屏高只有 360~430dp，照竖屏比例算弹层会被压得只剩几十 dp，看不到内容（MGAide 弹层同坑）。
 */
@Composable
private fun readerSheetMaxHeight(portraitFraction: Float, landscapeFraction: Float): Dp {
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val fraction = if (rememberIsPhoneLandscape()) landscapeFraction else portraitFraction
    return (screenHeight * fraction).dp
}

/** BlurBottomSheet 的标题栏高度（76dp）：内容从它下面开始排。 */
private val SheetTitleBar = 76.dp

/**
 * 弹层底部留白：弹层整体被下移了「状态栏 + 5dp」，底部还要避开手势条，
 * 只留 navInset 的话最下面那行字会被屏幕裁掉，所以把状态栏高度也补回来。
 */
@Composable
private fun sheetBottomPadding(): Dp =
    WindowInsets.statusBars.asPaddingValues().calculateTopPadding() +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp

private fun paperLabel(paper: ReaderPaper): String = when (paper) {
    ReaderPaper.SYSTEM -> t("跟随")
    ReaderPaper.PAPER -> t("纸白")
    ReaderPaper.IVORY -> t("象牙")
    ReaderPaper.SAGE -> t("护眼")
    ReaderPaper.DARK -> t("夜里")
}

private fun fontLabel(font: ReaderFont): String = when (font) {
    ReaderFont.SYSTEM -> t("系统")
    ReaderFont.SERIF -> t("衬线")
    ReaderFont.SANS -> t("无衬线")
}

private fun pageAnimationLabel(animation: ReaderPageAnimation): String = when (animation) {
    ReaderPageAnimation.SLIDE -> t("滑动")
    ReaderPageAnimation.SIMULATION -> t("仿真")
    ReaderPageAnimation.PARAGRAPH_WAVE -> t("段落接续")
    ReaderPageAnimation.COVER -> t("覆盖")
}

/** 弹层自己的采样层；个别材质档拿不到时退回一块空采样层，玻璃钮照常可用。 */
@Composable
private fun sheetBackdrop(): GlassBackdrop {
    val fallback = rememberLayerBackdrop()
    return LocalSheetContentBackdrop.current ?: fallback
}

/** 弹层标题栏左侧关闭钮：NexioUI 玻璃 IconButton（采弹层自己的内容层）。 */
@Composable
private fun SheetCloseAction(onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        backdrop = sheetBackdrop(),
        icon = NexioIcons.Close,
        contentDescription = t("关闭"),
        modifier = Modifier.padding(start = 12.dp),
        iconSize = 22.dp,
    )
}

/**
 * 阅读设置面板：全部用 NexioUI 组件拼（BlurBottomSheet + Card + BasicComponent 单选行 + Slider + SwitchPreference）。
 * 纸面是横向色块预览，改哪项立刻生效。
 */
@Composable
internal fun ReaderSettingsSheet(
    show: Boolean,
    style: ReaderStyle,
    appDark: Boolean,
    onDismiss: () -> Unit,
    onUpdate: (ReaderStyle) -> Unit,
    onReset: () -> Unit,
) {
    // 横屏（参考 MGAide）：高度只有 360~430dp，按竖屏 72% 算只剩两百来 dp；横屏放宽到 88%
    val maxHeight = readerSheetMaxHeight(0.72f, 0.88f)
    BlurBottomSheet(
        show = show,
        title = t("阅读设置"),
        onDismissRequest = onDismiss,
        dimBackground = true,
        startAction = { SheetCloseAction(onDismiss) },
        endAction = {
            IconButton(
                onClick = onReset,
                backdrop = sheetBackdrop(),
                icon = NexioIcons.Reset,
                contentDescription = t("恢复默认排版"),
                modifier = Modifier.padding(end = 12.dp),
                iconSize = 22.dp,
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = SheetTitleBar)
                .heightIn(max = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = sheetBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 纸面：横向色块预览（NexioUI Card，颜色就是纸面色）
            ReaderSection(t("纸面")) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ReaderPaper.entries.forEach { paper ->
                        val swatch = readerPalette(paper, appDark)
                        val selected = style.paper == paper
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) {
                                        NexioTheme.colorScheme.primary
                                    } else {
                                        NexioTheme.colorScheme.outline.copy(alpha = 0.4f)
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                )
                                .padding(2.dp),
                        ) {
                            Card(
                                onClick = { onUpdate(style.copy(paper = paper)) },
                                modifier = Modifier.fillMaxWidth().height(54.dp),
                                cornerRadius = 13.dp,
                                insideMargin = PaddingValues(horizontal = 2.dp),
                                colors = CardDefaults.defaultColors(
                                    color = swatch.background,
                                    contentColor = swatch.ink,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = NexioIcons.Basic.Check,
                                            contentDescription = null,
                                            tint = swatch.ink,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                    NexioText(text = paperLabel(paper), fontSize = 11.sp, color = swatch.ink, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // 翻页方式
            ReaderSection(t("翻页方式")) {
                ReaderOptionCard(
                    options = listOf(t("左右翻页"), t("上下滚动")),
                    selected = if (style.paged) 0 else 1,
                    onSelect = { onUpdate(style.copy(paged = it == 0)) },
                )
            }

            // 翻页动画（只在左右翻页时生效）
            ReaderSection(t("翻页动画")) {
                ReaderOptionCard(
                    options = ReaderPageAnimation.entries.map(::pageAnimationLabel),
                    selected = style.pageAnimation.ordinal.coerceIn(0, ReaderPageAnimation.entries.lastIndex),
                    onSelect = { onUpdate(style.copy(pageAnimation = ReaderPageAnimation.entries[it])) },
                )
            }

            // 字号
            ReaderSection(t("字号") + " · " + style.fontSize) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReaderStepButton("A-", enabled = style.fontSize > ReaderStyle.MIN_FONT) {
                        onUpdate(style.copy(fontSize = (style.fontSize - 1).coerceAtLeast(ReaderStyle.MIN_FONT)))
                    }
                    Slider(
                        value = style.fontSize.toFloat(),
                        onValueChange = { onUpdate(style.copy(fontSize = it.roundToInt())) },
                        valueRange = ReaderStyle.MIN_FONT.toFloat()..ReaderStyle.MAX_FONT.toFloat(),
                        steps = ReaderStyle.MAX_FONT - ReaderStyle.MIN_FONT - 1,
                        dark = NexioTheme.isDark,
                        modifier = Modifier.weight(1f),
                    )
                    ReaderStepButton("A+", enabled = style.fontSize < ReaderStyle.MAX_FONT) {
                        onUpdate(style.copy(fontSize = (style.fontSize + 1).coerceAtMost(ReaderStyle.MAX_FONT)))
                    }
                }
            }

            // 行距 / 段距
            ReaderSection(t("行距")) {
                ReaderOptionCard(
                    options = ReaderStyle.LINE_SPACINGS.map { it.toString() + "×" },
                    selected = nearestIndex(ReaderStyle.LINE_SPACINGS, style.lineSpacing),
                    onSelect = { onUpdate(style.copy(lineSpacing = ReaderStyle.LINE_SPACINGS[it])) },
                )
            }
            ReaderSection(t("段距")) {
                ReaderOptionCard(
                    options = listOf(t("紧凑"), t("标准"), t("宽松")),
                    selected = nearestIndex(ReaderStyle.PARAGRAPH_SPACINGS, style.paragraphSpacing),
                    onSelect = { onUpdate(style.copy(paragraphSpacing = ReaderStyle.PARAGRAPH_SPACINGS[it])) },
                )
            }

            // 字体
            ReaderSection(t("字体")) {
                ReaderFont.entries.forEachIndexed { index, font ->
                    ReaderRadioRow(
                        title = fontLabel(font),
                        selected = style.font == font,
                        onClick = { onUpdate(style.copy(font = font)) },
                    )
                    if (index < ReaderFont.entries.lastIndex) ReaderRowDivider()
                }
            }
            ReaderSection(t("字重")) {
                val labels = listOf(t("细"), t("常规"), t("中等"), t("粗"))
                ReaderStyle.WEIGHTS.forEachIndexed { index, weight ->
                    ReaderRadioRow(
                        title = labels.getOrElse(index) { weight.toString() },
                        selected = style.weight == weight,
                        onClick = { onUpdate(style.copy(weight = weight)) },
                    )
                    if (index < ReaderStyle.WEIGHTS.lastIndex) ReaderRowDivider()
                }
            }

            // 边距
            ReaderSection(t("左右边距") + " · " + style.horizontalMargin + " dp") {
                Slider(
                    value = style.horizontalMargin.toFloat(),
                    onValueChange = { onUpdate(style.copy(horizontalMargin = it.roundToInt())) },
                    valueRange = ReaderStyle.MIN_H_MARGIN.toFloat()..ReaderStyle.MAX_H_MARGIN.toFloat(),
                    steps = ReaderStyle.MAX_H_MARGIN - ReaderStyle.MIN_H_MARGIN - 1,
                    dark = NexioTheme.isDark,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
            ReaderSection(t("上下边距") + " · " + style.verticalMargin + " dp") {
                Slider(
                    value = style.verticalMargin.toFloat(),
                    onValueChange = { onUpdate(style.copy(verticalMargin = it.roundToInt())) },
                    valueRange = ReaderStyle.MIN_V_MARGIN.toFloat()..ReaderStyle.MAX_V_MARGIN.toFloat(),
                    steps = ReaderStyle.MAX_V_MARGIN - ReaderStyle.MIN_V_MARGIN - 1,
                    dark = NexioTheme.isDark,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }

            // 开关
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                SwitchPreference(
                    checked = style.indent,
                    onCheckedChange = { onUpdate(style.copy(indent = it)) },
                    title = t("段首缩进"),
                    summary = t("作者自己排了版就不再加空格喵"),
                )
                ReaderRowDivider()
                SwitchPreference(
                    checked = style.showRuby,
                    onCheckedChange = { onUpdate(style.copy(showRuby = it)) },
                    title = t("注音与着重号"),
                    summary = t("关掉就只显示正文，读起来更安静喵"),
                )
                ReaderRowDivider()
                SwitchPreference(
                    checked = style.volumeKeyPaging,
                    onCheckedChange = { onUpdate(style.copy(volumeKeyPaging = it)) },
                    title = t("音量键翻页"),
                    summary = t("仅适用于翻页模式，下一段就别按了喵"),
                )
                ReaderRowDivider()
                SwitchPreference(
                    checked = style.keepScreenOn,
                    onCheckedChange = { onUpdate(style.copy(keepScreenOn = it)) },
                    title = t("阅读时常亮"),
                )
            }
        }
    }
}

@Composable
private fun ReaderSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        NexioText(
            text = title,
            style = NexioTheme.textStyles.footnote1,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp),
        )
        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
            content()
        }
    }
}

@Composable
private fun ReaderRowDivider() {
    HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp))
}

/** 单选行：NexioUI BasicComponent + 勾选图标。 */
@Composable
private fun ReaderRadioRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    startAction: (@Composable () -> Unit)? = null,
) {
    BasicComponent(
        title = title,
        onClick = onClick,
        startAction = startAction,
        endActions = {
            if (selected) {
                Icon(
                    imageVector = NexioIcons.Basic.Check,
                    contentDescription = null,
                    tint = NexioTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        },
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    )
}

/** 一组单选项（BasicComponent 行 + 勾选），放在一张卡里。 */
@Composable
private fun ReaderOptionCard(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, label ->
            ReaderRadioRow(
                title = label,
                selected = index == selected,
                onClick = { onSelect(index) },
            )
            if (index < options.lastIndex) ReaderRowDivider()
        }
    }
}

@Composable
private fun ReaderStepButton(label: String, enabled: Boolean, onClick: () -> Unit) {
    FlatTextButton(
        text = label,
        onClick = onClick,
        enabled = enabled,
        minWidth = 44.dp,
        minHeight = 36.dp,
        insideMargin = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
        colors = ButtonDefaults.textButtonColors(),
    )
}

private fun nearestIndex(values: List<Float>, target: Float): Int =
    values.indices.minByOrNull { abs(values[it] - target) } ?: 0

private fun nearestIndex(values: List<Int>, target: Int): Int =
    values.indices.minByOrNull { abs(values[it] - target) } ?: 0

/** 目录面板：本篇章节 + 系列篇目（有系列时）。 */
@Composable
internal fun ReaderTocSheet(
    show: Boolean,
    chapters: List<NovelChapterEntry>,
    blocks: List<NovelBlock>,
    currentBlock: Int,
    seriesTitle: String?,
    episodes: List<Pair<Long, String>>,
    currentNovelId: Long,
    episodesLoading: Boolean,
    onDismiss: () -> Unit,
    onJump: (Int) -> Unit,
    onOpenEpisode: (Long) -> Unit,
    onOpenSeries: (() -> Unit)?,
) {
    val scheme = NexioTheme.colorScheme
    // 横屏（参考 MGAide）：目录 / 书签列表放宽到屏高 86%
    val maxHeight = readerSheetMaxHeight(0.66f, 0.86f)
    val activeChapter = chapters.lastOrNull { it.blockIndex <= currentBlock }?.blockIndex
    BlurBottomSheet(
        show = show,
        title = t("目录"),
        onDismissRequest = onDismiss,
        dimBackground = true,
        startAction = { SheetCloseAction(onDismiss) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = SheetTitleBar)
                .heightIn(max = maxHeight),
        ) {
            if (chapters.isEmpty() && episodes.isEmpty() && !episodesLoading) {
                NexioText(
                    text = t("这篇没有单独的分节，往下读就好喵"),
                    style = NexioTheme.textStyles.footnote1,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                )
            }
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = sheetBottomPadding())) {
                if (chapters.isNotEmpty()) {
                    item(key = "toc-caption") {
                        NexioText(
                            text = t("本篇章节"),
                            style = NexioTheme.textStyles.footnote1,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                        )
                    }
                    item(key = "toc-card") {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                            chapters.forEachIndexed { index, entry ->
                                val active = entry.blockIndex == activeChapter
                                BasicComponent(
                                    title = entry.title,
                                    titleColor = if (active) {
                                        BasicComponentDefaults.titleColor(color = scheme.primary)
                                    } else {
                                        BasicComponentDefaults.titleColor()
                                    },
                                    onClick = { onJump(entry.blockIndex) },
                                    endActions = {
                                        if (active) {
                                            NexioText(
                                                text = t("正在读"),
                                                style = NexioTheme.textStyles.footnote2,
                                                color = scheme.primary,
                                            )
                                        }
                                    },
                                    insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                )
                                if (index < chapters.lastIndex) ReaderRowDivider()
                            }
                        }
                    }
                }
                if (episodesLoading || episodes.isNotEmpty()) {
                    item(key = "series-caption") {
                        NexioText(
                            text = seriesTitle?.takeIf { it.isNotBlank() } ?: t("系列篇目"),
                            style = NexioTheme.textStyles.footnote1,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                        )
                    }
                    if (episodesLoading && episodes.isEmpty()) {
                        item(key = "series-loading") {
                            NexioText(
                                text = t("正在读系列目录…"),
                                style = NexioTheme.textStyles.footnote1,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 10.dp),
                            )
                        }
                    } else {
                        item(key = "series-card") {
                            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                                episodes.forEachIndexed { index, (id, title) ->
                                    val active = id == currentNovelId
                                    BasicComponent(
                                        title = title.ifBlank { id.toString() },
                                        titleColor = if (active) {
                                            BasicComponentDefaults.titleColor(color = scheme.primary)
                                        } else {
                                            BasicComponentDefaults.titleColor()
                                        },
                                        onClick = { if (id != currentNovelId) onOpenEpisode(id) else onDismiss() },
                                        endActions = {
                                            if (active) {
                                                NexioText(
                                                    text = t("当前篇"),
                                                    style = NexioTheme.textStyles.footnote2,
                                                    color = scheme.primary,
                                                )
                                            }
                                        },
                                        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                    )
                                    if (index < episodes.lastIndex) ReaderRowDivider()
                                }
                            }
                        }
                    }
                    if (onOpenSeries != null) {
                        item(key = "series-open") {
                            Box(modifier = Modifier.padding(top = 8.dp)) {
                                NovelSmallButton(text = t("系列目录与追更"), onClick = onOpenSeries)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 书签面板：加当前页、看书签列表、点了跳回去。 */
@Composable
internal fun ReaderBookmarkSheet(
    show: Boolean,
    bookmarks: List<ReaderBookmark>,
    currentChapter: String,
    currentExcerpt: String,
    onDismiss: () -> Unit,
    onAdd: () -> Unit,
    onJump: (ReaderBookmark) -> Unit,
    onRemove: (ReaderBookmark) -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val maxHeight = readerSheetMaxHeight(0.6f, 0.86f)
    BlurBottomSheet(
        show = show,
        title = t("书签"),
        onDismissRequest = onDismiss,
        dimBackground = true,
        startAction = { SheetCloseAction(onDismiss) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = SheetTitleBar)
                .heightIn(max = maxHeight),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NexioText(
                    text = t("当前位置"),
                    style = NexioTheme.textStyles.footnote1,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (currentChapter.isNotBlank()) {
                            NexioText(text = currentChapter, style = NexioTheme.textStyles.footnote1, color = scheme.primary)
                        }
                        NexioText(
                            text = currentExcerpt.ifBlank { t("这一页没有正文") },
                            style = NexioTheme.textStyles.footnote1,
                            color = scheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Box(modifier = Modifier.padding(top = 4.dp)) {
                            NovelSmallButton(text = t("记下这一页"), onClick = onAdd)
                        }
                    }
                }
            }
            if (bookmarks.isEmpty()) {
                NexioText(
                    text = t("还没有书签，读到想记住的地方再点一下喵"),
                    style = NexioTheme.textStyles.footnote1,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.padding(top = 10.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = sheetBottomPadding()),
                ) {
                    item(key = "bookmark-card") {
                        Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                            bookmarks.forEachIndexed { index, bookmark ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onJump(bookmark) }
                                        .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        NexioText(
                                            text = bookmark.chapterTitle.ifBlank { bookmark.excerpt.take(20) },
                                            style = NexioTheme.textStyles.body2,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        NexioText(
                                            text = bookmark.excerpt.ifBlank {
                                                t("第") + " " + (bookmark.paragraphIndex + 1) + " " + t("段")
                                            },
                                            style = NexioTheme.textStyles.footnote2,
                                            color = scheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .clickable(onClick = { onRemove(bookmark) })
                                            .padding(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = NexioIcons.Close,
                                            contentDescription = t("删除书签"),
                                            tint = scheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                                if (index < bookmarks.lastIndex) ReaderRowDivider()
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 阅读器「更多」菜单：翻译开关 / 切换引擎 / 导出 txt / 浏览器打开 / 复制链接。 */
@Composable
internal fun ReaderMoreSheet(
    show: Boolean,
    translating: Boolean,
    hasTranslation: Boolean,
    translationMode: NovelTranslationMode,
    onDismiss: () -> Unit,
    onSearch: () -> Unit,
    onTranslate: () -> Unit,
    onSelectTranslationMode: (NovelTranslationMode) -> Unit,
    onOpenAi: () -> Unit,
    onExport: () -> Unit,
    onOpenBrowser: () -> Unit,
    onCopyLink: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    BlurBottomSheet(
        show = show,
        title = t("更多"),
        onDismissRequest = onDismiss,
        dimBackground = true,
        startAction = { SheetCloseAction(onDismiss) },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = SheetTitleBar)
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = sheetBottomPadding()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                BasicComponent(
                    title = t("全文搜索"),
                    summary = t("在当前小说里找字词，命中会高亮喵"),
                    onClick = onSearch,
                )
                ReaderRowDivider()
                BasicComponent(
                    title = when {
                        translating -> t("取消翻译")
                        hasTranslation -> t("重新翻译")
                        else -> t("AI 翻译全文")
                    },
                    summary = when {
                        translating -> t("正在翻，先别走开喵")
                        hasTranslation -> t("已有译文缓存，接着翻就行喵")
                        else -> t("用已配置的引擎翻译整篇，进度会自动保存喵")
                    },
                    onClick = onTranslate,
                )
                if (hasTranslation) {
                    ReaderRowDivider()
                    ReaderRadioRow(
                        title = t("看原文"),
                        selected = translationMode == NovelTranslationMode.OFF,
                        onClick = { onSelectTranslationMode(NovelTranslationMode.OFF) },
                    )
                    ReaderRowDivider()
                    ReaderRadioRow(
                        title = t("看译文"),
                        selected = translationMode == NovelTranslationMode.TRANSLATED,
                        onClick = { onSelectTranslationMode(NovelTranslationMode.TRANSLATED) },
                    )
                    ReaderRowDivider()
                    ReaderRadioRow(
                        title = t("双语对照"),
                        selected = translationMode == NovelTranslationMode.BILINGUAL,
                        onClick = { onSelectTranslationMode(NovelTranslationMode.BILINGUAL) },
                    )
                }
                ReaderRowDivider()
                BasicComponent(
                    title = t("切换翻译引擎"),
                    summary = t("去设置里配接口、模型和目标语言喵"),
                    onClick = onOpenAi,
                )
            }
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                BasicComponent(
                    title = t("导出 TXT"),
                    summary = t("保存到 Download/NexioPixiv，正文原样导出喵"),
                    onClick = onExport,
                )
                ReaderRowDivider()
                BasicComponent(title = t("在浏览器打开"), onClick = onOpenBrowser)
                ReaderRowDivider()
                BasicComponent(title = t("复制链接"), onClick = onCopyLink)
            }
            NexioText(
                text = t("字号、边距、纸面这些在「设定」里调喵"),
                style = NexioTheme.textStyles.footnote2,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
    }
}
