package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.nexio.pixiv.R
import com.nexio.pixiv.data.HomeTab
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.ui.components.PexiovBottomBar
import com.nexio.pixiv.ui.components.SettingsGroup
import com.nexio.pixiv.ui.glass.AppMaterialSettings
import com.nexio.pixiv.ui.navigationItem

/**
 * 材质设置页：顶部放一份主页底栏的副本（可拖动滑块、可点页签，背景纯蓝），
 * 切换材质后能直接看到底栏效果；下面才是各档材质的选择行。整页固定不滚动。
 */
@Composable
internal fun MaterialSettingsScreen(onBack: () -> Unit) {
    val level = AppMaterialSettings.level
    val softTierAvailable = AppMaterialSettings.isGlassCapable()
    val materialLocked = !AppMaterialSettings.isMaterialSelectable()
    SettingsSubScaffold(
        title = t(R.string.material),
        onBack = onBack,
        recordKey = listOf(level, softTierAvailable, materialLocked),
        scrollable = false,
        hasSmallTitle = false,
    ) {
        MaterialPreviewCard()
        NexioText(
            text = t(R.string.material_preview_hint),
            style = NexioTheme.textStyles.footnote2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        SettingsGroup(title = t(R.string.app_material_effect)) {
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
                                contentDescription = t(R.string.current),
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

/**
 * 底栏预览卡：直接抄主页的 [PexiovBottomBar]（滑块能拖、页签能点），背景是一块饱和纯蓝，
 * 玻璃采的就是这块纯色底，切换材质时长相和主页底栏一致。
 */
@Composable
private fun MaterialPreviewCard() {
    val previewBackdrop = rememberLayerBackdrop()
    val items = remember { HomeTab.entries.map { it.navigationItem() } }
    var selected by remember { mutableIntStateOf(0) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .clip(RoundedCornerShape(20.dp)),
        ) {
            // 采样层：铺一层饱和的纯蓝色底，底栏的折射 / 柔光在这上面最显眼
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(previewBackdrop),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(PreviewBackdropColor),
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                PexiovBottomBar(
                    items = items,
                    selectedIndex = selected,
                    onSelect = { selected = it },
                    backdrop = previewBackdrop,
                )
            }
        }
    }
}

/** 预览底栏采样的纯色底：饱和度高的中蓝色，玻璃的折射边和柔光最容易被看出来。 */
private val PreviewBackdropColor = Color(0xFF3D7BFF)

/** 材质档的说明小字。 */
private fun materialSummary(level: String): String = when (level) {
    AppMaterialSettings.BEST -> t(R.string.material_best_summary)
    AppMaterialSettings.LIQUID -> t(R.string.liquid_stronger_refraction_shift)
    AppMaterialSettings.BALANCED -> t(R.string.frosted_blur_only_no_refraction)
    else -> t(R.string.no_glass_solid_colors_saves)
}
