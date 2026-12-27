package com.nexio.pixiv.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.nexio.pixiv.R
import com.nexio.pixiv.data.I18n

/** 系统「添加到桌面」确认结果回调：成功时带新分配的 appWidgetId，给用户一个明确反馈。 */
class WidgetPinReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        if (id > 0) {
            Toast.makeText(context.applicationContext, I18n.t(R.string.added_home_screen), Toast.LENGTH_SHORT).show()
        }
    }
}
