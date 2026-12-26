package com.nexio.pixiv.ui.screens

import android.content.ClipData
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Close
import com.haooz.nexioui.icon.basic.Search
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.ListView
import com.haooz.nexioui.icon.extended.More
import com.haooz.nexioui.icon.extended.Notes
import com.haooz.nexioui.icon.extended.Settings
import com.haooz.nexioui.icon.extended.Theme
import com.haooz.nexioui.icon.extended.Translate
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.overlaydialog.LocalOverlayDialogBackdrop
import com.haooz.nexioui.slider.Slider
import com.haooz.nexioui.slider.SliderColors
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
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
import com.nexio.pixiv.data.NovelFavorites
import com.nexio.pixiv.data.NovelProgress
import com.nexio.pixiv.data.NovelReaderSettings
import com.nexio.pixiv.data.NovelSaver
import com.nexio.pixiv.data.NovelTranslationMode
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.ReaderBookmark
import com.nexio.pixiv.data.ReaderPageAnimation
import com.nexio.pixiv.data.ReaderPaper
import com.nexio.pixiv.data.ReaderStyle
import com.nexio.pixiv.data.SeriesApi
import com.nexio.pixiv.data.SeriesFilter
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.data.TranslationProgress
import com.nexio.pixiv.data.TranslationStore
import com.nexio.pixiv.data.displayNovelLines
import com.nexio.pixiv.data.isTranslatableProse
import com.nexio.pixiv.data.resolveReaderHeadingTitle
import com.nexio.pixiv.ui.NovelViewModel
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import com.nexio.pixiv.ui.components.rememberLoadingNote
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 顶栏与底栏给正文留出的高度（正文不会钻到玻璃控件下面）。 */
private val ReaderTopChromeHeight = 54.dp
private val ReaderBottomChromeHeight = 148.dp

/** 手机横屏：顶/底 chrome 压缩后给正文留出的高度（底部工具排改为单行，不再叠两行）。 */
private val ReaderLandscapeTopChromeHeight = 48.dp
private val ReaderLandscapeBottomChromeHeight = 64.dp

/** 搜索命中的高亮底色：在浅色/夜里纸面上都看得清。 */
private val ReaderSearchHighlight = Color(0x55F5A623)

private object PageTurnSettled : CancellationException("Paged turn settled")

/** 翻页控制器：连续点击边缘时在动画途中改目标页，不会重新起一段动画而卡顿。 */
private class PagedTurnController {
    var targetPage by mutableStateOf<Int?>(null)
    var job: Job? = null
    var token: Int = 0
    var acceptingRetarget: Boolean = false
    val waveDirection = Animatable(1f)
    var waveDirTarget: Float = 1f
    var waveDirJob: Job? = null

    val isActive: Boolean
        get() = targetPage != null || job?.isActive == true
}

/** 延迟到 pager / list 建好之后才确定的「跳到某个正文块」动作。 */
private class BlockJumper {
    var action: (Int) -> Unit = {}
}

private data class SeriesNextInfo(val novel: Novel, val order: Int?)

private data class NovelViewerPage(val imageId: String, val displayUrl: String, val originalUrl: String)

private class NovelViewerRequest(val pages: List<NovelViewerPage>, val startIndex: Int, val anchor: Rect?)

