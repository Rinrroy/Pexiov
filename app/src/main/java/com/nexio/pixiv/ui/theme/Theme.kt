package com.nexio.pixiv.ui.theme

import androidx.compose.runtime.Composable
import com.haooz.nexioui.theme.NexioTheme

/**
 * 主题统一走 NexioUI：浅色默认白底（NexioLightColorScheme），
 * 控件、按压指示与过滚动都由库提供。
 */
@Composable
fun NexioPixivTheme(
    isDark: Boolean,
    content: @Composable () -> Unit,
) {
    NexioTheme(isDark = isDark, content = content)
}
