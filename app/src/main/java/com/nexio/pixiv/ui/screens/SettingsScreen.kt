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
                                contentDescription = "头像",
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
                                text = AuthManager.userName.ifBlank { profile?.name ?: "已登录" },
                                style = NexioTheme.textStyles.body1,
                                maxLines = 1,
                            )
                            NexioText(
                                text = com.nexio.pixiv.data.I18n.t("UID ${AuthManager.userId}") +
                                    ((profile?.totalIllusts ?: 0).takeIf { it > 0 }?.let { " · $it 作品" } ?: ""),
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
                    title = t("关注的作者") + (count?.let { " · $it" } ?: ""),
                    summary = t("看看关注的作者最近画了什么喵"),
                    onClick = onOpenFollowing,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
        }
        SettingsGroup(title = com.nexio.pixiv.data.I18n.t("账号")) {
            if (AuthManager.isLoggedIn) {
                ArrowPreference(
                    title = t("登录凭证"),
                    summary = t("换设备时可导出 Refresh Token，记得保密喵"),
                    onClick = onAccount,
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = if (syncing) t("正在同步公开收藏…") else t("同步公开收藏"),
                    summary = t("这里只取回公开收藏，不会批量上传本地星标喵"),
                    onClick = onSyncFavorites,
                    modifier = Modifier.preferenceClip(RowPosition.Middle),
                )
                ArrowPreference(
                    title = com.nexio.pixiv.data.I18n.t("退出登录"),
                    onClick = { confirmLogout = true },
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            } else {
                ArrowPreference(
                    title = com.nexio.pixiv.data.I18n.t("登录 pixiv"),
                    summary = com.nexio.pixiv.data.I18n.t("同步收藏、解锁 R18 排行喵"),
                    onClick = onLogin,
                    modifier = Modifier.preferenceClip(RowPosition.First),
                )
                ArrowPreference(
                    title = t("使用 Refresh Token 登录"),
                    summary = t("手里有令牌就直接进，不用开网页喵"),
                    onClick = onTokenLogin,
                    modifier = Modifier.preferenceClip(RowPosition.Last),
                )
            }
        }
        SettingsGroup(title = com.nexio.pixiv.data.I18n.t("浏览")) {
            ArrowPreference(
                title = com.nexio.pixiv.data.I18n.t("珍藏册"),
                summary = com.nexio.pixiv.data.I18n.t("网页端的收藏集，插画小说都能装喵"),
                onClick = onOpenCollections,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            ArrowPreference(
                title = com.nexio.pixiv.data.I18n.t("浏览历史"),
                summary = com.nexio.pixiv.data.I18n.t("看过的作品、上次读到的地方，都在这里喵"),
                onClick = onOpenHistory,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            ArrowPreference(
                title = t("系列追更"),
                summary = t("漫画和小说有新篇了吗？去瞧瞧吧"),
                onClick = onOpenSeriesShelf,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            ArrowPreference(
                title = t("下载队列"),
                summary = t("来看看下载进度，没下好的图可以再试喵"),
                onClick = onOpenDownloads,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            ArrowPreference(
                title = t("屏蔽管理"),
                summary = t("屏蔽过的画师、标签和作品都在这儿喵"),
                onClick = onOpenMutes,
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
        SettingsGroup(title = t("FANBOX")) {
            ArrowPreference(
                title = t("打开 FANBOX"),
                summary = t("像官网一样看推荐创作者、搜索标签和投稿，全部原生页面喵"),
                onClick = onOpenFanbox,
                modifier = Modifier.preferenceClip(RowPosition.Single),
            )
        }
        SettingsGroup(title = com.nexio.pixiv.data.I18n.t("设置")) {
            ArrowPreference(
                title = com.nexio.pixiv.data.I18n.t("设置"),
                summary = com.nexio.pixiv.data.I18n.t("材质、缓存、翻译和提醒，都在里面喵"),
                onClick = onOpenSettings,
                modifier = Modifier.preferenceClip(RowPosition.First),
            )
            ArrowPreference(
                title = t("问题反馈"),
                summary = t("应用内反馈、开发进度和联系方式都在这喵"),
                onClick = onOpenFeedback,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            ArrowPreference(
                title = t("捐赠支持"),
                summary = t("请作者喝杯奶茶，金额随意喵"),
                onClick = onOpenDonate,
                modifier = Modifier.preferenceClip(RowPosition.Middle),
            )
            ArrowPreference(
                title = com.nexio.pixiv.data.I18n.t("关于 Pexiov"),
                summary = com.nexio.pixiv.data.I18n.t("v${com.nexio.pixiv.BuildConfig.VERSION_NAME}"),
                onClick = onOpenAbout,
                modifier = Modifier.preferenceClip(RowPosition.Last),
            )
        }
    }

    OverlayDialog(
        show = confirmLogout,
        title = com.nexio.pixiv.data.I18n.t("退出登录？"),
        summary = com.nexio.pixiv.data.I18n.t("本地星标会保留，账号同步与 R18 排行将不可用"),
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
                text = com.nexio.pixiv.data.I18n.t("取消"),
                onClick = { confirmLogout = false },
                modifier = Modifier.weight(1f),
            )
            FlatTextButton(
                text = com.nexio.pixiv.data.I18n.t("退出"),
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
