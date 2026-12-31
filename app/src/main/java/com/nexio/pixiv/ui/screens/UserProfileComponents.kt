package com.nexio.pixiv.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridScope
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.dropdown.MorphDropdownMenu
import com.haooz.nexioui.dropdown.MorphDropdownMenuItem
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.More
import com.haooz.nexioui.material.NexioGlassStyle
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.surface.Surface
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.backdrop.shadow.glassShadow
import com.haooz.softglass.glass.BrightTone
import com.haooz.softglass.glass.CustomizeFill
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.ThemeFill
import com.haooz.softglass.glass.applySoftGlass
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ExternalOpen
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.PixivUser
import com.nexio.pixiv.data.UserMangaSeries
import com.nexio.pixiv.data.UserNovelSeries
import com.nexio.pixiv.data.UserProfile
import com.nexio.pixiv.data.UserRelationKind
import com.nexio.pixiv.data.UserRequestPlan
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.UserTab
import com.nexio.pixiv.ui.components.AuthorAvatar
import com.nexio.pixiv.ui.components.BioText
import com.nexio.pixiv.ui.components.ExpandableBioText
import com.nexio.pixiv.ui.components.FollowButton
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.StatPill
import com.nexio.pixiv.ui.components.TranslatePill
import com.nexio.pixiv.ui.components.UserPreviewCard
import com.nexio.pixiv.ui.components.formatCount
import com.nexio.pixiv.ui.components.quietClick
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import com.nexio.pixiv.ui.components.rememberTranslatedText
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import java.text.NumberFormat

internal data class UserImagePreview(
    val title: String,
    val url: String,
    val originRect: Rect = Rect.Zero,
    val aspectRatio: Float = 0f,
    val cropped: Boolean = true,
    val cornerRadiusPx: Float = 0f,
)

private val UserTabHeight = 36.dp

/** 预览图起点的根坐标矩形与图片宽高比；滚动时原地更新，不触发重组。 */
private class PreviewOrigin {
    var rect: Rect = Rect.Zero
    var aspectRatio: Float = 0f
}

