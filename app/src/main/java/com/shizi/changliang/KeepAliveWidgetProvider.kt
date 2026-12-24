package com.shizi.changliang

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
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
        private fun createRoundedBackground(context: Context, color: Int): Bitmap {
            val size = (72f * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
            val radius = 14f * context.resources.displayMetrics.density
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.FILL
            }
            val bounds = RectF(0f, 0f, size.toFloat(), size.toFloat())
            canvas.drawRoundRect(bounds, radius, radius, paint)
            return bitmap
        }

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
            val backgroundColor = appearance.getInt("color", Color.rgb(8, 15, 27))
            val opacity = appearance.getInt("opacity", 80).coerceIn(0, 100)
            val widgetBackground = Color.argb(
                opacity * 255 / 100,
                Color.red(backgroundColor),
                Color.green(backgroundColor),
                Color.blue(backgroundColor)
            )
            views.setImageViewBitmap(R.id.widget_background, createRoundedBackground(context, widgetBackground))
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
