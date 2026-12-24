package com.nexio.pixiv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.segmentedcontrol.SegmentedControl
import com.haooz.nexioui.segmentedcontrol.SegmentedControlDefaults
import com.haooz.nexioui.topbarmaterial.LocalTopBarMaterial
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.melt.GlassMeltConfig
import com.haooz.softglass.melt.GlassMeltGroup
import com.nexio.pixiv.data.RankingMode

/** 排行主分段用的固定榜单：日榜 / 周榜 / 月榜 / 原创。 */
internal val MainRankingNormalModes = listOf(
    RankingMode.DAILY,
    RankingMode.WEEKLY,
    RankingMode.MONTHLY,
    RankingMode.ORIGINAL,
)

/**
 * 主界面标题栏下方分段控件区的固定尺寸（与各页列表顶部留白共用同一套数值）：
 * 顶栏底 → 8dp → 控件 42dp → 10dp → 列表内容。
 */
internal object MainHeaderMetrics {
    val TopPadding = 8.dp
    val RowGap = 6.dp
    val BottomGap = 10.dp
    val RowHeight = SegmentedControlDefaults.ContainerHeight

    /** 顶栏底到列表内容起始的总高度。 */
    val SingleRowHeight = TopPadding + RowHeight + BottomGap
    val DoubleRowHeight = TopPadding + RowHeight + RowGap + RowHeight + BottomGap

    /** 相对 homePadding 顶距基准还要补的高度（基准已含分段区顶部 8dp，这里补控件行与底部间距）。 */
    val SingleRowContentExtra = SingleRowHeight - 8.dp
    val DoubleRowContentExtra = DoubleRowHeight - 8.dp
}

/** 标题栏下方分段区占的总高度（0 / 1 / 2 行）。 */
internal fun mainHeaderHeight(rows: Int): Dp = when {
    rows >= 2 -> MainHeaderMetrics.DoubleRowHeight
    rows == 1 -> MainHeaderMetrics.SingleRowHeight
    else -> 0.dp
}

/** 标题栏下方单行分段控件；外层关掉融球，避免和顶栏按钮粘在一起。 */
@Composable
internal fun MainHeaderSegment(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    backdrop: GlassBackdrop,
    selectOnPress: Boolean = false,
) {
    val surfaceAlpha = LocalTopBarMaterial.current?.alpha?.invoke() ?: 1f
    GlassMeltGroup(
        modifier = Modifier.fillMaxWidth(),
        config = GlassMeltConfig(enabled = false),
    ) {
        SegmentedControl(
            options = options,
            selectedIndex = selectedIndex.coerceIn(0, (options.size - 1).coerceAtLeast(0)),
            onSelect = onSelect,
            backdrop = backdrop,
            surfaceAlpha = surfaceAlpha,
            selectOnPress = selectOnPress,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 动态页主分段 +（好P友 / 最新 时的）二级分段；两条共用同一条标题栏头部区。 */
@Composable
internal fun FeedHeaderSegments(
    tabs: List<Pair<Int, String>>,
    tab: Int,
    subSelected: Int,
    onSelectTab: (Int) -> Unit,
    onSelectSub: (Int) -> Unit,
    backdrop: GlassBackdrop,
) {
    val mainIndex = tabs.indexOfFirst { it.first == tab }.coerceAtLeast(0)
    val surfaceAlpha = LocalTopBarMaterial.current?.alpha?.invoke() ?: 1f
    GlassMeltGroup(
        modifier = Modifier.fillMaxWidth(),
        config = GlassMeltConfig(enabled = false),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(MainHeaderMetrics.RowGap),
        ) {
            SegmentedControl(
                options = tabs.map { it.second },
                selectedIndex = mainIndex,
                onSelect = { index -> onSelectTab(tabs.getOrNull(index)?.first ?: 0) },
                backdrop = backdrop,
                surfaceAlpha = surfaceAlpha,
                selectOnPress = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (subSelected >= 0) {
                SegmentedControl(
                    options = listOf("插画·漫画", "小说"),
                    selectedIndex = subSelected.coerceIn(0, 1),
                    onSelect = onSelectSub,
                    backdrop = backdrop,
                    surfaceAlpha = surfaceAlpha,
                    selectOnPress = true,
                    modifier = Modifier.fillMaxWidth(0.58f),
                )
            }
        }
    }
}
