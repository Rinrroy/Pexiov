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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.textfield.TextField
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.haooz.softglass.shape.ContinuousRoundedRectangle
import com.nexio.pixiv.R
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.widget.RankingWidget
import com.nexio.pixiv.widget.StandardWidgetVariant
import com.nexio.pixiv.widget.WidgetPinOutcome
import com.nexio.pixiv.widget.WidgetPinReceiver
import com.nexio.pixiv.widget.WidgetPinRoute
import com.nexio.pixiv.widget.WidgetSnapshot
import com.nexio.pixiv.widget.WidgetStyle
import com.nexio.pixiv.widget.XiaomiWidgetPinning
import com.nexio.pixiv.widget.standardPinRoute
import com.nexio.pixiv.widget.systemPinOutcome
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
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
    favorites: FavoritesStore,
    onOpenLogin: () -> Unit,
    autoPin: Boolean = false,
    widgetId: Int = 0,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    val miuiLauncher = rememberIsMiuiLauncher()
    var snapshot by remember { mutableStateOf<WidgetSnapshot?>(null) }
    var refreshing by remember { mutableStateOf(false) }
    var autoPinDone by remember { mutableStateOf(false) }
    var pinStatus by remember { mutableStateOf<String?>(null) }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val pickerState = rememberWidgetFavoritePickerState()
    val pidController = remember(context, widgetId) { WidgetPidController(context, widgetId) { snapshot = it } }

    fun refresh() {
        if (refreshing) return
        refreshing = true
        scope.launch {
            try {
                val fresh = withContext(Dispatchers.IO) {
                    RankingWidget.refreshSnapshot(context, widgetId)
                }
                if (fresh != null) snapshot = fresh
            } finally {
                refreshing = false
            }
        }
    }

    LaunchedEffect(context, widgetId) {
        val cached = withContext(Dispatchers.IO) { RankingWidget.cached(context, widgetId) }
        if (snapshot == null) snapshot = cached
        refresh()
    }

    fun pinCallback(): PendingIntent = PendingIntent.getBroadcast(
        context,
        1001,
        Intent(context, WidgetPinReceiver::class.java).setAction("com.nexio.pixiv.WIDGET_PINNED"),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )

    fun showManualFallback() {
        val message = I18n.t(R.string.widget_manual_add_fallback)
        pinStatus = message
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    // MIUI 广播未添加成功时的原有兜底：再尝试一次系统 requestPinAppWidget。
    fun requestPinFallback(manager: AppWidgetManager, provider: ComponentName) {
        if (!manager.isRequestPinAppWidgetSupported) {
            val message = I18n.t(R.string.this_launcher_does_not_support)
            pinStatus = message
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            return
        }
        val requested = runCatching { manager.requestPinAppWidget(provider, Bundle(), pinCallback()) }.getOrDefault(false)
        if (requested) {
            pinStatus = I18n.t(R.string.system_add_prompt_was_opened)
        } else {
            val message = I18n.t(R.string.could_not_open_add_prompt)
            pinStatus = message
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    // 非小米标准桌面：走系统 requestPinAppWidget；调用失败时提示并按页面下方步骤手动添加。
    fun requestStandardPin(manager: AppWidgetManager, variant: StandardWidgetVariant) {
        val provider = ComponentName(context.applicationContext, variant.providerClass)
        val supported = manager.isRequestPinAppWidgetSupported
        // extras 与回调都传非空，兼容会读取 extras / 结果回调的桌面实现。
        val requested = if (supported) {
            runCatching { manager.requestPinAppWidget(provider, Bundle(), pinCallback()) }.getOrDefault(false)
        } else {
            false
        }
        when (systemPinOutcome(isRequestPinSupported = supported, requestAccepted = requested)) {
            WidgetPinOutcome.REQUESTED -> pinStatus = I18n.t(R.string.widget_manual_add_prompt_hint)
            WidgetPinOutcome.MANUAL_GUIDE -> showManualFallback()
        }
    }

    fun addToHome(variant: StandardWidgetVariant = StandardWidgetVariant.COMPACT) {
        val manager = AppWidgetManager.getInstance(context)
        val route = standardPinRoute(miuiLauncher, manager.isRequestPinAppWidgetSupported)
        if (route == WidgetPinRoute.MANUAL_GUIDE) {
            showManualFallback()
            return
        }
        if (route == WidgetPinRoute.SYSTEM_PIN) {
            requestStandardPin(manager, variant)
            return
        }
        val provider = ComponentName(context.applicationContext, variant.providerClass)
        // MIUI / HyperOS 桌面：requestPinAppWidget 在这类桌面上常被静默吞掉（确认页不弹），
        // 桌面自带 INSTALL_WIDGET 广播（已申请 INSTALL_WIDGET 权限）可直接添加。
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
    }

    // 从长按图标「添加小部件」快捷方式进来：预览出来后直接拉起添加
    LaunchedEffect(autoPin) {
        if (autoPin && !autoPinDone) {
            autoPinDone = true
            delay(400)
            addToHome()
        }
    }

    if (pickerOpen) {
        WidgetFavoritePicker(
            favorites = favorites,
            controller = pidController,
            state = pickerState,
            onBack = { pickerOpen = false },
            onOpenLogin = onOpenLogin,
        )
        return
    }

    NexioSubPage(
        title = I18n.t(
            if (widgetId > 0) R.string.widget_instance_settings_title else R.string.home_screen_widget,
        ),
        onBack = onBack,
        recordKey = listOf(snapshot?.illustId, snapshot?.updatedAt, refreshing),
    ) { behavior, _, _ ->
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize()
                .scrollEdge(list, behavior)
                .collapsibleTopInset(behavior)
                .nestedScroll(behavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = subPageTopPadding(hasSmallTitle = false),
                bottom = SubPageBottomPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "intro") {
                Hint(
                    I18n.t(R.string.shows_todays_1_daily_ranking),
                )
            }
            item(key = "cover-scope-hint") {
                Hint(
                    I18n.t(
                        if (widgetId > 0) {
                            R.string.widget_instance_hint
                        } else {
                            R.string.widget_default_cover_hint
                        },
                    ),
                )
            }
            item(key = "actions") {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        FlatTextButton(
                            text = I18n.t(R.string.add_home_screen),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = { addToHome() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        FlatTextButton(
                            text = I18n.t(if (refreshing) R.string.refreshing_preview else R.string.refresh_preview),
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
                    }
                }
            }
            item(key = "cover") {
                WidgetPidCard(
                    controller = pidController,
                    onOpenPicker = {
                        pidController.clearMessage()
                        pickerOpen = true
                    },
                )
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
                        if (!miuiLauncher) {
                            AddSizeButton { addToHome(StandardWidgetVariant.COMPACT) }
                        }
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
                        if (!miuiLauncher) {
                            AddSizeButton { addToHome(StandardWidgetVariant.WIDE) }
                        }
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
                        if (!miuiLauncher) {
                            AddSizeButton { addToHome(StandardWidgetVariant.LARGE) }
                        }
                    }
                }
            }
            if (!miuiLauncher) {
                item(key = "manual-add") {
                    Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            NexioText(
                                text = I18n.t(R.string.widget_manual_add_title),
                                style = NexioTheme.textStyles.subtitle,
                                color = NexioTheme.colorScheme.onSurface,
                            )
                            ManualAddStep("1", I18n.t(R.string.widget_manual_add_step_1))
                            ManualAddStep("2", I18n.t(R.string.widget_manual_add_step_2))
                            ManualAddStep("3", I18n.t(R.string.widget_manual_add_step_3))
                        }
                    }
                }
            }
        }
    }
}