/**
 * 沉浸式小说阅读器（界面照 Hikari-Pixiv 的阅读页）。
 *
 * - 内容画在采样层里，顶栏 / 底栏的圆钮都用 NexioUI 的玻璃 IconButton 采这一层（半透明）；
 * - 顶栏：返回圆钮 + 胶囊标题（或全文搜索栏）+ 更多圆钮；底栏：百分比、滑条与左右圆钮、六颗工具圆钮；
 * - 正文首屏是书名 + 作者，分页或滚动由 [NovelReaderSettings] 决定；
 * - 翻页动画支持滑动 / 仿真 / 段落接续 / 覆盖；点击左右边缘连点跟手，不再误收放工具栏；
 * - 翻译在阅读器里直接跑，原文 / 译文 / 双语对照随时切；阅读进度写回浏览历史，书签存 [NovelBookmarks]。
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
    // 排版只看这些字段：纸面/常亮/音量键/翻页动画不进排版样式，换纸面或动画不会重新分页。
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
    // 双语对照：原文条（小一号、灰字、带左竖线）与译文（加粗到至少 Medium）
    val sourceFontSize = (layoutStyle.fontSize - 2).coerceAtLeast(11)
    val baseSourceStyle = remember(baseBodyStyle, layoutStyle.fontSize, layoutStyle.lineSpacing, layoutStyle.weight) {
        baseBodyStyle.copy(
            fontSize = sourceFontSize.sp,
            lineHeight = (sourceFontSize * layoutStyle.lineSpacing.coerceAtMost(1.6f)).sp,
            fontWeight = FontWeight(layoutStyle.weight),
        )
    }
    val sourceStyle = remember(baseSourceStyle, palette) { baseSourceStyle.copy(color = palette.subtle) }
    val baseSourceChapterStyle = remember(baseBodyStyle, layoutStyle.fontSize) {
        baseBodyStyle.copy(
            fontSize = (layoutStyle.fontSize + 1).sp,
            fontWeight = FontWeight.Medium,
            lineHeight = ((layoutStyle.fontSize + 1) * 1.4f).sp,
        )
    }
    val sourceChapterStyle = remember(baseSourceChapterStyle, palette) { baseSourceChapterStyle.copy(color = palette.subtle) }
    val basePairedBodyStyle = remember(baseBodyStyle, layoutStyle.weight) {
        baseBodyStyle.copy(fontWeight = FontWeight(maxOf(layoutStyle.weight, 500)))
    }
    val pairedBodyStyle = remember(basePairedBodyStyle, palette) { basePairedBodyStyle.copy(color = palette.ink) }
    val sliderColors = remember(palette) { readerSliderColors(palette) }

    val content = detail?.content.orEmpty()
    val blocks = remember(content) { NovelBlocks.build(content) }
    // 送去翻译的行：章节标题 + 段落（双语模式下章节标题也要原文 / 译文对照）
    val lines = remember(blocks) { NovelBlocks.translationLines(blocks) }
    val lineIndexOfBlock = remember(blocks) {
        val map = IntArray(blocks.size) { -1 }
        var index = 0
        blocks.forEachIndexed { blockIndex, block ->
            if (block is NovelBlock.Chapter || block is NovelBlock.Paragraph) map[blockIndex] = index++
        }
        map
    }
    val blockOfLine = remember(blocks) {
        val list = ArrayList<Int>()
        blocks.forEachIndexed { blockIndex, block ->
            if (block is NovelBlock.Chapter || block is NovelBlock.Paragraph) list += blockIndex
        }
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
    var translationMode by remember(novel.id, language, rules, lines) {
        // 沿用上次选的「看原文 / 看译文 / 双语对照」（没选过时按默认走原文）
        mutableStateOf(NovelReaderSettings.translationMode ?: NovelTranslationMode.OFF)
    }
    fun selectTranslationMode(mode: NovelTranslationMode) {
        translationMode = mode
        NovelReaderSettings.updateTranslationMode(mode)
    }
    var translatedTitle by remember(novel.id, language) {
        mutableStateOf(shown.titleTranslation.takeIf { it.isNotBlank() })
    }
    var translateJob by remember(novel.id, language, rules, lines) { mutableStateOf<Job?>(null) }
    var titleJob by remember(novel.id, language) { mutableStateOf<Job?>(null) }
    var cacheReady by remember(novel.id, language, rules, lines) { mutableStateOf(false) }
    val translating = translateJob != null
    val hasTranslation = progress.done > 0 || progress.complete || progress.issues.isNotEmpty()
    // 「看译文 / 双语对照」的选择是跨书记住的；这本书没有译文时（还没翻、也没有缓存）仍按原文显示，
    // 底栏「翻译」钮也只有真的在翻或真的在显示译文时才高亮。
    val showingTranslation = translationMode != NovelTranslationMode.OFF && hasTranslation
    val displayMode = if (hasTranslation) translationMode else NovelTranslationMode.OFF
    LaunchedEffect(shown.titleTranslation) {
        if (translatedTitle.isNullOrBlank() && shown.titleTranslation.isNotBlank()) {
            translatedTitle = shown.titleTranslation
        }
    }
    LaunchedEffect(novel.id, language, rules, lines) {
        if (lines.isEmpty()) return@LaunchedEffect
        try {
            val (cache, snapshot) = withContext(Dispatchers.IO) {
                val cache = AiTranslationCache.open(context, novel.id, language, rules, lines)
                var loaded = cache.load()
                // 旧版译文缓存只按段落（不含章节标题）算键；新版把章节标题也送去翻译，键随之改变。
                // 新键找不到时回退读一次纯段落旧缓存，把段落译文搬到新下标（章节标题先留空待补）。
                val legacyLines = NovelBlocks.paragraphLines(blocks)
                if (loaded == null && legacyLines.size != lines.size) {
                    val old = AiTranslationCache.open(context, novel.id, language, rules, legacyLines).load()
                    if (old != null) {
                        val merged = arrayOfNulls<String>(lines.size)
                        var paragraph = 0
                        blockOfLine.forEachIndexed { lineIndex, blockIndex ->
                            if (blocks.getOrNull(blockIndex) is NovelBlock.Paragraph) {
                                merged[lineIndex] = old.lines.getOrNull(paragraph)
                                paragraph++
                            }
                        }
                        val migrated = TranslationProgress(merged.toList(), emptyMap())
                        if (cache.save(migrated)) loaded = migrated
                    }
                }
                cache to loaded
            }
            if (snapshot != null) {
                progress = snapshot
                // 没手动选过模式时维持旧行为：有缓存译文就直接看译文；
                // 选过（比如双语对照 / 看原文）就按用户选的来。
                if (NovelReaderSettings.translationMode == null) {
                    translationMode = NovelTranslationMode.TRANSLATED
                }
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
    DisposableEffect(novel.id, language) {
        onDispose { titleJob?.cancel() }
    }
    val displayLines = remember(lines, progress, displayMode) {
        displayNovelLines(lines, progress.lines, displayMode)
    }
    val headingTitle = remember(shown.title, translatedTitle, displayMode) {
        resolveReaderHeadingTitle(shown.title, translatedTitle, displayMode)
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
        // 开翻后从原文切到译文；已经是译文 / 双语对照则保持用户选的那种
        if (translationMode == NovelTranslationMode.OFF) {
            selectTranslationMode(NovelTranslationMode.TRANSLATED)
        }
        if (translatedTitle.isNullOrBlank() && isTranslatableProse(shown.title)) {
            titleJob?.cancel()
            titleJob = scope.launch {
                runCatching { AiTranslator.translateText(shown.title, engine, language) }
                    .getOrNull()?.takeIf { it.isNotBlank() }?.let { translatedTitle = it }
            }
        }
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

    // 已有译文或进入译文/双语模式时，缺标题译文就补一条（官方译文优先，其次 AI）。
    LaunchedEffect(displayMode, shown.title, translatedTitle) {
        if (displayMode == NovelTranslationMode.OFF) return@LaunchedEffect
        if (!translatedTitle.isNullOrBlank()) return@LaunchedEffect
        if (!isTranslatableProse(shown.title) || !AiSettings.isReady()) return@LaunchedEffect
        val engine = AiSettings.snapshot()
        titleJob?.cancel()
        titleJob = scope.launch {
            runCatching { AiTranslator.translateText(shown.title, engine, language) }
                .getOrNull()?.takeIf { it.isNotBlank() }?.let { translatedTitle = it }
        }
    }

    var chrome by remember(novel.id) { mutableStateOf(true) }
    var showSettings by remember { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    var showMore by remember { mutableStateOf(false) }
    var searchActive by remember(novel.id) { mutableStateOf(false) }
    var searchQuery by remember(novel.id) { mutableStateOf("") }
    val searchHits = remember(blocks, searchQuery, searchActive) {
        if (!searchActive || searchQuery.isBlank()) emptyList() else NovelBlocks.search(blocks, searchQuery)
    }
    var searchHitIndex by remember(novel.id, searchQuery) { mutableIntStateOf(0) }
    val activeHighlightQuery = if (searchActive) searchQuery.trim() else ""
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

    val jumper = remember(novel.id) { BlockJumper() }
    fun jumpToBlock(blockIndex: Int) {
        jumper.action(blockIndex)
    }

    // ── 内嵌插图地址解析 ───────────────────────────────────
    val repository = remember { PixivRepository() }
    val imageUrls = remember(novel.id) { mutableStateMapOf<String, String>() }
    val imageRatios = remember(novel.id) { mutableStateMapOf<String, Float>() }
    val imageBounds = remember(novel.id) { HashMap<String, Rect>() }
    LaunchedEffect(shown.embeddedImages) {
        shown.embeddedImages.forEach { (key, image) ->
            if (image.displayUrl.isNotBlank()) {
                imageUrls[key] = image.displayUrl
                if (image.aspectRatio > 0f) imageRatios[key] = image.aspectRatio
            }
        }
    }
    LaunchedEffect(blocks, shown.embeddedImages) {
        val embedded = shown.embeddedImages
        blocks.filterIsInstance<NovelBlock.Image>().forEach { block ->
            val illustId = block.pixivIllustId ?: return@forEach
            val key = block.imageId
            if (imageUrls.containsKey(key)) return@forEach
            if (embedded.containsKey(key) || embedded.containsKey(illustId)) return@forEach
            // 只有第 1 页能用详情主图直接补；其他页没有地址时保留占位行。
            if (block.pixivPage != 1) return@forEach
            val id = illustId.toLongOrNull() ?: return@forEach
            val info = runCatching { repository.illustDetail(id) }.getOrNull() ?: return@forEach
            val url = info.masterUrl.ifBlank { info.thumbUrl }
            if (url.isNotBlank()) {
                imageUrls[key] = url
                if (info.width > 0 && info.height > 0) imageRatios[key] = info.width.toFloat() / info.height
            }
        }
    }
    fun imageUrlFor(block: NovelBlock.Image): String? =
        imageUrls[block.imageId] ?: block.pixivIllustId?.let { imageUrls[it] ?: imageUrls["$it-1"] }

    fun imageRatioFor(block: NovelBlock.Image): Float {
        val key = block.imageId
        val fallback = block.pixivIllustId?.let { listOf(it, "$it-1") }.orEmpty()
        val found = if (imageRatios.containsKey(key)) imageRatios[key] else fallback.firstNotNullOfOrNull { imageRatios[it] }
        return found ?: 0f
    }
    val viewerPages = remember(blocks, imageUrls.toMap(), shown.embeddedImages) {
        blocks.mapNotNull { raw ->
            val block = raw as? NovelBlock.Image ?: return@mapNotNull null
            val url = imageUrls[block.imageId]
                ?: block.pixivIllustId?.let { imageUrls[it] ?: imageUrls["$it-1"] }
                ?: return@mapNotNull null
            val embedded = shown.embeddedImages[block.imageId]
                ?: block.pixivIllustId?.let { shown.embeddedImages[it] ?: shown.embeddedImages["$it-1"] }
            NovelViewerPage(
                imageId = block.imageId,
                displayUrl = embedded?.displayUrl?.takeIf { it.isNotBlank() } ?: url,
                originalUrl = embedded?.originalUrl.orEmpty(),
            )
        }
    }
    var viewerRequest by remember(novel.id) { mutableStateOf<NovelViewerRequest?>(null) }
    fun openImage(imageId: String) {
        val idx = viewerPages.indexOfFirst { it.imageId == imageId }
        if (idx < 0) return
        viewerRequest = NovelViewerRequest(viewerPages, idx, imageBounds[imageId])
    }

    // ── 系列下一话 / 最新话 ────────────────────────────────
    val seriesRef = shown.seriesRef
    var seriesNext by remember(novel.id) { mutableStateOf<SeriesNextInfo?>(null) }
    var seriesLatest by remember(novel.id) { mutableStateOf(false) }
    var seriesLoaded by remember(novel.id) { mutableStateOf(false) }
    LaunchedEffect(seriesRef?.id, shown.nextNovelId, shown.nextNovelTitle, shown.seriesLatest, shown.userName, shown.userId) {
        val ref = seriesRef ?: return@LaunchedEffect
        val detailNextId = shown.nextNovelId?.takeIf { it != shown.id }
        if (detailNextId != null) {
            if (seriesNext?.novel?.id != detailNextId) {
                seriesNext = SeriesNextInfo(
                    Novel(
                        id = detailNextId,
                        title = shown.nextNovelTitle.ifBlank { "#$detailNextId" },
                        userName = shown.userName,
                        userId = shown.userId,
                        description = "",
                        tags = emptyList(),
                        textCount = 0,
                        bookmarkCount = 0,
                        coverUrl = shown.coverUrl,
                        createDate = "",
                    ),
                    order = null,
                )
            }
            seriesLatest = false
        } else if (shown.seriesLatest) {
            seriesLatest = true
        }
        val owner = SeriesApi.owner
        if (owner <= 0 || seriesLoaded) return@LaunchedEffect
        val loaded = runCatching { SeriesApi.loadAll(owner, ref, SeriesFilter.current()) }.getOrNull() ?: return@LaunchedEffect
        val novels = loaded.mapNotNull { it.novel }
        val currentIndex = novels.indexOfFirst { it.id == shown.id }
        val next = if (currentIndex >= 0) {
            novels.getOrNull(currentIndex + 1)
        } else {
            val order = shown.seriesOrder ?: 0
            novels.filter { (it.seriesOrder ?: 0) > order }.minByOrNull { it.seriesOrder ?: Int.MAX_VALUE }
        }
        if (next != null) {
            seriesNext = SeriesNextInfo(next, next.seriesOrder)
            seriesLatest = false
        } else if (currentIndex >= 0 || novels.isNotEmpty()) {
            seriesNext = null
            seriesLatest = true
        }
        seriesLoaded = true
    }

    val contentBackdrop = rememberLayerBackdrop()
    val noneTier = AppMaterialSettings.isNoneTier()
    // 结构变化（chrome / 重新分页 / 纸面）才自增；翻页与滚动的重录判据在绘制期读，见下方 mustRecord
    var recordTick by remember { mutableIntStateOf(0) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val pageMaxWidth = maxWidth
        val horizontalPad = style.horizontalMargin.dp
        val verticalPad = style.verticalMargin.dp
        // 手机横屏（参考 MGAide）：高度只有 360~430dp，上下 chrome 若照竖屏留 54+148dp，
        // 正文只剩两百来 dp。横屏改为顶栏 48dp + 底栏单行 64dp，正文区域显著变大。
        val isPhoneLandscape = rememberIsPhoneLandscape()
        val topInset = statusTop + if (isPhoneLandscape) ReaderLandscapeTopChromeHeight else ReaderTopChromeHeight
        // 分页模式底部工具栏是浮层（同 Hikari：只留导航条 + 4dp），不再给整块 148dp 留空；
        // 滚动模式仍保留底部留白，结尾几段才能滑到工具栏上方。
        val bottomInset = navBottom + when {
            style.paged -> 4.dp
            isPhoneLandscape -> ReaderLandscapeBottomChromeHeight
            else -> ReaderBottomChromeHeight
        }
        val contentWidth = with(density) { (maxWidth - horizontalPad * 2).roundToPx().coerceAtLeast(0) }
        val contentHeight = with(density) {
            (maxHeight - verticalPad * 2 - topInset - bottomInset).roundToPx().coerceAtLeast(0)
        }
        val isRtlPager = LocalLayoutDirection.current == LayoutDirection.Rtl
        val resolvedImageUrls = imageUrls.toMap()
        val resolvedImageRatios = imageRatios.toMap()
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
            baseSourceStyle,
            baseSourceChapterStyle,
            basePairedBodyStyle,
            headingTitle,
            shown.userName,
            activeHighlightQuery,
            resolvedImageUrls,
            resolvedImageRatios,
            seriesRef != null,
        ) {
            if (!layoutStyle.paged || blocks.isEmpty() || contentWidth <= 0 || contentHeight <= 0) {
                emptyList()
            } else {
                paginateNovel(
                    blocks = blocks,
                    displayLines = displayLines,
                    lineIndexOfBlock = lineIndexOfBlock,
                    style = layoutStyle,
                    hasExplicitAuthorIndent = authorIndent,
                    widthPx = contentWidth,
                    heightPx = contentHeight,
                    density = density,
                    measurer = measurer,
                    bodyStyle = baseBodyStyle,
                    chapterStyle = baseChapterStyle,
                    headingTitle = headingTitle.primary,
                    headingAuthor = shown.userName,
                    headingStyle = baseHeadingStyle,
                    linkColor = ReaderLinkColor,
                    highlightQuery = activeHighlightQuery,
                    highlightColor = if (activeHighlightQuery.isNotBlank()) ReaderSearchHighlight else Color.Unspecified,
                    onJumpPage = { page ->
                        NovelBlocks.blockIndexForSectionPage(blocks, page)?.let { jumpToBlock(it) }
                    },
                    onJumpUri = ::openUri,
                    headingOriginalTitle = headingTitle.originalSubtitle,
                    imageUrls = resolvedImageUrls,
                    imageRatios = resolvedImageRatios,
                    hasSeriesEnd = seriesRef != null,
                    sourceBodyStyle = baseSourceStyle,
                    sourceChapterStyle = baseSourceChapterStyle,
                    pairedBodyStyle = basePairedBodyStyle,
                )
            }
        }
        val pagerState = rememberPagerState(pageCount = { pages.size.coerceAtLeast(1) })
        val listState = rememberLazyListState()

        // ── 翻页控制器（连点跟手、目标页累积、动画途中改目标） ──
        val pagedTurn = remember(novel.id) { PagedTurnController() }
        fun setWaveDirection(forward: Boolean, immediate: Boolean) {
            val target = if (forward) 1f else -1f
            if (pagedTurn.waveDirTarget == target && (!immediate || pagedTurn.waveDirection.value == target)) return
            pagedTurn.waveDirTarget = target
            pagedTurn.waveDirJob?.cancel()
            pagedTurn.waveDirJob = scope.launch {
                if (immediate) {
                    pagedTurn.waveDirection.snapTo(target)
                } else {
                    pagedTurn.waveDirection.animateTo(
                        targetValue = target,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = 550f,
                            visibilityThreshold = 0.01f,
                        ),
                    )
                }
            }
        }
        LaunchedEffect(pagerState, style.paged) {
            if (!style.paged) return@LaunchedEffect
            var prevPos = pagerState.currentPage + pagerState.currentPageOffsetFraction
            snapshotFlow {
                Pair(
                    pagerState.currentPage + pagerState.currentPageOffsetFraction,
                    pagedTurn.isActive,
                )
            }.collect { (pos, programmatic) ->
                val delta = pos - prevPos
                prevPos = pos
                if (!programmatic && abs(delta) > 0.0015f) {
                    val nearBoundary = abs(pos - pos.roundToInt()) < 0.05f
                    setWaveDirection(forward = delta > 0f, immediate = nearBoundary)
                }
            }
        }
        val latestReaderPages by rememberUpdatedState(pages)
        val latestPaged by rememberUpdatedState(style.paged)
        val latestVolumeKey by rememberUpdatedState(style.volumeKeyPaging)
        fun cancelPendingPageTurn() {
            pagedTurn.token++
            pagedTurn.acceptingRetarget = false
            pagedTurn.targetPage = null
            pagedTurn.job?.cancel()
            pagedTurn.job = null
        }
        fun turnPagedBy(delta: Int): Boolean {
            val curPages = latestReaderPages
            if (!latestPaged || curPages.isEmpty() || delta == 0) return false
            val activePending = if (pagedTurn.isActive) pagedTurn.targetPage else null
            val nextPage = computeNextPagedTarget(
                currentPage = pagerState.currentPage,
                targetPage = pagerState.targetPage,
                pendingTargetPage = activePending,
                isScrollInProgress = pagerState.isScrollInProgress,
                pageCount = curPages.size,
                delta = delta,
            ) ?: return false
            setWaveDirection(forward = delta > 0, immediate = !pagerState.isScrollInProgress)
            if (pagedTurn.acceptingRetarget && pagedTurn.job?.isActive == true) {
                pagedTurn.targetPage = nextPage
                return true
            }
            val token = ++pagedTurn.token
            pagedTurn.targetPage = nextPage
            pagedTurn.acceptingRetarget = false
            pagedTurn.job?.cancel()
            pagedTurn.job = scope.launch {
                try {
                    pagerState.scroll(androidx.compose.foundation.MutatePriority.Default) {
                        val scrollScope = this
                        val pagePitchPx = (pagerState.layoutInfo.pageSize + pagerState.layoutInfo.pageSpacing).toFloat()
                        if (pagePitchPx <= 0f) {
                            val goal = pagedTurn.targetPage ?: nextPage
                            with(pagerState) { scrollScope.updateCurrentPage(goal, 0f) }
                            return@scroll
                        }
                        val startPos = pagerState.currentPage + pagerState.currentPageOffsetFraction
                        val anim = Animatable(startPos)
                        pagedTurn.acceptingRetarget = true
                        try {
                            coroutineScope {
                                snapshotFlow { pagedTurn.targetPage }
                                    .collectLatest { goal ->
                                        if (goal == null) return@collectLatest
                                        anim.animateTo(
                                            targetValue = goal.toFloat(),
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = 800f,
                                                visibilityThreshold = 0.002f,
                                            ),
                                        ) {
                                            val actual = pagerState.currentPage + pagerState.currentPageOffsetFraction
                                            val deltaPx = (value - actual) * pagePitchPx
                                            if (abs(deltaPx) > 0.01f) {
                                                scrollBy(deltaPx)
                                            }
                                        }
                                        with(pagerState) { scrollScope.updateCurrentPage(goal, 0f) }
                                        if (pagedTurn.targetPage == goal) {
                                            pagedTurn.acceptingRetarget = false
                                            pagedTurn.targetPage = null
                                            throw PageTurnSettled
                                        }
                                    }
                            }
                        } catch (_: PageTurnSettled) {
                            // Settled cleanly at latest requested target page.
                        }
                    }
                } finally {
                    if (pagedTurn.token == token) {
                        pagedTurn.acceptingRetarget = false
                        pagedTurn.targetPage = null
                        pagedTurn.job = null
                    }
                }
            }
            return true
        }
        val latestTurnPagedBy by rememberUpdatedState(::turnPagedBy)

        // 真正执行跳转：分页跳页 / 滚动跳项（目录、书签、搜索命中、[jump:] 链接共用）。
        jumper.action = { blockIndex ->
            val clamped = blockIndex.coerceIn(0, (blocks.size - 1).coerceAtLeast(0))
            currentBlock = clamped
            if (style.paged) {
                if (pages.isNotEmpty()) {
                    val targetPage = pages.indexOfLast { it.blockIndex <= clamped }.coerceAtLeast(0)
                    cancelPendingPageTurn()
                    pagedTurn.job = scope.launch { pagerState.animateScrollToPage(targetPage) }
                }
            } else if (blocks.isNotEmpty()) {
                scope.launch { listState.animateScrollToItem((clamped + 1).coerceAtMost(blocks.size)) }
            }
        }

        // 采样层重录判据（绘制期求值）：翻页 / 滚动只要动过就补录一帧。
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
        // 结构变化才自增 recordKey：chrome 收放、重新分页（译文 / 排版 / 搜索高亮）、换纸面
        LaunchedEffect(pages, chrome, palette, displayLines, headingTitle, searchActive) { recordTick++ }

        // 断点恢复：进来只做一次
        LaunchedEffect(blocks, pages.size, style.paged) {
            if (blocks.isEmpty() || restored) return@LaunchedEffect
            val entry = session ?: HistoryStore.openNovel(shown).also { session = it }
            val saved = entry.progress
            if (saved != null) {
                val lineIndex = saved.resolve(lines)
                val block = lineIndex?.let { blockOfLine.getOrNull(it) }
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
            val lineIndex = lineIndexOfBlock.getOrNull(block) ?: return
            HistoryStore.saveNovel(entry, NovelProgress.capture(lines, lineIndex, 0, 1))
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
        DisposableEffect(novel.id) {
            NovelReaderSettings.volumeKeyHandler = handler@{ next ->
                if (!latestVolumeKey || !latestPaged) return@handler false
                latestTurnPagedBy(if (next) 1 else -1)
                true
            }
            onDispose { NovelReaderSettings.volumeKeyHandler = null }
        }

        // 搜索：命中列表变化后自动跳到当前进度之后的第一个命中
        LaunchedEffect(searchActive, searchHits) {
            if (!searchActive || searchHits.isEmpty()) return@LaunchedEffect
            val first = searchHits.indexOfFirst { it.blockIndex >= currentBlock }.takeIf { it >= 0 } ?: 0
            searchHitIndex = first
            jumpToBlock(searchHits[first].blockIndex)
        }
        BackHandler(enabled = searchActive) {
            searchActive = false
            searchQuery = ""
        }

        // 顶栏搜索栏展开 / 收起进度（状态提到外面，动画跨 AnimatedVisibility 过渡保留）
        val searchProgress = remember { Animatable(if (searchActive) 1f else 0f) }
        LaunchedEffect(searchActive) {
            searchProgress.animateTo(
                targetValue = if (searchActive) 1f else 0f,
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = 380f,
                    visibilityThreshold = 0.001f,
                ),
            )
        }
        val focusRequester = remember { FocusRequester() }
        val keyboard = LocalSoftwareKeyboardController.current
        LaunchedEffect(searchActive) {
            if (searchActive) {
                delay(90L)
                runCatching { focusRequester.requestFocus() }
            } else {
                keyboard?.hide()
            }
        }

        val seriesEnd: (@Composable () -> Unit)? = seriesRef?.let { ref ->
            {
                SeriesEndCard(
                    seriesTitle = shown.seriesTitle.orEmpty(),
                    next = seriesNext,
                    isLatest = seriesLatest && seriesNext == null,
                    fallbackCoverUrl = shown.coverUrl,
                    fallbackAuthor = shown.userName,
                    palette = palette,
                    onOpenEpisode = { episode -> onOpenEpisode(episode) },
                    onOpenSeries = { onOpenSeries(ref) },
                )
            }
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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(palette.background)
                    .then(
                        if (style.paged) {
                            Modifier.pointerInput(novel.id, isRtlPager) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(
                                        requireUnconsumed = false,
                                        pass = PointerEventPass.Initial,
                                    )
                                    val alreadyConsumed = down.isConsumed
                                    val zone = resolvePagedTapZone(
                                        x = down.position.x,
                                        width = size.width.toFloat(),
                                        isRtl = isRtlPager,
                                    )
                                    val interceptInInitial = !alreadyConsumed &&
                                        zone != PagedTapZone.CENTER &&
                                        latestReaderPages.isNotEmpty() &&
                                        pagedTurn.isActive
                                    if (interceptInInitial) {
                                        down.consume()
                                    }

                                    val downPosition = down.position
                                    val downUptime = down.uptimeMillis
                                    val touchSlop = viewConfiguration.touchSlop
                                    val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                                    var canceled = alreadyConsumed
                                    var completedTap = false

                                    while (true) {
                                        val event = awaitPointerEvent(
                                            pass = if (interceptInInitial) PointerEventPass.Initial else PointerEventPass.Final,
                                        )
                                        val activePointers = event.changes.count { it.pressed }
                                        if (activePointers > 1) {
                                            canceled = true
                                        }
                                        val change = event.changes.firstOrNull { it.id == down.id }
                                        if (change == null) {
                                            if (activePointers == 0) break
                                            continue
                                        }
                                        if ((change.position - downPosition).getDistance() > touchSlop) {
                                            canceled = true
                                        }
                                        if (change.uptimeMillis - downUptime >= longPressTimeout) {
                                            canceled = true
                                        }
                                        if (interceptInInitial && change.pressed && !canceled) {
                                            change.consume()
                                        } else if (!interceptInInitial && change.isConsumed) {
                                            canceled = true
                                        }
                                        if (!change.pressed) {
                                            if (!canceled) {
                                                if (interceptInInitial) {
                                                    change.consume()
                                                }
                                                completedTap = true
                                            }
                                            if (activePointers == 0) break
                                        }
                                    }

                                    if (completedTap) {
                                        if (latestReaderPages.isEmpty()) {
                                            chrome = !chrome
                                        } else {
                                            when (zone) {
                                                PagedTapZone.PREV -> latestTurnPagedBy(-1)
                                                PagedTapZone.NEXT -> latestTurnPagedBy(1)
                                                PagedTapZone.CENTER -> chrome = !chrome
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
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
                    val pageAnim = style.pageAnimation
                    val rtlSign = if (isRtlPager) -1f else 1f
                    val fullPageWidthPx = with(density) { pageMaxWidth.toPx() }.coerceAtLeast(1f)
                    val curlPath = remember { Path() }
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        pageSpacing = 0.dp,
                        beyondViewportPageCount = 1,
                        flingBehavior = PagerDefaults.flingBehavior(
                            state = pagerState,
                            snapPositionalThreshold = 0.32f,
                            snapAnimationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = 650f,
                            ),
                        ),
                    ) { pageIndex ->
                        val page = pages.getOrNull(pageIndex)
                        val pageModifier = when (pageAnim) {
                            ReaderPageAnimation.SLIDE ->
                                Modifier
                                    .fillMaxSize()
                                    .background(palette.background)

                            ReaderPageAnimation.PARAGRAPH_WAVE ->
                                Modifier
                                    .fillMaxSize()

                            ReaderPageAnimation.COVER ->
                                Modifier
                                    .fillMaxSize()
                                    .zIndex(-pageIndex.toFloat())
                                    .graphicsLayer {
                                        val pageOffset = (pageIndex - pagerState.currentPage) - pagerState.currentPageOffsetFraction
                                        translationX = if (pageOffset > 0f) -pageOffset * size.width * rtlSign else 0f
                                    }
                                    .background(palette.background)
                                    .drawWithContent {
                                        drawContent()
                                        val pageOffset = (pageIndex - pagerState.currentPage) - pagerState.currentPageOffsetFraction
                                        if (pageOffset > 0.001f && pageOffset < 1f) {
                                            drawRect(
                                                color = Color.Black.copy(
                                                    alpha = pageOffset * if (palette.dark) 0.28f else 0.10f,
                                                ),
                                            )
                                            val shadowW = 26.dp.toPx()
                                            val shadowStart = computeCoverShadowStartX(
                                                pageOffset = pageOffset,
                                                pageWidthPx = size.width,
                                                shadowWidthPx = shadowW,
                                                isRtl = isRtlPager,
                                            )
                                            val edgeFade = (pageOffset * 6f).coerceIn(0f, 1f) *
                                                ((1f - pageOffset) * 6f).coerceIn(0f, 1f)
                                            val shadowAlpha = (if (palette.dark) 0.55f else 0.24f) * edgeFade
                                            drawRect(
                                                brush = Brush.horizontalGradient(
                                                    colors = if (isRtlPager) {
                                                        listOf(Color.Transparent, Color.Black.copy(alpha = shadowAlpha))
                                                    } else {
                                                        listOf(Color.Black.copy(alpha = shadowAlpha), Color.Transparent)
                                                    },
                                                    startX = shadowStart,
                                                    endX = shadowStart + shadowW,
                                                ),
                                                topLeft = Offset(shadowStart, 0f),
                                                size = Size(shadowW, size.height),
                                            )
                                        }
                                    }

                            ReaderPageAnimation.SIMULATION ->
                                Modifier
                                    .fillMaxSize()
                                    .zIndex(-pageIndex.toFloat())
                                    .graphicsLayer {
                                        val pageOffset = (pageIndex - pagerState.currentPage) - pagerState.currentPageOffsetFraction
                                        translationX = if (pageOffset != 0f && abs(pageOffset) < 1f) {
                                            -pageOffset * size.width * rtlSign
                                        } else {
                                            0f
                                        }
                                    }
                                    .drawWithContent {
                                        val pageOffset = (pageIndex - pagerState.currentPage) - pagerState.currentPageOffsetFraction
                                        if (pageOffset < 0f && pageOffset > -1f) {
                                            val curl = (-pageOffset).coerceIn(0f, 1f)
                                            val wave = sin(curl * PI).toFloat()
                                            val w = size.width
                                            val h = size.height
                                            val foldX = if (isRtlPager) curl * w else (1f - curl) * w
                                            val flapW = (wave * w * 0.28f).coerceAtLeast(0f)
                                            val castShadowW = (flapW * 0.45f + 18.dp.toPx()) * wave
                                            val creaseShadeW = 24.dp.toPx() * wave

                                            if (isRtlPager) {
                                                clipRect(left = foldX, top = 0f, right = w, bottom = h) {
                                                    drawRect(palette.background)
                                                    this@drawWithContent.drawContent()
                                                    if (creaseShadeW > 0.5f) {
                                                        drawRect(
                                                            brush = Brush.horizontalGradient(
                                                                colors = listOf(
                                                                    Color.Black.copy(alpha = if (palette.dark) 0.26f else 0.11f),
                                                                    Color.Transparent,
                                                                ),
                                                                startX = foldX,
                                                                endX = foldX + creaseShadeW,
                                                            ),
                                                            topLeft = Offset(foldX, 0f),
                                                            size = Size(creaseShadeW, h),
                                                        )
                                                    }
                                                }
                                            } else {
                                                clipRect(left = 0f, top = 0f, right = foldX, bottom = h) {
                                                    drawRect(palette.background)
                                                    this@drawWithContent.drawContent()
                                                    if (creaseShadeW > 0.5f) {
                                                        val startX = (foldX - creaseShadeW).coerceAtLeast(0f)
                                                        drawRect(
                                                            brush = Brush.horizontalGradient(
                                                                colors = listOf(
                                                                    Color.Transparent,
                                                                    Color.Black.copy(alpha = if (palette.dark) 0.26f else 0.11f),
                                                                ),
                                                                startX = startX,
                                                                endX = foldX,
                                                            ),
                                                            topLeft = Offset(startX, 0f),
                                                            size = Size(foldX - startX, h),
                                                        )
                                                    }
                                                }
                                            }

                                            // Cast shadow on the revealed underneath page.
                                            if (castShadowW > 0.5f) {
                                                val sStart = if (isRtlPager) foldX - castShadowW else foldX
                                                drawRect(
                                                    brush = Brush.horizontalGradient(
                                                        colors = if (isRtlPager) {
                                                            listOf(
                                                                Color.Transparent,
                                                                Color.Black.copy(alpha = if (palette.dark) 0.62f else 0.32f),
                                                            )
                                                        } else {
                                                            listOf(
                                                                Color.Black.copy(alpha = if (palette.dark) 0.62f else 0.32f),
                                                                Color.Transparent,
                                                            )
                                                        },
                                                        startX = sStart,
                                                        endX = sStart + castShadowW,
                                                    ),
                                                    topLeft = Offset(sStart, 0f),
                                                    size = Size(castShadowW, h),
                                                )
                                            }

                                            // Cylindrical folded paper back flap.
                                            if (flapW > 1f) {
                                                val taper = 6.dp.toPx() * wave
                                                val outerX = if (isRtlPager) foldX + flapW else foldX - flapW
                                                curlPath.reset()
                                                curlPath.moveTo(foldX, 0f)
                                                curlPath.quadraticTo(
                                                    (foldX + outerX) * 0.5f,
                                                    taper,
                                                    outerX,
                                                    taper * 0.6f,
                                                )
                                                curlPath.lineTo(outerX, h - taper * 0.6f)
                                                curlPath.quadraticTo(
                                                    (foldX + outerX) * 0.5f,
                                                    h - taper,
                                                    foldX,
                                                    h,
                                                )
                                                curlPath.close()

                                                val backBase = palette.background
                                                val backShadow = lerpColor(
                                                    backBase,
                                                    Color.Black,
                                                    if (palette.dark) 0.42f else 0.16f,
                                                )
                                                val backCrest = lerpColor(
                                                    backBase,
                                                    Color.White,
                                                    if (palette.dark) 0.10f else 0.45f,
                                                )
                                                val backEdge = lerpColor(
                                                    backBase,
                                                    Color.Black,
                                                    if (palette.dark) 0.28f else 0.10f,
                                                )
                                                drawPath(
                                                    path = curlPath,
                                                    brush = Brush.horizontalGradient(
                                                        colorStops = if (isRtlPager) {
                                                            arrayOf(
                                                                0f to backShadow,
                                                                0.32f to backCrest,
                                                                0.75f to backBase,
                                                                1f to backEdge,
                                                            )
                                                        } else {
                                                            arrayOf(
                                                                0f to backEdge,
                                                                0.25f to backBase,
                                                                0.68f to backCrest,
                                                                1f to backShadow,
                                                            )
                                                        },
                                                        startX = minOf(foldX, outerX),
                                                        endX = maxOf(foldX, outerX),
                                                    ),
                                                )
                                                val innerLipW = 10.dp.toPx() * wave
                                                val lipStart = if (isRtlPager) outerX else outerX - innerLipW
                                                drawRect(
                                                    brush = Brush.horizontalGradient(
                                                        colors = if (isRtlPager) {
                                                            listOf(
                                                                Color.Black.copy(alpha = if (palette.dark) 0.34f else 0.14f),
                                                                Color.Transparent,
                                                            )
                                                        } else {
                                                            listOf(
                                                                Color.Transparent,
                                                                Color.Black.copy(alpha = if (palette.dark) 0.34f else 0.14f),
                                                            )
                                                        },
                                                        startX = lipStart,
                                                        endX = lipStart + innerLipW,
                                                    ),
                                                    topLeft = Offset(lipStart, 0f),
                                                    size = Size(innerLipW, h),
                                                )
                                            }
                                        } else {
                                            drawRect(palette.background)
                                            this@drawWithContent.drawContent()
                                        }
                                    }
                        }
                        Box(
                            modifier = pageModifier.padding(
                                start = horizontalPad,
                                end = horizontalPad,
                                top = topInset + verticalPad,
                                bottom = bottomInset + verticalPad,
                            ),
                        ) {
                            if (page != null) {
                                ReaderPageBody(
                                    page = page,
                                    bodyStyle = bodyStyle,
                                    pairedBodyStyle = pairedBodyStyle,
                                    sourceStyle = sourceStyle,
                                    chapterStyle = chapterStyle,
                                    sourceChapterStyle = sourceChapterStyle,
                                    headingStyle = headingStyle,
                                    palette = palette,
                                    paragraphSpacing = style.paragraphSpacing.dp,
                                    pageIndex = pageIndex,
                                    pagerState = pagerState,
                                    pageAnimation = pageAnim,
                                    waveDirection = { pagedTurn.waveDirection.value },
                                    fullPageWidthPx = fullPageWidthPx,
                                    isRtl = isRtlPager,
                                    highlightQuery = activeHighlightQuery,
                                    highlightColor = if (activeHighlightQuery.isNotBlank()) ReaderSearchHighlight else Color.Unspecified,
                                    imageBounds = imageBounds,
                                    onOpenImage = ::openImage,
                                    onImageLoaded = { recordTick++ },
                                    seriesEnd = seriesEnd,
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
                                headingTitle.originalSubtitle?.let { original ->
                                    NexioText(
                                        text = original,
                                        style = baseHeadingStyle.copy(
                                            fontSize = (layoutStyle.fontSize + 1).sp,
                                            fontWeight = FontWeight.Medium,
                                            lineHeight = ((layoutStyle.fontSize + 1) * 1.4f).sp,
                                        ),
                                        color = palette.subtle,
                                        modifier = Modifier
                                            .padding(bottom = 8.dp)
                                            .readerOriginalRule(palette.subtle),
                                    )
                                }
                                NexioText(text = headingTitle.primary, style = headingStyle, color = palette.ink)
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
                                    .then(
                                        if (block is NovelBlock.Image) {
                                            Modifier
                                        } else {
                                            Modifier.clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                            ) { chrome = !chrome }
                                        },
                                    ),
                            ) {
                                when (block) {
                                    is NovelBlock.Chapter -> {
                                        val display = displayLines.getOrNull(lineIndexOfBlock.getOrNull(blockIndex) ?: -1)
                                        if (display?.paired == true) {
                                            Column(
                                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                                                verticalArrangement = Arrangement.spacedBy(BilingualPairGap),
                                            ) {
                                                NexioText(
                                                    text = display.source,
                                                    style = sourceChapterStyle,
                                                    modifier = Modifier.readerOriginalRule(palette.subtle),
                                                )
                                                NexioText(
                                                    text = display.text,
                                                    style = chapterStyle,
                                                    color = palette.ink,
                                                    modifier = Modifier.absolutePadding(left = OriginalRuleInset),
                                                )
                                            }
                                        } else {
                                            NexioText(
                                                text = display?.text ?: block.title,
                                                style = chapterStyle,
                                                color = palette.ink,
                                                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                                            )
                                        }
                                    }
                                    is NovelBlock.Image -> {
                                        val url = imageUrlFor(block)
                                        if (url != null) {
                                            val ratio = imageRatioFor(block).takeIf { it.isFinite() && it > 0f }
                                                ?.coerceIn(0.35f, 4f) ?: 1.4f
                                            AsyncImage(
                                                model = url,
                                                contentDescription = t("插图"),
                                                contentScale = ContentScale.Fit,
                                                onSuccess = { recordTick++ },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 6.dp)
                                                    .aspectRatio(ratio)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { openImage(block.imageId) }
                                                    .onGloballyPositioned {
                                                        imageBounds[block.imageId] = it.boundsInRoot()
                                                    },
                                            )
                                        } else {
                                            NexioText(
                                                text = block.pixivIllustId?.let { "· 插图 PID $it ·" } ?: "· 插图 ·",
                                                style = NexioTheme.textStyles.footnote1,
                                                color = palette.subtle,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
                                            )
                                        }
                                    }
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
                                        val display = displayLines.getOrNull(lineIndexOfBlock[blockIndex])
                                        if (display?.paired == true) {
                                            val indent = pairedIndentPrefix(block, layoutStyle, authorIndent)
                                            val sourceRendered = remember(
                                                block,
                                                display.source,
                                                indent,
                                                layoutStyle,
                                                baseSourceStyle,
                                                activeHighlightQuery,
                                            ) {
                                                buildReaderParagraph(
                                                    paragraph = block,
                                                    overrideText = display.source,
                                                    indentPrefix = indent,
                                                    fontSizeSp = sourceFontSize,
                                                    baseWeight = layoutStyle.weight,
                                                    bodyStyle = baseSourceStyle,
                                                    linkColor = ReaderLinkColor,
                                                    showRuby = layoutStyle.showRuby,
                                                    density = density,
                                                    measurer = measurer,
                                                    onJumpPage = { page ->
                                                        NovelBlocks.blockIndexForSectionPage(blocks, page)?.let { jumpToBlock(it) }
                                                    },
                                                    onJumpUri = ::openUri,
                                                    highlightQuery = activeHighlightQuery,
                                                    highlightColor = ReaderSearchHighlight,
                                                )
                                            }
                                            val translatedRendered = remember(
                                                block,
                                                display.text,
                                                indent,
                                                layoutStyle,
                                                basePairedBodyStyle,
                                                activeHighlightQuery,
                                            ) {
                                                buildReaderParagraph(
                                                    paragraph = block,
                                                    overrideText = display.text,
                                                    indentPrefix = indent,
                                                    fontSizeSp = layoutStyle.fontSize,
                                                    baseWeight = layoutStyle.weight,
                                                    bodyStyle = basePairedBodyStyle,
                                                    linkColor = ReaderLinkColor,
                                                    showRuby = false,
                                                    density = density,
                                                    measurer = measurer,
                                                    onJumpPage = { page ->
                                                        NovelBlocks.blockIndexForSectionPage(blocks, page)?.let { jumpToBlock(it) }
                                                    },
                                                    onJumpUri = ::openUri,
                                                    highlightQuery = activeHighlightQuery,
                                                    highlightColor = ReaderSearchHighlight,
                                                )
                                            }
                                            Column(verticalArrangement = Arrangement.spacedBy(BilingualPairGap)) {
                                                CompositionLocalProvider(LocalReaderInk provides palette.subtle) {
                                                    BasicText(
                                                        text = sourceRendered.text,
                                                        inlineContent = sourceRendered.inline,
                                                        style = sourceStyle,
                                                        modifier = Modifier.readerOriginalRule(palette.subtle),
                                                    )
                                                }
                                                CompositionLocalProvider(LocalReaderInk provides palette.ink) {
                                                    BasicText(
                                                        text = translatedRendered.text,
                                                        inlineContent = translatedRendered.inline,
                                                        style = pairedBodyStyle,
                                                        modifier = Modifier.absolutePadding(left = OriginalRuleInset),
                                                    )
                                                }
                                            }
                                        } else {
                                            val displayed = display?.text ?: block.text
                                            val indent = if (displayed == block.text) {
                                                NovelBlocks.resolveIndentPrefix(block, layoutStyle.indent, authorIndent)
                                            } else if (block.first && layoutStyle.indent && !authorIndent) {
                                                "\u3000\u3000"
                                            } else {
                                                ""
                                            }
                                            val rendered = remember(
                                                block,
                                                displayed,
                                                indent,
                                                layoutStyle,
                                                baseBodyStyle,
                                                activeHighlightQuery,
                                            ) {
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
                                                    highlightQuery = activeHighlightQuery,
                                                    highlightColor = ReaderSearchHighlight,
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
                        if (seriesEnd != null) {
                            item(key = "series-end") { seriesEnd() }
                        }
                    }
                }
            }
        }

        // ── 顶部 chrome（采样层外，NexioUI 玻璃圆钮） ────────
        AnimatedVisibility(
            visible = chrome || searchActive,
            enter = fadeIn(tween(160)) + slideInVertically(tween(220)) { -it / 2 },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(200)) { -it / 2 },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            val p = searchProgress.value.coerceIn(0f, 1f)
            val showSearchUi = searchActive || p > 0.01f
            val showTitleUi = !searchActive || p < 0.99f
            val slideDir = if (isRtlPager) -1f else 1f
            val slidePx = with(density) { 12.dp.toPx() } * slideDir
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(
                    onClick = {
                        if (searchActive) {
                            searchActive = false
                            searchQuery = ""
                        } else {
                            onBack()
                        }
                    },
                    backdrop = contentBackdrop,
                    contentDescription = if (searchActive) t("关闭搜索") else t("返回"),
                    performHapticFeedback = false,
                    buttonHeight = 40.dp,
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (showTitleUi) {
                            Icon(
                                imageVector = NexioIcons.ChevronBackward,
                                contentDescription = null,
                                tint = palette.ink,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        alpha = (1f - p * 1.8f).coerceIn(0f, 1f)
                                        rotationZ = -90f * p * slideDir
                                        val s = 1f - 0.28f * p
                                        scaleX = s
                                        scaleY = s
                                    },
                            )
                        }
                        if (showSearchUi) {
                            Icon(
                                imageVector = NexioIcons.Basic.Close,
                                contentDescription = null,
                                tint = palette.ink,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        alpha = ((p - 0.25f) / 0.75f).coerceIn(0f, 1f)
                                        rotationZ = 90f * (1f - p) * slideDir
                                        val s = 0.72f + 0.28f * p
                                        scaleX = s
                                        scaleY = s
                                    },
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(50))
                        .background(palette.chrome.copy(alpha = 0.86f))
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (showTitleUi) {
                        NexioText(
                            text = shown.title,
                            fontSize = 14.sp,
                            color = palette.ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.graphicsLayer {
                                alpha = (1f - p * 2.2f).coerceIn(0f, 1f)
                                translationX = -p * slidePx
                                val s = 1f - 0.05f * p
                                scaleX = s
                                scaleY = s
                            },
                        )
                    }
                    if (showSearchUi) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    alpha = ((p - 0.2f) / 0.8f).coerceIn(0f, 1f)
                                    translationX = (1f - p) * slidePx
                                    val s = 0.96f + 0.04f * p
                                    scaleX = s
                                    scaleY = s
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = NexioIcons.Basic.Search,
                                contentDescription = null,
                                tint = palette.subtle.copy(alpha = 0.7f),
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (searchQuery.isEmpty()) {
                                    NexioText(
                                        text = t("搜索全文…"),
                                        fontSize = 14.sp,
                                        color = palette.subtle,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = {
                                        searchQuery = it
                                        searchHitIndex = 0
                                    },
                                    enabled = searchActive,
                                    singleLine = true,
                                    textStyle = TextStyle(color = palette.ink, fontSize = 14.sp),
                                    cursorBrush = SolidColor(NexioTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(focusRequester),
                                )
                            }
                            if (searchQuery.isNotBlank()) {
                                Spacer(Modifier.width(6.dp))
                                NexioText(
                                    text = if (searchHits.isNotEmpty()) {
                                        "${searchHitIndex + 1}/${searchHits.size}"
                                    } else {
                                        t("无结果")
                                    },
                                    fontSize = 12.sp,
                                    color = palette.subtle,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                IconButton(
                    onClick = {
                        if (searchActive) {
                            if (searchHits.isNotEmpty()) {
                                val nextIdx = (searchHitIndex + 1) % searchHits.size
                                searchHitIndex = nextIdx
                                jumpToBlock(searchHits[nextIdx].blockIndex)
                            }
                        } else {
                            showMore = true
                        }
                    },
                    backdrop = contentBackdrop,
                    contentDescription = if (searchActive) t("下一处") else t("更多"),
                    performHapticFeedback = false,
                    buttonHeight = 40.dp,
                    enabled = !searchActive || searchHits.isNotEmpty(),
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (showTitleUi) {
                            Icon(
                                imageVector = NexioIcons.More,
                                contentDescription = null,
                                tint = palette.ink,
                                modifier = Modifier
                                    .size(21.dp)
                                    .graphicsLayer {
                                        alpha = if (searchActive) (1f - p * 1.8f).coerceIn(0f, 1f) else 1f
                                        rotationZ = 90f * p * slideDir
                                        val s = 1f - 0.28f * p
                                        scaleX = s
                                        scaleY = s
                                    },
                            )
                        }
                        if (showSearchUi) {
                            Icon(
                                imageVector = NexioIcons.ChevronForward,
                                contentDescription = null,
                                tint = palette.ink.copy(alpha = if (searchHits.isEmpty()) 0.35f else 1f),
                                modifier = Modifier
                                    .size(21.dp)
                                    .graphicsLayer {
                                        alpha = ((p - 0.25f) / 0.75f).coerceIn(0f, 1f)
                                        rotationZ = -90f * (1f - p) * slideDir
                                        val s = 0.72f + 0.28f * p
                                        scaleX = s
                                        scaleY = s
                                    },
                            )
                        }
                    }
                }
            }
        }

        // ── 底部 chrome：百分比 + 滑条 + 工具圆钮 ──────────
        AnimatedVisibility(
            visible = chrome,
            enter = fadeIn(tween(160)) + slideInVertically(tween(220)) { it / 2 },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(200)) { it / 2 },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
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
                                latestTurnPagedBy(-1)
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
                                    cancelPendingPageTurn()
                                    pagedTurn.job = scope.launch { pagerState.animateScrollToPage(page) }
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
                                latestTurnPagedBy(1)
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
                    ReaderToolGlass(NexioIcons.Notes, t("书签"), false, contentBackdrop, compact = compact) { showBookmarks = true }
                    val liked = NovelFavorites.contains(shown.id)
                    ReaderToolGlass(
                        icon = if (liked) NexioIcons.FavoritesFill else NexioIcons.Favorites,
                        label = if (liked) t("已喜欢") else t("喜欢"),
                        active = liked,
                        backdrop = contentBackdrop,
                        compact = compact,
                    ) {
                        val nowLiked = NovelFavorites.toggle(shown)
                        toast(if (nowLiked) t("已喜欢") else t("已取消喜欢"))
                    }
                    ReaderToolGlass(
                        icon = NexioIcons.Translate,
                        label = t("翻译"),
                        active = translating || showingTranslation,
                        backdrop = contentBackdrop,
                        compact = compact,
                    ) {
                        when {
                            translating -> {
                                translateJob?.cancel()
                                toast(t("已取消翻译"))
                            }
                            hasTranslation -> {
                                selectTranslationMode(
                                    when (translationMode) {
                                        NovelTranslationMode.OFF -> NovelTranslationMode.TRANSLATED
                                        NovelTranslationMode.TRANSLATED -> NovelTranslationMode.BILINGUAL
                                        NovelTranslationMode.BILINGUAL -> NovelTranslationMode.OFF
                                    },
                                )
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

        // 附图查看：一镜到底（从正文里的图位置放大到全屏，返回时缩回对应的图）
        val activeViewer = viewerRequest
        if (activeViewer != null) {
            NovelImageViewerOverlay(
                request = activeViewer,
                backdrop = contentBackdrop,
                imageBounds = imageBounds,
                onDismiss = { viewerRequest = null },
            )
        }
    }

    val bookmarks = remember(novel.id, bookmarkVersion) { NovelBookmarks.list(novel.id) }

    fun addBookmark() {
        val block = currentBlock.coerceIn(0, (blocks.size - 1).coerceAtLeast(0))
        val lineIndex = lineIndexOfBlock.getOrNull(block) ?: 0
        val excerpt = displayLines.getOrNull(lineIndex)?.text?.take(48).orEmpty()
        val chapterTitle = chapters.lastOrNull { it.blockIndex <= block }?.title.orEmpty()
        NovelBookmarks.add(
            ReaderBookmark(
                id = UUID.randomUUID().toString(),
                novelId = novel.id,
                blockIndex = block,
                paragraphIndex = lineIndex,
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
            currentExcerpt = lineIndexOfBlock.getOrNull(currentBlock)
                ?.let { displayLines.getOrNull(it)?.text }.orEmpty(),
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
            hasTranslation = hasTranslation,
            translationMode = translationMode,
            onDismiss = { showMore = false },
            onSearch = {
                showMore = false
                searchActive = true
                searchQuery = ""
                searchHitIndex = 0
                chrome = true
            },
            onTranslate = {
                showMore = false
                if (translating) translateJob?.cancel() else translate()
            },
            onSelectTranslationMode = { mode ->
                showMore = false
                selectTranslationMode(mode)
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
                    val subDir = if (com.nexio.pixiv.data.AppSettings.saveByType) "小说" else ""
                    val result = withContext(Dispatchers.IO) {
                        NovelSaver.saveText(
                            context = context,
                            fileName = "pixiv_novel_${shown.id}.txt",
                            text = text,
                            subDir = subDir,
                        )
                    }
                    val driveQueued = result.isSuccess && com.nexio.pixiv.data.AppSettings.driveAutoUpload &&
                        com.nexio.pixiv.data.GoogleAuth.isConnected &&
                        result.getOrNull()?.let { uri ->
                            com.nexio.pixiv.data.DownloadQueue.enqueueDriveOnly(
                                uri.toString(),
                                "pixiv_novel_${shown.id}.txt",
                                subDir,
                            ) > 0
                        } == true
                    toast(
                        if (result.isSuccess) {
                            t("已保存到 Download/NexioPixiv") +
                                if (driveQueued) " · ${t("已排队上传谷歌云盘喵")}" else ""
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
private fun NovelImageViewerOverlay(
    request: NovelViewerRequest,
    backdrop: GlassBackdrop,
    imageBounds: Map<String, Rect>,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val pages = request.pages
    val startIndex = request.startIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = startIndex, pageCount = { pages.size.coerceAtLeast(1) })
    val progress = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    var currentIndex by remember { mutableIntStateOf(startIndex) }
    var exitAnchor by remember { mutableStateOf(request.anchor) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, spring(dampingRatio = 0.86f, stiffness = 420f, visibilityThreshold = 0.001f))
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { currentIndex = it }
    }
    fun close() {
        if (closing) return
        closing = true
        exitAnchor = pages.getOrNull(currentIndex)?.let { imageBounds[it.imageId] } ?: request.anchor
        scope.launch {
            progress.animateTo(0f, tween(220))
            onDismiss()
        }
    }
    BackHandler(enabled = !closing) { close() }
    val p = progress.value.coerceIn(0f, 1f)
    val activeAnchor = (if (closing) exitAnchor else request.anchor)
        ?.takeIf { it.width > 1f && it.height > 1f && it.left.isFinite() && it.top.isFinite() }
    BoxWithConstraints(modifier = Modifier.fillMaxSize().zIndex(10f)) {
        val screenW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val screenH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val targetScaleX = if (activeAnchor != null) lerpFloat(activeAnchor.width / screenW, 1f, p) else 1f
        val targetScaleY = if (activeAnchor != null) lerpFloat(activeAnchor.height / screenH, 1f, p) else 1f
        val targetTransX = if (activeAnchor != null) (activeAnchor.center.x - screenW / 2f) * (1f - p) else 0f
        val targetTransY = if (activeAnchor != null) (activeAnchor.center.y - screenH / 2f) * (1f - p) else 0f
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.96f * p)))
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = targetScaleX
                    scaleY = targetScaleY
                    translationX = targetTransX
                    translationY = targetTransY
                    transformOrigin = TransformOrigin.Center
                    clip = activeAnchor != null && p < 0.999f
                    shape = RoundedCornerShape((10f * (1f - p)).coerceAtLeast(0f).dp)
                    alpha = if (activeAnchor != null) 1f else p
                },
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = p > 0.995f && !closing,
            ) { index ->
                val page = pages.getOrNull(index) ?: return@HorizontalPager
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(page.imageId) { detectTapGestures { close() } },
                    contentAlignment = Alignment.Center,
                ) {
                    // 先用正文里已经缓存的小图顶住，再叠加载原图（大图加载不黑屏）。
                    AsyncImage(
                        model = page.displayUrl,
                        contentDescription = t("插图"),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (page.originalUrl.isNotBlank() && page.originalUrl != page.displayUrl) {
                        AsyncImage(
                            model = page.originalUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .graphicsLayer { alpha = p },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = { close() },
                backdrop = backdrop,
                icon = NexioIcons.Basic.Close,
                contentDescription = t("关闭"),
                performHapticFeedback = false,
                iconSize = 22.dp,
                buttonHeight = 40.dp,
            )
            Spacer(Modifier.weight(1f))
            NexioText(
                text = "${currentIndex + 1} / ${pages.size.coerceAtLeast(1)}",
                fontSize = 13.sp,
                color = Color.White,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction.coerceIn(0f, 1f)

@Composable
private fun ReaderPageBody(
    page: ReaderPage,
    bodyStyle: TextStyle,
    pairedBodyStyle: TextStyle,
    sourceStyle: TextStyle,
    chapterStyle: TextStyle,
    sourceChapterStyle: TextStyle,
    headingStyle: TextStyle,
    palette: ReaderPalette,
    paragraphSpacing: androidx.compose.ui.unit.Dp,
    pageIndex: Int = 0,
    pagerState: PagerState? = null,
    pageAnimation: ReaderPageAnimation = ReaderPageAnimation.SLIDE,
    waveDirection: () -> Float = { 1f },
    fullPageWidthPx: Float = 0f,
    isRtl: Boolean = false,
    highlightQuery: String = "",
    highlightColor: Color = Color.Unspecified,
    imageBounds: MutableMap<String, Rect>? = null,
    onOpenImage: ((String) -> Unit)? = null,
    onImageLoaded: () -> Unit = {},
    seriesEnd: (@Composable () -> Unit)? = null,
) {
    val sliceHeights = remember(page) {
        page.slices.map { slice ->
            when (slice) {
                is ReaderSlice.Heading -> slice.heightPx
                is ReaderSlice.Chapter -> slice.heightPx
                is ReaderSlice.Paragraph -> slice.heightPx
                is ReaderSlice.Notice -> slice.heightPx
                is ReaderSlice.Image -> slice.heightPx
                is ReaderSlice.SeriesEnd -> slice.heightPx
            }
        }
    }
    val sliceFractions = remember(sliceHeights) {
        val total = sliceHeights.sum().coerceAtLeast(1)
        var acc = 0
        sliceHeights.map { h ->
            val frac = acc.toFloat() / total
            acc += h
            frac
        }
    }
    Column {
        page.slices.forEachIndexed { position, slice ->
            if (position > 0) {
                val previous = page.slices.getOrNull(position - 1)
                val gap = if (slice.isPairedAfter(previous)) BilingualPairGap else paragraphSpacing
                Spacer(Modifier.height(gap))
            }
            val waveModifier = if (pageAnimation == ReaderPageAnimation.PARAGRAPH_WAVE && pagerState != null) {
                val yFraction = sliceFractions.getOrElse(position) { 0f }
                Modifier.graphicsLayer {
                    val pageOffset = (pageIndex - pagerState.currentPage) - pagerState.currentPageOffsetFraction
                    translationX = computeParagraphWaveExtraOffsetPx(
                        pageOffset = pageOffset,
                        sliceFraction = yFraction,
                        pageWidthPx = fullPageWidthPx,
                        waveDirection = waveDirection(),
                        isRtl = isRtl,
                    )
                }
            } else {
                Modifier
            }
            Box(waveModifier) {
                when (slice) {
                    is ReaderSlice.Heading -> Column(modifier = Modifier.padding(bottom = 4.dp)) {
                        slice.originalTitle?.let { original ->
                            NexioText(
                                text = original,
                                style = sourceChapterStyle,
                                modifier = Modifier
                                    .padding(bottom = 8.dp)
                                    .readerOriginalRule(palette.subtle),
                            )
                        }
                        NexioText(text = slice.title, style = headingStyle, color = palette.ink)
                        NexioText(
                            text = slice.author,
                            style = NexioTheme.textStyles.footnote1,
                            color = palette.subtle,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                    is ReaderSlice.Chapter -> {
                        val style = when {
                            slice.original -> sourceChapterStyle
                            slice.paired -> chapterStyle
                            else -> chapterStyle
                        }
                        val inset = when {
                            slice.original -> Modifier.readerOriginalRule(palette.subtle)
                            slice.paired -> Modifier.absolutePadding(left = OriginalRuleInset)
                            else -> Modifier
                        }
                        if (highlightQuery.isNotBlank() && highlightColor != Color.Unspecified) {
                            val highlighted = remember(slice.title, highlightQuery, highlightColor) {
                                applyReaderHighlight(AnnotatedString(slice.title), highlightQuery, highlightColor)
                            }
                            BasicText(text = highlighted, style = style, modifier = inset)
                        } else {
                            NexioText(
                                text = slice.title,
                                style = style,
                                color = if (slice.original) palette.subtle else palette.ink,
                                modifier = inset,
                            )
                        }
                    }
                    is ReaderSlice.Paragraph -> {
                        val style = when {
                            slice.original -> sourceStyle
                            slice.paired -> pairedBodyStyle
                            else -> bodyStyle
                        }
                        val inset = when {
                            slice.original -> Modifier.readerOriginalRule(palette.subtle)
                            slice.paired -> Modifier.absolutePadding(left = OriginalRuleInset)
                            else -> Modifier
                        }
                        CompositionLocalProvider(
                            LocalReaderInk provides if (slice.original) palette.subtle else palette.ink,
                        ) {
                            BasicText(
                                text = slice.text,
                                inlineContent = slice.inline,
                                style = style,
                                modifier = inset,
                            )
                        }
                    }
                    is ReaderSlice.Notice -> NexioText(
                        text = slice.text,
                        style = NexioTheme.textStyles.footnote1,
                        color = palette.subtle,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    )
                    is ReaderSlice.Image -> {
                        val heightDp = with(LocalDensity.current) { slice.heightPx.toDp() }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(heightDp)
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onOpenImage?.invoke(slice.imageId) }
                                .onGloballyPositioned {
                                    imageBounds?.put(slice.imageId, it.boundsInRoot())
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            AsyncImage(
                                model = slice.url,
                                contentDescription = t("插图"),
                                contentScale = ContentScale.Fit,
                                onSuccess = { onImageLoaded() },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    is ReaderSlice.SeriesEnd -> seriesEnd?.invoke()
                }
            }
        }
    }
}

@Composable
private fun SeriesEndCard(
    seriesTitle: String,
    next: SeriesNextInfo?,
    isLatest: Boolean,
    fallbackCoverUrl: String,
    fallbackAuthor: String,
    palette: ReaderPalette,
    onOpenEpisode: (Novel) -> Unit,
    onOpenSeries: () -> Unit,
) {
    val accent = NexioTheme.colorScheme.primary
    val cardShape = RoundedCornerShape(20.dp)
    val coverShape = RoundedCornerShape(12.dp)
    val surface = if (palette.dark) Color.White.copy(alpha = 0.06f) else palette.ink.copy(alpha = 0.04f)
    val borderColor = palette.ink.copy(alpha = if (palette.dark) 0.12f else 0.08f)

    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.weight(1f).height(0.8.dp).background(palette.subtle.copy(alpha = 0.25f)))
            NexioText(text = "◆", fontSize = 10.sp, color = palette.subtle.copy(alpha = 0.45f))
            Box(Modifier.weight(1f).height(0.8.dp).background(palette.subtle.copy(alpha = 0.25f)))
        }

        if (next != null) {
            val episode = next.novel
            val coverUrl = episode.coverUrl.ifBlank { fallbackCoverUrl }
            val author = episode.userName.ifBlank { fallbackAuthor }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(surface)
                    .border(0.8.dp, borderColor, cardShape)
                    .clickable { onOpenEpisode(episode) },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .width(68.dp)
                            .height(94.dp)
                            .clip(coverShape)
                            .background(palette.ink.copy(alpha = 0.06f))
                            .border(0.6.dp, borderColor, coverShape),
                    ) {
                        if (coverUrl.isNotBlank()) {
                            AsyncImage(
                                model = coverUrl,
                                contentDescription = episode.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(accent.copy(alpha = 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                NexioText(
                                    text = t("下一话"),
                                    fontSize = 11.sp,
                                    color = accent,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                            next.order?.let { order ->
                                NexioText(
                                    text = t("第") + " $order " + t("话"),
                                    fontSize = 11.sp,
                                    color = palette.subtle,
                                    maxLines = 1,
                                )
                            }
                        }
                        NexioText(
                            text = episode.title.ifBlank { "#${episode.id}" },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (seriesTitle.isNotBlank()) {
                            NexioText(
                                text = seriesTitle,
                                fontSize = 12.sp,
                                color = palette.subtle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            NexioText(
                                text = author,
                                fontSize = 12.sp,
                                color = palette.subtle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            NexioText(
                                text = t("继续阅读") + " ›",
                                fontSize = 12.sp,
                                color = accent,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        } else if (isLatest) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(cardShape)
                    .background(surface)
                    .border(0.8.dp, borderColor, cardShape)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(accent.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        NexioText(
                            text = t("本话为系列最新"),
                            fontSize = 11.sp,
                            color = accent,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
                if (seriesTitle.isNotBlank()) {
                    NexioText(
                        text = seriesTitle,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.ink,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                NexioText(
                    text = fallbackAuthor,
                    fontSize = 12.sp,
                    color = palette.subtle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(10.dp))
        }

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable { onOpenSeries() }
                .padding(horizontal = 14.dp, vertical = 6.dp),
        ) {
            NexioText(text = t("查看系列全部话数"), fontSize = 12.sp, color = palette.subtle)
        }
    }
}

// ── 翻页手势 / 动画的纯计算函数（可 JVM 单测） ─────────────────

internal enum class PagedTapZone {
    PREV,
    CENTER,
    NEXT,
}

internal fun resolvePagedTapZone(x: Float, width: Float, isRtl: Boolean): PagedTapZone {
    if (width <= 0f) return PagedTapZone.CENTER
    val fraction = x / width
    return when {
        fraction < 1f / 3f -> if (isRtl) PagedTapZone.NEXT else PagedTapZone.PREV
        fraction > 2f / 3f -> if (isRtl) PagedTapZone.PREV else PagedTapZone.NEXT
        else -> PagedTapZone.CENTER
    }
}

/**
 * 连续点击左右边缘时累积目标页：动画途中再次点击会以「上一次的目标页」为基准，
 * 而不是回到当前还在滑动中的页面，连点 3 下就翻 3 页。
 */