/** 画师主页沉浸式头部：全幅背景（真实背景图，缺省用头像放大模糊兜底）/ 去卡片化身份资料 / 统计 / 简介。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UserProfileHeaderCard(
    userId: Long,
    profile: UserProfile?,
    worksCount: Int,
    onCopyUid: () -> Unit,
    onPreviewImage: (UserImagePreview) -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenRequests: () -> Unit,
    onOpenRelation: (UserRelationKind) -> Unit,
    modifier: Modifier = Modifier,
    hiddenPreviewUrl: String? = null,
    onMediaHeightChanged: (Int) -> Unit = {},
    onHeroLoaded: () -> Unit = {},
) {
    val scheme = NexioTheme.colorScheme
    val density = LocalDensity.current
    val avatarCornerRadiusPx = with(density) { 41.dp.toPx() }
    val isSelf = AuthManager.isLoggedIn && AuthManager.userId == userId
    val displayName = profile?.name?.takeIf { it.isNotBlank() } ?: t(R.string.artist_with_id).format(userId)
    val bannerUrl = profile?.backgroundImageUrl.orEmpty()
    val avatarUrl = profile?.avatarUrl.orEmpty()
    val hasBanner = bannerUrl.isNotBlank()
    val hasAvatar = avatarUrl.isNotBlank()
    val heroHeight = if (rememberIsPhoneLandscape()) 200.dp else 280.dp
    val bannerOrigin = remember(bannerUrl) { PreviewOrigin() }
    val avatarOrigin = remember(avatarUrl) { PreviewOrigin() }

    Box(modifier = modifier.fillMaxWidth().clipToBounds()) {
        // 背景主视觉：铺到状态栏与屏幕两侧
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(heroHeight)
                .clipToBounds()
                .onSizeChanged { onMediaHeightChanged(it.height) }
                .onGloballyPositioned { coords ->
                    val pos = coords.positionInRoot()
                    bannerOrigin.rect = Rect(
                        pos.x,
                        pos.y,
                        pos.x + coords.size.width,
                        pos.y + coords.size.height,
                    )
                }
                .then(
                    if (hasBanner) {
                        Modifier.clickable(role = Role.Button) {
                            onPreviewImage(
                                UserImagePreview(
                                    title = t(R.string.user_profile_banner_preview),
                                    url = bannerUrl,
                                    originRect = bannerOrigin.rect,
                                    aspectRatio = bannerOrigin.aspectRatio,
                                    cropped = true,
                                ),
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            when {
                hasBanner -> {
                    AsyncImage(
                        model = bannerUrl,
                        contentDescription = t(R.string.user_profile_banner_preview),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = if (hiddenPreviewUrl == bannerUrl) 0f else 1f },
                        onSuccess = { state ->
                            onHeroLoaded()
                            val drawable = state.result.drawable
                            val w = drawable.intrinsicWidth
                            val h = drawable.intrinsicHeight
                            if (w > 0 && h > 0) bannerOrigin.aspectRatio = w.toFloat() / h
                        },
                    )
                }
                hasAvatar -> {
                    // 没有个人背景图：用高清头像放大模糊做氛围底，再压一层主题色蒙版
                    AsyncImage(
                        model = avatarUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.25f
                                scaleY = 1.25f
                            }
                            .blur(24.dp, BlurredEdgeTreatment.Rectangle),
                        onSuccess = { onHeroLoaded() },
                    )
                    Box(Modifier.fillMaxSize().background(scheme.surface.copy(alpha = 0.22f)))
                }
                else -> {
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                0f to scheme.primary.copy(alpha = 0.38f),
                                0.55f to scheme.surfaceVariant,
                                1f to scheme.surface,
                            ),
                        ),
                    )
                }
            }

            // 顶部压暗保证状态栏 / 顶栏按钮可读，底部渐隐回页面底色让资料区自然落底
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.56f to Color.Transparent,
                        0.82f to scheme.surface.copy(alpha = 0.84f),
                        1f to scheme.surface,
                    ),
                ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = heroHeight - 58.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .quietClick(enabled = hasAvatar) {
                            onPreviewImage(
                                UserImagePreview(
                                    title = t(R.string.user_profile_avatar_preview),
                                    url = avatarUrl,
                                    originRect = avatarOrigin.rect,
                                    aspectRatio = avatarOrigin.aspectRatio.takeIf { it > 0.05f } ?: 1f,
                                    cropped = true,
                                    cornerRadiusPx = avatarCornerRadiusPx,
                                ),
                            )
                        }
                        .size(88.dp)
                        .shadow(8.dp, ContinuousCapsule, clip = false)
                        .clip(ContinuousCapsule)
                        .background(scheme.surface)
                        .padding(3.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(82.dp)
                            .graphicsLayer { alpha = if (hiddenPreviewUrl == avatarUrl) 0f else 1f }
                            .onGloballyPositioned { coords ->
                                val pos = coords.positionInRoot()
                                avatarOrigin.rect = Rect(
                                    pos.x,
                                    pos.y,
                                    pos.x + coords.size.width,
                                    pos.y + coords.size.height,
                                )
                            },
                    ) {
                        AuthorAvatar(
                            displayName,
                            avatarUrl,
                            82.dp,
                            onImageAspect = { avatarOrigin.aspectRatio = it },
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    NexioText(
                        text = displayName,
                        style = NexioTheme.textStyles.title2,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val handleText = buildString {
                        profile?.account?.takeIf { it.isNotBlank() }?.let {
                            append("@").append(it).append(" · ")
                        }
                        append("UID ").append(userId)
                    }
                    NexioText(
                        text = handleText,
                        style = NexioTheme.textStyles.footnote1,
                        color = scheme.onSurface.copy(alpha = 0.66f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(ContinuousCapsule)
                            .clickable(role = Role.Button, onClick = onCopyUid)
                            .padding(vertical = 2.dp),
                    )
                }
                if (!isSelf) {
                    // 交由 FollowButton 直接查询 /v1/user/follow/detail 作为唯一真源，
                    // 避免异步 profile 到达时覆盖用户刚点的关注操作或被匿名网页 isFollowed=false 误重置。
                    FollowButton(userId = userId)
                }
            }

            // 身份与关系徽章（仅在有值时展示，避免无谓占高）
            val badges = buildList {
                if (profile?.isOfficial == true) add(HeaderBadge(t(R.string.user_profile_badge_official), primary = true))
                if (profile?.isPremium == true) add(HeaderBadge(t(R.string.user_profile_badge_premium), primary = false))
                if (!isSelf && profile?.followedBack == true) {
                    add(HeaderBadge(t(R.string.user_profile_badge_follows_you), primary = true))
                }
                if (!isSelf && profile?.isMypixiv == true) {
                    add(HeaderBadge(t(R.string.user_profile_badge_mypixiv), primary = false))
                }
                if (profile?.isAcceptRequest == true) {
                    add(HeaderBadge(t(R.string.user_profile_badge_requests), primary = true, onClick = onOpenRequests))
                }
            }
            if (badges.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    badges.forEach { badge ->
                        ProfileBadgePill(text = badge.text, primary = badge.primary, onClick = badge.onClick)
                    }
                }
            }

            // 去卡片化统计栏：作品 / 关注 / 好P友 / 公开收藏，用细竖线分隔
            val followingCount = profile?.following ?: 0
            val mypixivCount = profile?.mypixivCount ?: 0
            val bookmarkCount = profile?.publicBookmarkCount ?: 0
            val stats = buildList {
                add(
                    UserStat(
                        value = formatCount(worksCount),
                        label = t(R.string.user_profile_stat_works),
                    ),
                )
                add(
                    UserStat(
                        value = formatCount(followingCount),
                        label = t(R.string.user_profile_stat_following),
                        onClick = if (followingCount > 0) {
                            { onOpenRelation(UserRelationKind.FOLLOWING) }
                        } else {
                            null
                        },
                    ),
                )
                if (mypixivCount > 0) {
                    add(
                        UserStat(
                            value = formatCount(mypixivCount),
                            label = t(R.string.user_profile_stat_mypixiv),
                            onClick = { onOpenRelation(UserRelationKind.MYPIXIV) },
                        ),
                    )
                }
                if (bookmarkCount > 0) {
                    add(
                        UserStat(
                            value = formatCount(bookmarkCount),
                            label = t(R.string.user_profile_stat_bookmarks),
                            onClick = onOpenBookmarks,
                        ),
                    )
                }
            }
            val showStats = worksCount > 0 || followingCount > 0 || mypixivCount > 0 || bookmarkCount > 0
            if (showStats) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    stats.forEachIndexed { index, stat ->
                        if (index > 0) {
                            Box(
                                Modifier
                                    .width(1.dp)
                                    .height(26.dp)
                                    .background(scheme.onSurface.copy(alpha = 0.08f)),
                            )
                        }
                        val cellModifier = Modifier
                            .weight(1f)
                            .then(
                                if (stat.onClick != null) {
                                    Modifier
                                        .continuousClip(12.dp)
                                        .clickable(role = Role.Button, onClick = stat.onClick)
                                } else {
                                    Modifier
                                },
                            )
                            .padding(vertical = 4.dp)
                        StatPill(
                            value = stat.value,
                            label = stat.label,
                            modifier = cellModifier,
                        )
                    }
                }
            }

            // 简介：默认 4 行，超出时在末行末尾跟主题色「更多」（无点击反馈）；搭配翻译与屏蔽
            val comment = profile?.comment?.takeIf { it.isNotBlank() }
            if (comment != null) {
                val bio = rememberTranslatedText(comment)
                var bioExpanded by remember(userId, comment) { mutableStateOf(false) }
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ExpandableBioText(
                        text = bio.text,
                        expanded = bioExpanded,
                        onToggle = { bioExpanded = !bioExpanded },
                        collapsedMaxLines = 4,
                        moreLabel = t(R.string.more),
                        collapseLabel = t(R.string.collapse),
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        TranslatePill(state = bio)
                        if (!isSelf) {
                            MuteActions(null, userId, profile?.name.orEmpty(), emptyList())
                        }
                    }
                }
            } else if (!isSelf) {
                MuteActions(null, userId, profile?.name.orEmpty(), emptyList())
            }
        }
    }
}

private data class UserStat(
    val value: String,
    val label: String,
    val onClick: (() -> Unit)? = null,
)

private data class HeaderBadge(
    val text: String,
    val primary: Boolean,
    val onClick: (() -> Unit)? = null,
)

@Composable
internal fun ProfileBadgePill(
    text: String,
    primary: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val scheme = NexioTheme.colorScheme
    val bg = if (primary) scheme.primary.copy(alpha = 0.12f) else scheme.onSurface.copy(alpha = 0.07f)
    val fg = if (primary) scheme.primary else scheme.onSurfaceVariant
    Box(
        modifier = Modifier
            .clip(ContinuousCapsule)
            .background(bg)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        NexioText(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
    }
}

/**
 * 画师主页分类切换条（横滑胶囊）：
 * - ≤ 3 个分类时等宽铺满（同 [KindSegmentedControl]）；
 * - ≥ 4 个分类时边缘出血横向滚动胶囊，自动把当前选中的分类滚进视口。
 * @param bleed 内联在瀑布流里时传外边距（16dp）向两侧出血；吸顶浮层里传 0dp
 * @param horizontalPadding 吸顶浮层在整屏宽度下需要自己留左右边距，内联时外层已有边距传 0dp
 */