/** 非小米标准桌面时每个预览卡片下的「添加此尺寸」按钮，走系统 requestPinAppWidget。 */
@Composable
private fun AddSizeButton(onClick: () -> Unit) {
    FlatTextButton(
        text = I18n.t(R.string.widget_add_size),
        colors = ButtonDefaults.textButtonColorsPrimary(),
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    )
}

/** 手动添加步骤的一行：序号 + 说明。 */
@Composable
private fun ManualAddStep(index: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NexioText(
            text = index,
            style = NexioTheme.textStyles.footnote1,
            color = NexioTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
        NexioText(
            text = text,
            style = NexioTheme.textStyles.footnote1,
            color = NexioTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
    }
}

/** 从系统设置切回时重新判断，避免在页面停留期间切换默认桌面后仍走旧入口。 */
@Composable
internal fun rememberIsMiuiLauncher(): Boolean {
    val context = LocalContext.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    return remember(context, lifecycleState) { XiaomiWidgetPinning.isMiuiLauncher(context) }
}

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
        SimpleDateFormat("MM-dd HH:mm", I18n.locale).format(Date(it))
    }.orEmpty()
    val rankText = if (custom) {
        I18n.t(R.string.widget_custom_pid_rank, snapshot.illustId.toString())
    } else {
        "${I18n.t(R.string.daily_ranking)} · #1"
    }
    val updatedText = when {
        custom -> {
            val format = NumberFormat.getIntegerInstance(I18n.locale)
            I18n.t(R.string.widget_custom_stats, format.format(snapshot.views), format.format(snapshot.bookmarks))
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
 * 小组件主图设置状态（安卓小组件页与小米小部件页共用）：
 * PID 输入和「从收藏选择」都通过 [apply] 走同一套 setCustomPid 保存、渲染与回传路径。
 * 控制器挂在设置页上，开关收藏选择面板、页面重组时输入内容、忙碌状态与提示不会丢。
 */
@Stable
internal class WidgetPidController(
    context: Context,
    val widgetId: Int = 0,
    private val onChanged: (WidgetSnapshot?) -> Unit,
) {
    private val appContext = context.applicationContext
    private var defaultPid by mutableLongStateOf(RankingWidget.customPid(appContext))
    private var overridePid by mutableLongStateOf(
        if (widgetId > 0 && RankingWidget.hasOwnOverride(appContext, widgetId)) {
            RankingWidget.effectivePid(appContext, widgetId)
        } else {
            0L
        },
    )

    /** 当前实际生效的主图 PID（实例覆盖优先，否则跟随应用级默认）；0 表示日榜第一。 */
    var currentPid by mutableLongStateOf(
        if (widgetId > 0) RankingWidget.effectivePid(appContext, widgetId) else defaultPid,
    )
        private set
    var draft by mutableStateOf(
        (if (widgetId > 0) overridePid else defaultPid).takeIf { it > 0L }?.toString().orEmpty(),
    )
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    /** 这个组件自己设置了独立主图（应用级默认设置页则看默认 PID 是否非 0）。 */
    val hasOwnPid: Boolean get() = if (widgetId > 0) overridePid > 0L else defaultPid > 0L

    fun onDraftChange(input: String) {
        draft = input.filter { it.isDigit() }.take(12)
    }

    fun clearMessage() {
        message = null
    }

    /** 应用指定作品 PID；成功后更新输入框并回调最新快照，失败保留原主图与 PID。 */
    suspend fun apply(pid: Long, failureRes: Int = R.string.widget_custom_pid_failed): Boolean {
        if (busy || pid <= 0L) return false
        busy = true
        message = null
        return try {
            val snapshot = withContext(Dispatchers.IO) {
                if (widgetId > 0) {
                    RankingWidget.setWidgetCustomPid(appContext, widgetId, pid)
                } else {
                    RankingWidget.setCustomPid(appContext, pid)
                }
            }
            if (snapshot != null) {
                if (widgetId > 0) {
                    overridePid = pid
                } else {
                    defaultPid = pid
                }
                currentPid = pid
                draft = pid.toString()
                onChanged(snapshot)
                true
            } else {
                message = I18n.t(failureRes)
                false
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Exception) {
            message = I18n.t(failureRes)
            false
        } finally {
            busy = false
        }
    }

    suspend fun reset() {
        if (busy) return
        busy = true
        message = null
        try {
            if (widgetId > 0) {
                val fresh = withContext(Dispatchers.IO) {
                    RankingWidget.clearWidgetCustomPid(appContext, widgetId)
                }
                overridePid = 0L
                defaultPid = RankingWidget.customPid(appContext)
                currentPid = RankingWidget.effectivePid(appContext, widgetId)
                draft = ""
                onChanged(fresh)
            } else {
                val fresh = withContext(Dispatchers.IO) { RankingWidget.clearCustomPid(appContext) }
                defaultPid = RankingWidget.customPid(appContext)
                currentPid = defaultPid
                draft = ""
                if (fresh != null) onChanged(fresh)
            }
        } finally {
            busy = false
        }
    }
}

/**
 * 指定 PID 作主图卡片（安卓小组件页与小米小部件页共用）：
 * 继续支持手输 pixiv 作品 PID，也可「从收藏选择」搜索并选中作品；确认后把该作品封面设成小组件主图，
 * 之后日榜刷新不再覆盖。
 */
@Composable
internal fun WidgetPidCard(
    controller: WidgetPidController,
    onOpenPicker: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PreviewLabel(
                title = I18n.t(
                    if (controller.widgetId > 0) R.string.widget_instance_cover_title else R.string.widget_custom_pid,
                ),
                summary = when {
                    controller.hasOwnPid -> {
                        I18n.t(R.string.widget_custom_pid_active, controller.currentPid.toString())
                    }
                    controller.widgetId > 0 && controller.currentPid > 0L -> {
                        I18n.t(R.string.widget_instance_follows_default_pid, controller.currentPid.toString())
                    }
                    controller.widgetId > 0 -> I18n.t(R.string.widget_instance_follows_default_daily)
                    else -> I18n.t(R.string.widget_custom_pid_desc)
                },
                modifier = Modifier.fillMaxWidth(),
            )
            TextField(
                value = controller.draft,
                onValueChange = controller::onDraftChange,
                label = I18n.t(R.string.widget_custom_pid_hint),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            FlatTextButton(
                text = I18n.t(R.string.widget_custom_pid_apply),
                colors = ButtonDefaults.textButtonColorsPrimary(),
                enabled = !controller.busy && controller.draft.toLongOrNull()?.let { it > 0L } == true,
                onClick = {
                    val pid = controller.draft.toLongOrNull() ?: return@FlatTextButton
                    scope.launch { controller.apply(pid) }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            FlatTextButton(
                text = I18n.t(R.string.widget_favorite_pick),
                enabled = !controller.busy,
                onClick = onOpenPicker,
                modifier = Modifier.fillMaxWidth(),
            )
            if (controller.hasOwnPid) {
                FlatTextButton(
                    text = I18n.t(
                        if (controller.widgetId > 0) {
                            R.string.widget_instance_reset
                        } else {
                            R.string.widget_custom_pid_reset
                        },
                    ),
                    enabled = !controller.busy,
                    onClick = { scope.launch { controller.reset() } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            controller.message?.let { text ->
                NexioText(
                    text = text,
                    style = NexioTheme.textStyles.footnote1,
                    color = NexioTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
