package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.Link
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.progressiveblurtopbar.ProgressiveBlurTopBar
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.CollapsibleTopAppBar
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.nexioui.topbarmaterial.rememberTopBarMaterialState
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.UserProfile
import com.nexio.pixiv.ui.components.FollowButton
import com.nexio.pixiv.ui.components.IllustTile
import com.nexio.pixiv.ui.components.documentTopBarBlurHeight

/**
 * 画师主页：头像 / 名字 / UID / 简介 / 关注数 + 关注按钮，下面是 TA 的作品（两列）。
 * 结构与小说、详情页同构：DetailPageBackdrop + 固定高度顶栏（不显示折叠大标题）。
 */
@Composable
fun UserScreen(
    userId: Long,
    onBack: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
    onOpenLogin: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val repository = remember { PixivRepository() }
    val context = androidx.compose.ui.platform.LocalContext.current
    var profile by remember(userId) { mutableStateOf<UserProfile?>(null) }
    var works by remember(userId) { mutableStateOf<List<Illust>>(emptyList()) }
    var loading by remember(userId) { mutableStateOf(true) }
    var error by remember(userId) { mutableStateOf<String?>(null) }

    LaunchedEffect(userId) {
        loading = true
        error = null
        profile = runCatching { repository.userProfile(userId) }.getOrNull()
        profile?.let {
            com.nexio.pixiv.data.HistoryStore.record(
                kind = com.nexio.pixiv.data.HistoryKind.User,
                id = userId.toString(),
                title = it.name,
                cover = it.avatarUrl,
            )
        }
        works = runCatching { repository.userIllusts(userId) }.getOrDefault(emptyList())
        if (profile == null && works.isEmpty()) error = ErrorText.of("加载失败")
        loading = false
    }

    val listState = rememberLazyListState()
    val resampleEpoch = remember { mutableIntStateOf(0) }
    LaunchedEffect(listState.isScrollInProgress) { resampleEpoch.intValue++ }
    LaunchedEffect(works.size, MuteStore.version) { resampleEpoch.intValue++ }

    com.nexio.pixiv.ui.components.DetailPageBackdrop(
        modifier = modifier,
        recordKey = works.size to MuteStore.version,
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
                    top = topBarContentTopPadding(scrollBehavior),
                    bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AsyncImage(
                                    model = profile?.avatarUrl.orEmpty(),
                                    contentDescription = profile?.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(NexioTheme.colorScheme.surfaceVariant),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    NexioText(
                                        text = profile?.name ?: "画师 $userId",
                                        style = NexioTheme.textStyles.headline2,
                                        maxLines = 1,
                                    )
                                    NexioText(
                                        text = buildString {
                                            append("UID $userId")
                                            profile?.let { append(" · 关注 ${it.following}") }
                                            if (works.isNotEmpty()) append(" · 作品 ${works.size}")
                                        },
                                        style = NexioTheme.textStyles.footnote2,
                                        color = NexioTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                FollowButton(userId = userId)
                            }
                            MuteActions(null, userId, profile?.name.orEmpty(), emptyList())
                            profile?.comment?.takeIf { it.isNotBlank() }?.let { text ->
                                Text(
                                    text = text,
                                    color = NexioTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                    maxLines = 6,
                                )
                            }
                        }
                    }
                }

                if (loading) {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                            contentAlignment = Alignment.Center,
                        ) { CircularProgressIndicator() }
                    }
                }

                error?.let { message ->
                    item {
                        NexioText(
                            text = message,
                            style = NexioTheme.textStyles.body2,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                val muted = MuteStore.hiddenUser(userId)
                val shownWorks = if (muted) emptyList() else com.nexio.pixiv.data.ContentFilter.visible(works)
                if (!loading && shownWorks.isEmpty() && error == null) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            NexioText(
                                text = when {
                                    muted -> "已在本机屏蔽这位画师"
                                    works.isNotEmpty() -> "作品已被当前设置过滤"
                                    AuthManager.isLoggedIn -> "这位画师没有公开的插画作品（可能只发小说）"
                                    else -> "登录后才能拉取画师的作品列表"
                                },
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                            if (!muted && !AuthManager.isLoggedIn) {
                                FlatTextButton(
                                    text = "去登录",
                                    onClick = onOpenLogin,
                                    colors = ButtonDefaults.textButtonColorsPrimary(),
                                )
                            }
                        }
                    }
                }

                // 两列作品：每两个一行，瀑布流高度交给 IllustTile 自己的比例
                items((shownWorks.size + 1) / 2) { rowIndex ->
                    val left = shownWorks.getOrNull(rowIndex * 2)
                    val right = shownWorks.getOrNull(rowIndex * 2 + 1)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (left != null) {
                            IllustTile(
                                illust = left,
                                onClick = { onOpenDetail(left) },
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        if (right != null) {
                            IllustTile(
                                illust = right,
                                onClick = { onOpenDetail(right) },
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        },
        overlay = { scrollBehavior, backdrop ->
            val material = rememberTopBarMaterialState(scrollBehavior)
            val blurAlpha = material.alpha()
            ProgressiveBlurTopBar(
                backdrop = backdrop,
                height = documentTopBarBlurHeight(),
                tintIntensity = 0.12f,
                blurAlpha = blurAlpha,
                maskAlpha = { blurAlpha },
                resampleKey = resampleEpoch.intValue,
                sampleTrack = {
                    scrollBehavior.state.heightOffset + scrollBehavior.edge.scrolledPx +
                        scrollBehavior.edge.overScrollPx
                },
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                CollapsibleTopAppBar(
                    title = profile?.name ?: "画师",
                    largeTitle = profile?.name ?: "画师",
                    showLargeTitle = false,
                    titleModifier = Modifier.padding(horizontal = 56.dp),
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
                            onClick = {
                                com.nexio.pixiv.data.ExternalOpen.open(
                                    context,
                                    "https://www.pixiv.net/users/$userId",
                                )
                            },
                            backdrop = backdrop,
                            icon = NexioIcons.Link,
                            contentDescription = "在浏览器打开",
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    },
                )
            }
        },
    )
}
