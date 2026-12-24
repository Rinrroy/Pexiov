package com.nexio.pixiv.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.scrolledge.scrollEdge
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.widget.RankingWidget
import com.nexio.pixiv.widget.RankingWidgetProvider
import com.nexio.pixiv.widget.WidgetSnapshot
import com.nexio.pixiv.widget.WidgetStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 桌面小组件设置页：预览三种尺寸的日榜小组件、刷新预览画面，并调起系统「添加到桌面」确认。
 * 从设置 → 桌面小组件进入；也可以从长按应用图标的「添加小部件」快捷方式进入（自动拉起添加）。
 */
@Composable
internal fun WidgetSettingsScreen(
    onBack: () -> Unit,
    autoPin: Boolean = false,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var snapshot by remember { mutableStateOf(RankingWidget.cached(context)) }
    var refreshing by remember { mutableStateOf(false) }
    var autoPinDone by remember { mutableStateOf(false) }

    fun refresh() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            val fresh = withContext(Dispatchers.IO) { RankingWidget.refreshSnapshot(context) }
            if (fresh != null) snapshot = fresh
            refreshing = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    fun pinToHome() {
        val manager = AppWidgetManager.getInstance(context)
        val provider = ComponentName(context.applicationContext, RankingWidgetProvider::class.java)
        if (!manager.isRequestPinAppWidgetSupported) {
            Toast.makeText(context, I18n.t("当前桌面不支持一键添加，请长按桌面空白处添加 Pexiov 小组件"), Toast.LENGTH_LONG).show()
            return
        }
        val requested = runCatching { manager.requestPinAppWidget(provider, null, null) }.getOrDefault(false)
        if (!requested) {
            Toast.makeText(context, I18n.t("没能调起添加确认，请在桌面长按空白处添加喵"), Toast.LENGTH_LONG).show()
        }
    }

    // 从长按图标「添加小部件」快捷方式进来：预览出来后直接拉起系统添加确认
    LaunchedEffect(autoPin) {
        if (autoPin && !autoPinDone) {
            autoPinDone = true
            delay(400)
            pinToHome()
        }
    }

    NexioSubPage(
        title = I18n.t("桌面小组件"),
        onBack = onBack,
        recordKey = listOf(snapshot?.illustId, snapshot?.updatedAt, refreshing),
    ) { behavior, _ ->
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().navigationBarsPadding()
                .scrollEdge(list, behavior)
                .collapsibleTopInset(behavior)
                .nestedScroll(behavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = topBarContentTopPadding(behavior),
                bottom = 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "intro") {
                Hint(
                    I18n.t(
                        "桌面小组件显示今天的日排行第 1 名，2×2、4×2、2×4、4×4 会自动换版式；点它直接打开作品详情喵",
                    ),
                )
            }
            item(key = "actions") {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        NexioText(
                            text = if (refreshing) I18n.t("正在刷新预览…") else I18n.t("桌面小组件"),
                            style = NexioTheme.textStyles.subtitle,
                        )
                        FlatTextButton(
                            text = I18n.t("添加到桌面"),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = { pinToHome() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FlatTextButton(
                            text = I18n.t("刷新预览"),
                            enabled = !refreshing,
                            onClick = { refresh() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Hint(
                            I18n.t("也可以长按桌面上的 Pexiov 图标，选「添加小部件」快速添加喵"),
                        )
                    }
                }
            }
            item(key = "preview-small") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PreviewLabel(I18n.t("小尺寸 · 2×2"), I18n.t("整张封面配底部标题"))
                        WidgetPreview(snapshot, WidgetStyle.SMALL, Modifier.width(160.dp).height(160.dp))
                    }
                }
            }
            item(key = "preview-wide") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PreviewLabel(I18n.t("宽版 · 4×2"), I18n.t("左侧封面，右侧标题、画师和更新时间"))
                        WidgetPreview(snapshot, WidgetStyle.WIDE, Modifier.fillMaxWidth().height(136.dp))
                    }
                }
            }
            item(key = "preview-large") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PreviewLabel(I18n.t("大尺寸 · 4×4 / 2×4"), I18n.t("大图铺满，文字更大更清楚"))
                        WidgetPreview(
                            snapshot,
                            WidgetStyle.LARGE,
                            Modifier.fillMaxWidth().aspectRatio(1.15f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewLabel(title: String, summary: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        NexioText(
            text = title,
            style = NexioTheme.textStyles.subtitle,
            color = NexioTheme.colorScheme.onSurface,
        )
        NexioText(
            text = summary,
            style = NexioTheme.textStyles.footnote2,
            color = NexioTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 与桌面 RemoteViews 同款的小组件预览（卡面深色底 + 封面 + 底部渐变信息区）。 */
@Composable
internal fun WidgetPreview(
    snapshot: WidgetSnapshot?,
    style: WidgetStyle,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    val cardColor = Color(0xFF1B1B1F)
    val title = snapshot?.title?.takeIf { it.isNotBlank() } ?: I18n.t("正在获取今天的日榜第一喵…")
    val author = snapshot?.author.orEmpty()
    val stamp = snapshot?.updatedAt?.takeIf { it > 0L }?.let {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(it))
    }.orEmpty()
    when (style) {
        WidgetStyle.WIDE -> Row(
            modifier = modifier.clip(shape).background(cardColor),
        ) {
            CoverImage(snapshot, Modifier.weight(0.42f).fillMaxHeight())
            Column(
                modifier = Modifier.weight(0.58f).fillMaxHeight().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                RankLine()
                NexioText(
                    text = title,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
                if (author.isNotEmpty()) {
                    NexioText(
                        text = author,
                        color = Color(0xFFD6D4DE),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                NexioText(
                    text = if (stamp.isEmpty()) I18n.t("点击看作品") else "${I18n.t("更新于")} $stamp",
                    color = Color(0xFF8E8C99),
                    fontSize = 10.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        WidgetStyle.LARGE -> Box(modifier = modifier.clip(shape).background(cardColor)) {
            CoverImage(snapshot, Modifier.matchParentSize())
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(150.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)))),
            )
            Column(
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp),
            ) {
                RankLine(fontSize = 12)
                NexioText(
                    text = title,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
                if (author.isNotEmpty()) {
                    NexioText(
                        text = author,
                        color = Color(0xFFD6D4DE),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                NexioText(
                    text = if (stamp.isEmpty()) I18n.t("点击看作品") else "${I18n.t("更新于")} $stamp",
                    color = Color(0xFFA9A7B4),
                    fontSize = 11.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        WidgetStyle.SMALL -> Box(modifier = modifier.clip(shape).background(cardColor)) {
            CoverImage(snapshot, Modifier.matchParentSize())
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(64.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))),
            )
            Column(
                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp),
            ) {
                RankLine(fontSize = 10)
                NexioText(
                    text = title,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
        }
    }
}

@Composable
private fun RankLine(fontSize: Int = 11) {
    NexioText(
        text = "${I18n.t("日排行")} · #1",
        color = Color(0xFFFFB4AB),
        fontSize = fontSize.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
    )
}

@Composable
private fun CoverImage(snapshot: WidgetSnapshot?, modifier: Modifier = Modifier) {
    val cover = snapshot?.cover
    if (cover != null) {
        Image(
            bitmap = cover.asImageBitmap(),
            contentDescription = snapshot.title,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Box(modifier = modifier.background(Color(0xFF2B2B31)))
    }
}
