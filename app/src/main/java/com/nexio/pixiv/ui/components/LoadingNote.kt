package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.ContinuousCapsule
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.PexiovIcons
import kotlinx.coroutines.delay

/** 加载时轮换的提示文案，显示时按当前语言读取。 */
internal val loadingNotes = listOf(
    R.string.digging_around_one_moment,
    R.string.network_bit_slow_hang,
    R.string.carrying_works_over,
    R.string.almost_there_no_rush,
)

/** 每次翻页 / 续页时的小字。 */
internal val LOADING_MORE_NOTE = R.string.turning_one_more_page

private const val NOTE_INTERVAL_MS = 2600L

/** 每 2.6 秒换一句的加载小字。 */
@Composable
fun rememberLoadingNote(notes: List<Int> = loadingNotes): String {
    var index by remember { mutableIntStateOf(0) }
    LaunchedEffect(notes) {
        while (true) {
            delay(NOTE_INTERVAL_MS)
            index = (index + 1) % notes.size
        }
    }
    return I18n.t(notes[index.coerceIn(0, notes.lastIndex)])
}

/** 内容已出现时，进度与重试只占一行，失败保留已读列表。 */
@Composable
fun LoadingMoreNote(modifier: Modifier = Modifier, text: String = "正在加载更多…") {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 44.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
    ) {
        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, size = 16.dp)
        NexioText(
            text = t(text),
            style = NexioTheme.textStyles.footnote1,
            color = NexioTheme.colorScheme.onSurface.copy(alpha = 0.68f),
        )
    }
}

@Composable
internal fun RetryButton(onClick: () -> Unit, compact: Boolean = true) {
    val colors = NexioTheme.colorScheme
    val ink = if (compact) colors.primary else colors.onPrimary
    Row(
        Modifier.heightIn(min = 44.dp).clip(ContinuousCapsule)
            .background(if (compact) colors.primary.copy(alpha = 0.10f) else colors.primary)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = if (compact) 16.dp else 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(NexioIcons.Refresh, null, Modifier.size(17.dp), tint = ink)
        NexioText(
            text = t(if (compact) "重试" else "重新加载"),
            style = NexioTheme.textStyles.body2,
            color = ink,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
internal fun RetryNote(text: String = t(R.string.local_ui_0069), onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        Row(
            Modifier.widthIn(max = 420.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            NexioText(
                text.ifBlank { t(R.string.failed_load) },
                modifier = Modifier.weight(1f, fill = false),
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurface.copy(alpha = 0.72f),
            )
            RetryButton(onRetry)
        }
    }
}

/** 首屏失败单独呈现。原因可以是权限、限流或连接错误，保留服务返回的具体信息。 */
@Composable
internal fun LoadFailure(
    reason: String? = null,
    title: String = t(R.string.failed_load),
    color: Color = NexioTheme.colorScheme.onSurface,
    onRetry: () -> Unit,
) {
    val detail = reason?.trim()?.takeIf { it.isNotEmpty() && it != title && it != t(R.string.failed_load) }
    val accent = NexioTheme.colorScheme.primary
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(68.dp).background(accent.copy(alpha = 0.09f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(PexiovIcons.CloudAlert, null, Modifier.size(36.dp), tint = accent)
        }
        NexioText(
            title,
            modifier = Modifier.padding(top = 16.dp),
            style = NexioTheme.textStyles.body1,
            fontWeight = FontWeight.SemiBold,
            color = color,
            textAlign = TextAlign.Center,
        )
        NexioText(
            detail ?: t(R.string.local_ui_0111),
            modifier = Modifier.widthIn(max = 288.dp).padding(top = 6.dp, bottom = 20.dp),
            style = NexioTheme.textStyles.footnote1,
            color = color.copy(alpha = color.alpha * 0.68f),
            textAlign = TextAlign.Center,
        )
        RetryButton(onRetry, compact = false)
    }
}
