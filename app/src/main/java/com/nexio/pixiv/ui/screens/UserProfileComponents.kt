package com.nexio.pixiv.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.smalltitle.SmallTitle
import com.haooz.nexioui.surface.Surface
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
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
import com.nexio.pixiv.ui.UserTab
import com.nexio.pixiv.ui.components.AuthorAvatar
import com.nexio.pixiv.ui.components.BioText
import com.nexio.pixiv.ui.components.ExpandToggle
import com.nexio.pixiv.ui.components.FollowButton
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.StatPill
import com.nexio.pixiv.ui.components.TranslatePill
import com.nexio.pixiv.ui.components.UserPreviewCard
import com.nexio.pixiv.ui.components.formatCount
import com.nexio.pixiv.ui.components.quietClick
import com.nexio.pixiv.ui.components.rememberTranslatedText
import java.text.NumberFormat

internal data class UserImagePreview(
    val title: String,
    val url: String,
)

private val UserTabHeight = 36.dp

/** 画师主页头部卡片：封面图 / 头像与身份 / 状态徽章 / 统计条 / 可展开完整简介与翻译 / 屏蔽入口。 */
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
) {
    val scheme = NexioTheme.colorScheme
    val isSelf = AuthManager.isLoggedIn && AuthManager.userId == userId
    val displayName = profile?.name?.takeIf { it.isNotBlank() } ?: t(R.string.artist_with_id).format(userId)
    val bannerUrl = profile?.backgroundImageUrl.orEmpty()
    val avatarUrl = profile?.avatarUrl.orEmpty()

    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
        Column(modifier = Modifier.fillMaxWidth().animateContentSize(tween(220))) {
            if (bannerUrl.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1620f / 580f)
                        .heightIn(max = 188.dp)
                        .clickable(role = Role.Button) {
                            onPreviewImage(UserImagePreview(t(R.string.user_profile_banner_preview), bannerUrl))
                        },
                ) {
                    AsyncImage(
                        model = bannerUrl,
                        contentDescription = t(R.string.user_profile_banner_preview),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(44.dp)
                            .background(
                                Brush.verticalGradient(
                                    0f to scheme.surfaceContainer.copy(alpha = 0f),
                                    1f to scheme.surfaceContainer,
                                ),
                            ),
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier.quietClick(enabled = avatarUrl.isNotBlank()) {
                            onPreviewImage(UserImagePreview(t(R.string.user_profile_avatar_preview), avatarUrl))
                        },
                    ) {
                        AuthorAvatar(displayName, avatarUrl, 60.dp)
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        NexioText(
                            text = displayName,
                            style = NexioTheme.textStyles.title3,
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
                            style = NexioTheme.textStyles.footnote2,
                            color = scheme.onSurfaceVariant,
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

                // 统计栏：作品 / 关注 / 好P友 / 公开收藏
                val followingCount = profile?.following ?: 0
                val mypixivCount = profile?.mypixivCount ?: 0
                val bookmarkCount = profile?.publicBookmarkCount ?: 0
                val showStats = worksCount > 0 || followingCount > 0 || mypixivCount > 0 || bookmarkCount > 0
                if (showStats) {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatPill(
                            value = formatCount(worksCount),
                            label = t(R.string.user_profile_stat_works),
                            modifier = Modifier.weight(1f).padding(vertical = 2.dp),
                        )
                        StatPill(
                            value = formatCount(followingCount),
                            label = t(R.string.user_profile_stat_following),
                            modifier = Modifier
                                .weight(1f)
                                .continuousClip(12.dp)
                                .then(
                                    if (followingCount > 0) {
                                        Modifier.clickable(role = Role.Button) { onOpenRelation(UserRelationKind.FOLLOWING) }
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(vertical = 2.dp),
                        )
                        if (mypixivCount > 0) {
                            StatPill(
                                value = formatCount(mypixivCount),
                                label = t(R.string.user_profile_stat_mypixiv),
                                modifier = Modifier
                                    .weight(1f)
                                    .continuousClip(12.dp)
                                    .clickable(role = Role.Button) { onOpenRelation(UserRelationKind.MYPIXIV) }
                                    .padding(vertical = 2.dp),
                            )
                        }
                        if (bookmarkCount > 0) {
                            StatPill(
                                value = formatCount(bookmarkCount),
                                label = t(R.string.user_profile_stat_bookmarks),
                                modifier = Modifier
                                    .weight(1f)
                                    .continuousClip(12.dp)
                                    .clickable(role = Role.Button, onClick = onOpenBookmarks)
                                    .padding(vertical = 2.dp),
                            )
                        }
                    }
                }

                // 简介：默认 4 行，超出时给出 Pexiov 同款「展开简介 / 收起」胶囊；搭配翻译与屏蔽
                val comment = profile?.comment?.takeIf { it.isNotBlank() }
                if (comment != null) {
                    HorizontalDivider()
                    val bio = rememberTranslatedText(comment)
                    var bioExpanded by remember(userId, comment) { mutableStateOf(false) }
                    var bioOverflow by remember(userId, bio.text) { mutableStateOf(false) }
                    BioText(
                        text = bio.text,
                        maxLines = if (bioExpanded) Int.MAX_VALUE else 4,
                        onTextLayout = { result ->
                            if (!bioExpanded) bioOverflow = result.hasVisualOverflow
                        },
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (bioOverflow || bioExpanded) {
                            ExpandToggle(
                                expanded = bioExpanded,
                                onToggle = { bioExpanded = !bioExpanded },
                            )
                        }
                        TranslatePill(state = bio)
                        if (!isSelf) {
                            MuteActions(null, userId, profile.name, emptyList())
                        }
                    }
                } else if (!isSelf) {
                    MuteActions(null, userId, profile?.name.orEmpty(), emptyList())
                }
            }
        }
    }
}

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
 * 画师主页分类切换条：
 * - ≤ 3 个分类时等宽铺满（同 [KindSegmentedControl]）；
 * - ≥ 4 个分类时边缘出血横向滚动胶囊，自动把当前选中的分类滚进视口。
 */
@Composable
internal fun UserTabBar(
    tabs: List<UserTab>,
    selected: UserTab,
    counts: Map<UserTab, Int>,
    onSelect: (UserTab) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    if (tabs.size <= 3) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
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
                    modifier = Modifier.weight(1f),
                )
            }
        }
        return
    }
    val rowState = rememberLazyListState()
    val selectedIndex = tabs.indexOf(selected).coerceAtLeast(0)
    LaunchedEffect(selectedIndex, tabs.size) {
        if (selectedIndex in tabs.indices) {
            rowState.animateScrollToItem(selectedIndex)
        }
    }
    LazyRow(
        state = rowState,
        modifier = Modifier
            .bleedArtwork(16.dp)
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .selectableGroup(),
        contentPadding = PaddingValues(horizontal = 16.dp),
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
            )
        }
    }
}

