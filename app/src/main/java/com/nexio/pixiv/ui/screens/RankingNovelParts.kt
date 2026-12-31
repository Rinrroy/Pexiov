package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.RankingViewModel
import com.nexio.pixiv.ui.components.LoadingMoreNote
import com.nexio.pixiv.ui.components.RetryNote

/** 小说榜列表尾部：加载下一页 / 失败重试 / 上滑加载更多 / 已全部加载。 */
@Composable
internal fun NovelRankingFooter(viewModel: RankingViewModel) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            viewModel.novelLoadingMore -> LoadingMoreNote()
            viewModel.novelMoreFailed -> RetryNote(onRetry = viewModel::loadMoreNovel)
            viewModel.novelHasMore -> NexioText(
                text = t(R.string.local_ui_0011),
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            else -> NexioText(
                text = t(R.string.local_ui_0031),
                style = NexioTheme.textStyles.footnote2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
