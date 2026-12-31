package com.nexio.pixiv.ui.screens

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.haooz.nexioui.button.ButtonDefaults
import com.haooz.nexioui.button.FlatTextButton
import com.haooz.nexioui.card.Card
import com.haooz.nexioui.text.NexioText
import com.haooz.nexioui.theme.NexioTheme
import com.haooz.nexioui.topappbar.collapsibleTopInset
import com.nexio.pixiv.R
import com.nexio.pixiv.data.FavoritesStore
import com.nexio.pixiv.data.I18n
import com.nexio.pixiv.ui.components.NexioSubPage
import com.nexio.pixiv.ui.components.scrollEdge
import com.nexio.pixiv.widget.RankingWidget
import com.nexio.pixiv.widget.WidgetPinReceiver
import com.nexio.pixiv.widget.WidgetSnapshot
import com.nexio.pixiv.widget.WidgetStyle
import com.nexio.pixiv.widget.XiaomiPinResult
import com.nexio.pixiv.widget.XiaomiWidgetPinning
import com.nexio.pixiv.widget.XiaomiWidgetVariant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 小米小部件设置页：两款小米桌面专属小组件（2×2 / 4×2）。
 *
 * 点「添加到桌面」走小米私有安装广播（`INSTALL_WIDGET`）；缺「创建桌面快捷方式」权限时
 * 跳到系统权限页，返回后自动重试一次；成功与否由桌面 onUpdate 带回的新 widget id 确认（会弹 Toast）。
 */
@Composable
internal fun XiaomiWidgetSettingsScreen(
    onBack: () -> Unit,
    favorites: FavoritesStore,
    onOpenLogin: () -> Unit,
    widgetId: Int = 0,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var snapshot by remember { mutableStateOf<WidgetSnapshot?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var pendingPermission by remember { mutableStateOf<XiaomiWidgetVariant?>(null) }
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    val pickerState = rememberWidgetFavoritePickerState()
    val pidController = remember(context, widgetId) { WidgetPidController(context, widgetId) { snapshot = it } }

    fun addToHome(variant: XiaomiWidgetVariant, fromRetry: Boolean = false) {
        status = I18n.t(R.string.adding_home_screen)
        scope.launch {
            when (XiaomiWidgetPinning.request(context, variant)) {
                XiaomiPinResult.ADDED -> {
                    pendingPermission = null
                    status = I18n.t(R.string.added_home_screen)
                }
                XiaomiPinResult.REQUESTED -> Unit
                XiaomiPinResult.NEED_PERMISSION -> {
                    if (fromRetry) {
                        val message = I18n.t(R.string.xiaomi_widget_unavailable)
                        status = message
                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                    } else {
                        pendingPermission = variant
                        status = I18n.t(R.string.xiaomi_widget_permission_required)
                        Toast.makeText(context, status, Toast.LENGTH_LONG).show()
                        runCatching {
                            context.startActivity(XiaomiWidgetPinning.permissionSettingsIntent(context))
                        }
                    }
                }
                XiaomiPinResult.UNAVAILABLE -> {
                    pendingPermission = null
                    if (requestSystemPin(context, variant)) {
                        status = I18n.t(R.string.system_add_prompt_was_opened)
                    } else {
                        val message = I18n.t(R.string.xiaomi_widget_unavailable)
                        status = message
                        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    // 权限页返回（ON_RESUME）后自动再试一次刚才那一款
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val variant = pendingPermission
                if (variant != null) {
                    pendingPermission = null
                    addToHome(variant, fromRetry = true)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(context, widgetId) {
        val cached = withContext(Dispatchers.IO) { RankingWidget.cached(context, widgetId) }
        if (snapshot == null) snapshot = cached
        val fresh = withContext(Dispatchers.IO) { RankingWidget.refreshSnapshot(context, widgetId) }
        if (fresh != null) snapshot = fresh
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
            if (widgetId > 0) R.string.widget_instance_settings_title else R.string.xiaomi_widgets,
        ),
        onBack = onBack,
        recordKey = listOf(snapshot?.illustId, snapshot?.updatedAt, status),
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
                Hint(I18n.t(R.string.xiaomi_widget_intro))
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
            item(key = "cover") {
                WidgetPidCard(
                    controller = pidController,
                    onOpenPicker = {
                        pidController.clearMessage()
                        pickerOpen = true
                    },
                )
            }
            if (!XiaomiWidgetPinning.isMiuiLauncher(context)) {
                item(key = "not-miui") {
                    Hint(I18n.t(R.string.this_launcher_does_not_support))
                }
            }
            items(XiaomiWidgetVariant.entries, key = { it.name }) { variant ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PreviewLabel(
                            I18n.t(variant.labelRes),
                            I18n.t(variant.summaryRes),
                            Modifier.fillMaxWidth(),
                        )
                        when (variant.style) {
                            WidgetStyle.WIDE -> WidgetPreview(
                                snapshot,
                                WidgetStyle.WIDE,
                                Modifier.fillMaxWidth().height(136.dp),
                            )
                            WidgetStyle.LARGE -> WidgetPreview(
                                snapshot,
                                WidgetStyle.LARGE,
                                Modifier.fillMaxWidth().aspectRatio(1.15f),
                            )
                            else -> WidgetPreview(
                                snapshot,
                                WidgetStyle.SMALL,
                                Modifier.width(160.dp).height(160.dp),
                            )
                        }
                        FlatTextButton(
                            text = I18n.t(R.string.add_home_screen),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            onClick = { addToHome(variant) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            status?.let { message ->
                item(key = "status") {
                    NexioText(
                        text = message,
                        style = NexioTheme.textStyles.footnote1,
                        color = NexioTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** 非小米桌面 / 私有广播不可用时的回落：走系统 requestPinAppWidget。 */
private fun requestSystemPin(context: Context, variant: XiaomiWidgetVariant): Boolean {
    val app = context.applicationContext
    val manager = AppWidgetManager.getInstance(app)
    if (!manager.isRequestPinAppWidgetSupported) return false
    val provider = ComponentName(app, variant.providerClass)
    val callback = PendingIntent.getBroadcast(
        app,
        1001,
        Intent(app, WidgetPinReceiver::class.java).setAction("com.nexio.pixiv.WIDGET_PINNED"),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
    )
    return runCatching { manager.requestPinAppWidget(provider, Bundle(), callback) }.getOrDefault(false)
}