@Composable
private fun UserTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = NexioTheme.colorScheme
    Surface(
        modifier = modifier
            .height(UserTabHeight)
            .clip(ContinuousRoundedRectangle(20.dp))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        color = if (selected) scheme.primary else scheme.surfaceVariant,
    ) {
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
                color = if (selected) scheme.onPrimary else scheme.onSurface.copy(alpha = 0.72f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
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
 * 资料页签内容（直接发射为网格 FullLine 项，零嵌套滚动）：
 * 完整个人简介 + 社交外链 + 基本信息 + 创作环境（含工作台照片）+ 社交关系入口 + 相关画师预览。
 */
internal fun LazyStaggeredGridScope.userProfileInfoItems(
    userId: Long,
    profile: UserProfile?,
    relatedArtists: List<PixivUser>,
    relatedLoading: Boolean,
    relatedFailed: Boolean,
    onRetryRelated: () -> Unit,
    onCopyText: (label: String, value: String, toast: String) -> Unit,
    onPreviewImage: (UserImagePreview) -> Unit,
    onOpenUser: (Long) -> Unit,
    onOpenRelation: (UserRelationKind) -> Unit,
) {
    // 1. 完整个人简介（不截断）
    item(key = "profile-bio", span = StaggeredGridItemSpan.FullLine) {
        val comment = profile?.comment?.takeIf { it.isNotBlank() }
        SettingsGroup(title = t(R.string.user_profile_section_bio)) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (comment != null) {
                    val bio = rememberTranslatedText(comment)
                    BioText(text = bio.text, maxLines = Int.MAX_VALUE)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TranslatePill(state = bio)
                        ProfileBadgePill(
                            text = t(R.string.user_profile_copy_bio),
                            onClick = {
                                onCopyText("bio", comment, t(R.string.user_profile_bio_copied))
                            },
                        )
                    }
                } else {
                    NexioText(
                        text = t(R.string.user_profile_no_bio),
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    // 2. 社交与外链（社交账号 + 个人网站 + pixiv 主页）
    item(key = "profile-links", span = StaggeredGridItemSpan.FullLine) {
        val context = LocalContext.current
        val links = buildList {
            profile?.socialLinks?.forEach { add(it.label to it.url) }
            add(t(R.string.user_profile_field_pixiv_url) to "https://www.pixiv.net/users/$userId")
        }
        SettingsGroup(title = t(R.string.user_profile_section_links)) {
            links.forEachIndexed { index, (title, url) ->
                if (index > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                ArrowPreference(
                    title = title,
                    summary = url,
                    modifier = Modifier.preferenceClip(rowPositionOf(index, links.size)),
                    onClick = { ExternalOpen.open(context, url) },
                )
            }
        }
    }

    // 3. 基本信息（UID / 账号 / 性别 / 地区 / 生日 / 职业 / 会员状态）
    item(key = "profile-basic", span = StaggeredGridItemSpan.FullLine) {
        val rows = buildBasicInfoRows(userId, profile, onCopyText)
        SettingsGroup(title = t(R.string.user_profile_section_basic)) {
            rows.forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                BasicComponent(
                    title = row.label,
                    summary = row.value,
                    modifier = Modifier.preferenceClip(rowPositionOf(index, rows.size)),
                    onClick = row.onClick,
                )
            }
        }
    }

    // 4. 创作环境 / 工作台（仅在作者填写过任意项或上传过工作台照片时显示）
    val workspace = profile?.workspace
    if (workspace != null && !workspace.isEmpty) {
        item(key = "profile-workspace", span = StaggeredGridItemSpan.FullLine) {
            val fields = buildList {
                if (workspace.pc.isNotBlank()) add(t(R.string.user_profile_workspace_pc) to workspace.pc)
                if (workspace.monitor.isNotBlank()) add(t(R.string.user_profile_workspace_monitor) to workspace.monitor)
                if (workspace.tool.isNotBlank()) add(t(R.string.user_profile_workspace_tool) to workspace.tool)
                if (workspace.tablet.isNotBlank()) add(t(R.string.user_profile_workspace_tablet) to workspace.tablet)
                if (workspace.scanner.isNotBlank()) add(t(R.string.user_profile_workspace_scanner) to workspace.scanner)
                if (workspace.mouse.isNotBlank()) add(t(R.string.user_profile_workspace_mouse) to workspace.mouse)
                if (workspace.printer.isNotBlank()) add(t(R.string.user_profile_workspace_printer) to workspace.printer)
                if (workspace.desktop.isNotBlank()) add(t(R.string.user_profile_workspace_desktop) to workspace.desktop)
                if (workspace.music.isNotBlank()) add(t(R.string.user_profile_workspace_music) to workspace.music)
                if (workspace.desk.isNotBlank()) add(t(R.string.user_profile_workspace_desk) to workspace.desk)
                if (workspace.chair.isNotBlank()) add(t(R.string.user_profile_workspace_chair) to workspace.chair)
                if (workspace.comment.isNotBlank()) add(t(R.string.user_profile_workspace_comment) to workspace.comment)
            }
            SettingsGroup(title = t(R.string.user_profile_section_workspace)) {
                if (workspace.imageUrl.isNotBlank()) {
                    AsyncImage(
                        model = workspace.imageUrl,
                        contentDescription = t(R.string.user_profile_workspace_photo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                            .aspectRatio(16f / 9f)
                            .continuousClip(14.dp)
                            .background(NexioTheme.colorScheme.surfaceVariant)
                            .clickable(role = Role.Button) {
                                onPreviewImage(UserImagePreview(t(R.string.user_profile_workspace_photo), workspace.imageUrl))
                            },
                    )
                    if (fields.isNotEmpty()) HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                }
                fields.forEachIndexed { index, (label, value) ->
                    if (index > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    val pos = if (workspace.imageUrl.isNotBlank()) {
                        if (index == fields.lastIndex) RowPosition.Last else RowPosition.Middle
                    } else {
                        rowPositionOf(index, fields.size)
                    }
                    BasicComponent(
                        title = label,
                        summary = value,
                        modifier = Modifier.preferenceClip(pos),
                    )
                }
            }
        }
    }

    // 5. 社交关系入口（TA 的关注 / 好P友 / 相关画师）
    val followingCount = profile?.following ?: 0
    val mypixivCount = profile?.mypixivCount ?: 0
    val connectionItems = buildList {
        if (followingCount > 0 || AuthManager.isLoggedIn) {
            add(
                Triple(
                    t(R.string.user_profile_relations_following),
                    if (followingCount > 0) formatCount(followingCount) else "",
                    UserRelationKind.FOLLOWING,
                ),
            )
        }
        if (mypixivCount > 0) {
            add(
                Triple(
                    t(R.string.user_profile_relations_mypixiv),
                    formatCount(mypixivCount),
                    UserRelationKind.MYPIXIV,
                ),
            )
        }
        if (AuthManager.isLoggedIn) {
            add(Triple(t(R.string.user_profile_relations_related), "", UserRelationKind.RELATED))
        }
    }
    if (connectionItems.isNotEmpty()) {
        item(key = "profile-connections", span = StaggeredGridItemSpan.FullLine) {
            SettingsGroup(title = t(R.string.user_profile_section_connections)) {
                connectionItems.forEachIndexed { index, (title, summary, kind) ->
                    if (index > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ArrowPreference(
                        title = title,
                        summary = summary.ifBlank { null },
                        modifier = Modifier.preferenceClip(rowPositionOf(index, connectionItems.size)),
                        onClick = { onOpenRelation(kind) },
                    )
                }
            }
        }
    }

    // 6. 相关画师内联预览（登录后展示前 4 位，点「查看全部」进入完整分页列表）
    if (AuthManager.isLoggedIn) {
        if (relatedArtists.isNotEmpty()) {
            item(key = "profile-related-head", span = StaggeredGridItemSpan.FullLine) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SmallTitle(
                        text = t(R.string.user_profile_section_related),
                        modifier = Modifier.weight(1f),
                    )
                    FlatTextButton(
                        text = t(R.string.view_all),
                        onClick = { onOpenRelation(UserRelationKind.RELATED) },
                    )
                }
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

private data class ProfileInfoRow(
    val label: String,
    val value: String,
    val onClick: (() -> Unit)? = null,
)

private fun buildBasicInfoRows(
    userId: Long,
    profile: UserProfile?,
    onCopyText: (label: String, value: String, toast: String) -> Unit,
): List<ProfileInfoRow> {
    val rows = ArrayList<ProfileInfoRow>(8)
    rows += ProfileInfoRow(
        label = t(R.string.user_profile_field_uid),
        value = userId.toString(),
        onClick = { onCopyText("uid", userId.toString(), t(R.string.user_profile_uid_copied)) },
    )
    profile?.account?.takeIf { it.isNotBlank() }?.let { account ->
        rows += ProfileInfoRow(
            label = t(R.string.user_profile_field_account),
            value = "@$account",
            onClick = { onCopyText("account", account, t(R.string.user_profile_account_copied)) },
        )
    }
    profile?.gender?.takeIf { it.isNotBlank() }?.let { raw ->
        val display = formatGender(raw)
        if (display.isNotBlank()) {
            rows += ProfileInfoRow(t(R.string.user_profile_field_gender), display)
        }
    }
    profile?.region?.takeIf { it.isNotBlank() }?.let { region ->
        rows += ProfileInfoRow(t(R.string.user_profile_field_region), region)
    }
    formatBirthday(profile).takeIf { it.isNotBlank() }?.let { birthday ->
        rows += ProfileInfoRow(t(R.string.user_profile_field_birthday), birthday)
    }
    profile?.job?.takeIf { it.isNotBlank() }?.let { job ->
        rows += ProfileInfoRow(t(R.string.user_profile_field_job), job)
    }
    if (profile != null) {
        rows += ProfileInfoRow(
            label = t(R.string.user_profile_field_membership),
            value = t(
                if (profile.isPremium) R.string.user_profile_membership_premium else R.string.user_profile_membership_standard,
            ),
        )
    }
    return rows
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

/** 顶栏「更多」弹层（对齐 NovelMoreSheet）：分享 / 复制 UID / 复制链接 / 浏览器打开 / 刷新。 */
@Composable
internal fun UserMoreDialog(
    show: Boolean,
    backdrop: GlassBackdrop,
    onDismiss: () -> Unit,
    onShare: () -> Unit,
    onCopyUid: () -> Unit,
    onCopyLink: () -> Unit,
    onOpenBrowser: () -> Unit,
    onRefresh: () -> Unit,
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
                    title = t(R.string.user_profile_share),
                    modifier = Modifier.preferenceClip(RowPosition.First),
                    onClick = onShare,
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                BasicComponent(
                    title = t(R.string.user_profile_copy_uid),
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                    onClick = onCopyUid,
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                BasicComponent(
                    title = t(R.string.copy_link),
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                    onClick = onCopyLink,
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                BasicComponent(
                    title = t(R.string.open_browser),
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                    onClick = onOpenBrowser,
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                BasicComponent(
                    title = t(R.string.user_profile_refresh),
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                    onClick = onRefresh,
                )
            }
        }
    }
}

/** 头像 / 封面图 / 工作台照片大图预览弹层。 */
@Composable
internal fun UserImagePreviewDialog(
    preview: UserImagePreview?,
    backdrop: GlassBackdrop,
    onDismiss: () -> Unit,
    onOpenBrowser: (String) -> Unit,
) {
    OverlayDialog(
        show = preview != null,
        title = preview?.title.orEmpty(),
        liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
        renderInRootScaffold = false,
        onDismissRequest = onDismiss,
    ) {
        val current = preview ?: return@OverlayDialog
        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AsyncImage(
                model = current.url,
                contentDescription = current.title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 380.dp)
                    .continuousClip(16.dp)
                    .background(NexioTheme.colorScheme.surfaceVariant),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FlatTextButton(
                    text = t(R.string.open_browser),
                    onClick = { onOpenBrowser(current.url) },
                    modifier = Modifier.weight(1f),
                )
                FlatTextButton(
                    text = t(R.string.close),
                    onClick = onDismiss,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}
