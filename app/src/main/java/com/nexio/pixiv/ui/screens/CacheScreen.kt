package com.nexio.pixiv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.haooz.nexioui.button.Button
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.card.PressFeedbackType
import com.haooz.nexioui.icon.NexioIcons
import com.haooz.nexioui.icon.extended.Image
import com.haooz.nexioui.icon.extended.Notes
import com.haooz.nexioui.icon.extended.Photos
import com.haooz.nexioui.icon.extended.Refresh
import com.haooz.nexioui.icon.extended.Translate
import com.haooz.nexioui.icon.extended.Update
import com.haooz.nexioui.iconbutton.IconButton
import com.haooz.nexioui.overlaydialog.LocalOverlayDialogBackdrop
import com.haooz.nexioui.overlaydialog.NexioPopupHost
import com.haooz.nexioui.overlaydialog.OverlayDialog
import com.haooz.nexioui.overlaydialog.overlayDialogBackdrop
import com.haooz.nexioui.scaffold.Scaffold
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.softglass.shape.continuousClip
import com.nexio.pixiv.data.CacheBucket
import com.nexio.pixiv.data.CacheKind
import com.nexio.pixiv.data.CacheReport
import com.nexio.pixiv.data.I18n.t
import com.nexio.pixiv.data.cacheAge
import com.nexio.pixiv.data.cacheSizeLabel
import com.nexio.pixiv.data.cacheSizeParts
import com.nexio.pixiv.ui.CacheViewModel
import com.nexio.pixiv.ui.components.NexioSubPage

/** 清理确认弹窗的目标：全部或某一类。 */
private sealed interface CacheClearTarget {
    data object All : CacheClearTarget
    data class Kind(val kind: CacheKind) : CacheClearTarget
}

internal fun cacheKindLabel(kind: CacheKind): String = when (kind) {
    CacheKind.Images -> t("图片缓存")
    CacheKind.NovelTranslations -> t("小说译文")
    CacheKind.MangaTranslations -> t("漫画译文")
    CacheKind.TagTranslations -> t("标签译文")
    CacheKind.UpdatePackages -> t("安装包")
}

/**
 * 缓存管理页：顶部大数字是缓存总占用，中间一张卡一键清理，下面按分类列出各项占用。
 *
 * 只清能重新生成 / 重新下载的缓存，已保存到相册或下载目录的文件不在此列。
 */
