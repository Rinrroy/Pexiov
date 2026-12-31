package com.nexio.pixiv.ui.screens

import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.MuteStore
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.PixivUser
import com.nexio.pixiv.data.UserRelationKind
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.UserPreviewCard
import com.nexio.pixiv.ui.components.followLoadMore
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.ui.components.stateItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** 画师关系列表二级页：TA 的公开关注 / 好P友 / 相关画师（与 FollowingScreen 同构，复用 UserPreviewCard）。 */
@Composable
internal fun UserRelationsScreen(
    userId: Long,
    userName: String,
    kind: UserRelationKind,
    onBack: () -> Unit,
    onOpenUser: (Long) -> Unit,
    onOpenLogin: () -> Unit,
) {
    val repository = remember { PixivRepository() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val loggedIn = AuthManager.isLoggedIn

    val users = remember(userId, kind) { mutableStateListOf<PixivUser>() }
    var nextUrl by remember(userId, kind) { mutableStateOf<String?>(null) }
    var loading by remember(userId, kind) { mutableStateOf(loggedIn) }
    var loadingMore by remember(userId, kind) { mutableStateOf(false) }
    var failed by remember(userId, kind) { mutableStateOf(false) }
    var endReached by remember(userId, kind) { mutableStateOf(false) }
    var reloadEpoch by remember(userId, kind) { mutableIntStateOf(0) }
    var moreJob by remember(userId, kind) { mutableStateOf<Job?>(null) }

    val title = when (kind) {
        UserRelationKind.FOLLOWING -> t(R.string.user_profile_relations_following)
        UserRelationKind.MYPIXIV -> t(R.string.user_profile_relations_mypixiv)
        UserRelationKind.RELATED -> t(R.string.user_profile_relations_related)
    }

    LaunchedEffect(userId, kind, loggedIn, reloadEpoch) {
        moreJob?.cancel()
        moreJob = null
        loadingMore = false
        if (!loggedIn) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        failed = false
        endReached = false
        nextUrl = null
        try {
            val batch = repository.userRelationsBatch(userId, kind, nextUrl = null)
            users.clear()
            users.addAll(batch.users)
            nextUrl = batch.nextUrl
            endReached = batch.nextUrl == null
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }

    fun loadMore() {
        val cursor = nextUrl ?: return
        if (loading || loadingMore || endReached) return
        val epoch = reloadEpoch
        loadingMore = true
        failed = false
        moreJob = scope.launch {
            try {
                val batch = repository.userRelationsBatch(userId, kind, nextUrl = cursor)
                if (epoch != reloadEpoch) return@launch
                val seen = users.mapTo(HashSet()) { it.userId }
                users.addAll(batch.users.filter { seen.add(it.userId) })
                nextUrl = batch.nextUrl?.takeIf { it != cursor }
                endReached = nextUrl == null
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                if (epoch == reloadEpoch) failed = true
            } finally {
                if (epoch == reloadEpoch) loadingMore = false
            }
        }
    }

    val shown = remember(users.toList(), MuteStore.version) {
        users.filterNot { MuteStore.hiddenUser(it.userId) }
    }

    NexioSubPage(
        title = title,
        onBack = onBack,
        recordKey = listOf(userId, kind, shown.size, loading, loadingMore, failed, endReached),
        endAction = if (loggedIn) {
            { backdrop, alpha, shadow ->
                IconButton(
                    onClick = { reloadEpoch++ },
                    enabled = !loading,
                    backdrop = backdrop,
                    icon = NexioIcons.Refresh,
                    contentDescription = t(R.string.user_profile_refresh),
                    backdropAlpha = alpha,
                    shadowAlpha = shadow,
                )
            }
        } else {
            null
        },
    ) { behavior, _, _ ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .scrollEdge(listState, behavior)
                .collapsibleTopInset(behavior)
                .nestedScroll(behavior.nestedScrollConnection)
                .followLoadMore(
                    enabled = loggedIn && shown.isNotEmpty() && !endReached,
                    loading = loading || loadingMore,
                    onLoadMore = { loadMore() },
                    resetKey = userId to kind,
                ),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = subPageTopPadding(hasSmallTitle = false),
                bottom = SubPageBottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!loggedIn) {
                stateItem(listState, "relations-login") {
                    EmptyState(text = t(R.string.user_profile_sign_in_relations)) {
                        FlatTextButton(
                            text = t(R.string.sign_in),
                            onClick = onOpenLogin,
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                        )
                    }
                }
                return@LazyColumn
            }
            if (userName.isNotBlank() && shown.isNotEmpty()) {
                item(key = "relations-owner") {
                    Hint(userName)
                }
            }
            if (shown.isEmpty()) {
                stateItem(listState, "relations-state") {
                    when {
                        loading -> LoadingNote()
                        failed -> LoadFailure(title = t(R.string.local_ui_0017)) { reloadEpoch++ }
                        else -> EmptyState(t(R.string.user_profile_empty_relations))
                    }
                }
                return@LazyColumn
            }
            items(shown, key = { it.userId }) { user ->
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
            item(key = "relations-tail") {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        failed -> RetryNote { loadMore() }
                        endReached -> NexioText(
                            text = t(R.string.local_ui_0031),
                            fontSize = 14.sp,
                            color = NexioTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
