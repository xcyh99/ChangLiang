package com.shizi.changliang

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.TypedValue
import android.widget.RemoteViews

class KeepAliveWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        update(context, appWidgetManager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: android.os.Bundle
    ) {
        update(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    companion object {
        // Recalculate all visual dimensions from the launcher's reported 1x1 cell size.
        private const val REFERENCE_CELL_DP = 72f
        private const val CONTENT_RATIO = 0.90f
        private const val REFERENCE_TEXT_SP = 14f
        private const val REFERENCE_CORNER_DP = 14f

        private fun createRoundedBackground(
            context: Context,
            color: Int,
            sideDp: Float
        ): Bitmap {
            val density = context.resources.displayMetrics.density
            val sizePx = (sideDp * density).toInt().coerceAtLeast(1)
            val radiusPx = REFERENCE_CORNER_DP * (sideDp / REFERENCE_CELL_DP) * density
            val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.FILL
            }
            val bounds = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
            canvas.drawRoundRect(bounds, radiusPx, radiusPx, paint)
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
            val appearance = context.getSharedPreferences("widget_appearance", Context.MODE_PRIVATE)
            val backgroundColor = appearance.getInt("color", Color.rgb(8, 15, 27))
            val opacity = appearance.getInt("opacity", 80).coerceIn(0, 100)
            val widgetBackground = Color.argb(
                opacity * 255 / 100,
                Color.red(backgroundColor),
                Color.green(backgroundColor),
                Color.blue(backgroundColor)
            )
            val density = context.resources.displayMetrics.density

            ids.forEach { appWidgetId ->
                val options = manager.getAppWidgetOptions(appWidgetId)
                val cellWidthDp = options.getInt(
                    AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,
                    REFERENCE_CELL_DP.toInt()
                ).coerceAtLeast(1).toFloat()
                val cellHeightDp = options.getInt(
                    AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,
                    REFERENCE_CELL_DP.toInt()
                ).coerceAtLeast(1).toFloat()

                // Keep the panel square and leave a proportional transparent margin around it.
                val cellSideDp = minOf(cellWidthDp, cellHeightDp)
                val panelSideDp = (cellSideDp * CONTENT_RATIO).coerceAtLeast(1f)
                val horizontalInsetPx = (((cellWidthDp - panelSideDp) / 2f) * density)
                    .toInt().coerceAtLeast(0)
                val verticalInsetPx = (((cellHeightDp - panelSideDp) / 2f) * density)
                    .toInt().coerceAtLeast(0)
                // Bulb follows the full widget scale; text follows only half of the scale change.
                // Example: bulb 2x => text 1.5x; bulb 0.8x => text 0.9x.
                val bulbScale = panelSideDp / REFERENCE_CELL_DP
                val textScale = 1f + (bulbScale - 1f) * 0.5f
                val textSizeSp = REFERENCE_TEXT_SP * textScale

                val views = RemoteViews(context.packageName, R.layout.widget_keep_alive)
                views.setViewPadding(
                    R.id.widget_root,
                    horizontalInsetPx,
                    verticalInsetPx,
                    horizontalInsetPx,
                    verticalInsetPx
                )
                views.setImageViewBitmap(
                    R.id.widget_background,
                    createRoundedBackground(context, widgetBackground, panelSideDp)
                )
                views.setImageViewResource(
                    R.id.widget_bulb,
                    if (active) R.drawable.ic_bulb_on else R.drawable.ic_bulb_off
                )
                views.setTextViewText(R.id.widget_status, if (active) "常亮中" else "已关闭")
                views.setTextViewText(R.id.widget_duration, durationText)
                views.setTextColor(R.id.widget_status, stateColor)
                views.setTextColor(R.id.widget_duration, stateColor)
                views.setTextViewTextSize(
                    R.id.widget_status,
                    TypedValue.COMPLEX_UNIT_SP,
                    textSizeSp
                )
                views.setTextViewTextSize(
                    R.id.widget_duration,
                    TypedValue.COMPLEX_UNIT_SP,
                    textSizeSp
                )
                val intent = Intent(context, WidgetActionReceiver::class.java)
                    .setAction("com.shizi.changliang.ACTION_TOGGLE")
                val pending = PendingIntent.getBroadcast(
                    context, 702, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(R.id.widget_root, pending)
                manager.updateAppWidget(appWidgetId, views)
            }
        }
    }
}
