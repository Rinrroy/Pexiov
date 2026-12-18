package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.PixivisionItem

/**
 * 推荐页顶部的 pixivision 卡片：大图 + 站名 + 标题，下面一排圆点。
 *
 * 用 HorizontalPager 但页数开到极大、取模映射，等于无限循环：既保留库自带的甩动曲线，
 * 又永远到不了首尾——到边界不消费手势就会漏给主页切 tab 的 pager，那才是「滑着滑着跳到排行」的根因。
 */
@Composable
fun PixivisionCarousel(
    items: List<PixivisionItem>,
    onOpen: (PixivisionItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val count = items.size
    val startPage = remember(count) { Int.MAX_VALUE / 2 - (Int.MAX_VALUE / 2) % count }
    val pagerState = rememberPagerState(initialPage = startPage) { Int.MAX_VALUE }

    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            pageSpacing = 10.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val item = items[page % count]
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .continuousClip(18.dp)
                    .clickable { onOpen(item) },
            ) {
                AsyncImage(
                    model = item.coverUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.35f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.72f),
                            ),
                        ),
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    NexioText(
                        text = "pixivision",
                        style = NexioTheme.textStyles.footnote2,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                    NexioText(
                        text = item.title,
                        style = NexioTheme.textStyles.body1,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (count > 1) {
            val current = pagerState.settledPage % count
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .height(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(count) { index ->
                    val active = index == current
                    Box(
                        modifier = Modifier
                            .size(if (active) 7.dp else 6.dp)
                            .background(
                                color = if (active) {
                                    NexioTheme.colorScheme.onSurface
                                } else {
                                    NexioTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                },
                                shape = CircleShape,
                            ),
                    )
                }
            }
        }
    }
}
