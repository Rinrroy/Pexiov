package com.nexio.pixiv.ui.screens

import android.content.ClipData
import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.More
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.navstack.LocalContentFrozen
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textbutton.TextButton
import com.haooz.nexioui.textbutton.TextButtonDefaults
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topbarmaterial.TopBarMaterialState
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBorder
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.ExternalOpen
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.MuteEntry
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.NovelFavorites
import com.nexio.pixiv.data.NovelSaver
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.ui.NovelViewModel
import com.nexio.pixiv.ui.Page
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.components.AuthorRow
import com.nexio.pixiv.ui.components.CommentDialogs
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NovelCard
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.ScrollablePageState
import com.nexio.pixiv.ui.components.TagActionSheet
import com.nexio.pixiv.ui.components.TagFlow
import com.nexio.pixiv.ui.components.TranslatePill
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import com.nexio.pixiv.ui.components.formatCount
import com.nexio.pixiv.ui.components.quietClick
import com.nexio.pixiv.ui.components.rememberCommentComposerState
import com.nexio.pixiv.ui.components.rememberInlineComments
import com.nexio.pixiv.ui.components.rememberTranslatedText
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.ui.components.smoothScrollToTop
import com.nexio.pixiv.ui.components.topBarClickToTop
import com.nexio.pixiv.ui.morph.LocalNovelCoverClick
import com.nexio.pixiv.ui.morph.LocalNovelCoverMotion
import com.nexio.pixiv.ui.morph.LocalRelatedNovelSessions
import com.nexio.pixiv.ui.morph.NovelCoverSource
import com.nexio.pixiv.ui.morph.NovelHeroRadius
import com.nexio.pixiv.ui.morph.RelatedNovelRadius
import com.nexio.pixiv.ui.morph.novelCoverTarget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 小说详情页：版式对齐插画 / 漫画详情页 [DetailScreen]。
 *
 * 结构：沉浸式封面主视觉（模糊封面铺底 + 居中书封）→ 白色 / #242424 顶部分区里的
 * 标题（点开简介与标签）/ 统计 / PID 行 → 作者行 + 作者的其他小说 → 系列卡 → 评论区。
 * 顶栏滚过主视觉后过渡为顶部渐变模糊 + 玻璃圆钮，底部操作栏沿用玻璃圆钮 + 主按钮。
 *
 * 不在详情页里铺原文，正文只在阅读器 [NovelReaderScreen] 里显示。
 */
