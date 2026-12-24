package com.nexio.pixiv.ui.screens

import android.content.ClipData
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.ListView
import com.haooz.nexioui.icon.extended.More
import com.haooz.nexioui.icon.extended.Settings
import com.haooz.nexioui.icon.extended.Theme
import com.haooz.nexioui.icon.extended.Translate
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.slider.Slider
import com.haooz.nexioui.slider.SliderColors
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.overlaydialog.LocalOverlayDialogBackdrop
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.nexio.pixiv.data.AiSettings
import com.nexio.pixiv.data.AiTranslationCache
import com.nexio.pixiv.data.AiTranslator
import com.nexio.pixiv.data.ExternalOpen
import com.nexio.pixiv.data.HistoryStore
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.NovelBlock
import com.nexio.pixiv.data.NovelBlocks
import com.nexio.pixiv.data.NovelBookmarks
import com.nexio.pixiv.data.NovelProgress
import com.nexio.pixiv.data.NovelReaderSettings
import com.nexio.pixiv.data.NovelSaver
import com.nexio.pixiv.data.ReaderBookmark
import com.nexio.pixiv.data.ReaderPaper
import com.nexio.pixiv.data.ReaderStyle
import com.nexio.pixiv.data.SeriesApi
import com.nexio.pixiv.data.SeriesFilter
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.data.TranslationProgress
import com.nexio.pixiv.data.TranslationStore
import com.nexio.pixiv.ui.NovelViewModel
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import com.nexio.pixiv.ui.components.rememberLoadingNote
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import java.util.UUID
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 顶栏与底栏给正文留出的高度（正文不会钻到玻璃控件下面）。 */
private val ReaderTopChromeHeight = 54.dp
private val ReaderBottomChromeHeight = 148.dp

/** 手机横屏：顶/底 chrome 压缩后给正文留出的高度（底部工具排改为单行，不再叠两行）。 */
private val ReaderLandscapeTopChromeHeight = 48.dp
private val ReaderLandscapeBottomChromeHeight = 64.dp

/**
 * 沉浸式小说阅读器（界面照 Hikari-Pixiv 的阅读页）。
 *
 * - 内容画在采样层里，顶栏 / 底栏的圆钮都用 NexioUI 的玻璃 IconButton 采这一层（半透明）；
 * - 顶栏：返回圆钮 + 胶囊标题 + 更多圆钮；底栏：百分比、滑条与左右圆钮、五颗工具圆钮；
 * - 正文首屏是书名 + 作者，分页或滚动由 [NovelReaderSettings] 决定；
 * - 翻译在阅读器里直接跑，译文与原文随时切；阅读进度写回浏览历史，书签存 [NovelBookmarks]。
 */
