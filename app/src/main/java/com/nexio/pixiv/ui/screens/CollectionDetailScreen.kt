package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.CollectionApi
import com.nexio.pixiv.data.CollectionWork
import com.nexio.pixiv.data.ErrorText
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.EmptyState
import com.nexio.pixiv.ui.components.LoadFailure
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.PageCountBadge
import com.nexio.pixiv.ui.components.WorkArt
import com.nexio.pixiv.ui.components.WorkCover
import com.nexio.pixiv.ui.components.coverBand
import com.nexio.pixiv.ui.components.rememberIsPhoneLandscape
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.ui.components.stateItem
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds
import kotlinx.coroutines.CancellationException

/**
 * 珍藏册详情：一册里的作品瓦片。
 *
 * 插画点进去是应用内详情页；小说官方没给 App 接口，只能开浏览器。
 */
@Composable
fun CollectionDetailScreen(
    id: String,
    title: String,
    cover: String,
    onBack: () -> Unit,
    onOpenIllust: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onOpenWeb: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
) {
    val uriHandler = LocalUriHandler.current
    var works by remember(id) { mutableStateOf<List<CollectionWork>>(emptyList()) }
    var loading by remember(id) { mutableStateOf(true) }

    var attempt by remember(id) { mutableIntStateOf(0) }
    var failure by remember(id) { mutableStateOf<String?>(null) }
    LaunchedEffect(id, attempt) {
        loading = true
        failure = null
        try {
            works = CollectionApi.detail(id)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: Exception) {
            failure = ErrorText.of(e)
        } finally {
            loading = false
        }
    }

    val gridState = rememberLazyStaggeredGridState()
    NexioSubPage(
        title = title.ifBlank { "珍藏册" },
        onBack = onBack,
        modifier = modifier,
        recordKey = listOf(works.size, failure, loading),
    ) { scrollBehavior, _, _ ->
        LazyVerticalStaggeredGrid(
            // 手机横屏（参考 MGAide）：二级网格从 2 列提到 4 列
            columns = StaggeredGridCells.Fixed(if (rememberIsPhoneLandscape()) 4 else 2),
            state = gridState,
            modifier = Modifier
                .fillMaxSize()
                .scrollEdge(gridState, scrollBehavior)
                .collapsibleTopInset(scrollBehavior)
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = subPageTopPadding(hasSmallTitle = false),
                bottom = SubPageBottomPadding,
            ),
            verticalItemSpacing = 12.dp,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (works.isEmpty()) {
                stateItem(gridState) {
                    when {
                        loading -> LoadingNote()
                        failure != null -> LoadFailure(failure) { attempt++ }
                        else -> EmptyState(t(R.string.local_ui_0066)) {
                            FlatTextButton(text = t(R.string.open_web), onClick = onOpenWeb)
                        }
                    }
                }
            }
            items(works, key = { it.id }) { work ->
                val morphBounds = rememberMorphSourceBounds(14f)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .hiddenWhileMorphSource(if (work.kind == "illust") work.id else 0L)
                        .morphSourceBounds(morphBounds)
                        .continuousClip(14.dp)
                        .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .clickable {
                            if (work.kind == "illust") {
                                morphBounds.register(work.id)
                                onOpenIllust(work.id)
                            } else {
                                uriHandler.openUri("https://www.pixiv.net/novel/show.php?id=${work.id}")
                            }
                        },
                ) {
                    val art = remember(work.imageUrl) { WorkArt(work.imageUrl) }
                    Box(Modifier.fillMaxWidth().aspectRatio(0.72f)) {
                        WorkCover(art, work.title, Modifier.fillMaxSize(), gridState)
                        if (work.kind == "illust") {
                            PageCountBadge(work.pageCount, Modifier.align(Alignment.BottomEnd).padding(8.dp))
                        }
                    }
                    Column(modifier = Modifier.fillMaxWidth().coverBand(art).padding(12.dp)) {
                        NexioText(
                            text = work.title.ifBlank { "作品 ${work.id}" },
                            color = Color.White,
                            style = NexioTheme.textStyles.footnote1,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        NexioText(
                            text = work.userName,
                            style = NexioTheme.textStyles.footnote2,
                            color = Color.White.copy(alpha = 0.84f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
