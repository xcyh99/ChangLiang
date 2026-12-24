package com.shizi.changliang

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews

class KeepAliveWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        update(context, appWidgetManager, appWidgetIds)
    }

    companion object {
        fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val mode = KeepAliveController.mode(context)
            val active = mode != KeepAlivePolicy.MODE_OFF
            val lastMode = KeepAliveController.lastMode(context)
            val lastDuration = KeepAliveController.lastDurationMillis(context)
            val durationText = when (lastMode) {
                KeepAlivePolicy.MODE_ALWAYS -> "一直亮"
                KeepAlivePolicy.MODE_TIMER -> {
                    val minutes = ((lastDuration + 59_999L) / 60_000L).coerceAtLeast(1L)
                    "${minutes}分钟"
                }
                else -> "一直亮"
            }
            val stateColor = if (active) Color.rgb(255, 213, 79) else Color.rgb(158, 158, 158)
            val views = RemoteViews(context.packageName, R.layout.widget_keep_alive)
            val appearance = context.getSharedPreferences("widget_appearance", Context.MODE_PRIVATE)
            val backgroundColor = appearance.getInt("color", Color.rgb(13, 43, 91))
            val opacity = appearance.getInt("opacity", 80).coerceIn(0, 100)
            val widgetBackground = Color.argb(
                opacity * 255 / 100,
                Color.red(backgroundColor),
                Color.green(backgroundColor),
                Color.blue(backgroundColor)
            )
            views.setInt(R.id.widget_root, "setBackgroundColor", widgetBackground)
            views.setImageViewResource(
                R.id.widget_bulb,
                if (active) R.drawable.ic_bulb_on else R.drawable.ic_bulb_off
            )
            views.setTextViewText(R.id.widget_status, if (active) "常亮中" else "已关闭")
            views.setTextViewText(R.id.widget_duration, durationText)
            views.setTextColor(R.id.widget_status, stateColor)
            views.setTextColor(R.id.widget_duration, stateColor)
            val intent = Intent(context, WidgetActionReceiver::class.java)
                .setAction("com.shizi.changliang.ACTION_TOGGLE")
            val pending = PendingIntent.getBroadcast(
                context, 702, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            ids.forEach { manager.updateAppWidget(it, views) }
        }
    }
}
