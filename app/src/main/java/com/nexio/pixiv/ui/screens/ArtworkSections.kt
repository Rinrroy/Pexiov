package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.icon.extended.Image
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.components.CommentActions
import com.nexio.pixiv.ui.components.CommentComposerState
import com.nexio.pixiv.ui.components.CommentItem
import com.nexio.pixiv.ui.components.InlineCommentsState
import com.nexio.pixiv.ui.components.LoadingNote
import com.nexio.pixiv.ui.components.PageCountBadge
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.components.commentRowFullBleed
import com.nexio.pixiv.ui.components.formatCount
import com.nexio.pixiv.ui.components.rememberCommentTranslation
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds

@Composable
internal fun ArtworkSectionHeader(
    title: String,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    refresh: Boolean = false,
    expanded: Boolean? = null,
    onToggle: (() -> Unit)? = null,
) {
    val colors = NexioTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp).heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.weight(1f).heightIn(min = 44.dp).clip(ContinuousCapsule)
                .then(if (onToggle == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onToggle)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            NexioText(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
            if (expanded != null) {
                Icon(
                    NexioIcons.ChevronForward,
                    t(if (expanded) R.string.hide_comments else R.string.show_comments),
                    Modifier.size(15.dp).rotate(if (expanded) -90f else 90f),
                    tint = colors.onSurface.copy(alpha = 0.68f),
                )
            }
        }
        if (action != null && onAction != null) {
            Row(
                modifier = Modifier.heightIn(min = 44.dp).clip(ContinuousCapsule)
                    .clickable(role = Role.Button, onClick = onAction).padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                NexioText(action, color = colors.onSurface.copy(alpha = 0.68f), style = NexioTheme.textStyles.footnote1)
                Icon(
                    if (refresh) NexioIcons.Refresh else NexioIcons.ChevronForward,
                    null,
                    Modifier.size(if (refresh) 16.dp else 13.dp),
                    tint = colors.onSurface.copy(alpha = 0.68f),
                )
            }
        }
    }
}

@Composable
internal fun MoreFromArtist(
    works: List<Illust>,
    onOpenArtist: () -> Unit,
    onOpenDetail: (Illust) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            ArtworkSectionHeader(t(R.string.more_by_this_artist), t(R.string.all), onOpenArtist)
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(works, key = { it.id }) { work ->
                val sources = remember(work.thumbUrl) {
                    listOf(work.coverUrl, work.thumbUrl, work.masterUrl).filter(String::isNotBlank).distinct()
                }
                var source by remember(sources) { mutableIntStateOf(0) }
                val url = sources.getOrNull(source)
                val bounds = rememberMorphSourceBounds(14f)
                val ratio = if (work.height > 0 && work.width > 0) work.width.toFloat() / work.height else 0.8f
                Box(
                    Modifier.height(146.dp).width(146.dp * ratio.coerceIn(0.72f, 1.35f))
                        .hiddenWhileMorphSource(work.id).morphSourceBounds(bounds)
                        .continuousClip(14.dp).background(NexioTheme.colorScheme.surfaceContainer)
                        .clickable(role = Role.Button) {
                            bounds.register(work.id)
                            onOpenDetail(work)
                        },
                ) {
                    if (url != null) {
                        AsyncImage(
                            model = url,
                            contentDescription = work.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize(),
                            onError = { source++ },
                        )
                    } else {
                        Column(
                            Modifier.align(Alignment.Center).padding(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                NexioIcons.Image,
                                t(R.string.failed_load),
                                Modifier.size(22.dp),
                                tint = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                            NexioText(work.title, style = NexioTheme.textStyles.footnote2, maxLines = 2)
                        }
                    }
                    PageCountBadge(work.pageCount, Modifier.align(Alignment.TopEnd).padding(7.dp))
                }
            }
        }
    }
}

@Composable
internal fun ArtworkDiscussion(
    state: InlineCommentsState,
    composer: CommentComposerState,
    collapsible: Boolean,
    onOpenAll: () -> Unit,
    onOpenUser: (Long) -> Unit,
    /** 评论总数；>0 时标题显示「评论 N」，未知传 0。 */
    commentTotal: Int = 0,
) {
    val colors = NexioTheme.colorScheme
    var open by remember(state, collapsible) { mutableStateOf(!collapsible) }
    val closed = state.closed
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ArtworkSectionHeader(
            title = if (commentTotal > 0) t(R.string.comments_with_count, formatCount(commentTotal)) else t(R.string.comments),
            action = if (closed) null else t(R.string.all),
            onAction = if (closed) null else onOpenAll,
            expanded = if (collapsible) open else null,
            onToggle = if (collapsible) ({ open = !open }) else null,
        )
        if (!open) return@Column
        if (closed) {
            NexioText(
                text = t(R.string.comments_closed),
                modifier = Modifier.padding(vertical = 8.dp),
                style = NexioTheme.textStyles.footnote1,
                color = colors.onSurfaceVariant,
            )
            return@Column
        }
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp)
                .continuousClip(16.dp).background(colors.onSurface.copy(alpha = 0.065f))
                .clickable(role = Role.Button) { composer.open() }.padding(horizontal = 15.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(PexiovIcons.Write, null, Modifier.size(18.dp), tint = colors.onSurface.copy(alpha = 0.68f))
            NexioText(t(R.string.add_comment), style = NexioTheme.textStyles.body2, color = colors.onSurface.copy(alpha = 0.68f))
        }
        if (state.items.isEmpty()) {
            when {
                state.loading -> LoadingNote(text = t(R.string.loading_comments))
                state.error != null -> RetryNote(state.error.orEmpty(), state::refresh)
                state.loaded -> NexioText(
                    t(R.string.no_comments_yet),
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = colors.onSurface.copy(alpha = 0.68f),
                    style = NexioTheme.textStyles.footnote1,
                )
            }
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            state.items.forEachIndexed { index, comment ->
                val translation = rememberCommentTranslation(comment)
                if (index > 0) HorizontalDivider(modifier = Modifier.padding(start = 44.dp))
                Column(
                    modifier = Modifier
                        .commentRowFullBleed()
                        .fillMaxWidth()
                        .clickable(
                            role = Role.Button,
                            onClickLabel = t(R.string.reply),
                            onClick = { composer.open(comment) },
                        ),
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                    ) {
                        CommentItem(comment, onOpenUser, translation = translation)
                        CommentActions(
                            comment,
                            onReply = composer::open,
                            onDelete = composer::askDelete,
                            translation = translation,
                        )
                    }
                }
            }
        }
    }
}
