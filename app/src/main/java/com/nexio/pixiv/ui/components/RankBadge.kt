package com.nexio.pixiv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.text.NexioText
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.haooz.softglass.shape.continuousBorder

private val medals = listOf(
    Brush.linearGradient(listOf(Color(0xFFFFE39A), Color(0xFFFFF3CE), Color(0xFFF6B844))),
    Brush.linearGradient(listOf(Color(0xFFCBD6E3), Color(0xFFF6FBFF), Color(0xFFABBDCF))),
    Brush.linearGradient(listOf(Color(0xFFF2B58B), Color(0xFFFFDEC0), Color(0xFFD6926A))),
)

@Composable
internal fun RankBadge(rank: Int, modifier: Modifier = Modifier, compact: Boolean = false) {
    if (rank < 1) return
    val medal = medals.getOrNull(rank - 1)
    val shape = ContinuousRoundedRectangle(if (compact) 10.dp else 12.dp)
    val face = if (medal == null) {
        Modifier.background(Color(0xA0323238), shape)
    } else {
        Modifier.background(medal, shape).continuousBorder(1.dp, Color.White.copy(alpha = 0.54f), shape)
    }
    Box(
        modifier.then(face).defaultMinSize(if (compact) 21.dp else 32.dp, if (compact) 21.dp else 28.dp)
            .padding(horizontal = if (compact) 2.dp else 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        NexioText(
            text = rank.toString().padStart(2, '0'),
            fontSize = if (compact && rank >= 100) 9.sp else if (compact) 11.sp else 14.sp,
            lineHeight = if (compact) 13.sp else 16.sp,
            fontWeight = FontWeight.Bold,
            color = if (medal == null) Color.White else Color(0xFF342B26),
            maxLines = 1,
        )
    }
}