internal fun computeNextPagedTarget(
    currentPage: Int,
    targetPage: Int,
    pendingTargetPage: Int?,
    isScrollInProgress: Boolean,
    pageCount: Int,
    delta: Int,
): Int? {
    if (pageCount <= 1 || delta == 0) return null
    val lastIndex = pageCount - 1
    val basePage = when {
        pendingTargetPage != null -> pendingTargetPage.coerceIn(0, lastIndex)
        isScrollInProgress -> targetPage.coerceIn(0, lastIndex)
        else -> currentPage.coerceIn(0, lastIndex)
    }
    val nextPage = (basePage + delta).coerceIn(0, lastIndex)
    return if (nextPage == basePage) null else nextPage
}

/**
 * 「段落接续」翻页动画里，位于页面纵向 [sliceFraction] 的切片在翻页时的额外水平位移。
 * 从拖动第一像素就响应（无死区），上半部分领先、下半部分跟随，相邻页在每个高度仍保持一页宽。
 */
internal fun computeParagraphWaveExtraOffsetPx(
    pageOffset: Float,
    sliceFraction: Float,
    pageWidthPx: Float,
    waveDirection: Float,
    isRtl: Boolean,
    amplitude: Float = 0.26f,
): Float {
    if (pageWidthPx <= 0f || pageOffset == 0f || abs(pageOffset) >= 1f) return 0f
    val y = sliceFraction.coerceIn(0f, 1f)
    val dir = waveDirection.coerceIn(-1f, 1f)
    if (abs(dir) < 0.001f) return 0f
    val u = if (pageOffset < 0f) -pageOffset else 1f - pageOffset
    val rtlSign = if (isRtl) -1f else 1f
    val wave = sin(u * PI).toFloat()
    return -dir * amplitude * (0.5f - y) * wave * pageWidthPx * rtlSign
}

/** 「覆盖」翻页动画里，底层页上阴影的起始 x 坐标（紧贴上层页滑走后的边缘）。 */
internal fun computeCoverShadowStartX(
    pageOffset: Float,
    pageWidthPx: Float,
    shadowWidthPx: Float,
    isRtl: Boolean,
): Float {
    val edgeX = if (isRtl) (1f - pageOffset) * pageWidthPx else pageOffset * pageWidthPx
    return if (isRtl) edgeX - shadowWidthPx else edgeX
}
