package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.arrowpreference.ArrowPreference
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.SharedScrollBehavior
import com.haooz.softglass.backdrop.GlassBackdrop
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.components.bottomBarContentPadding

/**
 * 我的：账号信息与登录入口；设备偏好都挪到二级页 [SettingsPage]。
 */
@Composable
fun SettingsScreen(
    backdrop: GlassBackdrop,
    scrollBehavior: SharedScrollBehavior,
    onLogin: () -> Unit,
    onTokenLogin: () -> Unit,
    onAccount: () -> Unit,
    onOpenFollowing: () -> Unit,
    onLogout: () -> Unit,
    syncing: Boolean,
    onOpenSeriesShelf: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenMutes: () -> Unit,
    onSyncFavorites: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenFeedback: () -> Unit = {},
    onOpenDonate: () -> Unit = {},
    onOpenAbout: () -> Unit = {},
    onOpenCollections: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenFanbox: () -> Unit = {},
    onOpenDetail: (com.nexio.pixiv.data.Illust) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var confirmLogout by remember { mutableStateOf(false) }
    // 自己的主页内容：资料卡 + 最近作品
    val repository = remember { com.nexio.pixiv.data.PixivRepository() }
    var profile by remember { mutableStateOf<com.nexio.pixiv.data.MyProfile?>(null) }
    var loadedWorks by remember { mutableStateOf<List<com.nexio.pixiv.data.Illust>>(emptyList()) }
    val myWorks = remember(
        loadedWorks,
        com.nexio.pixiv.data.MuteStore.version,
        com.nexio.pixiv.data.AppSettings.r18Enabled,
        com.nexio.pixiv.data.AppSettings.r18gEnabled,
        com.nexio.pixiv.data.AppSettings.showAi,
    ) {
        com.nexio.pixiv.data.ContentFilter.visible(loadedWorks)
    }
    LaunchedEffect(AuthManager.isLoggedIn, AuthManager.userId) {
        profile = null
        loadedWorks = emptyList()
        if (!AuthManager.isLoggedIn) return@LaunchedEffect
        profile = runCatching { repository.myProfile() }.getOrNull()
        loadedWorks = runCatching {
            repository.userWorks(AuthManager.userId, limit = 8)
        }.getOrDefault(emptyList())
    }
    // 资料请求失败时退回登录时存下的头像，别让卡片空着
    val avatarUrl = profile?.avatarUrl?.takeIf { it.isNotEmpty() } ?: AuthManager.userAvatar
    val scrollState = rememberScrollState()
    val bottomPadding = bottomBarContentPadding()

    Column(
        modifier = modifier
            .fillMaxSize()
            .scrollEdge(scrollState, scrollBehavior)
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp)
            .padding(homePadding(scrollBehavior, bottom = bottomPadding)),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (AuthManager.isLoggedIn) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (avatarUrl.isNotEmpty()) {
                            coil.compose.AsyncImage(
                                model = avatarUrl,
                                contentDescription = t(R.string.avatar),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape),
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            NexioText(
                                text = AuthManager.userName.ifBlank { profile?.name ?: t(R.string.signed_in) },
                                style = NexioTheme.textStyles.body1,
                                maxLines = 1,
                            )
                            NexioText(
                                text = "UID ${AuthManager.userId}" +
                                    ((profile?.totalIllusts ?: 0).takeIf { it > 0 }?.let { t(R.string.profile_work_count, it) } ?: ""),
                                style = NexioTheme.textStyles.footnote2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                    if (!profile?.comment.isNullOrBlank()) {
                        com.nexio.pixiv.ui.components.BioText(
                            text = profile?.comment.orEmpty(),
                            maxLines = 4,
                        )
                    }
                    if (myWorks.isNotEmpty()) {
                        androidx.compose.foundation.lazy.LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(myWorks.size) { index ->
                                val work = myWorks[index]
                                com.nexio.pixiv.ui.components.IllustTile(
                                    illust = work,
                                    modifier = Modifier.width(112.dp),
                                    onClick = { onOpenDetail(work) },
                                )
                            }
                        }
                    }
                }
                com.haooz.nexioui.divider.HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                val count = profile?.takeIf { it.userId == AuthManager.userId }?.followingCount
                ArrowPreference(
                    title = t(R.string.followed_artists) + (count?.let { " · $it" } ?: ""),
                    summary = t(R.string.see_recent_works_by_artists),
                    onClick = onOpenFollowing,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
        }
        SettingsGroup(title = t(R.string.account)) {
            if (AuthManager.isLoggedIn) {
                ArrowPreference(
                    title = t(R.string.sign_credentials),
                    summary = t(R.string.export_token_summary),
                    onClick = onAccount,
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = if (syncing) t(R.string.syncing_public_bookmarks) else t(R.string.sync_public_bookmarks),
                    summary = t(R.string.bookmark_import_summary),
                    onClick = onSyncFavorites,
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                )
                ArrowPreference(
                    title = t(R.string.sign_out),
                    onClick = { confirmLogout = true },
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            } else {
                ArrowPreference(
                    title = t(R.string.sign_in_pixiv),
                    summary = t(R.string.sync_bookmarks_unlock_r_18),
                    onClick = onLogin,
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = t(R.string.token_sign_in),
                    summary = t(R.string.refresh_token_login_hint),
                    onClick = onTokenLogin,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
        }
        SettingsGroup(title = t(R.string.browse)) {
            ArrowPreference(
                title = t(R.string.collections),
                summary = t(R.string.web_collections_art_novels),
                onClick = onOpenCollections,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            ArrowPreference(
                title = t(R.string.browsing_history),
                summary = t(R.string.history_summary),
                onClick = onOpenHistory,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            ArrowPreference(
                title = t(R.string.series_tracking),
                summary = t(R.string.open_shelf_ill_check_new),
                onClick = onOpenSeriesShelf,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            ArrowPreference(
                title = t(R.string.download_queue),
                summary = t(R.string.download_queue_summary),
                onClick = onOpenDownloads,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            ArrowPreference(
                title = t(R.string.manage_mutes),
                summary = t(R.string.i_keep_muted_artists_tags),
                onClick = onOpenMutes,
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = "FANBOX") {
            ArrowPreference(
                title = t(R.string.open_fanbox),
                summary = t(R.string.fanbox_summary),
                onClick = onOpenFanbox,
                modifier = Modifier.preferenceClip(RowPosition.Single),
            )
        }
        SettingsGroup(title = t(R.string.settings)) {
            ArrowPreference(
                title = t(R.string.settings),
                summary = t(R.string.settings_overview),
                onClick = onOpenSettings,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            ArrowPreference(
                title = t(R.string.feedback),
                summary = t(R.string.feedback_summary),
                onClick = onOpenFeedback,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            ArrowPreference(
                title = t(R.string.donate),
                summary = t(R.string.buy_author_milk_tea_any),
                onClick = onOpenDonate,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            ArrowPreference(
                title = t(R.string.about_pexiov),
                summary = "v${com.nexio.pixiv.BuildConfig.VERSION_NAME}",
                onClick = onOpenAbout,
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
    }

    OverlayDialog(
        show = confirmLogout,
        title = t(R.string.confirm_sign_out),
        summary = t(R.string.sign_out_summary),
        liquidGlassBackdrop = overlayDialogBackdrop(backdrop),
        onDismissRequest = { confirmLogout = false },
    ) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FlatTextButton(
                text = t(R.string.cancel),
                onClick = { confirmLogout = false },
                modifier = Modifier.weight(1f),
            )
            FlatTextButton(
                text = t(R.string.exit),
                onClick = {
                    confirmLogout = false
                    onLogout()
                },
                colors = ButtonDefaults.textButtonColorsPrimary(),
                modifier = Modifier.weight(1f),
            )
        }
    }
}
