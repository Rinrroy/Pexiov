package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.haooz.nexioui.basiccomponent.BasicComponent
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.divider.HorizontalDivider
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.basic.Check
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.softglass.backdrop.backdrops.layerBackdrop
import com.haooz.softglass.backdrop.backdrops.rememberLayerBackdrop
import com.nexio.pixiv.data.HomeTab
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.PexiovBottomBar
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import com.nexio.pixiv.ui.navigationItem

/**
 * 材质设置页：顶部先放一张「主页底栏预览」（复刻主页底栏、无功能），切换材质立刻看到底栏效果；
 * 下面才是各档材质的选择行。旧的材质下拉（带缩略图）已撤回，这里单独成页。
 */
@Composable
internal fun MaterialSettingsScreen(onBack: () -> Unit) {
    val level = AppMaterialSettings.level
    val softTierAvailable = AppMaterialSettings.isGlassCapable()
    val materialLocked = !AppMaterialSettings.isMaterialSelectable()
    SettingsSubScaffold(
        title = t("材质"),
        onBack = onBack,
        recordKey = listOf(level, softTierAvailable, materialLocked),
    ) {
        MaterialPreviewCard()
        NexioText(
            text = t("切换材质后，上面的底栏预览会立刻跟着变喵"),
            style = NexioTheme.textStyles.footnote2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        SettingsGroup(title = t("应用材质效果")) {
            val options = if (materialLocked) {
                listOf(AppMaterialSettings.NONE)
            } else {
                buildList {
                    if (softTierAvailable) {
                        add(AppMaterialSettings.BEST)
                        add(AppMaterialSettings.LIQUID)
                    }
                    add(AppMaterialSettings.BALANCED)
                    add(AppMaterialSettings.NONE)
                }
            }
            options.forEachIndexed { index, value ->
                val position = when {
                    options.size == 1 -> RowPosition.Single
                    index == 0 -> RowPosition.First
                    index == options.lastIndex -> RowPosition.Last
                    else -> RowPosition.Middle
                }
                BasicComponent(
                    title = AppMaterialSettings.labelOf(value),
                    summary = materialSummary(value),
                    onClick = { AppMaterialSettings.persistAndApply(value) },
                    endActions = {
                        if (level == value) {
                            Icon(
                                imageVector = NexioIcons.Basic.Check,
                                contentDescription = t("当前"),
                                tint = NexioTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                    modifier = Modifier.preferenceClip(position),
                )
                if (index != options.lastIndex) {
                    HorizontalDivider(modifier = Modifier.padding(start = 16.dp, end = 16.dp))
                }
            }
        }
    }
}

/** 底栏预览卡：模拟一页作品网格当背景，底栏是主页同款（不可点），玻璃采这份模拟背景。 */
@Composable
private fun MaterialPreviewCard() {
    val previewBackdrop = rememberLayerBackdrop()
    val items = remember { HomeTab.entries.map { it.navigationItem() } }
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(232.dp)
                .clip(RoundedCornerShape(20.dp)),
        ) {
            MockGalleryBackdrop(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(previewBackdrop),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                PexiovBottomBar(
                    items = items,
                    selectedIndex = 0,
                    onSelect = {},
                    backdrop = previewBackdrop,
                )
            }
        }
    }
}

/** 模拟主页内容：几行圆角色块（作品缩略图），让底栏玻璃的模糊 / 折射有东西可采。 */
@Composable
private fun MockGalleryBackdrop(modifier: Modifier = Modifier) {
    val palettes = listOf(
        listOf(Color(0xFFFFB4A2), Color(0xFFFF6B8B)),
        listOf(Color(0xFF9AD0FF), Color(0xFF5F7FFF)),
        listOf(Color(0xFFBFE9C2), Color(0xFF4FC08D)),
        listOf(Color(0xFFFFE08A), Color(0xFFFF9E52)),
        listOf(Color(0xFFD3B6FF), Color(0xFF9370FF)),
        listOf(Color(0xFFA8E6F0), Color(0xFF47A9CE)),
        listOf(Color(0xFFFFC7E0), Color(0xFFE86FA8)),
        listOf(Color(0xFFC7E59B), Color(0xFF7FA93B)),
        listOf(Color(0xFFFFD5B8), Color(0xFFE28242)),
    )
    Column(
        modifier = modifier
            .background(NexioTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // 顶栏占位
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(3) { index ->
                Box(
                    modifier = Modifier
                        .weight(if (index == 0) 2f else 1f)
                        .height(22.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(NexioTheme.colorScheme.surfaceContainerHigh),
                )
            }
        }
        // 三行作品色块（最后一行被底栏压住，正好给玻璃采）
        val rows = palettes.chunked(3)
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { colors ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(if (row === rows.first()) 96.dp else 84.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(colors)),
                    )
                }
            }
        }
    }
}

/** 材质档的说明小字。 */
private fun materialSummary(level: String): String = when (level) {
    AppMaterialSettings.BEST -> "最通透：柔光加折射边光"
    AppMaterialSettings.LIQUID -> "流动液态：折射位移更明显"
    AppMaterialSettings.BALANCED -> "清透磨砂：只做模糊，不折射"
    else -> "关闭玻璃：纯实色，最省电"
}
