package com.nexio.pixiv.ui.screens

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Search
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.Image
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topbarmaterial.TopBarMaterialState
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.ContinuousCapsule
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.DownloadQueue
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.components.EditBarAction
import com.nexio.pixiv.ui.components.PexiovGlassActionBar
import com.nexio.pixiv.ui.components.formatCount
import com.nexio.pixiv.ui.components.quietClick

/** 让第一项跨过网格的内容边距，其他作品仍沿用双列网格的留白。 */
internal fun Modifier.bleedArtwork(edge: Dp) = layout { measurable, constraints ->
    val gutter = edge.roundToPx()
    val image = measurable.measure(constraints.offset(horizontal = gutter * 2))
    layout(constraints.maxWidth, image.height) { image.placeRelative(-gutter, 0) }
}

internal fun artworkFrameHeight(width: Dp, limit: Dp, ratio: Float): Dp {
    val validRatio = ratio.takeIf { it.isFinite() && it > 0f } ?: 0.7f
    // 最小可用高按横向 4:3（高为宽的 3/4）兜底，避免超宽图把主图压得过矮。
    return (width / validRatio).coerceAtLeast(width * 0.75f).coerceAtMost(limit)
}

/** 只由可见页控制系统栏。阅读器被盖住或出栈时还原手势条和系统手势行为。 */
@Composable
internal fun ArtworkSystemBars(
    lightStatusIcons: Boolean,
    immersive: Boolean = false,
    /** 变化时重新应用一次图标样式（比如看图器退出后恢复详情页自己的状态栏样式）。 */
    resetKey: Any? = null,
) {
    val window = LocalActivity.current?.window ?: return
    if (!LocalPageVisible.current) return
    val dark = NexioTheme.isDark
    DisposableEffect(window, lightStatusIcons, dark, resetKey) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !lightStatusIcons
        onDispose { controller.isAppearanceLightStatusBars = !dark }
    }
    if (immersive) {
        DisposableEffect(window) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            val previous = controller.systemBarsBehavior
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
            onDispose {
                controller.show(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior = previous
            }
        }
    }
}