@Composable
fun NovelScreen(
    novel: Novel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenUser: (Long) -> Unit = {},
    onOpenTag: (String) -> Unit = {},
    onOpenSeries: (SeriesRef) -> Unit,
    onStartReading: () -> Unit = {},
    /** 打开同系列 / 作者的其他小说（详情页内推入新的小说详情）。 */
    onOpenNovel: (Novel) -> Unit = {},
    /** 打开完整评论区页（详情内嵌区块的「查看更多」）。 */
    onOpenComments: () -> Unit = {},
    /** 网页登录态缺失时压登录页。 */
    onOpenLogin: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val clipboard = LocalClipboard.current
    val repository = remember { PixivRepository() }
    val viewModel: NovelViewModel = viewModel(key = "novel-${novel.id}") { NovelViewModel(novel) }
    val detail = viewModel.detail
    val shown = detail ?: novel
    var hint by remember(novel.id) { mutableStateOf<String?>(null) }
    var showMore by remember(novel.id) { mutableStateOf(false) }
    var titleExpanded by remember(novel.id) { mutableStateOf(AppSettings.detailDefaultExpanded) }

    if (MuteStore.hidden(shown.id, shown.userId, shown.tags, novel = true)) {
        ScrollablePageState(modifier) {
            EmptyState(t(R.string.this_novel_muted)) {
                MuteActions(MuteEntry.novel(shown.id, shown.title), shown.userId, shown.userName, shown.tags)
                NovelSmallButton(text = t(R.string.back), onClick = onBack)
            }
        }
        return
    }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun saveTxt() {
        val content = detail?.content
        if (content.isNullOrBlank()) {
            hint = t(R.string.text_not_loaded_yet)
            toast(t(R.string.text_not_loaded_yet))
            viewModel.load()
            return
        }
        hint = t(R.string.saving)
        scope.launch {
            val text = buildString {
                appendLine(shown.title)
                appendLine(shown.userName)
                shown.seriesTitle?.let { appendLine("系列：$it") }
                appendLine("PID ${shown.id}")
                appendLine()
                append(content)
            }
            val result = withContext(Dispatchers.IO) {
                NovelSaver.saveText(
                    context = context,
                    fileName = "pixiv_novel_${shown.id}.txt",
                    text = text,
                    subDir = if (AppSettings.saveByType) "小说" else "",
                )
            }
            hint = if (result.isSuccess) {
                t(R.string.saved_download_nexio_pixiv)
            } else {
                t(R.string.save_error, result.exceptionOrNull()?.message.orEmpty())
            }
            toast(hint ?: "")
        }
    }

    fun saveEpub() {
        val current = detail
        if (current == null || current.content.isBlank()) {
            hint = t(R.string.text_not_loaded_yet)
            toast(t(R.string.text_not_loaded_yet))
            viewModel.load()
            return
        }
        hint = t(R.string.saving)
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                NovelSaver.saveEpub(
                    context = context,
                    novel = current,
                    subDir = if (AppSettings.saveByType) "小说" else "",
                )
            }
            hint = if (result.isSuccess) {
                t(R.string.saved_download_nexio_pixiv)
            } else {
                t(R.string.save_error, result.exceptionOrNull()?.message.orEmpty())
            }
            toast(hint ?: "")
        }
    }

    fun copyLink() {
        scope.launch {
            clipboard.setClipEntry(
                ClipEntry(ClipData.newPlainText("novel", "https://www.pixiv.net/novel/show.php?id=${shown.id}")),
            )
            toast(t(R.string.link_copied))
        }
    }

    fun openBrowser() {
        ExternalOpen.open(context, "https://www.pixiv.net/novel/show.php?id=${shown.id}")
    }

    fun share() {
        try {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "${shown.title} ${shown.userName}\nhttps://www.pixiv.net/novel/show.php?id=${shown.id}")
            }
            context.startActivity(Intent.createChooser(send, t(R.string.share)))
        } catch (_: android.content.ActivityNotFoundException) {
        }
    }

    val liked = NovelFavorites.contains(shown.id)
    fun toggleLiked() {
        val nowLiked = NovelFavorites.toggle(shown)
        toast(if (nowLiked) t(R.string.liked) else t(R.string.removed_from_liked))
    }

    val listState = rememberLazyListState()
    // 小说详情内嵌评论区（同插画详情）：简介 / 系列 / 标签下方，详情落定后拉前 3 条
    val inlineComments = rememberInlineComments(novel = true, id = shown.id, enabled = detail != null)
    // 写评论 / 回复 / 贴纸 / 删除 的弹层状态（弹层在 overlay 里画）
    val commentComposer = rememberCommentComposerState()

    // 顶部主视觉图片滑出屏幕后，顶栏切到玻璃材质并淡入标题
    val topInset = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val toolbarEdge = with(LocalDensity.current) { (topInset + 46.dp).roundToPx() }
    val heroHeightPx = remember { mutableIntStateOf(0) }
    val pastHero by remember(listState, toolbarEdge) {
        derivedStateOf {
            val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
            val hero = heroHeightPx.intValue
            first != null && (first.index != 0 || (hero > 0 && first.offset + hero <= toolbarEdge))
        }
    }
    ArtworkSystemBars(lightStatusIcons = !pastHero || NexioTheme.isDark)
    val material = rememberTopBarMaterialState(pastHero)
    // 主视觉封面画进采样层后补录一帧，底栏 / 顶栏玻璃不会一直采到空封面
    val coverVersion = remember { mutableIntStateOf(0) }
    val coverMustRecord = remember(coverVersion) {
        var last = -1
        {
            val version = coverVersion.intValue
            val changed = version != last
            last = version
            changed
        }
    }
    val otherNovels = remember(
        viewModel.otherNovels,
        MuteStore.version,
        AppSettings.r18Enabled,
        AppSettings.r18gEnabled,
        AppSettings.r18Scope,
        AppSettings.showAi,
    ) {
        ContentFilter.visibleNovels(viewModel.otherNovels).filterNot { it.id == shown.id }.distinctBy { it.id }
    }
    val relatedNovels = remember(
        viewModel.related,
        shown.id,
        MuteStore.version,
        AppSettings.r18Enabled,
        AppSettings.r18gEnabled,
        AppSettings.showAi,
    ) {
        ContentFilter.visibleNovels(viewModel.related).filterNot { it.id == shown.id }.distinctBy { it.id }
    }

    Box(modifier = modifier.fillMaxSize()) {
        DetailPageBackdrop(
            recordKey = listOf(
                detail,
                MuteStore.version,
                titleExpanded,
                liked,
                showMore,
                hint,
                otherNovels.size,
                relatedNovels.size,
                viewModel.relatedLoading,
                viewModel.relatedFailed,
            ),
            extraMustRecord = coverMustRecord,
            overlayTopBar = false,
            headerBlur = { scrollBehavior, backdrop ->
                ProgressiveBlurTopBar(
                    backdrop = backdrop,
                    height = documentTopBarBlurHeight(),
                    tintIntensity = 0.8f,
                    sampleTrack = {
                        scrollBehavior.edge.scrolledPx + scrollBehavior.edge.overScrollPx
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .graphicsLayer { alpha = material.alpha() },
                ) {}
            },
            content = { scrollBehavior, _ ->
                val edge = 16.dp
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .scrollEdge(listState, scrollBehavior),
                    contentPadding = PaddingValues(start = edge, end = edge, bottom = 128.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // ── 顶部内容块：主视觉 + 标题 / 统计 / PID 行，统一放在白色 / #242424 背景块里 ──
                    item(key = "top-section") {
                        val topBackground = if (NexioTheme.isDark) Color(0xFF242424) else Color.White
                        Column(
                            modifier = Modifier
                                .bleedArtwork(edge)
                                .background(topBackground),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            NovelHero(
                                novel = shown,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .onSizeChanged { heroHeightPx.intValue = it.height },
                                onCoverLoaded = { coverVersion.intValue++ },
                            )
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = edge)
                                    .padding(bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                NovelSummary(shown, titleExpanded, onOpenTag) { titleExpanded = !titleExpanded }
                                NovelStats(shown)
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    val copyPid: () -> Unit = {
                                        scope.launch {
                                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("pid", shown.id.toString())))
                                        }
                                    }
                                    NexioText(
                                        text = "PID ${shown.id}",
                                        style = NexioTheme.textStyles.footnote1,
                                        color = NexioTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                                        modifier = Modifier.weight(1f).continuousClip(12.dp)
                                            .combinedClickable(onLongClick = copyPid, onClick = copyPid)
                                            .padding(vertical = 12.dp),
                                    )
                                    DetailAction(
                                        icon = PexiovIcons.Links,
                                        description = t(R.string.open_browser),
                                        onClick = { openBrowser() },
                                        buttonSize = 40.dp,
                                        iconSize = 20.dp,
                                    )
                                    MuteActions(
                                        MuteEntry.novel(shown.id, shown.title),
                                        shown.userId,
                                        shown.userName,
                                        shown.tags,
                                    )
                                }
                            }
                        }
                    }

                    // ── 作者：去掉卡片背景，直接落在页面分区底色上；作者的其他小说紧贴作者行 ──
                    item(key = "author") {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            AuthorRow(
                                userName = shown.userName,
                                userId = shown.userId,
                                onOpenUser = onOpenUser,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            )
                            if (otherNovels.isNotEmpty() && shown.userId > 0) {
                                MoreFromNovelist(
                                    works = otherNovels,
                                    onOpenArtist = { onOpenUser(shown.userId) },
                                    onOpenNovel = onOpenNovel,
                                    modifier = Modifier.bleedArtwork(edge),
                                )
                            }
                        }
                    }

                    if (shown.seriesRef != null) {
                        item(key = "series") {
                            NovelSeriesCard(shown, repository, onOpenSeries, onOpenNovel)
                        }
                    }

                    item(key = "comments") {
                        ArtworkDiscussion(
                            state = inlineComments,
                            composer = commentComposer,
                            onOpenAll = onOpenComments,
                            onOpenUser = onOpenUser,
                            collapsible = AppSettings.detailCommentsCollapsed,
                            commentTotal = maxOf(
                                shown.commentCount,
                                if (inlineComments.loaded && !inlineComments.hasNext) inlineComments.items.size else 0,
                            ),
                        )
                    }

                    val showRelated = relatedNovels.isNotEmpty() || viewModel.relatedLoading || viewModel.relatedFailed
                    if (showRelated) {
                        item(key = "related-header") {
                            ArtworkSectionHeader(t(R.string.related_works))
                        }
                        if (relatedNovels.isEmpty()) {
                            item(key = "related-pending") {
                                if (viewModel.relatedFailed) {
                                    LoadFailure(title = t(R.string.local_ui_0099)) { viewModel.retryRelated() }
                                } else {
                                    LoadingNote(text = t(R.string.loading_related))
                                }
                            }
                        } else {
                            items(relatedNovels, key = { "related-${it.id}" }) { work ->
                                // 相关推荐走本详情自己的子会话展开封面：直接走全局 push 时本层小说形变会话
                                // 已激活，NovelCoverSessions.open 会直接返回，点卡片没反应。
                                val sessions = LocalRelatedNovelSessions.current
                                val open: (NovelCoverSource, () -> Unit) -> Unit = remember(sessions, work) {
                                    { source, fallback ->
                                        if (sessions != null) sessions.open(Page.Novel(work), source) else fallback()
                                    }
                                }
                                CompositionLocalProvider(LocalNovelCoverClick provides open) {
                                    NovelCard(novel = work, onClick = { onOpenNovel(work) })
                                }
                            }
                        }
                    }

                    hint?.let { text ->
                        item(key = "hint") {
                            NexioText(
                                text = text,
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                }
            },
            overlay = { _, backdrop ->
                CommentDialogs(
                    state = commentComposer,
                    novel = true,
                    workId = shown.id,
                    backdrop = backdrop,
                    onPosted = { inlineComments.refresh() },
                    onDeleted = { inlineComments.refresh() },
                    onOpenLogin = onOpenLogin,
                )
                // 底部操作栏：和插画详情页同款——三颗 NexioUI 玻璃圆钮 + 主按钮
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    IconButton(
                        buttonHeight = TextButtonDefaults.MinHeight,
                        onClick = { toggleLiked() },
                        backdrop = backdrop,
                        icon = if (liked) PexiovIcons.HeartFilled else PexiovIcons.Heart,
                        contentDescription = if (liked) t(R.string.unlike) else t(R.string.like),
                        iconTint = if (liked) {
                            if (NexioTheme.isDark) Color(0xFFFF7896) else Color(0xFFD33963)
                        } else {
                            Color.Unspecified
                        },
                    )
                    IconButton(
                        buttonHeight = TextButtonDefaults.MinHeight,
                        onClick = { saveTxt() },
                        backdrop = backdrop,
                        icon = PexiovIcons.Downloads,
                        contentDescription = t(R.string.export),
                    )
                    IconButton(
                        buttonHeight = TextButtonDefaults.MinHeight,
                        onClick = { share() },
                        backdrop = backdrop,
                        icon = PexiovIcons.Share,
                        contentDescription = t(R.string.share),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        TextButton(
                            text = t(R.string.start_reading),
                            backdrop = backdrop,
                            primary = true,
                            onClick = onStartReading,
                        )
                    }
                }

                NovelTopBar(
                    title = shown.title.ifBlank { "PID ${shown.id}" },
                    pastHero = pastHero,
                    material = material,
                    backdrop = backdrop,
                    onBack = onBack,
                    onReturnToTop = { scope.launch { listState.smoothScrollToTop(density) } },
                    onMore = { showMore = true },
                )

                NovelMoreSheet(
                    show = showMore,
                    backdrop = backdrop,
                    onDismiss = { showMore = false },
                    onExport = {
                        showMore = false
                        saveTxt()
                    },
                    onExportEpub = {
                        showMore = false
                        saveEpub()
                    },
                    onCopyLink = {
                        showMore = false
                        copyLink()
                    },
                    onOpenBrowser = {
                        showMore = false
                        openBrowser()
                    },
                )
            },
        )
    }
}

