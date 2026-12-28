package com.nexio.pixiv.ui.screens

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Process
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
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.nexioui.topappbar.topBarContentTopPadding
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.widget.RankingWidget
import com.nexio.pixiv.widget.RankingWidgetProvider
import com.nexio.pixiv.widget.WidgetPinReceiver
import com.nexio.pixiv.widget.WidgetSnapshot
import com.nexio.pixiv.widget.WidgetStyle
import java.text.NumberFormat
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
    var snapshot by remember { mutableStateOf<WidgetSnapshot?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var autoPinDone by remember { mutableStateOf(false) }
    var pinStatus by remember { mutableStateOf<String?>(null) }

    fun refresh() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            try {
                val fresh = withContext(Dispatchers.IO) {
                    val next = RankingWidget.refreshSnapshot(context)
                    if (next != null) RankingWidget.renderAll(context, next)
                    next
                }
                if (fresh != null) snapshot = fresh
            } finally {
                refreshing = false
            }
        }
    }

    LaunchedEffect(context) {
        val cached = withContext(Dispatchers.IO) { RankingWidget.cached(context) }
        if (snapshot == null) snapshot = cached
        refresh()
    }

    fun requestPinFallback(manager: AppWidgetManager, provider: ComponentName) {
        if (!manager.isRequestPinAppWidgetSupported) {
            val message = I18n.t(R.string.this_launcher_does_not_support)
            pinStatus = message
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            return
        }
        // HyperOS / MIUI 的 AddItemActivity 会读 extras 与结果回调；两个都传非空，避免它加载后直接静默退出。
        val extras = Bundle()
        val callback = PendingIntent.getBroadcast(
            context,
            1001,
            Intent(context, WidgetPinReceiver::class.java).setAction("com.nexio.pixiv.WIDGET_PINNED"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        val requested = runCatching { manager.requestPinAppWidget(provider, extras, callback) }.getOrDefault(false)
        if (requested) {
            pinStatus = I18n.t(R.string.system_add_prompt_was_opened)
        } else {
            val message = I18n.t(R.string.could_not_open_add_prompt)
            pinStatus = message
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    fun pinToHome() {
        val manager = AppWidgetManager.getInstance(context)
        val provider = ComponentName(context.applicationContext, RankingWidgetProvider::class.java)
        // MIUI / HyperOS 桌面：requestPinAppWidget 在这类桌面上常被静默吞掉（确认页不弹），
        // 桌面自带 INSTALL_WIDGET 广播（已申请 INSTALL_WIDGET 权限）可直接添加。
        if (isMiuiLauncher(context)) {
            val before = manager.getAppWidgetIds(provider).size
            runCatching {
                val intent = Intent("com.miui.home.launcher.action.INSTALL_WIDGET").apply {
                    putExtra("miui.intent.extra.provider_component_name", provider.flattenToString())
                    putExtra("android.intent.extra.UID", Process.myUid())
                    putExtra("skipConfirmDialog", true)
                }
                context.sendBroadcast(intent)
            }
            pinStatus = I18n.t(R.string.adding_home_screen)
            scope.launch {
                delay(900)
                if (manager.getAppWidgetIds(provider).size > before) {
                    pinStatus = I18n.t(R.string.added_home_screen)
                    Toast.makeText(context, I18n.t(R.string.added_home_screen), Toast.LENGTH_SHORT).show()
                } else {
                    requestPinFallback(manager, provider)
                }
            }
            return
        }
        requestPinFallback(manager, provider)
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
        title = I18n.t(R.string.home_screen_widget),
        onBack = onBack,
        recordKey = listOf(snapshot?.illustId, snapshot?.updatedAt, refreshing),
    ) { behavior, _, _ ->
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
                    I18n.t(R.string.shows_todays_1_daily_ranking),
                )
            }
            item(key = "actions") {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        NexioText(
                            text = if (refreshing) I18n.t(R.string.refreshing_preview) else I18n.t(R.string.home_screen_widget),
                            style = NexioTheme.textStyles.subtitle,
                        )
                        FlatTextButton(
                            text = I18n.t(R.string.add_home_screen),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = { pinToHome() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FlatTextButton(
                            text = I18n.t(R.string.refresh_preview),
                            enabled = !refreshing,
                            onClick = { refresh() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        pinStatus?.let { message ->
                            NexioText(
                                text = message,
                                style = NexioTheme.textStyles.footnote1,
                                color = NexioTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Hint(
                            I18n.t(R.string.can_also_long_press_pexiov),
                        )
                    }
                }
            }
            item(key = "cover") {
                WidgetPidCard { snapshot = it }
            }
            item(key = "preview-small") {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PreviewLabel(I18n.t(R.string.small_2_2), I18n.t(R.string.full_cover_with_bottom_title))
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
                        PreviewLabel(I18n.t(R.string.wide_4_2), I18n.t(R.string.cover_left_title_artist_update))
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
                        PreviewLabel(I18n.t(R.string.large_4_4_2_4), I18n.t(R.string.full_bleed_cover_with_larger))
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

/** 米系桌面（MIUI / HyperOS）检测：有 com.miui.home 就按米系桌面处理。 */
private fun isMiuiLauncher(context: Context): Boolean = runCatching {
    context.packageManager.getPackageInfo("com.miui.home", 0)
    true
}.getOrDefault(false)

@Composable
internal fun PreviewLabel(title: String, summary: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
    val shape = ContinuousRoundedRectangle(20.dp)
    val cardColor = snapshot?.cardColor?.let { Color(it) } ?: Color(0xFF454C58)
    val custom = snapshot?.custom == true
    val title = snapshot?.title?.takeIf { it.isNotBlank() } ?: I18n.t(R.string.fetching_todays_1)
    val author = snapshot?.author.orEmpty()
    val stamp = snapshot?.updatedAt?.takeIf { it > 0L }?.let {
        SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(it))
    }.orEmpty()
    val rankText = if (custom) {
        I18n.t(R.string.widget_custom_pid_rank, snapshot?.illustId.toString())
    } else {
        "${I18n.t(R.string.daily_ranking)} · #1"
    }
    val updatedText = when {
        custom -> {
            val format = NumberFormat.getIntegerInstance(Locale.getDefault())
            I18n.t(R.string.widget_custom_stats, format.format(snapshot?.views ?: 0), format.format(snapshot?.bookmarks ?: 0))
        }
        stamp.isEmpty() -> I18n.t(R.string.tap_view)
        else -> I18n.t(R.string.updated_at, stamp)
    }
    when (style) {
        WidgetStyle.WIDE -> Row(
            modifier = modifier.clip(shape).background(cardColor),
        ) {
            CoverImage(snapshot, Modifier.weight(0.42f).fillMaxHeight())
            Column(
                modifier = Modifier.weight(0.58f).fillMaxHeight().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                RankLine(text = rankText, color = Color.White.copy(alpha = 0.8f))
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
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                NexioText(
                    text = updatedText,
                    color = Color.White.copy(alpha = 0.6f),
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
                RankLine(text = rankText, fontSize = 12)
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
                    text = updatedText,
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
                RankLine(text = rankText, fontSize = 10)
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
private fun RankLine(text: String, fontSize: Int = 11, color: Color = Color(0xFFFFB4AB)) {
    NexioText(
        text = text,
        color = color,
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

/**
 * 指定 PID 作主图卡片（安卓小组件页与小米小部件页共用）：
 * 输入 pixiv 作品 PID，确认后把该作品封面设成小组件主图；之后日榜刷新不再覆盖。
 */
@Composable
internal fun WidgetPidCard(onChanged: (WidgetSnapshot?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var currentPid by remember { mutableStateOf(RankingWidget.customPid(context)) }
    var draft by remember { mutableStateOf(currentPid.takeIf { it > 0L }?.toString().orEmpty()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PreviewLabel(
                title = I18n.t(R.string.widget_custom_pid),
                summary = if (currentPid > 0L) {
                    I18n.t(R.string.widget_custom_pid_active, currentPid.toString())
                } else {
                    I18n.t(R.string.widget_custom_pid_desc)
                },
                modifier = Modifier.fillMaxWidth(),
            )
            TextField(
                value = draft,
                onValueChange = { input -> draft = input.filter { it.isDigit() }.take(12) },
                label = I18n.t(R.string.widget_custom_pid_hint),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            FlatTextButton(
                text = I18n.t(R.string.widget_custom_pid_apply),
                colors = ButtonDefaults.textButtonColorsPrimary(),
                enabled = !busy && draft.toLongOrNull()?.let { it > 0L } == true,
                onClick = {
                    val pid = draft.toLongOrNull() ?: return@FlatTextButton
                    busy = true
                    message = null
                    scope.launch {
                        val snapshot = withContext(Dispatchers.IO) { RankingWidget.setCustomPid(context, pid) }
                        if (snapshot != null) {
                            currentPid = pid
                            onChanged(snapshot)
                        } else {
                            message = I18n.t(R.string.widget_custom_pid_failed)
                        }
                        busy = false
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            if (currentPid > 0L) {
                FlatTextButton(
                    text = I18n.t(R.string.widget_custom_pid_reset),
                    enabled = !busy,
                    onClick = {
                        busy = true
                        message = null
                        scope.launch {
                            val fresh = withContext(Dispatchers.IO) { RankingWidget.clearCustomPid(context) }
                            currentPid = RankingWidget.customPid(context)
                            if (currentPid <= 0L) draft = ""
                            if (fresh != null) onChanged(fresh)
                            busy = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            message?.let { text ->
                NexioText(
                    text = text,
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