@Composable
internal fun UserTabBar(
    tabs: List<UserTab>,
    selected: UserTab,
    counts: Map<UserTab, Int>,
    onSelect: (UserTab) -> Unit,
    modifier: Modifier = Modifier,
    bleed: androidx.compose.ui.unit.Dp = 16.dp,
    horizontalPadding: androidx.compose.ui.unit.Dp = 0.dp,
    contentPadding: androidx.compose.ui.unit.Dp = 16.dp,
    glassBackdrop: GlassBackdrop? = null,
) {
    val haptic = LocalHapticFeedback.current
    if (tabs.size <= 3) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPadding)
                .padding(vertical = 4.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tabs.forEach { tab ->
                UserTabPill(
                    label = userTabLabel(tab, counts[tab]),
                    selected = tab == selected,
                    onClick = {
                        if (tab != selected) {
                            haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                            onSelect(tab)
                        }
                    },
                    glassBackdrop = glassBackdrop,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        return
    }
    val selectedIndex = tabs.indexOf(selected).coerceAtLeast(0)
    val rowState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex)
    LaunchedEffect(selectedIndex, tabs.size) {
        if (selectedIndex in tabs.indices) {
            rowState.animateScrollToItem(selectedIndex)
        }
    }
    // LazyRow 会把内容裁到自己的视口边界。玻璃阴影需要 36dp 模糊范围，
    // 因此给玻璃胶囊上下各留 40dp 视口空间，再用垂直出血布局把视口向上提、
    // 把布局高度收回胶囊高度：阴影完整显示，同时不扩大可触摸/可滚动区域。
    val glassShadowBleed = 40.dp.takeIf { glassBackdrop != null }
    LazyRow(
        state = rowState,
        modifier = modifier
            .then(if (bleed > 0.dp) Modifier.bleedArtwork(bleed) else Modifier)
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .then(
                if (glassShadowBleed != null) {
                    Modifier.verticalDrawBleed(glassShadowBleed)
                } else {
                    Modifier
                },
            )
            .selectableGroup(),
        contentPadding = PaddingValues(
            start = contentPadding,
            end = contentPadding,
            top = glassShadowBleed ?: 0.dp,
            bottom = glassShadowBleed ?: 0.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(tabs, key = { _, tab -> tab.name }) { _, tab ->
            UserTabPill(
                label = userTabLabel(tab, counts[tab]),
                selected = tab == selected,
                onClick = {
                    if (tab != selected) {
                        haptic.performHapticFeedback(HapticFeedbackType.VirtualKey)
                        onSelect(tab)
                    }
                },
                glassBackdrop = glassBackdrop,
            )
        }
    }
}

/**
 * 让测量出来的内容向上、向下超出自身布局边界绘制，但布局上报高度只保留扣除后的主体高度。
 * 子内容按 [bleed] 向上偏移，视觉位置与未出血时一致；出血区域不参与命中测试。
 */
private fun Modifier.verticalDrawBleed(bleed: Dp): Modifier = layout { measurable, constraints ->
    val bleedPx = bleed.roundToPx()
    val placeable = measurable.measure(constraints)
    val reportedHeight = (placeable.height - bleedPx * 2).coerceAtLeast(0)
    layout(placeable.width, reportedHeight) {
        placeable.placeRelative(0, -bleedPx)
    }
}

/** 资料未就绪时的分类栏骨架：灰色胶囊占位，避免先闪 3 段默认分类再跳成真实分类。 */
@Composable
internal fun UserTabBarSkeleton(
    modifier: Modifier = Modifier,
    horizontalPadding: androidx.compose.ui.unit.Dp = 0.dp,
    glassBackdrop: GlassBackdrop? = null,
) {
    val placeholder = NexioTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(56.dp, 78.dp, 68.dp, 52.dp).forEach { width ->
            val pillModifier = Modifier
                .height(UserTabHeight)
                .width(width)
            if (glassBackdrop != null) {
                GlassCapsule(
                    backdrop = glassBackdrop,
                    modifier = pillModifier.capsuleGlassShadow(),
                    tinted = false,
                ) {
                    Box(Modifier.fillMaxSize())
                }
            } else {
                Box(
                    modifier = pillModifier
                        .clip(ContinuousCapsule)
                        .background(placeholder),
                )
            }
        }
    }
}

