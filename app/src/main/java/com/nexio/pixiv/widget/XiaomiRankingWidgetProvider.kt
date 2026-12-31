package com.nexio.pixiv.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 小米手机专用小组件基类：与安卓通用小组件共用同一份排行快照，
 * 同时响应系统刷新与小米桌面发的 `miui.appwidget.action.APPWIDGET_UPDATE`（换主题 / 深浅色时触发）。
 *
 * 三个尺寸各一个 provider（2×2 / 4×2 / 4×4，`resizeMode=none`），由小米桌面按 miuiWidget 规范加载。
 */
abstract class XiaomiRankingWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        XiaomiWidgetPinning.confirm(context, javaClass, appWidgetIds)
        runAsync { RankingWidget.refresh(context.applicationContext, appWidgetManager, appWidgetIds, javaClass) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle,
    ) {
        val ids = appWidgetManager.getAppWidgetIds(ComponentName(context, javaClass))
        runAsync { RankingWidget.renderCached(context.applicationContext, appWidgetManager, ids) }
    }

    override fun onEnabled(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = manager.getAppWidgetIds(ComponentName(context, javaClass))
        if (ids.isNotEmpty()) {
            runAsync { RankingWidget.refresh(context.applicationContext, manager, ids, javaClass) }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        runAsync { RankingWidget.deleteWidgets(context.applicationContext, appWidgetIds) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_MIUI_UPDATE) {
            val manager = AppWidgetManager.getInstance(context)
            val own = manager.getAppWidgetIds(ComponentName(context, javaClass))
            val requested = intent.getIntArrayExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS)
            val target = if (requested == null) own else own.filter { it in requested }.toIntArray()
            if (target.isNotEmpty()) onUpdate(context, manager, target)
            return
        }
        super.onReceive(context, intent)
    }

    private fun runAsync(block: suspend () -> Unit) {
        val pending = goAsync()
        val scope = CoroutineScope(Dispatchers.IO)
        scope.launch {
            try {
                withTimeoutOrNull(TimeUnit.SECONDS.toMillis(9L)) { block() }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Throwable) {
                // 任何异常都不能把桌面小组件弄崩；有旧快照就继续显示旧图
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        /** 小米桌面在主题 / 深浅色切换等场景下发的刷新广播。 */
        const val ACTION_MIUI_UPDATE = "miui.appwidget.action.APPWIDGET_UPDATE"
    }
}

/** 小米小部件 2×2（110×110dp）：整张封面 + 底部标题。 */
class XiaomiRankingCompactWidgetProvider : XiaomiRankingWidgetProvider()

/** 小米小部件 4×2（300×110dp）：左封面 + 右文字信息。 */
class XiaomiRankingWideWidgetProvider : XiaomiRankingWidgetProvider()

/** 小米小部件 4×4（300×250dp）：铺满封面 + 底部大号文字。 */
class XiaomiRankingLargeWidgetProvider : XiaomiRankingWidgetProvider()
