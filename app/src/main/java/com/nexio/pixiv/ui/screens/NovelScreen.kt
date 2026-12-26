package com.nexio.pixiv.ui.screens

import android.content.ClipData
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.Download
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.Link
import com.haooz.nexioui.icon.extended.More
import com.haooz.nexioui.icon.extended.Share
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textbutton.TextButton
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topbarmaterial.LocalTopBarMaterial
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.melt.GlassMeltConfig
import com.haooz.softglass.melt.GlassMeltGroup
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.DownloadQueue
import com.nexio.pixiv.data.ExternalOpen
import com.nexio.pixiv.data.GoogleAuth
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.MuteEntry
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.Novel
import com.nexio.pixiv.data.NovelFavorites
import com.nexio.pixiv.data.NovelSaver
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.ui.NovelViewModel
import com.nexio.pixiv.ui.components.AuthorRow
import com.nexio.pixiv.ui.components.CommentDialogs
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.ExpandToggle
import com.nexio.pixiv.ui.components.InlineCommentsSection
import com.nexio.pixiv.ui.components.ResampleOnChange
import com.nexio.pixiv.ui.components.TagFlow
import com.nexio.pixiv.ui.components.TranslatePill
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import com.nexio.pixiv.ui.components.rememberCommentComposerState
import com.nexio.pixiv.ui.components.rememberInlineComments
import com.nexio.pixiv.ui.components.rememberTranslatedText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 小说详情页（版式照 Hikari-Pixiv 的小说详情）：
 * 封面 + 标题 → 类型/PID/日期 → 作者行 → 统计卡 → 简介卡 → 系列卡 → 标签 → 底部操作栏。
 *
 * 不在详情页里铺原文，正文只在阅读器 [NovelReaderScreen] 里显示。
 * 顶栏与底部操作栏的圆钮都用 NexioUI 的玻璃 IconButton（半透明，采内容层），
 * 标签用 app 统一的 TagFlow（TagChip 胶囊）。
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
    /** 打开完整评论区页（详情内嵌区块的「查看更多」）。 */
    onOpenComments: () -> Unit = {},
    /** 网页登录态缺失时压登录页。 */
    onOpenLogin: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val viewModel: NovelViewModel = viewModel(key = "novel-${novel.id}") { NovelViewModel(novel) }
    val detail = viewModel.detail
    val shown = detail ?: novel
    var hint by remember(novel.id) { mutableStateOf<String?>(null) }
    var showMore by remember(novel.id) { mutableStateOf(false) }
    var descExpanded by remember(novel.id) { mutableStateOf(false) }
    val descText = rememberTranslatedText(shown.description, shown.descriptionTranslation)

    if (MuteStore.hidden(shown.id, shown.userId, shown.tags, novel = true)) {
        Column(
            modifier = modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            NexioText(text = t("此小说已被屏蔽"), color = NexioTheme.colorScheme.onSurfaceVariant)
            MuteActions(MuteEntry.novel(shown.id, shown.title), shown.userId, shown.userName, shown.tags)
            NovelSmallButton(text = t("返回"), onClick = onBack)
        }
        return
    }

    fun toast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
    }

    fun saveTxt() {
        val content = detail?.content
        if (content.isNullOrBlank()) {
            hint = t("正文还没加载好")
            toast(t("正文还没加载好"))
            viewModel.load()
            return
        }
        hint = t("保存中…")
        scope.launch {
            val text = buildString {
                appendLine(shown.title)
                appendLine(shown.userName)
                shown.seriesTitle?.let { appendLine("系列：$it") }
                appendLine("PID ${shown.id}")
                appendLine()
                append(content)
            }
            val subDir = if (AppSettings.saveByType) "小说" else ""
            val result = withContext(Dispatchers.IO) {
                NovelSaver.saveText(
                    context = context,
                    fileName = "pixiv_novel_${shown.id}.txt",
                    text = text,
                    subDir = subDir,
                )
            }
            val driveQueued = result.isSuccess && AppSettings.driveAutoUpload && GoogleAuth.isConnected &&
                result.getOrNull()?.let { uri ->
                    DownloadQueue.enqueueDriveOnly(uri.toString(), "pixiv_novel_${shown.id}.txt", subDir) > 0
                } == true
            hint = if (result.isSuccess) {
                t("已保存到 Download/NexioPixiv") + if (driveQueued) " · ${t("已排队上传谷歌云盘喵")}" else ""
            } else {
                t("保存失败") + "：" + result.exceptionOrNull()?.message.orEmpty()
            }
            toast(hint ?: "")
        }
    }

    fun copyLink() {
        scope.launch {
            clipboard.setClipEntry(
                ClipEntry(ClipData.newPlainText("novel", "https://www.pixiv.net/novel/show.php?id=${shown.id}")),
            )
            toast(t("已复制链接"))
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
            context.startActivity(Intent.createChooser(send, t("分享")))
        } catch (_: android.content.ActivityNotFoundException) {
        }
    }

    val listState = rememberLazyListState()
    val resampleEpoch = remember { mutableIntStateOf(0) }
    // 小说详情内嵌评论区（同插画详情：简介 / 系列 / 标签下方），转场落定后拉前 3 条
    val inlineComments = rememberInlineComments(novel = true, id = shown.id, enabled = detail != null)
    // 写评论 / 回复 / 贴纸 / 删除 的弹层状态（弹层在 overlay 里画）
    val commentComposer = rememberCommentComposerState()
    ResampleOnChange(resampleEpoch, { listState.isScrollInProgress }, { detail != null }, { showMore }, { descExpanded }, { hint })

    Box(modifier = modifier.fillMaxSize()) {
        DetailPageBackdrop(
            recordKey = listOf(detail != null, showMore, descExpanded, hint),
            content = { scrollBehavior, _ ->
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .scrollEdge(listState, scrollBehavior)
                        .collapsibleTopInset(scrollBehavior)
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        .padding(horizontal = 16.dp),
                    contentPadding = PaddingValues(
                        top = subPageTopPadding(hasSmallTitle = false),
                        bottom = 112.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // 封面 + 标题
                    item(key = "head") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            AsyncImage(
                                model = shown.coverUrl,
                                contentDescription = shown.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(112.dp)
                                    .height(158.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(NexioTheme.colorScheme.surfaceContainer),
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                NexioText(
                                    text = shown.title,
                                    style = NexioTheme.textStyles.title3,
                                    color = NexioTheme.colorScheme.onSurface,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                NovelMetaRow(novel = shown)
                            }
                        }
                    }

                    // 作者行
                    item(key = "author") {
                        AuthorRow(
                            userName = shown.userName,
                            userId = shown.userId,
                            onOpenUser = onOpenUser,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }

                    // 统计：字数 / 分钟
                    item(key = "stats-reading") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                NovelStat(
                                    value = if (shown.characterCount > 0) shown.characterCount.toString() else shown.textCount.toString(),
                                    label = t("字数"),
                                    modifier = Modifier.weight(1f),
                                )
                                NovelStat(
                                    value = if (shown.readMinutes > 0) shown.readMinutes.toString() else "—",
                                    label = t("分钟"),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    // 统计：收藏 / 浏览
                    item(key = "stats-eng") {
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                NovelStat(value = shown.bookmarkCount.toString(), label = t("收藏"), modifier = Modifier.weight(1f))
                                NovelStat(value = shown.viewCount.toString(), label = t("浏览"), modifier = Modifier.weight(1f))
                            }
                        }
                    }

                    // 简介
                    if (shown.description.isNotBlank()) {
                        item(key = "desc-title") { NovelSectionTitle(t("简介")) }
                        item(key = "desc") {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    NexioText(
                                        text = descText.text,
                                        style = NexioTheme.textStyles.body2,
                                        color = NexioTheme.colorScheme.onSurface,
                                        maxLines = if (descExpanded) Int.MAX_VALUE else 4,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        if (shown.description.length > 80 || shown.description.lines().size > 3) {
                                            ExpandToggle(
                                                expanded = descExpanded,
                                                onToggle = { descExpanded = !descExpanded },
                                            )
                                        }
                                        TranslatePill(state = descText)
                                    }
                                }
                            }
                        }
                    }

                    // 系列
                    shown.seriesRef?.let { ref ->
                        item(key = "series-title") { NovelSectionTitle(t("系列")) }
                        item(key = "series") {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    NexioText(
                                        text = shown.seriesTitle ?: t("系列"),
                                        style = NexioTheme.textStyles.body1,
                                        color = NexioTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    shown.seriesOrder?.let { order ->
                                        NexioText(
                                            text = t("第") + " $order " + t("话"),
                                            style = NexioTheme.textStyles.footnote1,
                                            color = NexioTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    NovelSmallButton(
                                        text = t("系列目录与追更"),
                                        onClick = { onOpenSeries(ref) },
                                        modifier = Modifier.align(Alignment.Start),
                                    )
                                }
                            }
                        }
                    }

                    // 标签：与插画详情页同一套 TagFlow（TagChip 胶囊，带 # 前缀）
                    if (shown.tags.isNotEmpty()) {
                        item(key = "tags-title") { NovelSectionTitle(t("标签")) }
                        item(key = "tags") {
                            TagFlow(
                                tags = shown.tags,
                                translations = shown.tagTranslations,
                                onPick = onOpenTag,
                                modifier = Modifier.padding(horizontal = 2.dp),
                            )
                        }
                    }

                    item(key = "comments") {
                        InlineCommentsSection(
                            state = inlineComments,
                            onAddComment = { commentComposer.open(null) },
                            onReply = { target -> commentComposer.open(target) },
                            onDelete = { target -> commentComposer.askDelete(target) },
                            onOpenAll = onOpenComments,
                        )
                    }

                    item(key = "mute") {
                        MuteActions(MuteEntry.novel(shown.id, shown.title), shown.userId, shown.userName, shown.tags)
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
            overlay = { scrollBehavior, backdrop ->
                CommentDialogs(
                    state = commentComposer,
                    novel = true,
                    workId = shown.id,
                    backdrop = backdrop,
                    onPosted = { inlineComments.refresh() },
                    onDeleted = { inlineComments.refresh() },
                    onOpenLogin = onOpenLogin,
                )
                // 底部操作栏：和插画详情页同款——三颗 NexioUI 玻璃圆钮（下载/链接/分享）+ 主按钮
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
                        onClick = { saveTxt() },
                        backdrop = backdrop,
                        icon = NexioIcons.Download,
                        contentDescription = t("导出"),
                    )
                    IconButton(
                        onClick = { openBrowser() },
                        backdrop = backdrop,
                        icon = NexioIcons.Link,
                        contentDescription = t("在浏览器打开"),
                    )
                    IconButton(
                        onClick = { share() },
                        backdrop = backdrop,
                        icon = NexioIcons.Share,
                        contentDescription = t("分享"),
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        TextButton(
                            text = t("开始阅读"),
                            backdrop = backdrop,
                            primary = true,
                            onClick = onStartReading,
                        )
                    }
                }

                val material = checkNotNull(LocalTopBarMaterial.current)
                ProgressiveBlurTopBar(
                    backdrop = backdrop,
                    height = documentTopBarBlurHeight(),
                    tintIntensity = 0.12f,
                    resampleKey = resampleEpoch.intValue,
                    sampleTrack = {
                        scrollBehavior.state.heightOffset + scrollBehavior.edge.scrolledPx +
                            scrollBehavior.edge.overScrollPx
                    },
                    modifier = Modifier.align(Alignment.TopCenter),
                ) {
                    CollapsibleTopAppBar(
                        title = shown.title,
                        largeTitle = shown.title,
                        showLargeTitle = false,
                        titleModifier = Modifier.padding(horizontal = 56.dp),
                        scrollBehavior = scrollBehavior,
                        materialState = material,
                        startAction = { backdropAlpha, shadowAlpha ->
                            IconButton(
                                onClick = onBack,
                                backdrop = backdrop,
                                icon = NexioIcons.ChevronBackward,
                                contentDescription = t("返回"),
                                performHapticFeedback = false,
                                iconSize = 25.dp,
                                iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
                                backdropAlpha = backdropAlpha,
                                shadowAlpha = shadowAlpha,
                            )
                        },
                        endAction = { backdropAlpha, shadowAlpha ->
                            val liked = NovelFavorites.contains(shown.id)
                            // 喜欢与更多两颗玻璃钮挨得近（6dp < 融球距离），关掉这一组的融球，避免两颗粘成一颗
                            GlassMeltGroup(config = GlassMeltConfig(enabled = false)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    IconButton(
                                        onClick = {
                                            val nowLiked = NovelFavorites.toggle(shown)
                                            toast(if (nowLiked) t("已喜欢") else t("已取消喜欢"))
                                        },
                                        backdrop = backdrop,
                                        icon = if (liked) NexioIcons.FavoritesFill else NexioIcons.Favorites,
                                        contentDescription = if (liked) t("取消喜欢") else t("喜欢"),
                                        iconTint = if (liked) NexioTheme.colorScheme.primary else Color.Unspecified,
                                        performHapticFeedback = false,
                                        iconSize = 22.dp,
                                        backdropAlpha = backdropAlpha,
                                        shadowAlpha = shadowAlpha,
                                    )
                                    IconButton(
                                        onClick = { showMore = true },
                                        backdrop = backdrop,
                                        icon = NexioIcons.More,
                                        contentDescription = t("更多"),
                                        performHapticFeedback = false,
                                        iconSize = 22.dp,
                                        backdropAlpha = backdropAlpha,
                                        shadowAlpha = shadowAlpha,
                                    )
                                }
                            }
                        },
                    )
                }

                NovelMoreSheet(
                    show = showMore,
                    backdrop = backdrop,
                    onDismiss = { showMore = false },
                    onExport = {
                        showMore = false
                        saveTxt()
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
            .clip(RoundedCornerShape(50))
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

@Composable
private fun NovelMetaRow(novel: Novel) {
    val scheme = NexioTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(scheme.primary.copy(alpha = 0.14f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            NexioText(text = t("小说"), style = NexioTheme.textStyles.footnote2, color = scheme.primary)
        }
        NexioText(
            text = "PID ${novel.id}",
            style = NexioTheme.textStyles.footnote2,
            color = scheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
    if (novel.createDate.isNotBlank()) {
        NexioText(
            text = novel.createDate.take(10).replace("-", "."),
            style = NexioTheme.textStyles.footnote2,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

@Composable
private fun NovelSectionTitle(text: String) {
    NexioText(
        text = text,
        style = NexioTheme.textStyles.footnote1,
        color = NexioTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

@Composable
private fun NovelStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        NexioText(
            text = value,
            style = NexioTheme.textStyles.title4,
            color = NexioTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
        )
        NexioText(text = label, style = NexioTheme.textStyles.footnote2, color = NexioTheme.colorScheme.onSurfaceVariant)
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
    onCopyLink: () -> Unit,
    onOpenBrowser: () -> Unit,
) {
    OverlayDialog(
        show = show,
        title = t("更多"),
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
                    title = t("导出 TXT"),
                    summary = t("保存到 Download/NexioPixiv，正文原样导出喵"),
                    onClick = onExport,
                )
                BasicComponent(title = t("复制链接"), onClick = onCopyLink)
                BasicComponent(title = t("在浏览器打开"), onClick = onOpenBrowser)
            }
        }
    }
}
