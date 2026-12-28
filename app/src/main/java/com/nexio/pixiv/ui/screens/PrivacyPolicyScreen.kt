package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.background.BgEffectBackground
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronBackward
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t

/** 隐私政策全文页：标题 + 更新日期 + 分节卡片。 */
@Composable
internal fun PrivacyPolicyScreen(onBack: () -> Unit) {
    val pageBackdrop = rememberLayerBackdrop()
    Box(Modifier.fillMaxSize()) {
        BgEffectBackground(
            dynamicBackground = true,
            modifier = Modifier.fillMaxSize().layerBackdrop(pageBackdrop),
            isDark = NexioTheme.isDark,
        ) {}
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = subPageTopPadding(hasSmallTitle = false),
                bottom = SubPageBottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    NexioText(
                        text = t(R.string.pexiov_privacy_policy),
                        style = NexioTheme.textStyles.title2,
                        color = NexioTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(6.dp))
                    NexioText(
                        text = PrivacyPolicyText.updated,
                        style = NexioTheme.textStyles.body2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(PrivacyPolicyText.sections) { section ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp)) {
                        NexioText(
                            text = section.title,
                            style = NexioTheme.textStyles.title3,
                            color = NexioTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(10.dp))
                        section.paragraphs.forEach { paragraph ->
                            NexioText(
                                text = paragraph,
                                style = NexioTheme.textStyles.body2,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 10.dp),
                            )
                        }
                    }
                }
            }
        }
        IconButton(
            onClick = onBack,
            backdrop = pageBackdrop,
            icon = NexioIcons.ChevronBackward,
            contentDescription = t(R.string.back),
            performHapticFeedback = false,
            iconSize = 25.dp,
            iconOffset = DpOffset(x = (-2).dp, y = 0.dp),
            modifier = Modifier
                .align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
                .padding(start = 12.dp, top = 4.dp),
        )
    }
}
