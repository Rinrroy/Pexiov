package com.nexio.pixiv.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.Download
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.Share
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.ImageSaver
import com.nexio.pixiv.data.PixivOriginal
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight
import kotlinx.coroutines.launch

/**
 * 作品二级预览页：
 * 顶栏 = 渐进模糊条 + 玻璃返回圆钮 + 星标圆钮（单击直接切换）。
 */
@Composable
fun DetailScreen(
    illust: Illust,
    favorites: FavoritesStore,
    onBack: () -> Unit,
    onOpenViewer: (Illust, Int) -> Unit,
    onOpenDetail: (Illust) -> Unit = {},
    onOpenUser: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { PixivRepository() }
    var saving by remember { mutableStateOf(false) }
    var saveResult by remember { mutableStateOf<String?>(null) }
    val starred = favorites.contains(illust.id)
    // 列表里的 pageCount 可能缺失（搜索接口不给），进页后按详情补一次，漫画才能被识别成多页
    var detail by remember(illust.id) { mutableStateOf(illust) }
    // 顶栏标题：折叠大标题是 30sp、不限行，长标题会撑出三四行把内容顶下去。
    // 这里截到 ~20 个字符（两行左右），完整标题仍在下面卡片里。
    val barTitle = remember(illust.title) { shortenForTopBar(illust.title) }
    // 详情页里点缩略图只是切换主图显示的页码，点主图才进全屏
    var pageIndex by remember(illust.id) { mutableIntStateOf(0) }
    // 主图占位比例：优先原始宽高，缺失时用竖图兜底
    val mainRatio = remember(detail.width, detail.height) {
        if (detail.width > 0 && detail.height > 0) {
            detail.width.toFloat() / detail.height.toFloat()
        } else {
            0.7f
        }
    }
    androidx.compose.runtime.LaunchedEffect(illust.id) {
        runCatching { repository.illustDetail(illust.id) }.getOrNull()?.let { d ->
            detail = illust.copy(
                pageCount = d.pageCount.coerceAtLeast(1),
                type = d.type,
                width = d.width.takeIf { it > 0 } ?: illust.width,
                height = d.height.takeIf { it > 0 } ?: illust.height,
                // 详情返回的是 custom-thumb，命名规则一致（_p0_）；不认识的格式就沿用列表图，免得页码替换失效
                thumbUrl = d.thumbUrl.takeIf { it.contains("_p0_") } ?: illust.thumbUrl,
            )
        }
    }
    var related by remember(illust.id) { mutableStateOf<List<Illust>>(emptyList()) }
    androidx.compose.runtime.LaunchedEffect(illust.id) {
        related = runCatching { repository.related(illust.id) }.getOrDefault(emptyList()).take(12)
    }

    fun toggleStar() {
        favorites.toggle(illust)
        if (AuthManager.isLoggedIn) {
            scope.launch {
                if (favorites.contains(illust.id)) {
                    repository.addBookmark(illust.id)
                } else {
                    repository.deleteBookmark(illust.id)
                }
            }
        }
    }

    val listState = rememberLazyListState()
    // 顶栏渐进模糊的采样重录指纹：滚动开始/结束、相关推荐到达、保存结果变化时自增，
    // 折叠进度由库在 draw 阶段跟踪，不拿它当 key（否则每帧重组整棵树）
    val resampleEpoch = remember { mutableIntStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(listState.isScrollInProgress) {
        resampleEpoch.intValue++
    }
    androidx.compose.runtime.LaunchedEffect(related.size, saveResult) {
        resampleEpoch.intValue++
    }

    DetailPageBackdrop(
        modifier = modifier,
        // 相关推荐到达 / 保存结果变化时补录一帧，顶栏模糊不会停在旧内容上
        recordKey = remember(related.size, saveResult) { listOf(related.size, saveResult) },
        content = { scrollBehavior, backdrop ->
            // 内容：LazyColumn + scrollEdge + collapsibleTopInset（Nexio 二级页同款），
            // 顶栏材质、渐进模糊与预测性返回时的采样都由它驱动
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdge(listState, scrollBehavior)
                    .collapsibleTopInset(scrollBehavior)
                    .nestedScroll(scrollBehavior.nestedScrollConnection)
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(
                    top = topBarContentTopPadding(scrollBehavior),
                    bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    AsyncImage(
                        model = detail.pageUrl(pageIndex),
                        contentDescription = illust.title,
                        // Fit：比例对不上时宁可留一点边，也不裁掉画面
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            // 已知比例先占位：加载前就把高度撑住，图片回来不再顶动下面的缩略条与正文
                            .aspectRatio(mainRatio)
                            .continuousClip(20.dp)
                            .clickable { onOpenViewer(detail, pageIndex) },
                    )
                }
                item {
                    AnimatedVisibility(visible = detail.pageCount > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(detail.pageUrls) { index, _ ->
                                val selected = index == pageIndex
                                AsyncImage(
                                    model = detail.pageUrl(index, thumb = true),
                                    contentDescription = "第 ${index + 1} 页",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .continuousClip(12.dp)
                                        .then(
                                            if (selected) {
                                                Modifier.border(
                                                    width = 2.dp,
                                                    color = NexioTheme.colorScheme.primary,
                                                    shape = RoundedCornerShape(12.dp),
                                                )
                                            } else {
                                                Modifier
                                            },
                                        )
                                        .clickable { pageIndex = index },
                                )
                            }
                        }
                    }
                }
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            NexioText(text = illust.title, style = NexioTheme.textStyles.headline1)
                            com.nexio.pixiv.ui.components.AuthorRow(
                                userName = illust.userName,
                                userId = illust.userId,
                                meta = "#${illust.rank} · ${illust.viewCount} 浏览",
                                onOpenUser = onOpenUser,
                            )
                            NexioText(
                                text = illust.tags.joinToString("  ") { "#$it" },
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                            NexioText(
                                text = if (detail.pageCount > 1) {
                                    "${detail.width}×${detail.height} · 共 ${detail.pageCount} 页 · PID ${detail.id}"
                                } else {
                                    "${detail.width}×${detail.height} · PID ${detail.id}"
                                },
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (detail.pageCount > 1) {
                    item {
                        FlatTextButton(
                            text = "开始阅读 · 共 ${detail.pageCount} 页",
                            onClick = { onOpenViewer(detail, pageIndex) },
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                item {
                    val multi = detail.pageCount > 1
                    FlatTextButton(
                        text = when {
                            saving -> saveResult ?: "保存中…"
                            multi -> "保存全部 · 共 ${detail.pageCount} 页"
                            else -> "保存原图到相册"
                        },
                        onClick = {
                            if (saving) return@FlatTextButton
                            saving = true
                            saveResult = null
                            scope.launch {
                                // 存的是 img-original 原图（不是 1200px 的 master）
                                val count = if (multi) detail.pageCount else 1
                                var ok = 0
                                repeat(count) { index ->
                                    saveResult = "保存中 ${index + 1} / $count"
                                    val result = ImageSaver.saveOriginal(
                                        context = context,
                                        candidates = PixivOriginal.candidates(detail.pageUrl(index), index),
                                        fileNameBase = "pixiv_${detail.id}_p$index",
                                    )
                                    if (result.isSuccess) ok++
                                }
                                saveResult = if (ok == count) {
                                    "已保存 $ok 张原图到相册 Pictures/NexioPixiv"
                                } else {
                                    "保存了 $ok / $count 张原图，其余失败"
                                }
                                saving = false
                            }
                        },
                        enabled = !saving,
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (detail.pageCount > 1) {
                    item {
                        FlatTextButton(
                            text = "只保存第 1 页",
                            onClick = {
                                if (saving) return@FlatTextButton
                                saving = true
                                saveResult = null
                                scope.launch {
                                    val result = ImageSaver.saveOriginal(
                                        context = context,
                                        candidates = PixivOriginal.candidates(detail.pageUrl(0), 0),
                                        fileNameBase = "pixiv_${detail.id}_p0",
                                    )
                                    saveResult = if (result.isSuccess) {
                                        "已保存第 1 页到相册 Pictures/NexioPixiv"
                                    } else {
                                        "保存失败：${result.exceptionOrNull()?.message}"
                                    }
                                    saving = false
                                }
                            },
                            enabled = !saving,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                saveResult?.let { text ->
                    item {
                        NexioText(
                            text = text,
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (related.isNotEmpty()) {
                    item { SmallTitle(text = "相关推荐") }
                    items(related.size) { i ->
                        com.nexio.pixiv.ui.components.IllustCard(
                            illust = related[i],
                            onClick = { onOpenDetail(related[i]) },
                        )
                    }
                }
                item { Box(modifier = Modifier.navigationBarsPadding().padding(bottom = 24.dp)) }
            }
        },
        overlay = { scrollBehavior, backdrop ->
            // 顶栏：渐进模糊条包着折叠标题栏（Nexio 同款结构），采内容层，滚动时图片在标题下虚化
            val material = rememberTopBarMaterialState(scrollBehavior)
            // 真机走 RenderEffect 分支，模糊层透明度只认 blurAlpha（maskAlpha 只管渐变遮罩）
            val blurAlpha = material.alpha()
            ProgressiveBlurTopBar(
                backdrop = backdrop,
                height = documentTopBarBlurHeight(),
                tintIntensity = 0.12f,
                blurAlpha = blurAlpha,
                maskAlpha = { blurAlpha },
                // 顶栏折叠/展开过程中采样内容在变，按滚动状态补录，模糊才不会停在旧帧
                resampleKey = resampleEpoch.intValue,
                // 折叠进度 / 滚动位移在 draw 阶段跟手重采样
                sampleTrack = {
                    scrollBehavior.state.heightOffset + scrollBehavior.edge.scrolledPx +
                        scrollBehavior.edge.overScrollPx
                },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                CollapsibleTopAppBar(
                    title = barTitle,
                    largeTitle = barTitle,
                    titleModifier = Modifier.padding(horizontal = 14.dp),
                    scrollBehavior = scrollBehavior,
                    materialState = material,
                    startAction = { backdropAlpha, shadowAlpha ->
                        IconButton(
                            onClick = onBack,
                            backdrop = backdrop,
                            icon = NexioIcons.ChevronBackward,
                            contentDescription = "返回",
                            performHapticFeedback = false,
                            iconSize = 25.dp,
                            iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    },
                    endAction = { backdropAlpha, shadowAlpha ->
                        IconButton(
                            onClick = { toggleStar() },
                            backdrop = backdrop,
                            icon = if (starred) NexioIcons.FavoritesFill else NexioIcons.Favorites,
                            contentDescription = if (starred) "取消星标" else "加星标",
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    },
                )
            }
        },
    )
}

/** 顶栏标题按字符数截断（折叠大标题 30sp，超过两行会顶出大片留白）。 */
private fun shortenForTopBar(title: String, maxChars: Int = 20): String =
    if (title.length <= maxChars) title else title.take(maxChars).trimEnd() + "…"
