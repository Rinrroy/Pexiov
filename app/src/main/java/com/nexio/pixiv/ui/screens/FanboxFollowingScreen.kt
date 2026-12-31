package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.nexio.pixiv.R
import com.nexio.pixiv.data.AuthManager
import com.nexio.pixiv.data.FanboxCreator
import com.nexio.pixiv.data.FanboxErrors
import com.nexio.pixiv.data.FanboxFollowing
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.ui.components.stateItem

/**
 * FANBOX「我关注的作者」：像官网的「从 pixiv 的已关注用户中搜索」一样，
 * 先拿自己 pixiv 的公开 / 私密关注列表，再用 `creator.listByIds` 查出其中开了 FANBOX 的作者。
 */
@Composable
internal fun FanboxFollowingScreen(
    onBack: () -> Unit,
    onOpenCreator: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenLogin: () -> Unit = {},
) {
    val listState = rememberLazyListState()
    var creators by remember { mutableStateOf<List<FanboxCreator>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    val loggedIn = AuthManager.isLoggedIn && AuthManager.userId > 0L

    LaunchedEffect(attempt, loggedIn) {
        creators = emptyList()
        error = null
        if (!loggedIn) {
            loading = false
            return@LaunchedEffect
        }
        loading = true
        runCatching { FanboxFollowing.creators(force = attempt > 0) }.fold(
            onSuccess = { creators = it },
            onFailure = { error = FanboxErrors.of(it) },
        )
        loading = false
    }

    NexioSubPage(
        title = t(R.string.artists_followed),
        onBack = onBack,
        modifier = modifier,
        recordKey = listOf(loggedIn, loading, error, creators.size),
    ) { behavior, _, _ ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .scrollEdge(listState, behavior)
                .collapsibleTopInset(behavior)
                .nestedScroll(behavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = subPageTopPadding(hasSmallTitle = false),
                bottom = SubPageBottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!loggedIn) {
                stateItem(listState) {
                    EmptyState(t(R.string.local_ui_0093)) {
                        FlatTextButton(text = t(R.string.sign_in), onClick = onOpenLogin)
                    }
                }
                return@LazyColumn
            }
            if (loading) {
                stateItem(listState) { LoadingNote() }
                return@LazyColumn
            }
            if (error != null) {
                stateItem(listState) {
                    LoadFailure(error.orEmpty()) { attempt += 1 }
                }
                return@LazyColumn
            }
            if (creators.isEmpty()) {
                stateItem(listState) { EmptyState(text = t(R.string.local_ui_0018)) }
            } else {
                items(creators, key = { "fc-${it.creatorId}" }) { c ->
                    FanboxFollowedCreatorRow(c = c, onClick = { onOpenCreator(c.creatorId) })
                }
            }
        }
    }
}

@Composable
private fun FanboxFollowedCreatorRow(c: FanboxCreator, onClick: () -> Unit) {
    val theme = NexioTheme.colorScheme
    val category = fanboxCategoryLabel(c.category)
    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(12.dp), onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FanboxAvatar(c.name, c.iconUrl, 42.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NexioText(
                        text = c.name,
                        style = NexioTheme.textStyles.body2,
                        fontWeight = FontWeight.Medium,
                        color = theme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (category.isNotBlank()) {
                        NexioText(text = category, style = NexioTheme.textStyles.footnote2, color = theme.primary, maxLines = 1)
                    }
                }
                NexioText(
                    text = "@${c.creatorId}",
                    style = NexioTheme.textStyles.footnote2,
                    color = theme.onSurfaceVariant,
                    maxLines = 1,
                )
                if (c.description.isNotBlank()) {
                    NexioText(
                        text = c.description.trim(),
                        style = NexioTheme.textStyles.footnote1,
                        color = theme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