@Composable
internal fun ArtworkTopBar(
    title: String,
    pastArtwork: Boolean,
    material: TopBarMaterialState,
    backdrop: GlassBackdrop,
    actionsAlpha: () -> Float = { 1f },
    onBack: () -> Unit,
    onOpenSearch: () -> Unit,
    onReturnToTop: () -> Unit,
    onTranslate: (() -> Unit)?,
    onViewCover: (() -> Unit)?,
) {
    val solid = material.alpha()
    Row(
        Modifier.fillMaxWidth().statusBarsPadding()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(start = 16.dp, end = 16.dp, bottom = (16f - 12f * solid).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.graphicsLayer { alpha = actionsAlpha() }) {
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
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Crossfade(
                targetState = pastArtwork,
                animationSpec = tween(durationMillis = 240),
                label = "artworkTopBarContent",
            ) { solidState ->
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (solidState) {
                        Row(
                            Modifier.heightIn(min = 42.dp).clip(ContinuousCapsule)
                                .clickable(
                                    interactionSource = null,
                                    indication = null,
                                    role = Role.Button,
                                    onClickLabel = t(R.string.back_top),
                                    onClick = onReturnToTop,
                                ),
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
        Row(
            modifier = Modifier.graphicsLayer { alpha = actionsAlpha() },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (onViewCover != null) {
                ImmersiveTopBarAction(
                    icon = NexioIcons.Image,
                    description = t(R.string.view_cover),
                    onClick = onViewCover,
                    backdrop = backdrop,
                    solid = solid,
                    iconSize = 24.dp,
                )
            }
            if (onTranslate != null) {
                ImmersiveTopBarAction(
                    icon = PexiovIcons.Translate,
                    description = t(R.string.manga_translation),
                    onClick = onTranslate,
                    backdrop = backdrop,
                    solid = solid,
                    iconSize = 24.dp,
                )
            }
            ImmersiveTopBarAction(
                icon = NexioIcons.Basic.Search,
                description = t(R.string.search),
                onClick = onOpenSearch,
                backdrop = backdrop,
                solid = solid,
                iconSize = 26.dp,
            )
        }
    }
}

/** 沉浸式顶栏圆钮：封面/主图上为半透明黑底白图标，滚过后过渡为 NexioUI 玻璃材质。 */
@Composable
internal fun ImmersiveTopBarAction(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    backdrop: GlassBackdrop,
    solid: Float,
    iconSize: Dp,
    iconOffset: DpOffset = DpOffset.Zero,
    performHapticFeedback: Boolean = true,
) {
    val colors = NexioTheme.colorScheme
    val scrim = Color.Black.copy(alpha = 0.34f * (1f - solid))
    IconButton(
        onClick = onClick,
        backdrop = backdrop,
        icon = icon,
        contentDescription = description,
        modifier = Modifier.background(scrim, ContinuousCapsule),
        iconSize = iconSize,
        iconOffset = iconOffset,
        backdropAlpha = solid,
        shadowAlpha = solid,
        iconTint = lerp(Color.White, colors.onSurface, solid),
        performHapticFeedback = performHapticFeedback,
    )
}

@Composable
internal fun ArtworkTitle(detail: Illust, expanded: Boolean, onToggle: (() -> Unit)?) {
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
            text = detail.title.ifBlank { "PID ${detail.id}" },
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
                label = "detailArrow",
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

@Composable
internal fun ArtworkStats(detail: Illust) {
    val muted = NexioTheme.colorScheme.onSurface.copy(alpha = 0.7f)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            ArtworkStat(PexiovIcons.Browse, t(R.string.local_ui_0103), detail.viewCount, Modifier.weight(1f, fill = false))
            ArtworkStat(PexiovIcons.Heart, t(R.string.like), detail.bookmarkCount, Modifier.weight(1f, fill = false))
            ArtworkStat(PexiovIcons.Like, t(R.string.like_work), detail.likeCount, Modifier.weight(1f, fill = false))
        }
        val meta = buildList {
            add(detail.typeLabel)
            if (detail.width > 0 && detail.height > 0) add("${detail.width} × ${detail.height}")
            detail.createDateLabel.takeIf { it.isNotEmpty() }?.let { add(it) }
            detail.ratingLabel?.let { add(it) }
            if (detail.aiType == 2) add(t(R.string.ai_generated))
        }
        NexioText(meta.joinToString("  ·  "), color = muted, style = NexioTheme.textStyles.footnote1)
    }
}

@Composable
private fun ArtworkStat(icon: ImageVector, label: String, count: Int, modifier: Modifier) {
    val ink = NexioTheme.colorScheme.onSurface
    Row(
        modifier = modifier.semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, label, Modifier.size(17.dp), tint = ink.copy(alpha = 0.62f))
        NexioText(
            text = formatCount(count),
            color = ink.copy(alpha = 0.82f),
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun DetailBottomBar(
    detail: Illust,
    pagerState: PagerState,
    favorites: FavoritesStore,
    backdrop: GlassBackdrop,
    liked: Boolean,
    liking: Boolean,
    onLike: () -> Unit,
    onNotice: (String) -> Unit,
    onShare: () -> Unit,
) {
    val dark = NexioTheme.isDark
    val starred = favorites.contains(detail.id)
    // 长按收藏开关：关掉后底栏只剩点按（收藏 / 点赞 / 下载 / 分享各管各的），长按不再进标签编辑弹层
    val longPressBookmark = AppSettings.longPressBookmark
    val haptics = LocalHapticFeedback.current
    fun enqueueDownload(allPages: Boolean) {
        if (detail.thumbUrl.isBlank()) {
            onNotice(t(R.string.no_original_image_url_available))
            return
        }
        if (detail.isUgoira) {
            val added = DownloadQueue.enqueueUgoiraGif(detail)
            val message = when {
                DownloadQueue.errorMessage.value != null -> t(R.string.download_history_retry)
                added == 0 -> t(R.string.this_ugoira_already_downloads)
                DownloadQueue.state.value.paused -> "${t(
                    R.string.added_download_queue,
                )} · ${t(R.string.animated_gif)} · ${t(R.string.paused)}"
                else -> "${t(R.string.added_download_queue)} · ${t(R.string.animated_gif)}"
            }
            onNotice(message)
            return
        }
        val count = detail.pageCount.coerceAtLeast(1)
        val indices = if (allPages) {
            (0 until count).toList()
        } else {
            listOf(pagerState.currentPage.coerceIn(0, count - 1))
        }
        val added = DownloadQueue.enqueue(detail, indices)
        val message = when {
            DownloadQueue.errorMessage.value != null -> t(R.string.download_history_retry)
            added == 0 -> t(R.string.pages_already_queued)
            DownloadQueue.state.value.paused -> I18n.quantity(R.plurals.queue_pages, added) + " · " + t(R.string.paused)
            else -> I18n.quantity(R.plurals.queue_pages, added)
        }
        onNotice(message)
    }
    val favoriteTint = when {
        !starred -> Color.Unspecified
        dark -> Color(0xFFFF7896)
        else -> Color(0xFFD33963)
    }
    val actions = listOf(
        EditBarAction(
            label = t(R.string.like),
            icon = if (starred) PexiovIcons.HeartFilled else PexiovIcons.Heart,
            tint = favoriteTint,
        ),
        EditBarAction(
            label = t(if (liked) R.string.local_ui_0034 else R.string.like_work),
            icon = if (liked) PexiovIcons.LikeFilled else PexiovIcons.Like,
            enabled = !liked && !liking,
            busy = liking,
            tint = if (liked) NexioTheme.colorScheme.primary else Color.Unspecified,
        ),
        EditBarAction(label = t(R.string.download), icon = PexiovIcons.Downloads),
        EditBarAction(label = t(R.string.share), icon = PexiovIcons.Share),
    )
    Box(modifier = Modifier.fillMaxWidth()) {
        PexiovGlassActionBar(
            actions = actions,
            showLabels = false,
            onAction = { index ->
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                when (index) {
                    0 -> favorites.quickBookmark(detail)
                    1 -> onLike()
                    2 -> enqueueDownload(allPages = false)
                    3 -> onShare()
                }
            },
            onLongClick = { index ->
                when (index) {
                    0 -> if (longPressBookmark) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        openBookmarkEditor(favorites, detail, backdrop)
                    }
                    2 -> {
                        // 长按下载：整份作品所有页一起入队
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        enqueueDownload(allPages = true)
                    }
                }
            },
            backdrop = backdrop,
        )
    }
}

@Composable
internal fun DetailAction(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    tint: Color = NexioTheme.colorScheme.onSurface,
    onLongClick: (() -> Unit)? = null,
    background: Color = Color.Transparent,
    enabled: Boolean = true,
    busy: Boolean = false,
    buttonSize: Dp = 48.dp,
    iconSize: Dp = 24.dp,
    iconOffset: DpOffset = DpOffset.Zero,
    backgroundInset: Dp = 5.dp,
) {
    Box(
        modifier = Modifier.size(buttonSize).clip(ContinuousCapsule)
            .combinedClickable(enabled = enabled, role = Role.Button, onLongClick = onLongClick, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(buttonSize - backgroundInset * 2).background(background, ContinuousCapsule),
            contentAlignment = Alignment.Center,
        ) {
            if (busy) {
                val busySize = iconSize - 4.dp
                CircularProgressIndicator(modifier = Modifier.size(busySize), strokeWidth = 2.dp, size = busySize)
            } else {
                Icon(
                    icon,
                    description,
                    Modifier.size(iconSize).offset(x = iconOffset.x, y = iconOffset.y),
                    tint = tint,
                )
            }
        }
    }
}
