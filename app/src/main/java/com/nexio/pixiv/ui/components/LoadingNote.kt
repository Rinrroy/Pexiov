package com.nexio.pixiv.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.progressindicator.CircularProgressIndicator
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n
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

/** 整块加载态：转圈 + 下方一行猫娘小字。 */
@Composable
fun LoadingNote(modifier: Modifier = Modifier) {
    val note = rememberLoadingNote()
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CircularProgressIndicator()
        NexioText(
            text = note,
            style = NexioTheme.textStyles.footnote2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** 列表尾部 / 续页加载：小转圈 + 右侧一行小字。 */
@Composable
fun LoadingMoreNote(
    modifier: Modifier = Modifier,
    @StringRes text: Int = LOADING_MORE_NOTE,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            size = 16.dp,
        )
        NexioText(
            text = I18n.t(text),
            style = NexioTheme.textStyles.footnote2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 骨架屏上方的一行小字（不占太多高度）。 */
@Composable
fun LoadingCaption(modifier: Modifier = Modifier) {
    val note = rememberLoadingNote()
    NexioText(
        text = note,
        style = NexioTheme.textStyles.footnote2,
        color = NexioTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.padding(vertical = 6.dp),
    )
}