@Composable
internal fun CacheScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val viewModel: CacheViewModel = viewModel(key = "cache") { CacheViewModel(context.applicationContext) }
    val report = viewModel.report
    val now = remember(report) { System.currentTimeMillis() }
    var pending by remember { mutableStateOf<CacheClearTarget?>(null) }
    val list = rememberLazyListState()

    // 弹窗挂到本页自己的 popupHost：直接在采样层里画玻璃弹窗会采到自己，RenderThread 递归崩溃。
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        popupHost = { NexioPopupHost() },
    ) {
        NexioSubPage(
            title = t("缓存管理"),
            onBack = onBack,
            modifier = Modifier.fillMaxSize(),
            endAction = { backdrop, backdropAlpha, shadowAlpha ->
                IconButton(
                    onClick = viewModel::refresh,
                    backdrop = backdrop,
                    icon = NexioIcons.Refresh,
                    contentDescription = t("重新统计"),
                    backdropAlpha = backdropAlpha,
                    shadowAlpha = shadowAlpha,
                )
            },
        ) { scrollBehavior, _ ->
            val popupBackdrop = LocalOverlayDialogBackdrop.current
            LazyColumn(
                state = list,
                modifier = Modifier
                    .fillMaxSize()
                    .scrollEdge(list, scrollBehavior)
                    .collapsibleTopInset(scrollBehavior)
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = topBarContentTopPadding(scrollBehavior),
                    bottom = 32.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "total") { CacheTotalCard(report) }
                item(key = "action") {
                    CacheActionCard(
                        report = report,
                        clearing = viewModel.clearing,
                        onClearAll = { pending = CacheClearTarget.All },
                    )
                }
                item(key = "section") {
                    NexioText(
                        text = "${t("分类")} (${CacheKind.entries.size})",
                        style = NexioTheme.textStyles.body2,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp, top = 6.dp),
                    )
                }
                items(CacheKind.entries, key = { it.name }) { kind ->
                    CacheKindCard(
                        kind = kind,
                        bucket = report?.get(kind),
                        now = now,
                        onClick = {
                            if ((report?.get(kind)?.bytes ?: 0L) > 0L) pending = CacheClearTarget.Kind(kind)
                        },
                    )
                }
            }

            if (popupBackdrop != null) {
                val target = pending
                val bytes = when (target) {
                    null -> 0L
                    CacheClearTarget.All -> report?.totalBytes ?: 0L
                    is CacheClearTarget.Kind -> report?.get(target.kind)?.bytes ?: 0L
                }
                OverlayDialog(
                    show = target != null,
                    title = if (target == CacheClearTarget.All) t("清理全部缓存？") else t("清理缓存？"),
                    summary = when (target) {
                        null -> ""
                        CacheClearTarget.All -> clearSummary(bytes)
                        is CacheClearTarget.Kind -> "${cacheKindLabel(target.kind)} · ${clearSummary(bytes)}"
                    },
                    liquidGlassBackdrop = overlayDialogBackdrop(popupBackdrop),
                    renderInRootScaffold = false,
                    onDismissRequest = { pending = null },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        FlatTextButton(
                            text = t("取消"),
                            onClick = { pending = null },
                            modifier = Modifier.weight(1f),
                        )
                        FlatTextButton(
                            text = t("清理"),
                            onClick = {
                                val chosen = pending
                                pending = null
                                viewModel.clear((chosen as? CacheClearTarget.Kind)?.kind)
                            },
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun clearSummary(bytes: Long): String =
    "${t("将释放")} ${cacheSizeLabel(bytes)} · ${t("用到时会重新生成或重新下载，已保存的文件不受影响喵")}"

/** 顶部总占用：大数字 + 单位，下面一行文件数。 */
@Composable
private fun CacheTotalCard(report: CacheReport?) {
    val parts = report?.let { cacheSizeParts(it.totalBytes) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row {
                NexioText(
                    text = parts?.first ?: "…",
                    style = NexioTheme.textStyles.title1,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.alignByBaseline(),
                )
                if (parts != null && parts.second.isNotEmpty()) {
                    NexioText(
                        text = parts.second,
                        style = NexioTheme.textStyles.title4,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .alignByBaseline()
                            .padding(start = 6.dp),
                    )
                }
            }
            NexioText(
                text = when {
                    report == null -> t("正在数喵…")
                    report.totalFiles == 0 -> t("还没有缓存喵")
                    else -> "${report.totalFiles} ${t("个文件")}"
                },
                style = NexioTheme.textStyles.body2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 一键清理卡：标题 + 小徽标 + 说明 + 蓝色长按钮。 */
@Composable
private fun CacheActionCard(report: CacheReport?, clearing: Boolean, onClearAll: () -> Unit) {
    val enabled = report != null && !report.empty && !clearing
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                NexioText(
                    text = t("清理缓存"),
                    style = NexioTheme.textStyles.title4,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .background(NexioTheme.colorScheme.tertiaryContainer, RoundedCornerShape(50))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    NexioText(
                        text = t("可重建"),
                        style = NexioTheme.textStyles.footnote2,
                        color = NexioTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
            NexioText(
                text = t("清掉图片和译文缓存，用到时会重新生成喵"),
                style = NexioTheme.textStyles.body2,
                color = NexioTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onClearAll,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 28.dp,
                minHeight = 54.dp,
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                NexioText(
                    text = if (clearing) t("正在清理…") else t("立即清理"),
                    style = NexioTheme.textStyles.button,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/** 分类卡：左侧浅色圆角图标 + 名称与占用说明，右侧占用大小；点击确认清理这一项。 */
@Composable
private fun CacheKindCard(kind: CacheKind, bucket: CacheBucket?, now: Long, onClick: () -> Unit) {
    val (accent, lightBg) = cachePalette(kind)
    val dark = NexioTheme.isDark
    val subtitle = when {
        bucket == null -> t("正在数喵…")
        bucket.files == 0 -> t("还没有缓存喵")
        kind == CacheKind.TagTranslations -> "${bucket.files} ${t("条译文")}"
        else -> {
            val files = "${bucket.files} ${t("个文件")}"
            val age = cacheAge(now, bucket.oldestAt)
            if (age == null) files else "$files · ${t("最早")} $age"
        }
    }
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        pressFeedbackType = PressFeedbackType.Sink,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .continuousClip(16.dp)
                    .background(if (dark) accent.copy(alpha = 0.22f) else lightBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = cacheIcon(kind),
                    contentDescription = null,
                    tint = if (dark) lerp(accent, Color.White, 0.35f) else accent,
                    modifier = Modifier.size(26.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                NexioText(
                    text = cacheKindLabel(kind),
                    style = NexioTheme.textStyles.title4,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
                NexioText(
                    text = subtitle,
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            NexioText(
                text = bucket?.let { cacheSizeLabel(it.bytes) } ?: "…",
                style = NexioTheme.textStyles.title4,
                maxLines = 1,
            )
        }
    }
}

private fun cacheIcon(kind: CacheKind): ImageVector = when (kind) {
    CacheKind.Images -> NexioIcons.Image
    CacheKind.NovelTranslations -> NexioIcons.Notes
    CacheKind.MangaTranslations -> NexioIcons.Photos
    CacheKind.TagTranslations -> NexioIcons.Translate
    CacheKind.UpdatePackages -> NexioIcons.Update
}

/** 色彩照参考图的分类色卡：主色 + 浅底（深色模式改用主色低透明度底与提亮的主色）。 */
private fun cachePalette(kind: CacheKind): Pair<Color, Color> = when (kind) {
    CacheKind.Images -> Color(0xFF34A853) to Color(0xFFE6F7E8)
    CacheKind.NovelTranslations -> Color(0xFF7A5AF8) to Color(0xFFEEEAFB)
    CacheKind.MangaTranslations -> Color(0xFFD99A2B) to Color(0xFFFFF4E0)
    CacheKind.TagTranslations -> Color(0xFF2E9E8F) to Color(0xFFE3F5F1)
    CacheKind.UpdatePackages -> Color(0xFF3B6FE0) to Color(0xFFE8F0FE)
}
