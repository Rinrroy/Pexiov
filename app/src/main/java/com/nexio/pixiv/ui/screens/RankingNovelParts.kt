package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.RankingViewModel
import com.nexio.pixiv.ui.components.RetryNote

/** 小说榜列表尾部：失败重试 / 已全部加载；自动补页封顶后，只看已关注可手动继续加载。 */
@Composable
internal fun NovelRankingFooter(viewModel: RankingViewModel, followedActive: Boolean = false) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        when {
            viewModel.novelMoreFailed -> RetryNote(onRetry = viewModel::loadMoreNovel)
            !viewModel.novelHasMore -> NexioText(
                text = t(R.string.local_ui_0031),
                style = NexioTheme.textStyles.footnote2,
                fontSize = 14.sp,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            followedActive && !viewModel.novelLoading && !viewModel.novelLoadingMore && viewModel.novelError == null ->
                FlatTextButton(text = t(R.string.load_more), onClick = viewModel::loadMoreNovel)
        }
    }
}