/**
 * 小说主视觉：封面铺满、模糊后压暗作底，中间放一张有阴影与细描边的书封卡片。
 * 顶部到状态栏、底部自然收在顶部分区的白色 / #242424 背景块上（同作品主图）。
 */
@Composable
private fun NovelHero(
    novel: Novel,
    modifier: Modifier = Modifier,
    onCoverLoaded: () -> Unit = {},
) {
    val topInset = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val shape = remember { ContinuousRoundedRectangle(NovelHeroRadius) }
    val motion = LocalNovelCoverMotion.current
    val context = LocalContext.current
    val coverUrl = novel.coverUrl.ifBlank { motion?.page?.novel?.coverUrl.orEmpty() }
    // 列表和详情的封面 URL 可能不同。保留同一本书最后成功显示的图，换源时扩散色不清空。
    var displayedCover by remember(novel.id, motion) {
        mutableStateOf<Painter?>(motion?.bitmap?.let { BitmapPainter(it) })
    }
    val request = remember(context, coverUrl) {
        ImageRequest.Builder(context).data(coverUrl).crossfade(false).build()
    }
    var failed by remember(coverUrl) { mutableStateOf(false) }
    val hasCover = coverUrl.isNotBlank() && !failed
    BoxWithConstraints(modifier = modifier.fillMaxWidth().background(Color.Black).clipToBounds()) {
        val coverHeight = (maxWidth * 0.72f).coerceIn(236.dp, 320.dp)
        val coverWidth = coverHeight * 0.72f
        Box(modifier = Modifier.fillMaxWidth().height(coverHeight + topInset + 52.dp)) {
            displayedCover?.let { cover ->
                Image(
                    painter = cover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .graphicsLayer {
                            scaleX = 1.22f
                            scaleY = 1.22f
                        }
                        .blur(32.dp, BlurredEdgeTreatment.Rectangle),
                )
                Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.42f)))
            }
            Box(
                modifier = Modifier.matchParentSize().background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.30f),
                        0.32f to Color.Transparent,
                        0.72f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.24f),
                    ),
                ),
            )
            Box(
                modifier = Modifier.matchParentSize().padding(top = topInset),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = coverWidth, height = coverHeight)
                        .novelCoverTarget(motion)
                        .shadow(22.dp, shape, clip = false)
                        .continuousClip(NovelHeroRadius)
                        .background(NexioTheme.colorScheme.surfaceContainer)
                        .continuousBorder(0.8.dp, Color.White.copy(alpha = 0.14f), shape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (hasCover) {
                        AsyncImage(
                            model = request,
                            placeholder = displayedCover,
                            error = displayedCover,
                            contentDescription = novel.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                            onError = { failed = displayedCover == null },
                            onSuccess = {
                                displayedCover = it.painter
                                onCoverLoaded()
                            },
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                PexiovIcons.Series,
                                null,
                                Modifier.size(34.dp),
                                tint = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                            NexioText(
                                text = t(R.string.novel),
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 标题 + 可展开的简介 / 译文 / 标签（对齐插画详情的 ArtworkSummary）。 */
@Composable
private fun NovelSummary(
    novel: Novel,
    expanded: Boolean,
    onOpenTag: (String) -> Unit,
    onToggle: () -> Unit,
) {
    val description = stripNovelHtml(novel.description)
    val hasContent = description.isNotBlank() || novel.tags.isNotEmpty()
    var tagMenu by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxWidth()) {
        NovelTitle(novel, expanded, onToggle.takeIf { hasContent })
        if (!hasContent) return@Column
        val translated = if (description.isNotBlank()) {
            rememberTranslatedText(description, novel.descriptionTranslation)
        } else {
            null
        }
        AnimatedVisibility(visible = expanded) {
            Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (translated != null) {
                    NexioText(
                        text = translated.text,
                        style = NexioTheme.textStyles.body2,
                        color = NexioTheme.colorScheme.onSurface,
                    )
                    TranslatePill(state = translated)
                }
                if (novel.tags.isNotEmpty()) {
                    TagFlow(
                        tags = novel.tags,
                        translations = novel.tagTranslations,
                        onPick = onOpenTag,
                        onLongPress = { tagMenu = it },
                    )
                }
            }
        }
    }
    tagMenu?.let { tag -> TagActionSheet(tag) { tagMenu = null } }
}

/** 去掉简介里可能混入的 HTML 标签与首尾空白。 */
private val brTagRegex = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val htmlTagRegex = Regex("<[^>]+>")
private val blankLinesRegex = Regex("\n{3,}")

private fun stripNovelHtml(text: String): String {
    if (!text.contains('<') && !text.contains('&')) return text.trim()
    return text.replace(brTagRegex, "\n")
        .replace(htmlTagRegex, "")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace(blankLinesRegex, "\n\n")
        .trim()
}

/** 标题行：整行轻点展开 / 收起简介与标签，右侧箭头跟手旋转（同作品详情标题）。 */
@Composable
private fun NovelTitle(novel: Novel, expanded: Boolean, onToggle: (() -> Unit)?) {
    val toggle = if (onToggle != null) {
        Modifier.quietClick(label = t(if (expanded) R.string.collapse else R.string.show), onClick = onToggle)
    } else {
        Modifier
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).then(toggle),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NexioText(
            text = novel.title.ifBlank { "PID ${novel.id}" },
            style = NexioTheme.textStyles.title3,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f).animateContentSize(),
            maxLines = if (expanded || onToggle == null) Int.MAX_VALUE else 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (onToggle != null) {
            val progress = animateFloatAsState(
                targetValue = if (expanded) 1f else 0f,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "novelTitleArrow",
            )
            Icon(
                NexioIcons.ChevronBackward,
                null,
                Modifier.size(20.dp).rotate(180f * progress.value - 90f),
                tint = NexioTheme.colorScheme.onSurface.copy(alpha = 0.68f),
            )
        }
    }
}

/** 统计行：浏览 / 收藏 / 字数 / 分钟（图标 + 数字），下方一行作品元信息（同 ArtworkStats）。 */
@Composable
private fun NovelStats(novel: Novel) {
    val muted = NexioTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    val characters = if (novel.characterCount > 0) novel.characterCount else novel.textCount
    val minutes = novel.readMinutes
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            NovelStat(PexiovIcons.Browse, t(R.string.browse), formatCount(novel.viewCount), Modifier.weight(1f, fill = false))
            NovelStat(PexiovIcons.Heart, t(R.string.bookmark), formatCount(novel.bookmarkCount), Modifier.weight(1f, fill = false))
            if (characters > 0) {
                NovelStat(
                    PexiovIcons.WordCount,
                    t(R.string.characters),
                    t(R.string.novel_character_count, formatCount(characters)),
                    Modifier.weight(1f, fill = false),
                )
            }
            if (minutes > 0) {
                NovelStat(
                    PexiovIcons.ReadingTime,
                    t(R.string.min),
                    "$minutes ${t(R.string.min)}",
                    Modifier.weight(1f, fill = false),
                )
            }
        }
        val meta = buildList {
            add(t(R.string.novel))
            novel.createDate.take(10).takeIf { it.length == 10 }?.let { add(it) }
            when (novel.xRestrict) {
                1 -> add("R-18")
                2 -> add("R-18G")
            }
            if (novel.aiType == 2) add(t(R.string.ai_generated))
            if (novel.isOriginal) add(t(R.string.original))
        }
        NexioText(meta.joinToString("  ·  "), color = muted, style = NexioTheme.textStyles.footnote1)
    }
}