@Composable
private fun UserTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    glassBackdrop: GlassBackdrop? = null,
) {
    val scheme = NexioTheme.colorScheme
    val shape = remember { ContinuousCapsule() }
    val pillModifier = modifier
        .height(UserTabHeight)
        // 投影必须挂在 clip 外层，否则会被胶囊裁切掉；画法与顶栏圆钮的 glassShadow 一致。
        .then(if (glassBackdrop != null) Modifier.capsuleGlassShadow(shape) else Modifier)
        .clip(shape)
        .selectable(selected = selected, role = Role.Tab, onClick = onClick)
    val content: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .height(UserTabHeight)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            NexioText(
                text = label,
                fontSize = 14.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                color = if (selected) scheme.onPrimary else scheme.onSurface.copy(alpha = 0.78f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    when {
        glassBackdrop != null -> GlassCapsule(
            backdrop = glassBackdrop,
            modifier = pillModifier,
            tinted = selected,
        ) { content() }
        selected -> Surface(modifier = pillModifier, color = scheme.primary) { content() }
        else -> Surface(modifier = pillModifier, color = scheme.surfaceContainerHighest) { content() }
    }
}

/** 吸顶玻璃胶囊投影：复用顶栏圆钮同一套 glassShadow（24dp 模糊、10% 黑、2dp 外扩）。 */
private fun Modifier.capsuleGlassShadow(shape: Shape = ContinuousCapsule()): Modifier =
    glassShadow(
        binding = null,
        glassShape = { shape },
        radius = 24.dp,
        color = Color.Black.copy(alpha = 0.1f),
        offset = DpOffset.Zero,
        spread = 2.dp,
        padding = 36.dp,
    )

/** 吸顶悬浮时每个未选中分类胶囊各自的柔光玻璃底，保持内联态的独立胶囊造型。 */
@Composable
private fun GlassCapsule(
    backdrop: GlassBackdrop,
    modifier: Modifier = Modifier,
    tinted: Boolean = false,
    content: @Composable () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    val isDark = NexioTheme.isDark
    val effectsOn = AppMaterialSettings.glassEffectsEnabled()
    val glassBlur = AppMaterialSettings.glassBlurDp()
    val glassStyle = AppMaterialSettings.chromeGlassStyle(
        base = NexioGlassStyle,
        isDark = isDark,
        fill = if (tinted) CustomizeFill(scheme.primary) else ThemeFill,
        tone = BrightTone,
    )
    val shape = remember { ContinuousCapsule() }
    val shapeBlock: () -> Shape = remember(shape) { { shape } }
    val effects: GlassEffectScope.() -> Unit = remember(effectsOn, glassBlur, glassStyle) {
        {
            if (effectsOn) {
                blur(glassBlur.dp.toPx())
                runtimeShaderEffect(
                    key = "UserTabPillGlass",
                    shaderString = SOFT_GLASS_LIVE_SHADER,
                    uniformShaderName = "content",
                ) {
                    applySoftGlass(style = glassStyle, width = size.width, height = size.height)
                }
            }
        }
    }
    val solidSurfaceColor = when {
        tinted -> scheme.primary
        !isDark -> Color.White.copy(alpha = AppMaterialSettings.solidSurfaceAlpha(0.6f))
        else -> Color(0xFF121212).copy(alpha = AppMaterialSettings.solidSurfaceAlpha(0.54f))
    }
    val solidSurface: DrawScope.() -> Unit = remember(solidSurfaceColor) {
        { drawRect(solidSurfaceColor) }
    }
    Box(
        modifier = modifier.drawBackdrop(
            backdrop = backdrop,
            shape = shapeBlock,
            effects = effects,
            shadow = null,
            onDrawSurface = if (effectsOn) null else solidSurface,
            melt = false,
        ),
        propagateMinConstraints = true,
    ) {
        content()
    }
}

internal fun userTabLabel(tab: UserTab, count: Int?): String {
    val base = when (tab) {
        UserTab.ILLUST -> t(R.string.illustration)
        UserTab.MANGA -> t(R.string.manga)
        UserTab.MANGA_SERIES -> t(R.string.manga_series)
        UserTab.NOVEL -> t(R.string.novel)
        UserTab.NOVEL_SERIES -> t(R.string.novel_series)
        UserTab.BOOKMARKS -> t(R.string.bookmark)
        UserTab.REQUESTS -> t(R.string.user_profile_tab_requests)
        UserTab.PROFILE -> t(R.string.user_profile_tab_about)
    }
    return if (count != null && count > 0) "$base ${formatCount(count)}" else base
}

/** 漫画系列卡片（对齐 Pexiov NovelCard / SeriesScreen 风格）：封面 + 标题 + 话数与日期 + 简介。 */
@Composable
internal fun UserMangaSeriesCard(
    series: UserMangaSeries,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = NexioTheme.colorScheme
    Card(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (series.coverUrl.isNotBlank()) {
                AsyncImage(
                    model = series.coverUrl,
                    contentDescription = series.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(108.dp)
                        .height(74.dp)
                        .continuousClip(12.dp)
                        .background(scheme.surfaceVariant),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                NexioText(
                    text = series.title.ifBlank { "${t(R.string.manga_series)} #${series.id}" },
                    style = NexioTheme.textStyles.body1,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (series.workCount > 0) {
                        ProfileBadgePill(
                            text = I18n.quantity(R.plurals.user_profile_series_episodes, series.workCount),
                            primary = true,
                        )
                    }
                    series.createDate.take(10).takeIf { it.length == 10 }?.let { date ->
                        NexioText(
                            text = date,
                            style = NexioTheme.textStyles.footnote2,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
                if (series.caption.isNotBlank()) {
                    NexioText(
                        text = series.caption,
                        style = NexioTheme.textStyles.footnote2,
                        color = scheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 小说系列卡片：封面（如有）+ 标题 + 篇数 / 字数 / 预计阅读时长 / 完结与原创标记 + 简介。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UserNovelSeriesCard(
    series: UserNovelSeries,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = NexioTheme.colorScheme
    Card(modifier = modifier.fillMaxWidth(), onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (series.coverUrl.isNotBlank()) {
                AsyncImage(
                    model = series.coverUrl,
                    contentDescription = series.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(72.dp)
                        .height(100.dp)
                        .continuousClip(12.dp)
                        .background(scheme.surfaceVariant),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                NexioText(
                    text = series.title.ifBlank { "${t(R.string.novel_series)} #${series.id}" },
                    style = NexioTheme.textStyles.body1,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (series.contentCount > 0) {
                        ProfileBadgePill(
                            text = I18n.quantity(R.plurals.user_profile_series_chapters, series.contentCount),
                            primary = true,
                        )
                    }
                    if (series.totalCharacterCount > 0) {
                        ProfileBadgePill(
                            text = t(R.string.novel_character_count, series.totalCharacterCount),
                        )
                    }
                    val minutes = series.estimatedMinutes
                    if (minutes > 0) {
                        ProfileBadgePill(
                            text = t(R.string.user_profile_series_reading_time, minutes),
                        )
                    }
                    if (series.isConcluded) {
                        ProfileBadgePill(text = t(R.string.user_profile_series_concluded))
                    }
                    if (series.isOriginal) {
                        ProfileBadgePill(text = t(R.string.original))
                    }
                }
                if (series.caption.isNotBlank()) {
                    NexioText(
                        text = series.caption,
                        style = NexioTheme.textStyles.footnote2,
                        color = scheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 约稿方案卡片（对齐 FanboxPostCard / FanboxPlanCard 风格）：封面 + 标题与价格 + 简介 + 接受类型标签。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UserRequestPlanCard(
    plan: UserRequestPlan,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = NexioTheme.colorScheme
    val priceText = remember(plan.standardPrice) {
        if (plan.standardPrice > 0) {
            t(R.string.user_profile_request_price, NumberFormat.getInstance().format(plan.standardPrice))
        } else {
            ""
        }
    }
    Card(modifier = modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp), onClick = onClick) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (plan.coverUrl.isNotBlank()) {
                AsyncImage(
                    model = plan.coverUrl,
                    contentDescription = plan.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f)
                        .heightIn(max = 200.dp)
                        .background(scheme.surfaceVariant),
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    NexioText(
                        text = plan.title.ifBlank { "${t(R.string.user_profile_tab_requests)} #${plan.id}" },
                        style = NexioTheme.textStyles.body1,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (priceText.isNotEmpty()) {
                        ProfileBadgePill(text = priceText, primary = true)
                    }
                }
                val flags = buildList {
                    if (plan.acceptIllust) add(t(R.string.illustration) to true)
                    if (plan.acceptManga) add(t(R.string.manga) to true)
                    if (plan.acceptUgoira) add(t(R.string.ugoira) to true)
                    if (plan.acceptNovel) add(t(R.string.novel) to true)
                    if (plan.acceptAdult) add(t(R.string.user_profile_request_adult) to true)
                    if (plan.acceptAnonymous) add(t(R.string.anonymous) to false)
                    if (plan.aiType == 2) add(t(R.string.user_profile_request_ai) to false)
                }
                if (flags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        flags.forEach { (label, primary) ->
                            ProfileBadgePill(text = label, primary = primary)
                        }
                    }
                }
                if (plan.description.isNotBlank()) {
                    NexioText(
                        text = plan.description,
                        style = NexioTheme.textStyles.footnote1,
                        color = scheme.onSurfaceVariant,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                NexioText(
                    text = "${t(R.string.user_profile_request_open_web)} →",
                    style = NexioTheme.textStyles.footnote2,
                    color = scheme.primary,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/**
 * 资料页签内容（直接发射为网格 FullLine 项，零嵌套滚动）。
 * 已移除与头部重复的简介、UID / 账号、会员状态、关注 / 好P友数量入口和 pixiv 主页链接；
 * 顺序调整为：基本信息 → 创作环境 → 社交与链接 → 相关画师。
 */
internal fun LazyStaggeredGridScope.userProfileInfoItems(
    userId: Long,
    profile: UserProfile?,
    relatedArtists: List<PixivUser>,
    relatedLoading: Boolean,
    relatedFailed: Boolean,
    onRetryRelated: () -> Unit,
    onPreviewImage: (UserImagePreview) -> Unit,
    hiddenPreviewUrl: String? = null,
    onOpenUser: (Long) -> Unit,
    onOpenRelation: (UserRelationKind) -> Unit,
) {
    // 1. 基本信息：只保留头部没有的字段，两列图标 + 文字磁贴
    val basicCells = buildBasicInfoCells(profile)
    if (basicCells.isNotEmpty()) {
        item(key = "profile-basic", span = StaggeredGridItemSpan.FullLine) {
            SettingsGroup(title = t(R.string.user_profile_section_basic)) {
                ProfileInfoGrid(basicCells)
            }
        }
    }

    // 2. 创作环境 / 工作台（仅在作者填写过任意项或上传过工作台照片时显示）
    val workspace = profile?.workspace
    if (workspace != null && !workspace.isEmpty) {
        item(key = "profile-workspace", span = StaggeredGridItemSpan.FullLine) {
            val photoOrigin = remember(workspace.imageUrl) { PreviewOrigin() }
            val photoCornerRadiusPx = with(LocalDensity.current) { 14.dp.toPx() }
            val fields = buildList {
                if (workspace.pc.isNotBlank()) {
                    add(ProfileInfoCell(PexiovIcons.PcTower, t(R.string.user_profile_workspace_pc), workspace.pc))
                }
                if (workspace.desktop.isNotBlank()) {
                    add(ProfileInfoCell(PexiovIcons.PcTower, t(R.string.user_profile_workspace_desktop), workspace.desktop))
                }
                if (workspace.monitor.isNotBlank()) {
                    add(ProfileInfoCell(PexiovIcons.Display, t(R.string.user_profile_workspace_monitor), workspace.monitor))
                }
                if (workspace.tablet.isNotBlank()) {
                    add(ProfileInfoCell(PexiovIcons.Tablet, t(R.string.user_profile_workspace_tablet), workspace.tablet))
                }
                if (workspace.mouse.isNotBlank()) {
                    add(ProfileInfoCell(PexiovIcons.Mouse, t(R.string.user_profile_workspace_mouse), workspace.mouse))
                }
                if (workspace.scanner.isNotBlank()) {
                    add(ProfileInfoCell(PexiovIcons.Scan, t(R.string.user_profile_workspace_scanner), workspace.scanner))
                }
                if (workspace.printer.isNotBlank()) {
                    add(ProfileInfoCell(PexiovIcons.Printer, t(R.string.user_profile_workspace_printer), workspace.printer))
                }
                if (workspace.tool.isNotBlank()) {
                    add(ProfileInfoCell(PexiovIcons.Pen, t(R.string.user_profile_workspace_tool), workspace.tool))
                }
                if (workspace.desk.isNotBlank()) {
                    add(ProfileInfoCell(PexiovIcons.Desk, t(R.string.user_profile_workspace_desk), workspace.desk))
                }
                if (workspace.chair.isNotBlank()) {
                    add(ProfileInfoCell(PexiovIcons.Chair, t(R.string.user_profile_workspace_chair), workspace.chair))
                }
                if (workspace.music.isNotBlank()) {
                    add(ProfileInfoCell(PexiovIcons.Music, t(R.string.user_profile_workspace_music), workspace.music))
                }
            }
            SettingsGroup(title = t(R.string.user_profile_section_workspace)) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (workspace.imageUrl.isNotBlank()) {
                        AsyncImage(
                            model = workspace.imageUrl,
                            contentDescription = t(R.string.user_profile_workspace_photo),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(16f / 9f)
                                .onGloballyPositioned { coords ->
                                    val pos = coords.positionInRoot()
                                    photoOrigin.rect = Rect(
                                        pos.x,
                                        pos.y,
                                        pos.x + coords.size.width,
                                        pos.y + coords.size.height,
                                    )
                                }
                                .continuousClip(14.dp)
                                .background(NexioTheme.colorScheme.surfaceVariant)
                                .graphicsLayer { alpha = if (hiddenPreviewUrl == workspace.imageUrl) 0f else 1f }
                                .clickable(role = Role.Button) {
                                    onPreviewImage(
                                        UserImagePreview(
                                            title = t(R.string.user_profile_workspace_photo),
                                            url = workspace.imageUrl,
                                            originRect = photoOrigin.rect,
                                            aspectRatio = photoOrigin.aspectRatio,
                                            cropped = true,
                                            cornerRadiusPx = photoCornerRadiusPx,
                                        ),
                                    )
                                },
                            onSuccess = { state ->
                                val drawable = state.result.drawable
                                val w = drawable.intrinsicWidth
                                val h = drawable.intrinsicHeight
                                if (w > 0 && h > 0) photoOrigin.aspectRatio = w.toFloat() / h
                            },
                        )
                    }
                    if (fields.isNotEmpty()) {
                        ProfileInfoGrid(cells = fields, contentPadding = PaddingValues(0.dp))
                    }
                    if (workspace.comment.isNotBlank()) {
                        ProfileInfoWideTile(
                            cell = ProfileInfoCell(
                                PexiovIcons.Comment,
                                t(R.string.user_profile_workspace_comment),
                                workspace.comment,
                            ),
                        )
                    }
                }
            }
        }
    }

    // 3. 社交与外链（只列作者填写的外部账号，不再重复 pixiv 主页链接）
    val links = profile?.socialLinks.orEmpty().filter { it.label.isNotBlank() && it.url.isNotBlank() }
    if (links.isNotEmpty()) {
        item(key = "profile-links", span = StaggeredGridItemSpan.FullLine) {
            val context = LocalContext.current
            SettingsGroup(title = t(R.string.user_profile_section_links)) {
                links.forEachIndexed { index, link ->
                    if (index > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ProfileLinkRow(
                        title = link.label,
                        url = link.url,
                        modifier = Modifier.preferenceClip(rowPositionOf(index, links.size)),
                        onClick = { ExternalOpen.open(context, link.url) },
                    )
                }
            }
        }
    }

    // 4. 相关画师内联预览（登录后展示前 4 位，点「查看全部」进入完整分页列表）
    if (AuthManager.isLoggedIn) {
        if (relatedArtists.isNotEmpty()) {
            item(key = "profile-related-head", span = StaggeredGridItemSpan.FullLine) {
                ArtworkSectionHeader(
                    title = t(R.string.user_profile_section_related),
                    action = t(R.string.all),
                    onAction = { onOpenRelation(UserRelationKind.RELATED) },
                )
            }
            val preview = relatedArtists.take(4)
            items(
                count = preview.size,
                key = { index -> "rel-${preview[index].userId}" },
                span = { StaggeredGridItemSpan.FullLine },
            ) { index ->
                val user = preview[index]
                UserPreviewCard(
                    name = user.name,
                    userId = user.userId,
                    avatarUrl = user.avatarUrl,
                    previews = user.previews,
                    account = user.account,
                    isFollowed = user.isFollowed,
                    onClick = { onOpenUser(user.userId) },
                )
            }
        } else if (relatedLoading) {
            item(key = "profile-related-loading", span = StaggeredGridItemSpan.FullLine) {
                LoadingNote()
            }
        } else if (relatedFailed) {
            item(key = "profile-related-retry", span = StaggeredGridItemSpan.FullLine) {
                RetryNote(onRetry = onRetryRelated)
            }
        }
    }
}

private data class ProfileInfoCell(
    val icon: ImageVector,
    val label: String,
    val value: String,
)

/** 两列图标 + 文字资料磁贴；奇数项最后一行左对齐。 */
@Composable
private fun ProfileInfoGrid(
    cells: List<ProfileInfoCell>,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(12.dp),
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(contentPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        cells.chunked(2).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { cell ->
                    ProfileInfoTile(cell = cell, modifier = Modifier.weight(1f).fillMaxHeight())
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ProfileInfoTile(
    cell: ProfileInfoCell,
    modifier: Modifier = Modifier,
    valueMaxLines: Int = 2,
) {
    val scheme = NexioTheme.colorScheme
    Row(
        modifier = modifier
            .continuousClip(14.dp)
            .background(scheme.onSurface.copy(alpha = 0.045f))
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(
            imageVector = cell.icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = scheme.primary.copy(alpha = 0.88f),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            NexioText(
                text = cell.label,
                fontSize = 11.sp,
                color = scheme.onSurfaceVariant.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            NexioText(
                text = cell.value,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
                maxLines = valueMaxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** 创作环境备注这类长文本：图标 + 标签 + 多行内容，占满一行。 */
@Composable
private fun ProfileInfoWideTile(cell: ProfileInfoCell) {
    val scheme = NexioTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .continuousClip(14.dp)
            .background(scheme.onSurface.copy(alpha = 0.045f))
            .padding(horizontal = 11.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(
            imageVector = cell.icon,
            contentDescription = null,
            modifier = Modifier.padding(top = 2.dp).size(18.dp),
            tint = scheme.primary.copy(alpha = 0.88f),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            NexioText(
                text = cell.label,
                fontSize = 11.sp,
                color = scheme.onSurfaceVariant.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            NexioText(
                text = cell.value,
                fontSize = 14.sp,
                color = scheme.onSurface,
                lineHeight = 20.sp,
            )
        }
    }
}

@Composable
private fun ProfileLinkRow(
    title: String,
    url: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Icon(
            imageVector = PexiovIcons.Links,
            contentDescription = null,
            modifier = Modifier.size(19.dp),
            tint = scheme.primary.copy(alpha = 0.88f),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            NexioText(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            NexioText(
                text = url,
                fontSize = 12.sp,
                color = scheme.onSurfaceVariant.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = NexioIcons.ChevronForward,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = scheme.onSurfaceVariant.copy(alpha = 0.68f),
        )
    }
}

private fun buildBasicInfoCells(profile: UserProfile?): List<ProfileInfoCell> {
    val cells = ArrayList<ProfileInfoCell>(4)
    if (profile == null) return cells
    profile.gender?.takeIf { it.isNotBlank() }?.let { raw ->
        val display = formatGender(raw)
        if (display.isNotBlank()) {
            cells += ProfileInfoCell(PexiovIcons.Profile, t(R.string.user_profile_field_gender), display)
        }
    }
    profile.region?.takeIf { it.isNotBlank() }?.let { region ->
        cells += ProfileInfoCell(PexiovIcons.Network, t(R.string.user_profile_field_region), region)
    }
    formatBirthday(profile).takeIf { it.isNotBlank() }?.let { birthday ->
        cells += ProfileInfoCell(PexiovIcons.Calendar, t(R.string.user_profile_field_birthday), birthday)
    }
    profile.job?.takeIf { it.isNotBlank() }?.let { job ->
        cells += ProfileInfoCell(PexiovIcons.Work, t(R.string.user_profile_field_job), job)
    }
    return cells
}

internal fun formatGender(raw: String): String = when (raw.trim().lowercase()) {
    "male", "1" -> t(R.string.user_profile_field_gender_male)
    "female", "2" -> t(R.string.user_profile_field_gender_female)
    "0", "" -> ""
    else -> raw.trim()
}

internal fun formatBirthday(profile: UserProfile?): String {
    if (profile == null) return ""
    if (profile.birth.isNotBlank()) return profile.birth
    return listOfNotNull(
        profile.birthYear.takeIf { it > 0 }?.toString(),
        profile.birthDay.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
}

internal fun rowPositionOf(index: Int, total: Int): RowPosition = when {
    total <= 1 -> RowPosition.Single
    index == 0 -> RowPosition.First
    index == total - 1 -> RowPosition.Last
    else -> RowPosition.Middle
}

/** 顶栏「更多」MorphDropdownMenu：收起态圆钮随头部材质从半透明黑底过渡到玻璃，展开时本身形变为菜单面板。 */
@Composable
internal fun UserMoreMenu(
    show: Boolean,
    backdrop: GlassBackdrop,
    fraction: Animatable<Float, *>,
    solid: Float,
    onDismiss: () -> Unit,
    onExpand: () -> Unit,
    onShare: () -> Unit,
    onCopyUid: () -> Unit,
    onCopyLink: () -> Unit,
    onOpenBrowser: () -> Unit,
    onRefresh: () -> Unit,
) {
    val scheme = NexioTheme.colorScheme
    MorphDropdownMenu(
        show = show,
        backdrop = backdrop,
        fraction = fraction,
        onDismiss = onDismiss,
        onExpand = onExpand,
        triggerIcon = NexioIcons.More,
        triggerIconSize = 24.dp,
        triggerContentDescription = t(R.string.more),
        triggerTint = androidx.compose.ui.graphics.lerp(Color.White, scheme.onSurface, solid),
        triggerBackground = Color.Black.copy(alpha = 0.34f * (1f - solid)),
        materialAlpha = solid,
    ) {
        MorphDropdownMenuItem(
            text = t(R.string.user_profile_share),
            onClick = onShare,
        )
        MorphDropdownMenuItem(
            text = t(R.string.user_profile_copy_uid),
            onClick = onCopyUid,
        )
        MorphDropdownMenuItem(
            text = t(R.string.copy_link),
            onClick = onCopyLink,
        )
        MorphDropdownMenuItem(
            text = t(R.string.open_browser),
            onClick = onOpenBrowser,
        )
        MorphDropdownMenuItem(
            text = t(R.string.user_profile_refresh),
            onClick = onRefresh,
        )
    }
}
