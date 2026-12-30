package com.nexio.pixiv.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.card.CardDefaults
import com.haooz.softglass.shape.continuousClip

/** 设置行圆角：组内首尾行裁成与卡片一致的 G2 圆角，中间行直角。 */
@Composable
fun Modifier.preferenceClip(position: RowPosition): Modifier {
    val radius = CardDefaults.CornerRadius
    return when (position) {
        RowPosition.Single -> continuousClip(radius)
        RowPosition.First -> continuousClip(radius, radius, 0.dp, 0.dp)
        RowPosition.Last -> continuousClip(0.dp, 0.dp, radius, radius)
        RowPosition.Middle -> this
    }
}

enum class RowPosition { Single, First, Middle, Last }