@Composable
private fun NovelStat(icon: ImageVector, label: String, value: String, modifier: Modifier = Modifier) {
    val ink = NexioTheme.colorScheme.onSurface
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, label, Modifier.size(17.dp), tint = ink.copy(alpha = 0.62f))
        NexioText(
            text = value,
            color = ink.copy(alpha = 0.82f),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** 作者的其他小说：横排书封，样式对齐插画详情的「作者的其他作品」。 */
@Composable
private fun MoreFromNovelist(
    works: List<Novel>,
    onOpenArtist: () -> Unit,
    onOpenNovel: (Novel) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            ArtworkSectionHeader(t(R.string.more_by_this_artist), t(R.string.all), onOpenArtist)
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(works, key = { it.id }) { work ->
                val sessions = LocalRelatedNovelSessions.current
                val source = remember(work.id, work.coverUrl) { NovelCoverSource(RelatedNovelRadius) }
                DisposableEffect(source) { onDispose { source.update(null) } }
                Box(
                    Modifier
                        .height(146.dp)
                        .width(146.dp * 0.72f)
                        .onGloballyPositioned(source::update)
                        .drawWithContent { if (!source.hidden) drawContent() }
                        .continuousClip(RelatedNovelRadius)
                        .background(NexioTheme.colorScheme.surfaceContainer)
                        .clickable(role = Role.Button) {
                            if (sessions != null) sessions.open(Page.Novel(work), source) else onOpenNovel(work)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (work.coverUrl.isNotBlank()) {
                        AsyncImage(
                            model = work.coverUrl,
                            onSuccess = { state ->
                                source.bitmap = (state.result.drawable as? BitmapDrawable)?.bitmap?.asImageBitmap()
                            },
                            contentDescription = work.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize(),
                        )
                    } else {
                        Icon(
                            PexiovIcons.Series,
                            work.title,
                            Modifier.size(26.dp),
                            tint = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun novelSeriesLabel(novel: Novel): String? {
    val title = novel.seriesTitle?.takeIf { it.isNotBlank() } ?: return null
    val order = novel.seriesOrder ?: 0
    return if (order > 0) t(R.string.series_episode, title, order) else t(R.string.series_title, title)
}

/** 系列卡：样式对齐插画详情的 DetailSeriesCard（图标 + 系列名 → 目录追更 → 下一话）。 */
@Composable
private fun NovelSeriesCard(
    novel: Novel,
    repository: PixivRepository,
    onOpenSeries: (SeriesRef) -> Unit,
    onOpenNovel: (Novel) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ref = novel.seriesRef ?: return
    var retryId by remember(novel.id) { mutableLongStateOf(0L) }
    var requested by remember(novel.id) { mutableLongStateOf(0L) }
    var error by remember(novel.id) { mutableStateOf<String?>(null) }
    val visible = LocalPageVisible.current && !LocalContentFrozen.current
    LaunchedEffect(requested, visible) {
        val id = requested
        if (id <= 0L) return@LaunchedEffect
        if (!visible) {
            requested = 0L
            return@LaunchedEffect
        }
        error = null
        retryId = 0L
        val work = repository.novelDetail(id)
        requested = 0L
        when {
            work == null || work.id != id -> retryId = id
            MuteStore.hidden(work.id, work.userId, work.tags, novel = true) || !ContentFilter.visible(work) ->
                error = t(R.string.this_chapter_filtered_or_muted)
            else -> onOpenNovel(work)
        }
    }
    val colors = NexioTheme.colorScheme
    val accentTonal = colors.primary.copy(alpha = if (NexioTheme.isDark) 0.22f else 0.12f)
    Card(
        modifier = modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(accentTonal, ContinuousRoundedRectangle(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(PexiovIcons.Series, null, Modifier.size(21.dp), tint = colors.primary)
                }
                NexioText(
                    text = novelSeriesLabel(novel) ?: ref.title,
                    modifier = Modifier.weight(1f),
                    style = NexioTheme.textStyles.body1,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val exploreEnabled = requested == 0L
                val exploreTint = if (exploreEnabled) colors.primary else colors.onSurface.copy(alpha = 0.38f)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(ContinuousCapsule)
                        .background(accentTonal)
                        .clickable(enabled = exploreEnabled, role = Role.Button) { onOpenSeries(ref) }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NexioText(
                        text = t(R.string.chapters_tracking),
                        modifier = Modifier.weight(1f),
                        style = NexioTheme.textStyles.body2,
                        fontWeight = FontWeight.Medium,
                        color = exploreTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(NexioIcons.ChevronForward, null, Modifier.size(16.dp), tint = exploreTint)
                }
                val nextId = novel.nextNovelId ?: 0L
                if (nextId > 0L) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ChapterNavButton(
                            text = t(R.string.next_chapter),
                            icon = NexioIcons.ChevronForward,
                            iconLeading = false,
                            enabled = exploreEnabled,
                            onClick = { requested = nextId },
                            modifier = Modifier.weight(1f),
                        )
                    }
                } else if (novel.seriesLatest) {
                    NexioText(
                        text = t(R.string.latest_chapter_this_series),
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        style = NexioTheme.textStyles.footnote1,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            when {
                requested > 0L -> LoadingMoreNote(
                    modifier = Modifier.padding(bottom = 8.dp),
                    text = "正在加载…",
                )
                retryId > 0L -> RetryNote(t(R.string.failed_load)) { requested = retryId }
                error != null -> NexioText(
                    text = error.orEmpty(),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** 顶栏：主视觉上为半透明黑底白图标，滚过后过渡为顶部渐变模糊 + NexioUI 玻璃材质并显示标题。 */
@Composable
private fun NovelTopBar(
    title: String,
    pastHero: Boolean,
    material: TopBarMaterialState,
    backdrop: GlassBackdrop,
    onBack: () -> Unit,
    onReturnToTop: () -> Unit,
    onMore: () -> Unit,
) {
    val solid = material.alpha()
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .topBarClickToTop(t(R.string.back_top), onReturnToTop)
            .padding(start = 16.dp, end = 16.dp, bottom = (16f - 12f * solid).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ImmersiveTopBarAction(
            icon = NexioIcons.ChevronBackward,
            description = t(R.string.back),
            onClick = onBack,
            backdrop = backdrop,
            solid = solid,
            iconSize = 25.dp,
            iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
            performHapticFeedback = false,
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Crossfade(
                targetState = pastHero,
                animationSpec = tween(durationMillis = 240),
                label = "novelTopBarContent",
            ) { solidState ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (solidState) {
                        Row(
                            Modifier.heightIn(min = 42.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            NexioText(
                                text = title,
                                modifier = Modifier.weight(1f, fill = false),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        ImmersiveTopBarAction(
            icon = NexioIcons.More,
            description = t(R.string.more),
            onClick = onMore,
            backdrop = backdrop,
            solid = solid,
            iconSize = 24.dp,
            performHapticFeedback = false,
        )
    }
}

/** 简洁小按钮：浅底主色字，比 FlatTextButton 主色填充态小一号。 */
@Composable
internal fun NovelSmallButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = NexioTheme.colorScheme
    Box(
        modifier = modifier
            .clip(ContinuousCapsule)
            .background(scheme.primary.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        NexioText(
            text = text,
            style = NexioTheme.textStyles.footnote1,
            color = scheme.primary,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

/**
 * 详情页「更多」菜单：导出 TXT / 复制链接 / 浏览器打开。
 *
 * 用页面自己的 OverlayDialog（不走底部弹层）：与插画详情页的下载弹窗同一套宿主，
 * 二级页里更稳（有反馈在小说介绍页点三点直接闪退）。
 */
@Composable
private fun NovelMoreSheet(
    show: Boolean,
    backdrop: GlassBackdrop,
    onDismiss: () -> Unit,
    onExport: () -> Unit,
    onExportEpub: () -> Unit,
    onCopyLink: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    OverlayDialog(
        show = show,
        title = t(R.string.more),
        liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
        renderInRootScaffold = false,
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                BasicComponent(
                    title = t(R.string.export_txt),
                    summary = t(R.string.saves_full_text_as_download),
                    onClick = onExport,
                )
                BasicComponent(
                    title = t(R.string.export_epub),
                    summary = t(R.string.saves_text_and_images_as_epub),
                    onClick = onExportEpub,
                )
                BasicComponent(title = t(R.string.copy_link), onClick = onCopyLink)
                BasicComponent(title = t(R.string.open_browser), onClick = onOpenBrowser)
            }
        }
    }
}
