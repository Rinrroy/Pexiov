package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.navstack.LocalContentFrozen
import com.haooz.nexioui.navstack.LocalPageVisible
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.shape.ContinuousCapsule
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.nexio.pixiv.R
import com.nexio.pixiv.data.ContentFilter
import com.nexio.pixiv.data.DownloadQueue
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.Illust
import com.nexio.pixiv.data.PixivRepository
import com.nexio.pixiv.data.SeriesRef
import com.nexio.pixiv.ui.PexiovIcons
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.RetryNote
import com.nexio.pixiv.ui.morph.hiddenWhileMorphSource
import com.nexio.pixiv.ui.morph.morphSourceBounds
import com.nexio.pixiv.ui.morph.rememberMorphSourceBounds

/** 上下话必须先取到完整标签和分级，再决定能否打开。离开详情时取消跳转。 */
@Composable
internal fun DetailSeriesCard(
    detail: Illust,
    series: SeriesRef,
    repository: PixivRepository,
    onOpenSeries: (SeriesRef) -> Unit,
    onOpenDetail: (Illust) -> Unit,
) {
    var retryId by remember(detail.id) { mutableLongStateOf(0L) }
    var requested by remember(detail.id) { mutableLongStateOf(0L) }
    var error by remember(detail.id) { mutableStateOf<String?>(null) }
    // 上一话 / 下一话没有独立卡片：用整张系列卡片的矩形当形变起点
    val morphBounds = rememberMorphSourceBounds()
    val visible = LocalPageVisible.current && !LocalContentFrozen.current
    LaunchedEffect(requested, visible) {
        val id = requested
        if (id <= 0L) return@LaunchedEffect
        if (!visible) {
            requested = 0L
            return@LaunchedEffect
        }
        error = null
        retryId = 0L
        val work = repository.illustDetail(id)
        requested = 0L
        when {
            work == null || work.id != id -> retryId = id
            !ContentFilter.visible(work) -> error = t(R.string.this_chapter_filtered_or_muted)
            else -> {
                morphBounds.register(work.id)
                onOpenDetail(work)
            }
        }
    }
    val colors = NexioTheme.colorScheme
    val accentTonal = colors.primary.copy(alpha = if (NexioTheme.isDark) 0.22f else 0.12f)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .hiddenWhileMorphSource(detail.seriesPrevId, detail.seriesNextId)
            .morphSourceBounds(morphBounds),
        insideMargin = PaddingValues(0.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(accentTonal, ContinuousRoundedRectangle(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(PexiovIcons.Series, null, Modifier.size(21.dp), tint = colors.primary)
                }
                NexioText(
                    text = detail.seriesLabel ?: series.title,
                    modifier = Modifier.weight(1f),
                    style = NexioTheme.textStyles.body1,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val exploreEnabled = requested == 0L
                val exploreTint = if (exploreEnabled) colors.primary else colors.onSurface.copy(alpha = 0.38f)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(ContinuousCapsule)
                        .background(accentTonal)
                        .clickable(enabled = exploreEnabled, role = Role.Button) { onOpenSeries(series) }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NexioText(
                        text = t(R.string.chapters_tracking),
                        modifier = Modifier.weight(1f),
                        style = NexioTheme.textStyles.body2,
                        fontWeight = FontWeight.Medium,
                        color = exploreTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(NexioIcons.ChevronForward, null, Modifier.size(16.dp), tint = exploreTint)
                }
                if (detail.seriesPrevId > 0L || detail.seriesNextId > 0L) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ChapterNavButton(
                            text = t(R.string.previous_chapter),
                            icon = NexioIcons.ChevronBackward,
                            iconLeading = true,
                            enabled = detail.seriesPrevId > 0L && requested == 0L,
                            onClick = { requested = detail.seriesPrevId },
                            modifier = Modifier.weight(1f),
                        )
                        ChapterNavButton(
                            text = t(R.string.next_chapter),
                            icon = NexioIcons.ChevronForward,
                            iconLeading = false,
                            enabled = detail.seriesNextId > 0L && requested == 0L,
                            onClick = { requested = detail.seriesNextId },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            when {
                requested > 0L -> LoadingMoreNote(
                    modifier = Modifier.padding(bottom = 8.dp),
                    text = "正在加载…",
                )
                retryId > 0L -> RetryNote(t(R.string.failed_load)) { requested = retryId }
                error != null -> NexioText(
                    text = error.orEmpty(),
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun ChapterNavButton(
    text: String,
    icon: ImageVector,
    iconLeading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NexioTheme.colorScheme
    val content = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.38f)
    val background = colors.onSurface.copy(
        alpha = when {
            !enabled -> if (NexioTheme.isDark) 0.05f else 0.03f
            NexioTheme.isDark -> 0.10f
            else -> 0.06f
        },
    )
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(ContinuousCapsule)
            .background(background)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconLeading) {
            Icon(icon, null, Modifier.size(15.dp), tint = content)
            Spacer(Modifier.width(4.dp))
        }
        NexioText(
            text = text,
            style = NexioTheme.textStyles.body2,
            color = content,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        if (!iconLeading) {
            Spacer(Modifier.width(4.dp))
            Icon(icon, null, Modifier.size(15.dp), tint = content)
        }
    }
}
