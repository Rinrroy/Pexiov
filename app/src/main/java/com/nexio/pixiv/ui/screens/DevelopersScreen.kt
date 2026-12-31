package com.nexio.pixiv.ui.screens

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.ChevronForward
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.AuthorAvatar

/** 开发者页成员：GitHub 用户名 + 角色文案。 */
private data class Developer(@StringRes val role: Int, val github: String)

private val PexiovDevelopers = listOf(
    Developer(R.string.developer, "Rinrroy"),
    Developer(R.string.technical_support, "SoxiaLiSA"),
    Developer(R.string.developer_role_ui_design, "HaoZai000"),
    Developer(R.string.developer_role_standards_tests, "Star-ZER0"),
    Developer(R.string.ui_landscape_adaptation, "Sennagi"),
    Developer(R.string.developer_role_performance, "SystemTemp"),
)

/** 开发者页：列出为 Pexiov 出过力的成员，点按打开对应 GitHub 主页。 */
@Composable
internal fun DevelopersScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    SettingsSubScaffold(
        title = t(R.string.developer),
        onBack = onBack,
        hasSmallTitle = false,
    ) {
        NexioText(
            text = t(R.string.developers_subtitle),
            fontSize = 14.sp,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            // 正文左右 16dp + 这里 12dp = 28dp，与折叠大标题的 TitlePadding 对齐
            modifier = modifier.padding(horizontal = 12.dp),
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                PexiovDevelopers.forEach { developer ->
                    DeveloperRow(developer) {
                        val url = if (developer.github == "SystemTemp") {
                            "https://systemtemp.pages.dev"
                        } else {
                            "https://github.com/${developer.github}"
                        }
                        uriHandler.openUri(url)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeveloperRow(developer: Developer, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AuthorAvatar(
            name = developer.github,
            model = "https://github.com/${developer.github}.png?size=160",
            size = 44.dp,
        )
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            NexioText(
                text = developer.github,
                style = NexioTheme.textStyles.title4,
                color = NexioTheme.colorScheme.onSurface,
            )
            NexioText(
                text = t(developer.role),
                style = NexioTheme.textStyles.footnote1,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = NexioIcons.ChevronForward,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = NexioTheme.colorScheme.onSurfaceVariantActions,
        )
    }
}
