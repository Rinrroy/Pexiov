package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.dropdown.MorphDropdownMenu
import com.haooz.nexioui.dropdown.MorphDropdownMenuItem
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.Download
import com.haooz.nexioui.icon.extended.Favorites
import com.haooz.nexioui.icon.extended.FavoritesFill
import com.haooz.nexioui.icon.extended.Share
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textbutton.TextButton
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.ImageSaver
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.ui.components.DetailPageBackdrop
import kotlinx.coroutines.launch

/** 糊条高度：有状态栏 64dp+状态栏，无状态栏（虚拟屏）120dp。 */
@Composable
private fun detailTopPadding(): androidx.compose.ui.unit.Dp {
    val statusBar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return if (statusBar > 0.dp) 64.dp + statusBar else 120.dp
}

/**
 * 作品二级预览页：
 * 顶栏 = 渐进模糊条 + 玻璃返回圆钮 + 收藏 MorphDropdownMenu（拖动后汇聚成圆）。
 */
@Composable
fun DetailScreen(
    illust: Illust,
    favorites: FavoritesStore,
    backdrop: GlassBackdrop,
    onBack: () -> Unit,
    onOpenViewer: (String) -> Unit,
    onOpenDetail: (Illust) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { PixivRepository() }
    var saving by remember { mutableStateOf(false) }
    var saveResult by remember { mutableStateOf<String?>(null) }
    var favMenu by remember { mutableStateOf(false) }
    val starred = favorites.contains(illust.id)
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

    DetailPageBackdrop(
        modifier = modifier,
        content = { whiteBackdrop ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = detailTopPadding()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AsyncImage(
                    model = illust.masterUrl,
                    contentDescription = illust.title,
                    contentScale = ContentScale.FillWidth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .continuousClip(20.dp)
                        .clickable { onOpenViewer(illust.masterUrl) },
                )

                Card {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        NexioText(text = illust.title, style = NexioTheme.textStyles.headline1)
                        NexioText(
                            text = "${illust.userName} · #${illust.rank} · ${illust.viewCount} 浏览",
                            style = NexioTheme.textStyles.footnote1,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                        NexioText(
                            text = illust.tags.joinToString("  ") { "#$it" },
                            style = NexioTheme.textStyles.footnote2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                        NexioText(
                            text = "${illust.width}×${illust.height} · 点击图片可放大",
                            style = NexioTheme.textStyles.footnote2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                TextButton(
                    text = if (saving) "保存中…" else "保存原图到相册",
                    onClick = {
                        if (saving) return@TextButton
                        saving = true
                        saveResult = null
                        scope.launch {
                            val result = ImageSaver.saveToGallery(
                                context = context,
                                url = illust.masterUrl,
                                fileName = "pixiv_${illust.id}_p0.jpg",
                            )
                            saveResult = if (result.isSuccess) "已保存到相册 Pictures/NexioPixiv" else "保存失败：${result.exceptionOrNull()?.message}"
                            saving = false
                        }
                    },
                    backdrop = whiteBackdrop,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth(),
                )

                saveResult?.let {
                    NexioText(
                        text = it,
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (related.isNotEmpty()) {
                    com.haooz.nexioui.smalltitle.SmallTitle(text = "相关推荐")
                    related.forEach { item ->
                        com.nexio.pixiv.ui.components.IllustCard(
                            illust = item,
                            onClick = { onOpenDetail(item) },
                        )
                    }
                }

                Box(modifier = Modifier.navigationBarsPadding().padding(bottom = 24.dp))
            }
        },
        overlay = { contentBackdrop, whiteBackdrop ->
            // 顶栏：渐进模糊 + 居中标题（采内容层，滚动时图片在标题下虚化）
            ProgressiveBlurTopBar(
                backdrop = contentBackdrop,
                tintIntensity = 0.12f,
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                NexioText(
                    text = illust.title,
                    style = NexioTheme.textStyles.headline2,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 15.dp, start = 72.dp, end = 72.dp),
                )
            }

            // 返回：玻璃圆钮
            IconButton(
                onClick = onBack,
                backdrop = contentBackdrop,
                icon = NexioIcons.ChevronBackward,
                contentDescription = "返回",
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(start = 12.dp, top = 4.dp),
            )

            // 收藏：MorphDropdownMenu，收起是圆钮，展开成菜单，拖回汇聚成圆
            // 外层 Box 负责定位（组件内部自己把面板对齐 TopEnd）
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    // 组件收起态自带 24dp 阴影 padding：右/上各抵消，圆钮才与返回钮同一水平线
                    .padding(end = 0.dp, top = 0.dp)
                    .offset(x = 12.dp, y = (-20).dp),
                contentAlignment = Alignment.TopEnd,
            ) {
            MorphDropdownMenu(
                show = favMenu,
                backdrop = contentBackdrop,
                triggerIcon = if (starred) NexioIcons.FavoritesFill else NexioIcons.Favorites,
                triggerContentDescription = "收藏",
                onDismiss = { favMenu = false },
                onExpand = { favMenu = true },
            ) {
                MorphDropdownMenuItem(
                    text = if (starred) "取消星标" else "加星标",
                    onClick = {
                        toggleStar()
                        favMenu = false
                    },
                )
                MorphDropdownMenuItem(
                    text = "保存原图",
                    onClick = {
                        favMenu = false
                        scope.launch {
                            ImageSaver.saveToGallery(
                                context = context,
                                url = illust.masterUrl,
                                fileName = "pixiv_${illust.id}_p0.jpg",
                            )
                        }
                    },
                )
            }
            }
        },
    )
}
