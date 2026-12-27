package com.nexio.pixiv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.AppIcon

/**
 * 冷启动遮罩：主题底色（浅 #F4F4F4 / 深黑，与窗口底色、系统启动窗口同色）+ 居中的 Pexiov logo。
 * 读偏好/解码存档完成前一直显示，完成后 NexioPixivApp 才换成真正的内容。
 */
@Composable
internal fun SplashMask() {
    Box(
        modifier = Modifier.fillMaxSize().background(NexioTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            AppIcon(96.dp, Modifier.continuousClip(26.dp))
            NexioText(
                text = t(R.string.app_name),
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = NexioTheme.colorScheme.onSurface,
            )
        }
    }
}
