package com.nexio.pixiv.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.Image
import com.haooz.nexioui.icon.extended.Update
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AppSettings
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.MyProfile
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.ui.OnPageVisibility
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.UpdateViewModel
import com.nexio.pixiv.ui.components.BioText
import com.nexio.pixiv.ui.components.bottomBarContentPadding
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds
import kotlinx.coroutines.CancellationException

/** 我的：身份、常用入口和作品预览。设备偏好由顶栏进入 [SettingsPage]。 */
@Composable
internal fun SettingsScreen(
    backdrop: GlassBackdrop,
    scrollBehavior: SharedScrollBehavior,
    onLogin: () -> Unit,
    onTokenLogin: () -> Unit,
    onAccount: () -> Unit,
    favorites: FavoritesStore,
    onOpenFavorites: () -> Unit,
    onOpenProfile: (Long) -> Unit,
    onOpenFollowing: () -> Unit,
    onOpenMutes: () -> Unit,
    onOpenCache: () -> Unit,
    onLogout: () -> Unit,
    syncing: Boolean,
    onOpenSeriesShelf: () -> Unit,
    onOpenDownloads: () -> Unit,
    onSyncFavorites: () -> Unit,
    updates: UpdateViewModel,
    modifier: Modifier = Modifier,
    onOpenUpdate: () -> Unit = {},
    onOpenFeedback: () -> Unit = {},
    onOpenDonate: () -> Unit = {},
    onOpenCollections: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenFanbox: () -> Unit = {},
    onOpenDetail: (Illust) -> Unit = {},
    /** 退出登录确认弹窗显隐：状态提到主界面，弹窗打开时主页底栏同样让位收起。 */
    confirmLogout: Boolean = false,
    onConfirmLogoutChange: (Boolean) -> Unit = {},
) {
    val userId = AuthManager.userId.takeIf { AuthManager.isLoggedIn }
    var expanded by remember(userId) { mutableStateOf(false) }
    var profile by remember(userId) { mutableStateOf<MyProfile?>(null) }
    var loadedWorks by remember(userId) { mutableStateOf(emptyList<Illust>()) }
    // 预热挂载的屏外页不提前拉资料；首次真正进入视口后只请求一次，二级页返回不重复请求。
    var profileRequested by remember(userId) { mutableStateOf(false) }
    OnPageVisibility(visibleKeys = userId) {
        if (userId == null || profileRequested) return@OnPageVisibility
        profileRequested = true
        val repository = PixivRepository()
        profile = loadProfilePart { repository.myProfile() }?.takeIf { it.userId == userId }
        loadedWorks = loadProfilePart { repository.userWorks(userId, limit = 8) }.orEmpty()
    }

    val scrollState = rememberScrollState()
    Column(
        modifier = modifier
            .fillMaxSize()
            .scrollEdge(scrollState, scrollBehavior)
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp)
            .padding(homePadding(scrollBehavior, bottom = bottomBarContentPadding())),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                ProfileHeader(
                    userId = userId,
                    profile = profile,
                    expanded = expanded,
                    onClick = if (userId == null) onLogin else ({ expanded = !expanded }),
                    onTokenLogin = onTokenLogin,
                )
                AnimatedVisibility(visible = expanded) {
                    Column {
                        ArrowPreference(
                            title = t(R.string.sign_credentials),
                            summary = t(R.string.export_token_summary),
                            onClick = onAccount,
                        )
                        if (!AppSettings.effectiveBookmarkHideSyncLocal) {
                            ArrowPreference(
                                title = if (syncing) t(R.string.syncing_public_bookmarks) else t(R.string.sync_public_bookmarks),
                                summary = t(R.string.bookmark_import_summary),
                                enabled = !syncing,
                                onClick = onSyncFavorites,
                            )
                        }
                        ArrowPreference(title = t(R.string.sign_out), onClick = { onConfirmLogoutChange(true) })
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                ProfileShortcuts(onOpenCollections, onOpenHistory, onOpenSeriesShelf, onOpenDownloads)
            }

            val icons = SettingsIconColors.current
            val works = rememberVisibleWorks(loadedWorks)
            val previews = if (works.isEmpty()) {
                // 仅预览本机页的全年龄作品，不读取私密收藏或浏览记录。
                val local = favorites.items
                remember(local, MuteStore.version, AppSettings.showAi, AppSettings.r18Scope) {
                    local.asSequence()
                        .filter { ContentFilter.ratingOf(it) == 0 && ContentFilter.visible(it) }
                        .take(8)
                        .toList()
                }
            } else {
                emptyList()
            }
            ProfileGallery(
                title = t(R.string.local_ui_0040),
                icon = PexiovIcons.Heart,
                tint = icons.pink,
                works = previews,
                onViewAll = onOpenFavorites,
                onOpenDetail = onOpenDetail,
            )
            if (userId != null && (works.isNotEmpty() || (profile?.totalIllusts ?: 0) > 0)) {
                val count = profile?.totalIllusts?.takeIf { it > 0 }
                ProfileGallery(
                    title = t(R.string.local_ui_0039) + (count?.let { " · $it" } ?: ""),
                    icon = NexioIcons.Image,
                    tint = icons.blue,
                    works = works,
                    onViewAll = { onOpenProfile(userId) },
                    onOpenDetail = onOpenDetail,
                )
            }

            ProfileTools(
                onOpenFollowing = if (userId == null) onLogin else onOpenFollowing,
                onOpenFanbox = onOpenFanbox,
                onOpenMutes = onOpenMutes,
                onOpenCache = onOpenCache,
            )
            Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
                SettingsLink(
                    t(R.string.app_updates),
                    NexioIcons.Update,
                    RowPosition.First,
                    onOpenUpdate,
                    updates.summary,
                    updates.hasUpdate,
                    iconTint = icons.blue,
                )
                SettingsLink(t(R.string.feedback), PexiovIcons.Feedback, RowPosition.Middle, onOpenFeedback, iconTint = icons.purple)
                SettingsLink(t(R.string.donate), PexiovIcons.Support, RowPosition.Last, onOpenDonate, iconTint = icons.pink)
            }
        }
    }

    OverlayDialog(
        show = confirmLogout,
        title = t(R.string.confirm_sign_out),
        summary = t(R.string.sign_out_summary),
        liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
        onDismissRequest = { onConfirmLogoutChange(false) },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlatTextButton(
                text = t(R.string.cancel),
                onClick = { onConfirmLogoutChange(false) },
                modifier = Modifier.weight(1f),
            )
            FlatTextButton(
                text = t(R.string.exit),
                onClick = {
                    onConfirmLogoutChange(false)
                    onLogout()
                },
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private suspend fun <T> loadProfilePart(load: suspend () -> T): T? = try {
    load()
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    null
}

@Composable
private fun ProfileHeader(
    userId: Long?,
    profile: MyProfile?,
    expanded: Boolean,
    onClick: () -> Unit,
    onTokenLogin: () -> Unit,
) {
    val colors = NexioTheme.colorScheme
    val secondary = colors.onSurface.copy(alpha = 0.68f)
    val compact = LocalDensity.current.fontScale > 1.15f
    val avatar = profile?.avatarUrl.orEmpty().ifBlank { AuthManager.userAvatar }
    Row(
        modifier = Modifier.fillMaxWidth().preferenceClip(RowPosition.First)
            .clickable(
                role = Role.Button,
                onClickLabel = if (userId == null) null else t(if (expanded) R.string.collapse else R.string.show),
                onClick = onClick,
            )
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(modifier = Modifier.size(if (compact) 44.dp else 56.dp).clip(ContinuousCapsule), contentAlignment = Alignment.Center) {
            Icon(PexiovIcons.Profile, null, Modifier.fillMaxSize(), tint = colors.primary)
            if (userId != null && avatar.isNotEmpty()) {
                AsyncImage(
                    model = avatar,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            NexioText(
                text = if (userId == null) t(R.string.sign_in_pixiv) else AuthManager.userName.ifBlank {
                    profile?.name.orEmpty().ifBlank { t(R.string.signed_in) }
                },
                style = NexioTheme.textStyles.title3,
                fontWeight = FontWeight.SemiBold,
                maxLines = if (userId == null) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            NexioText(
                text = if (userId == null) t(R.string.sync_bookmarks_unlock_r_18) else "UID $userId",
                style = NexioTheme.textStyles.footnote1,
                color = secondary,
            )
            if (userId != null && compact) {
                NexioText(t(R.string.local_ui_0112), style = NexioTheme.textStyles.footnote1, color = secondary)
            }
        }
        if (userId != null && !compact) {
            NexioText(t(R.string.local_ui_0112), style = NexioTheme.textStyles.footnote1, color = secondary)
        }
        Icon(
            NexioIcons.ChevronForward,
            contentDescription = null,
            modifier = Modifier.size(16.dp).rotate(if (userId == null) 0f else if (expanded) -90f else 90f),
            tint = secondary,
        )
    }
    if (userId == null) {
        ArrowPreference(title = t(R.string.token_sign_in), onClick = onTokenLogin)
    } else if (!profile?.comment.isNullOrBlank()) {
        BioText(
            text = profile.comment,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            maxLines = 4,
        )
    }
}

@Composable
private fun ProfileTools(
    onOpenFollowing: () -> Unit,
    onOpenFanbox: () -> Unit,
    onOpenMutes: () -> Unit,
    onOpenCache: () -> Unit,
) {
    val icons = SettingsIconColors.current
    val following = t(R.string.local_ui_0016)
    val actions = listOf(
        Shortcut(following, PexiovIcons.Following, icons.blue, onOpenFollowing),
        Shortcut(t(R.string.local_ui_0002), PexiovIcons.Fanbox, icons.orange, onOpenFanbox),
        Shortcut(t(R.string.manage_mutes), PexiovIcons.Mutes, icons.pink, onOpenMutes),
        Shortcut(t(R.string.cache_management), PexiovIcons.Cache, icons.teal, onOpenCache),
    )
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(4.dp)) {
            val stacked = maxWidth < 320.dp * LocalDensity.current.fontScale
            Column {
                actions.chunked(2).forEachIndexed { row, pair ->
                    if (row > 0) HorizontalDivider(modifier = Modifier.padding(horizontal = 12.dp))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        pair.forEachIndexed { index, action ->
                            if (index > 0) {
                                Box(Modifier.width(1.dp).height(20.dp).background(NexioTheme.colorScheme.onSurface.copy(alpha = 0.1f)))
                            }
                            ProfileTool(action, stacked, Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileTool(action: Shortcut, stacked: Boolean, modifier: Modifier) {
    val button = modifier.heightIn(min = 52.dp).continuousClip(16.dp)
        .clickable(role = Role.Button, onClick = action.open).padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
    val label: @Composable () -> Unit = {
        NexioText(
            text = action.title,
            style = NexioTheme.textStyles.body2,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Start,
        )
    }
    if (stacked) {
        Column(button, horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Icon(action.icon, null, Modifier.size(22.dp), tint = action.tint)
            label()
        }
    } else {
        Row(
            modifier = button,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(action.icon, null, Modifier.size(22.dp), tint = action.tint)
            label()
        }
    }
}

private class Shortcut(val title: String, val icon: ImageVector, val tint: Color, val open: () -> Unit)

@Composable
private fun ProfileShortcuts(
    collections: () -> Unit,
    history: () -> Unit,
    series: () -> Unit,
    downloads: () -> Unit,
) {
    val icons = SettingsIconColors.current
    val actions = buildList {
        add(Shortcut(t(R.string.collections), PexiovIcons.Album, icons.purple, collections))
        if (!AppSettings.effectiveHideLocalHistory) {
            add(Shortcut(t(R.string.browsing_history), PexiovIcons.History, icons.orange, history))
        }
        if (AppSettings.effectiveLocalSeries) {
            add(Shortcut(t(R.string.series_tracking), PexiovIcons.Series, icons.teal, series))
        }
        add(Shortcut(t(R.string.download_queue), PexiovIcons.Downloads, icons.blue, downloads))
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(4.dp)) {
        val columns = if (maxWidth < 280.dp * LocalDensity.current.fontScale) 2 else 4
        Column {
            actions.chunked(columns).forEach { line ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    line.forEach { action ->
                        Column(
                            modifier = Modifier.weight(1f)
                                .continuousClip(16.dp)
                                .clickable(role = Role.Button, onClick = action.open)
                                .padding(vertical = 14.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(action.icon, null, Modifier.size(28.dp), tint = action.tint)
                            NexioText(
                                text = action.title,
                                style = NexioTheme.textStyles.footnote1,
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileGallery(
    title: String,
    icon: ImageVector,
    tint: Color,
    works: List<Illust>,
    onViewAll: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
) {
    val colors = NexioTheme.colorScheme
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(0.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                .preferenceClip(if (works.isEmpty()) RowPosition.Single else RowPosition.First)
                .clickable(role = Role.Button, onClick = onViewAll).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                icon,
                null,
                Modifier.padding(end = 8.dp).size(24.dp),
                tint = tint,
            )
            NexioText(
                text = title,
                style = NexioTheme.textStyles.body1,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (works.isNotEmpty()) {
                NexioText(
                    text = t(R.string.view_all),
                    style = NexioTheme.textStyles.footnote1,
                    color = colors.onSurface.copy(alpha = 0.68f),
                )
            }
            Icon(NexioIcons.ChevronForward, null, Modifier.size(14.dp), tint = colors.onSurface.copy(alpha = 0.68f))
        }
        if (works.isEmpty()) return@Card
        if (works.size == 1) {
            val work = works.first()
            val bounds = rememberMorphSourceBounds(12f)
            Row(
                modifier = Modifier.fillMaxWidth().preferenceClip(RowPosition.Last)
                    .clickable(role = Role.Button) {
                        bounds.register(work.id)
                        onOpenDetail(work)
                    }
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                ProfileCover(work, Modifier.size(76.dp).hiddenWhileMorphSource(work.id).morphSourceBounds(bounds))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    NexioText(
                        text = work.title.ifBlank { t(R.string.artwork) },
                        style = NexioTheme.textStyles.body2,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (work.userName.isNotBlank()) {
                        NexioText(
                            text = work.userName,
                            style = NexioTheme.textStyles.footnote1,
                            color = colors.onSurface.copy(alpha = 0.68f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } else {
            LazyRow(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp)) {
                items(works, key = { it.id }) { work ->
                    val bounds = rememberMorphSourceBounds(12f)
                    val size = if (works.size <= 3) Modifier.fillParentMaxWidth(1f / works.size) else Modifier.width(104.dp)
                    ProfileCover(
                        work,
                        size.height(96.dp).padding(horizontal = 4.dp)
                            .hiddenWhileMorphSource(work.id).morphSourceBounds(bounds)
                            .continuousClip(12.dp)
                            .clickable(role = Role.Button) {
                                bounds.register(work.id)
                                onOpenDetail(work)
                            },
                        description = work.title.ifBlank { t(R.string.artwork) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileCover(work: Illust, modifier: Modifier, description: String? = null) {
    val colors = NexioTheme.colorScheme
    Box(modifier.continuousClip(12.dp).background(colors.surfaceContainer), contentAlignment = Alignment.Center) {
        Icon(NexioIcons.Image, null, Modifier.size(26.dp), tint = colors.onSurfaceVariant)
        AsyncImage(
            model = work.coverUrl,
            contentDescription = description,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}