@Composable
internal fun NovelReaderScreen(
    novel: Novel,
    onBack: () -> Unit,
    onOpenSeries: (SeriesRef) -> Unit = {},
    onOpenEpisode: (Novel) -> Unit = {},
    onOpenAi: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val viewModel: NovelViewModel = viewModel(key = "novel-reader-${novel.id}") { NovelViewModel(novel) }
    val detail = viewModel.detail
    val error = viewModel.error
    val shown = detail ?: novel

    val style = NovelReaderSettings.style
    val appDark = NexioTheme.isDark
    val palette = remember(style.paper, appDark) { readerPalette(style.paper, appDark) }
    // 排版只看这些字段：纸面/常亮/音量键不进排版样式，换纸面（日夜）不会重新分页，切换不卡。
    val layoutStyle = remember(
        style.fontSize,
        style.lineSpacing,
        style.weight,
        style.font,
        style.paged,
        style.horizontalMargin,
        style.verticalMargin,
        style.paragraphSpacing,
        style.indent,
        style.showRuby,
    ) {
        style.copy(paper = ReaderPaper.SYSTEM, keepScreenOn = true, volumeKeyPaging = false)
    }
    val family = remember(layoutStyle.font) { readerFontFamily(layoutStyle.font) }
    // 样式不带颜色：颜色在绘制时由 LocalReaderInk / palette.ink 叠上
    val baseBodyStyle = remember(layoutStyle, family) { readerBodyStyle(layoutStyle, family) }
    val bodyStyle = remember(baseBodyStyle, palette) { baseBodyStyle.copy(color = palette.ink) }
    val baseChapterStyle = remember(baseBodyStyle, layoutStyle.fontSize) {
        baseBodyStyle.copy(
            fontSize = (layoutStyle.fontSize + 4).sp,
            fontWeight = FontWeight.Bold,
            lineHeight = ((layoutStyle.fontSize + 4) * 1.4f).sp,
        )
    }
    val chapterStyle = remember(baseChapterStyle, palette) { baseChapterStyle.copy(color = palette.ink) }
    val baseHeadingStyle = remember(baseBodyStyle, layoutStyle.fontSize) {
        baseBodyStyle.copy(
            fontSize = (layoutStyle.fontSize + 8).sp,
            fontWeight = FontWeight.Bold,
            lineHeight = ((layoutStyle.fontSize + 8) * 1.3f).sp,
        )
    }
    val headingStyle = remember(baseHeadingStyle, palette) { baseHeadingStyle.copy(color = palette.ink) }
    val sliderColors = remember(palette) { readerSliderColors(palette) }

    val content = detail?.content.orEmpty()
    val blocks = remember(content) { NovelBlocks.build(content) }
    val lines = remember(blocks) { NovelBlocks.paragraphLines(blocks) }
    val paragraphIndexOfBlock = remember(blocks) {
        val map = IntArray(blocks.size) { -1 }
        var index = 0
        blocks.forEachIndexed { blockIndex, block ->
            if (block is NovelBlock.Paragraph) map[blockIndex] = index++
        }
        map
    }
    val blockOfParagraph = remember(blocks) {
        val list = ArrayList<Int>()
        blocks.forEachIndexed { blockIndex, block -> if (block is NovelBlock.Paragraph) list += blockIndex }
        list.toIntArray()
    }
    val chapters = remember(blocks) { NovelBlocks.resolveChapters(blocks, t("序章")) }
    val authorIndent = remember(blocks) { NovelBlocks.hasExplicitAuthorIndentation(blocks) }

    // ── 翻译（阅读器内直接跑） ─────────────────────────────
    val language = AiSettings.resolvedTargetLang
    val rules = AiSettings.activeRules
    var store by remember(novel.id, language, rules, lines) { mutableStateOf<TranslationStore?>(null) }
    var progress by remember(novel.id, language, rules, lines) {
        mutableStateOf(TranslationProgress(List(lines.size) { null }))
    }
    var showingTranslation by remember(novel.id, language, rules, lines) { mutableStateOf(false) }
    var translateJob by remember(novel.id, language, rules, lines) { mutableStateOf<Job?>(null) }
    var cacheReady by remember(novel.id, language, rules, lines) { mutableStateOf(false) }
    val translating = translateJob != null
    LaunchedEffect(novel.id, language, rules, lines) {
        if (lines.isEmpty()) return@LaunchedEffect
        try {
            val (cache, snapshot) = withContext(Dispatchers.IO) {
                val cache = AiTranslationCache.open(context, novel.id, language, rules, lines)
                cache to cache.load()
            }
            if (snapshot != null) {
                progress = snapshot
                showingTranslation = true
            }
            store = cache
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            store = null
        }
        cacheReady = true
    }
    DisposableEffect(novel.id, language, rules, lines) {
        onDispose { translateJob?.cancel() }
    }
    val displayLines = remember(lines, progress, showingTranslation) {
        if (showingTranslation) {
            lines.mapIndexed { index, original -> progress.lines.getOrNull(index) ?: original }
        } else {
            lines
        }
    }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun translate(only: Int? = null) {
        val cache = store ?: return
        if (translateJob != null || progress.complete) return
        if (!AiSettings.isReady()) {
            toast(t("先启用翻译并配置当前引擎喵"))
            onOpenAi()
            return
        }
        val engine = AiSettings.snapshot()
        val before = progress
        showingTranslation = true
        translateJob = scope.launch {
            try {
                AiTranslator.translateNovel(lines, before, engine, rules, language, only) { snapshot ->
                    withContext(NonCancellable) {
                        cache.save(snapshot)
                        withContext(Dispatchers.Main.immediate) { progress = snapshot }
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                toast(t("翻译中断，请检查当前服务配置"))
            } finally {
                translateJob = null
            }
        }
    }

    var chrome by remember(novel.id) { mutableStateOf(true) }
    var showSettings by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var session by remember(novel.id) { mutableStateOf<com.nexio.pixiv.data.HistoryEntry?>(null) }
    var restored by remember(novel.id) { mutableStateOf(false) }
    var currentBlock by remember(novel.id) { mutableIntStateOf(0) }
    var bookmarkVersion by remember { mutableIntStateOf(0) }

    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val view = LocalView.current
    DisposableEffect(style.keepScreenOn) {
        view.keepScreenOn = style.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    fun openUri(url: String) {
        ExternalOpen.open(context, url)
    }

    fun jumpToBlock(blockIndex: Int) {
        currentBlock = blockIndex.coerceIn(0, (blocks.size - 1).coerceAtLeast(0))
    }

    val contentBackdrop = rememberLayerBackdrop()
    val noneTier = AppMaterialSettings.isNoneTier()
    // 结构变化（chrome / 重新分页 / 纸面）才自增；翻页与滚动的重录判据在绘制期读，见下方 mustRecord
    var recordTick by remember { mutableIntStateOf(0) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val horizontalPad = style.horizontalMargin.dp
        val verticalPad = style.verticalMargin.dp
        // 手机横屏（参考 MGAide）：高度只有 360~430dp，上下 chrome 若照竖屏留 54+148dp，
        // 正文只剩两百来 dp。横屏改为顶栏 48dp + 底栏单行 64dp，正文区域显著变大。
        val isPhoneLandscape = rememberIsPhoneLandscape()
        val topInset = statusTop + if (isPhoneLandscape) ReaderLandscapeTopChromeHeight else ReaderTopChromeHeight
        val bottomInset = navBottom + if (isPhoneLandscape) ReaderLandscapeBottomChromeHeight else ReaderBottomChromeHeight
        val contentWidth = with(density) { (maxWidth - horizontalPad * 2).roundToPx().coerceAtLeast(0) }
        val contentHeight = with(density) {
            (maxHeight - verticalPad * 2 - topInset - bottomInset).roundToPx().coerceAtLeast(0)
        }
        val pages = remember(
            blocks,
            displayLines,
            layoutStyle,
            authorIndent,
            contentWidth,
            contentHeight,
            baseBodyStyle,
            baseChapterStyle,
            baseHeadingStyle,
            shown.title,
            shown.userName,
        ) {
            if (!layoutStyle.paged || blocks.isEmpty() || contentWidth <= 0 || contentHeight <= 0) {
                emptyList()
            } else {
                paginateNovel(
                    blocks = blocks,
                    displayLines = displayLines,
                    paragraphIndexOfBlock = paragraphIndexOfBlock,
                    style = layoutStyle,
                    hasExplicitAuthorIndent = authorIndent,
                    widthPx = contentWidth,
                    heightPx = contentHeight,
                    density = density,
                    measurer = measurer,
                    bodyStyle = baseBodyStyle,
                    chapterStyle = baseChapterStyle,
                    headingTitle = shown.title,
                    headingAuthor = shown.userName,
                    headingStyle = baseHeadingStyle,
                    linkColor = ReaderLinkColor,
                    highlightQuery = "",
                    highlightColor = Color.Unspecified,
                    onJumpPage = { page ->
                        NovelBlocks.blockIndexForSectionPage(blocks, page)?.let { jumpToBlock(it) }
                    },
                    onJumpUri = ::openUri,
                )
            }
        }
        val pagerState = rememberPagerState(pageCount = { pages.size.coerceAtLeast(1) })
        val listState = rememberLazyListState()

        // 采样层重录判据（绘制期求值）：翻页 / 滚动只要动过就补录一帧。
        // 以前用 snapshotFlow 每帧自增 recordTick，等于每帧重组整个阅读页；挪到绘制期读状态就不重组。
        val mustRecord = remember(pagerState, listState) {
            var lastPage = Int.MIN_VALUE
            var lastFraction = Float.NaN
            var lastIndex = Int.MIN_VALUE
            var lastOffset = Int.MIN_VALUE
            {
                val page = pagerState.currentPage
                val fraction = pagerState.currentPageOffsetFraction
                val index = listState.firstVisibleItemIndex
                val offset = listState.firstVisibleItemScrollOffset
                val moved = page != lastPage || fraction != lastFraction ||
                    index != lastIndex || offset != lastOffset
                lastPage = page
                lastFraction = fraction
                lastIndex = index
                lastOffset = offset
                moved
            }
        }
        // 结构变化才自增 recordKey：chrome 收放、重新分页（译文 / 排版）、换纸面
        LaunchedEffect(pages, chrome, palette) { recordTick++ }

        // 断点恢复：进来只做一次
        LaunchedEffect(blocks, pages.size, style.paged) {
            if (blocks.isEmpty() || restored) return@LaunchedEffect
            val entry = session ?: HistoryStore.openNovel(shown).also { session = it }
            val saved = entry.progress
            if (saved != null) {
                val paragraph = saved.resolve(lines)
                val block = paragraph?.let { blockOfParagraph.getOrNull(it) }
                if (block != null) {
                    currentBlock = block
                    if (style.paged && pages.isNotEmpty()) {
                        val page = pages.indexOfLast { it.blockIndex <= block }.coerceAtLeast(0)
                        pagerState.scrollToPage(page)
                    } else if (!style.paged) {
                        listState.scrollToItem(block + 1)
                    }
                }
            }
            restored = true
        }

        fun persist() {
            val entry = session ?: return
            if (!restored || blocks.isEmpty()) return
            val block = if (style.paged) {
                pages.getOrNull(pagerState.currentPage)?.blockIndex ?: currentBlock
            } else {
                (listState.firstVisibleItemIndex - 1).coerceIn(0, (blocks.size - 1).coerceAtLeast(0))
            }
            val paragraph = paragraphIndexOfBlock.getOrNull(block) ?: return
            HistoryStore.saveNovel(entry, NovelProgress.capture(lines, paragraph, 0, 1))
        }

        LaunchedEffect(pagerState, pages.size, style.paged) {
            if (!style.paged) return@LaunchedEffect
            snapshotFlow { pagerState.settledPage }.collect { page ->
                pages.getOrNull(page)?.let { currentBlock = it.blockIndex }
                persist()
            }
        }
        LaunchedEffect(listState, style.paged) {
            if (style.paged) return@LaunchedEffect
            snapshotFlow { listState.isScrollInProgress }.collect { moving ->
                if (!moving) {
                    currentBlock = (listState.firstVisibleItemIndex - 1).coerceAtLeast(0)
                    persist()
                }
            }
        }
        DisposableEffect(Unit) {
            onDispose { persist() }
        }

        // 音量键翻页
        val latestPaged by rememberUpdatedState(style.paged)
        val latestVolumeKey by rememberUpdatedState(style.volumeKeyPaging)
        val latestPageCount by rememberUpdatedState(pages.size)
        DisposableEffect(novel.id) {
            NovelReaderSettings.volumeKeyHandler = handler@{ next ->
                if (!latestVolumeKey || !latestPaged) return@handler false
                val last = (latestPageCount - 1).coerceAtLeast(0)
                val target = (pagerState.currentPage + if (next) 1 else -1).coerceIn(0, last)
                if (target != pagerState.currentPage) scope.launch { pagerState.animateScrollToPage(target) }
                true
            }
            onDispose { NovelReaderSettings.volumeKeyHandler = null }
        }

        // ── 正文（采样层内） ────────────────────────────────
        Box(
            modifier = Modifier.fillMaxSize().then(
                if (noneTier) {
                    Modifier
                } else {
                    Modifier.layerBackdrop(contentBackdrop, recordKey = recordTick, mustRecord = mustRecord)
                },
            ),
        ) {
            Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
                if (blocks.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(top = topInset + 32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        when {
                            error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                NexioText(text = error ?: "", color = palette.subtle, textAlign = TextAlign.Center)
                                com.haooz.nexioui.button.FlatTextButton(text = t("重试"), onClick = { viewModel.load() })
                            }
                            else -> NexioText(text = rememberLoadingNote(), color = palette.subtle)
                        }
                    }
                } else if (style.paged) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        pageSpacing = 12.dp,
                    ) { pageIndex ->
                        val page = pages.getOrNull(pageIndex)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    start = horizontalPad,
                                    end = horizontalPad,
                                    top = topInset + verticalPad,
                                    bottom = bottomInset + verticalPad,
                                )
                                .pointerInput(pageIndex, pages.size) {
                                    detectTapGestures { offset ->
                                        val width = size.width.toFloat()
                                        when {
                                            offset.x < width * 0.26f && pageIndex > 0 ->
                                                scope.launch { pagerState.animateScrollToPage(pageIndex - 1) }
                                            offset.x > width * 0.74f && pageIndex < pages.lastIndex ->
                                                scope.launch { pagerState.animateScrollToPage(pageIndex + 1) }
                                            else -> chrome = !chrome
                                        }
                                    }
                                },
                        ) {
                            if (page != null) {
                                ReaderPageBody(
                                    page = page,
                                    bodyStyle = bodyStyle,
                                    chapterStyle = chapterStyle,
                                    headingStyle = headingStyle,
                                    palette = palette,
                                    paragraphSpacing = style.paragraphSpacing.dp,
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = horizontalPad,
                            end = horizontalPad,
                            top = topInset + verticalPad,
                            bottom = bottomInset + verticalPad,
                        ),
                        verticalArrangement = Arrangement.spacedBy(style.paragraphSpacing.dp),
                    ) {
                        item(key = "heading") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { chrome = !chrome }
                                    .padding(bottom = 6.dp),
                            ) {
                                NexioText(text = shown.title, style = headingStyle, color = palette.ink)
                                NexioText(
                                    text = shown.userName,
                                    style = NexioTheme.textStyles.footnote1,
                                    color = palette.subtle,
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                        items(blocks.size, key = { it }) { blockIndex ->
                            val block = blocks[blockIndex]
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                    ) { chrome = !chrome },
                            ) {
                                when (block) {
                                    is NovelBlock.Chapter -> NexioText(
                                        text = block.title,
                                        style = chapterStyle,
                                        color = palette.ink,
                                        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                                    )
                                    is NovelBlock.Image -> NexioText(
                                        text = block.pixivIllustId?.let { "· 插图 PID $it ·" } ?: "· 插图 ·",
                                        style = NexioTheme.textStyles.footnote1,
                                        color = palette.subtle,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                                    )
                                    NovelBlock.PageBreak -> Box(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.Center)
                                                .fillMaxWidth(0.24f)
                                                .height(1.dp)
                                                .background(palette.subtle.copy(alpha = 0.35f)),
                                        )
                                    }
                                    is NovelBlock.Paragraph -> {
                                        val paragraphIndex = paragraphIndexOfBlock[blockIndex]
                                        val displayed = displayLines.getOrNull(paragraphIndex) ?: block.text
                                        val indent = if (displayed == block.text) {
                                            NovelBlocks.resolveIndentPrefix(block, layoutStyle.indent, authorIndent)
                                        } else if (block.first && layoutStyle.indent && !authorIndent) {
                                            "\u3000\u3000"
                                        } else {
                                            ""
                                        }
                                        val rendered = remember(block, displayed, indent, layoutStyle, baseBodyStyle) {
                                            buildReaderParagraph(
                                                paragraph = block,
                                                overrideText = displayed,
                                                indentPrefix = indent,
                                                fontSizeSp = layoutStyle.fontSize,
                                                baseWeight = layoutStyle.weight,
                                                bodyStyle = baseBodyStyle,
                                                linkColor = ReaderLinkColor,
                                                showRuby = layoutStyle.showRuby,
                                                density = density,
                                                measurer = measurer,
                                                onJumpPage = { page ->
                                                    NovelBlocks.blockIndexForSectionPage(blocks, page)?.let { jumpToBlock(it) }
                                                },
                                                onJumpUri = ::openUri,
                                            )
                                        }
                                        CompositionLocalProvider(LocalReaderInk provides palette.ink) {
                                            BasicText(
                                                text = rendered.text,
                                                inlineContent = rendered.inline,
                                                style = bodyStyle,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── 顶部 chrome（采样层外，NexioUI 玻璃圆钮） ────────
        if (chrome) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = onBack,
                    backdrop = contentBackdrop,
                    icon = NexioIcons.ChevronBackward,
                    contentDescription = t("返回"),
                    performHapticFeedback = false,
                    iconSize = 22.dp,
                    buttonHeight = 40.dp,
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(50))
                        .background(palette.chrome.copy(alpha = 0.86f))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    NexioText(
                        text = shown.title,
                        fontSize = 14.sp,
                        color = palette.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = { showMore = true },
                    backdrop = contentBackdrop,
                    icon = NexioIcons.More,
                    contentDescription = t("更多"),
                    performHapticFeedback = false,
                    iconSize = 21.dp,
                    buttonHeight = 40.dp,
                )
            }
        }

        // ── 底部 chrome：百分比 + 滑条 + 工具圆钮 ──────────
        if (chrome) {
            val total = if (style.paged) pages.size.coerceAtLeast(1) else blocks.size.coerceAtLeast(1)
            val position = if (style.paged) {
                pagerState.currentPage
            } else {
                (listState.firstVisibleItemIndex - 1).coerceIn(0, (blocks.size - 1).coerceAtLeast(0))
            }
            val fraction = if (total <= 1) 1f else (position.toFloat() / (total - 1)).coerceIn(0f, 1f)
            var dragFraction by remember(novel.id) { mutableFloatStateOf(-1f) }
            val shownFraction = if (dragFraction >= 0f) dragFraction else fraction
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 12.dp, end = 12.dp, bottom = if (isPhoneLandscape) 2.dp else 6.dp),
                verticalArrangement = Arrangement.spacedBy(if (isPhoneLandscape) 2.dp else 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (translating) {
                    NexioText(
                        text = t("翻译中") + " " + progress.done + "/" + lines.size,
                        style = NexioTheme.textStyles.footnote2,
                        color = palette.ink,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(palette.chrome.copy(alpha = 0.86f))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
                val percentLabel = (shownFraction * 100).roundToInt().coerceIn(0, 100).toString() + "%"
                if (!isPhoneLandscape) {
                    NexioText(
                        text = percentLabel,
                        style = NexioTheme.textStyles.footnote2,
                        color = palette.ink,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(palette.chrome.copy(alpha = 0.86f))
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isPhoneLandscape) {
                        // 横屏：百分比与滑条同一行，省掉一整行高度
                        NexioText(
                            text = percentLabel,
                            style = NexioTheme.textStyles.footnote2,
                            color = palette.ink,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(palette.chrome.copy(alpha = 0.86f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                    IconButton(
                        onClick = {
                            dragFraction = -1f
                            if (style.paged) {
                                if (pagerState.currentPage > 0) {
                                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                                }
                            } else {
                                scope.launch {
                                    val target = (listState.firstVisibleItemIndex - 1).coerceAtLeast(0)
                                    listState.animateScrollToItem(target)
                                }
                            }
                        },
                        backdrop = contentBackdrop,
                        icon = NexioIcons.ChevronBackward,
                        contentDescription = t("上一页"),
                        performHapticFeedback = false,
                        iconSize = 20.dp,
                        buttonHeight = 38.dp,
                    )
                    Slider(
                        value = shownFraction,
                        onValueChange = { dragFraction = it },
                        onValueChangeFinished = {
                            val target = dragFraction
                            dragFraction = -1f
                            if (target >= 0f) {
                                if (style.paged) {
                                    val page = (target * (pages.size - 1).coerceAtLeast(0)).roundToInt()
                                        .coerceIn(0, (pages.size - 1).coerceAtLeast(0))
                                    scope.launch { pagerState.animateScrollToPage(page) }
                                } else {
                                    val index = (target * (blocks.size - 1).coerceAtLeast(0)).roundToInt()
                                        .coerceIn(0, (blocks.size - 1).coerceAtLeast(0))
                                    scope.launch { listState.animateScrollToItem(index + 1) }
                                }
                            }
                        },
                        dark = palette.dark,
                        colors = sliderColors,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            dragFraction = -1f
                            if (style.paged) {
                                if (pagerState.currentPage < pages.lastIndex) {
                                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                                }
                            } else {
                                scope.launch {
                                    val target = (listState.firstVisibleItemIndex + 1).coerceAtMost(blocks.size)
                                    listState.animateScrollToItem(target)
                                }
                            }
                        },
                        backdrop = contentBackdrop,
                        icon = NexioIcons.ChevronForward,
                        contentDescription = t("下一页"),
                        performHapticFeedback = false,
                        iconSize = 20.dp,
                        buttonHeight = 38.dp,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 横屏：工具排改为只留图标（高度 42dp 而不是 42+文字 ≈ 60dp），文案进无障碍描述
                    val compact = isPhoneLandscape
                    ReaderToolGlass(NexioIcons.ListView, t("目录"), false, contentBackdrop, compact = compact) { showToc = true }
                    ReaderToolGlass(NexioIcons.Favorites, t("书签"), false, contentBackdrop, compact = compact) { showBookmarks = true }
                    ReaderToolGlass(
                        icon = NexioIcons.Translate,
                        label = t("翻译"),
                        active = showingTranslation || translating,
                        backdrop = contentBackdrop,
                        compact = compact,
                    ) {
                        when {
                            translating -> {
                                translateJob?.cancel()
                                toast(t("已取消翻译"))
                            }
                            progress.complete || progress.done > 0 || progress.issues.isNotEmpty() -> {
                                showingTranslation = !showingTranslation
                            }
                            else -> translate()
                        }
                    }
                    ReaderToolGlass(
                        icon = NexioIcons.Theme,
                        label = t("日夜"),
                        active = style.paper == ReaderPaper.DARK,
                        backdrop = contentBackdrop,
                        compact = compact,
                    ) {
                        NovelReaderSettings.update {
                            it.copy(paper = if (it.paper == ReaderPaper.DARK) ReaderPaper.SYSTEM else ReaderPaper.DARK)
                        }
                    }
                    ReaderToolGlass(NexioIcons.Settings, t("设定"), false, contentBackdrop, compact = compact) { showSettings = true }
                }
            }
        }
    }

    val bookmarks = remember(novel.id, bookmarkVersion) { NovelBookmarks.list(novel.id) }

    fun addBookmark() {
        val block = currentBlock.coerceIn(0, (blocks.size - 1).coerceAtLeast(0))
        val paragraph = paragraphIndexOfBlock.getOrNull(block) ?: 0
        val excerpt = displayLines.getOrNull(paragraph)?.take(48).orEmpty()
        val chapterTitle = chapters.lastOrNull { it.blockIndex <= block }?.title.orEmpty()
        NovelBookmarks.add(
            ReaderBookmark(
                id = UUID.randomUUID().toString(),
                novelId = novel.id,
                blockIndex = block,
                paragraphIndex = paragraph,
                chapterTitle = chapterTitle,
                excerpt = excerpt,
                createdAt = System.currentTimeMillis(),
            ),
        )
        bookmarkVersion++
        toast(t("已记下这一页"))
    }

    var episodes by remember(novel.id) { mutableStateOf<List<Novel>>(emptyList()) }
    var episodesLoading by remember(novel.id) { mutableStateOf(false) }
    LaunchedEffect(showToc, novel.seriesRef) {
        val ref = novel.seriesRef ?: return@LaunchedEffect
        if (!showToc || episodes.isNotEmpty() || episodesLoading) return@LaunchedEffect
        val owner = SeriesApi.owner
        if (owner <= 0) return@LaunchedEffect
        episodesLoading = true
        try {
            val page = SeriesApi.load(owner, ref, SeriesFilter.current())
            episodes = page.chapters.mapNotNull { it.novel }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            episodes = emptyList()
        } finally {
            episodesLoading = false
        }
    }

    // 阅读器的弹层改用正文采样层当玻璃背景：弹层在 Scaffold 弹层宿主里画，采得到纸面正文
    CompositionLocalProvider(LocalOverlayDialogBackdrop provides contentBackdrop) {
        ReaderSettingsSheet(
            show = showSettings,
            style = style,
            appDark = appDark,
            onDismiss = { showSettings = false },
            onUpdate = { next -> NovelReaderSettings.update { next } },
            onReset = { NovelReaderSettings.reset() },
        )
        ReaderTocSheet(
            show = showToc,
            chapters = chapters,
            blocks = blocks,
            currentBlock = currentBlock,
            seriesTitle = shown.seriesTitle,
            episodes = episodes.map { it.id to it.title },
            currentNovelId = shown.id,
            episodesLoading = episodesLoading,
            onDismiss = { showToc = false },
            onJump = { block ->
                showToc = false
                jumpToBlock(block)
            },
            onOpenEpisode = { id ->
                showToc = false
                episodes.firstOrNull { it.id == id }?.let(onOpenEpisode)
            },
            onOpenSeries = novel.seriesRef?.let { ref ->
                {
                    showToc = false
                    onOpenSeries(ref)
                }
            },
        )
        ReaderBookmarkSheet(
            show = showBookmarks,
            bookmarks = bookmarks,
            currentChapter = chapters.lastOrNull { it.blockIndex <= currentBlock }?.title.orEmpty(),
            currentExcerpt = paragraphIndexOfBlock.getOrNull(currentBlock)
                ?.let { displayLines.getOrNull(it) }.orEmpty(),
            onDismiss = { showBookmarks = false },
            onAdd = { addBookmark() },
            onJump = { bookmark ->
                showBookmarks = false
                jumpToBlock(bookmark.blockIndex)
            },
            onRemove = { bookmark ->
                NovelBookmarks.remove(novel.id, bookmark.id)
                bookmarkVersion++
            },
        )
        ReaderMoreSheet(
            show = showMore,
            translating = translating,
            hasTranslation = progress.done > 0 || progress.complete || progress.issues.isNotEmpty(),
            showingTranslation = showingTranslation,
            onDismiss = { showMore = false },
            onTranslate = {
                showMore = false
                if (translating) translateJob?.cancel() else translate()
            },
            onToggleTranslation = {
                showMore = false
                showingTranslation = !showingTranslation
            },
            onOpenAi = {
                showMore = false
                onOpenAi()
            },
            onExport = {
                showMore = false
                scope.launch {
                    val text = buildString {
                        appendLine(shown.title)
                        appendLine(shown.userName)
                        appendLine("PID ${shown.id}")
                        appendLine()
                        append(content)
                    }
                    val result = withContext(Dispatchers.IO) {
                        NovelSaver.saveText(
                            context = context,
                            fileName = "pixiv_novel_${shown.id}.txt",
                            text = text,
                            subDir = if (com.nexio.pixiv.data.AppSettings.saveByType) "小说" else "",
                        )
                    }
                    toast(
                        if (result.isSuccess) {
                            t("已保存到 Download/NexioPixiv")
                        } else {
                            t("保存失败") + "：" + result.exceptionOrNull()?.message.orEmpty()
                        },
                    )
                }
            },
            onOpenBrowser = {
                showMore = false
                ExternalOpen.open(context, "https://www.pixiv.net/novel/show.php?id=${shown.id}")
            },
            onCopyLink = {
                showMore = false
                scope.launch {
                    clipboard.setClipEntry(
                        ClipEntry(ClipData.newPlainText("novel", "https://www.pixiv.net/novel/show.php?id=${shown.id}")),
                    )
                    toast(t("已复制链接"))
                }
            },
        )
    }
}

/** 底部工具圆钮：NexioUI 玻璃 IconButton + 小字标签。 */
@Composable
private fun ReaderToolGlass(
    icon: ImageVector,
    label: String,
    active: Boolean,
    backdrop: GlassBackdrop,
    compact: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = if (active) NexioTheme.colorScheme.primary else Color.Unspecified
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        IconButton(
            onClick = onClick,
            backdrop = backdrop,
            icon = icon,
            contentDescription = label,
            performHapticFeedback = false,
            iconSize = 20.dp,
            iconTint = tint,
            buttonHeight = if (compact) 40.dp else 42.dp,
        )
        // 横屏（compact）：只留图标，省掉 10sp 文字那一行高度（底部 chrome 要压到 64dp 内）
        if (!compact) {
            NexioText(
                text = label,
                fontSize = 10.sp,
                color = if (active) NexioTheme.colorScheme.primary else NexioTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

private fun readerSliderColors(palette: ReaderPalette): SliderColors = SliderColors(
    activeTrack = palette.ink.copy(alpha = 0.72f),
    inactiveTrack = palette.ink.copy(alpha = 0.16f),
    thumb = palette.ink,
    activeTick = palette.ink,
    inactiveTick = palette.ink.copy(alpha = 0.35f),
    thumbShadow = Color(0x33000000),
)

@Composable
private fun ReaderPageBody(
    page: ReaderPage,
    bodyStyle: TextStyle,
    chapterStyle: TextStyle,
    headingStyle: TextStyle,
    palette: ReaderPalette,
    paragraphSpacing: androidx.compose.ui.unit.Dp,
) {
    Column(verticalArrangement = Arrangement.spacedBy(paragraphSpacing)) {
        page.slices.forEach { slice ->
            when (slice) {
                is ReaderSlice.Heading -> Column(modifier = Modifier.padding(bottom = 4.dp)) {
                    NexioText(text = slice.title, style = headingStyle, color = palette.ink)
                    NexioText(
                        text = slice.author,
                        style = NexioTheme.textStyles.footnote1,
                        color = palette.subtle,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                is ReaderSlice.Chapter -> NexioText(
                    text = slice.title,
                    style = chapterStyle,
                    color = palette.ink,
                )
                is ReaderSlice.Paragraph -> CompositionLocalProvider(LocalReaderInk provides palette.ink) {
                    BasicText(
                        text = slice.text,
                        inlineContent = slice.inline,
                        style = bodyStyle,
                    )
                }
                is ReaderSlice.Notice -> NexioText(
                    text = slice.text,
                    style = NexioTheme.textStyles.footnote1,
                    color = palette.subtle,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
            }
        }
    }
}
