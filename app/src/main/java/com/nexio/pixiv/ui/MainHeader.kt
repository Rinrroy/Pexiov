package com.nexio.pixiv.ui

import androidx.compose.ui.unit.dp
import com.haooz.nexioui.segmentedcontrol.SegmentedControlDefaults
import com.nexio.pixiv.data.NovelRankingMode
import com.nexio.pixiv.data.RankingMode

/**
 * 排行主分段前三格：插画日榜 / 周榜 / 月榜；第四格是「小说」（切到小说排行，原创榜收进特色菜单）。
 */
internal val MainRankingNormalModes = listOf(
    RankingMode.DAILY,
    RankingMode.WEEKLY,
    RankingMode.MONTHLY,
)

/** 小说排行在主分段里的日 / 周 / 月（与插画的三个主分段同位置）。 */
internal val MainNovelRankingModes = listOf(
    NovelRankingMode.DAILY,
    NovelRankingMode.WEEKLY,
    NovelRankingMode.MONTHLY,
)

/**
 * 主界面分段控件行的固定尺寸（分段现在放在各页列表首项，随内容一起滚出屏幕）：
 * 行高 42dp；顶栏渐进模糊带在无大标题展开量的页面上按「一行分段」的高度兜底，
 * 保证假渐进模糊样式下顶部糊带的观感一致。
 */
internal object MainHeaderMetrics {
    val TopPadding = 8.dp
    val BottomGap = 10.dp
    val RowHeight = SegmentedControlDefaults.ContainerHeight

    /** 顶栏底到列表内容起始的总高度（一行分段）。 */
    val SingleRowHeight = TopPadding + RowHeight + BottomGap
}
