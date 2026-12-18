package com.nexio.pixiv.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousClip

/** 设置行圆角：组内首尾行裁成与卡片一致的 G2 圆角，中间行直角。 */
@Composable
fun Modifier.preferenceClip(position: RowPosition): Modifier = when (position) {
    RowPosition.Single -> this.continuousClip(20.dp)
    RowPosition.First -> this.clip(
        ContinuousRoundedRectangle(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 0.dp, bottomStart = 0.dp),
    )
    RowPosition.Last -> this.clip(
        ContinuousRoundedRectangle(topStart = 0.dp, topEnd = 0.dp, bottomEnd = 20.dp, bottomStart = 20.dp),
    )
    RowPosition.Middle -> this
}

enum class RowPosition { Single, First, Middle, Last }
