package com.shizi.changliang

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.os.Build
import android.provider.Settings
import android.appwidget.AppWidgetManager

internal object KeepAliveController {
    private const val PREFS = "changliang_state"
    private const val KEY_MODE = "mode"
    private const val KEY_END_AT = "end_at"
    private const val KEY_ORIGINAL_TIMEOUT = "original_timeout"
    private const val KEY_HAS_ORIGINAL = "has_original"
    private const val KEY_LAST_MODE = "last_mode"
    private const val KEY_LAST_DURATION = "last_duration"
    private const val KEY_AUTO_STOP_SCREEN_OFF = "auto_stop_screen_off"
    private const val REQUEST_ALARM = 701
    const val ACTION_REFRESH = "com.shizi.changliang.ACTION_REFRESH_OR_EXPIRE"
    private var screenOffReceiver: BroadcastReceiver? = null

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun mode(context: Context): String =
        prefs(context).getString(KEY_MODE, KeepAlivePolicy.MODE_OFF) ?: KeepAlivePolicy.MODE_OFF

    fun endAt(context: Context): Long = prefs(context).getLong(KEY_END_AT, 0L)

    fun lastMode(context: Context): String =
        prefs(context).getString(KEY_LAST_MODE, KeepAlivePolicy.MODE_ALWAYS) ?: KeepAlivePolicy.MODE_ALWAYS

    fun lastDurationMillis(context: Context): Long =
        prefs(context).getLong(KEY_LAST_DURATION, 0L)

    fun isActive(context: Context): Boolean = mode(context) != KeepAlivePolicy.MODE_OFF

    fun autoStopOnScreenOff(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO_STOP_SCREEN_OFF, true)

    fun setAutoStopOnScreenOff(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO_STOP_SCREEN_OFF, enabled).apply()
        if (enabled && isActive(context)) registerScreenOffReceiver(context)
        else unregisterScreenOffReceiver(context)
    }

    private fun registerScreenOffReceiver(context: Context) {
        if (!autoStopOnScreenOff(context) || screenOffReceiver != null) return
        val appContext = context.applicationContext
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF && autoStopOnScreenOff(context)) {
                    stop(context)
                }
            }
        }
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                appContext.registerReceiver(receiver, IntentFilter(Intent.ACTION_SCREEN_OFF), Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                appContext.registerReceiver(receiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
            }
            screenOffReceiver = receiver
        } catch (_: Exception) {
            screenOffReceiver = null
        }
    }

    private fun unregisterScreenOffReceiver(context: Context) {
        val receiver = screenOffReceiver ?: return
        try { context.applicationContext.unregisterReceiver(receiver) } catch (_: Exception) { }
        screenOffReceiver = null
    }

    fun start(context: Context, mode: String, durationMillis: Long = 0L): Boolean {
        if (!Settings.System.canWrite(context)) return false
        val p = prefs(context)
        if (!p.getBoolean(KEY_HAS_ORIGINAL, false)) {
            val original = Settings.System.getInt(
                context.contentResolver,
                Settings.System.SCREEN_OFF_TIMEOUT,
                30_000
            )
            p.edit().putInt(KEY_ORIGINAL_TIMEOUT, original)
                .putBoolean(KEY_HAS_ORIGINAL, true).apply()
        }
        val endAt = if (mode == KeepAlivePolicy.MODE_TIMER) {
            System.currentTimeMillis() + durationMillis.coerceAtLeast(60_000L)
        } else 0L
        p.edit().putString(KEY_MODE, mode).putLong(KEY_END_AT, endAt)
            .putString(KEY_LAST_MODE, mode)
            .putLong(KEY_LAST_DURATION, if (mode == KeepAlivePolicy.MODE_TIMER) durationMillis.coerceAtLeast(60_000L) else 0L)
            .apply()
        applyCurrentTimeout(context)
        scheduleNext(context)
        registerScreenOffReceiver(context)
        updateWidget(context)
        return true
    }

    fun stop(context: Context): Boolean {
        cancelAlarm(context)
        unregisterScreenOffReceiver(context)
        val p = prefs(context)
        val hasOriginal = p.getBoolean(KEY_HAS_ORIGINAL, false)
        if (hasOriginal) {
            if (!Settings.System.canWrite(context)) return false
            val original = p.getInt(KEY_ORIGINAL_TIMEOUT, 30_000).coerceAtLeast(1)
            val restored = Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_OFF_TIMEOUT,
                original
            )
            if (!restored) return false
        }
        p.edit().putString(KEY_MODE, KeepAlivePolicy.MODE_OFF)
            .putLong(KEY_END_AT, 0L)
            .putBoolean(KEY_HAS_ORIGINAL, false)
            .remove(KEY_ORIGINAL_TIMEOUT).apply()
        updateWidget(context)
        return true
    }

    fun refreshOrExpire(context: Context) {
        val currentMode = mode(context)
        if (currentMode == KeepAlivePolicy.MODE_OFF) {
            updateWidget(context)
            return
        }
        if (!Settings.System.canWrite(context)) {
            updateWidget(context)
            return
        }
        registerScreenOffReceiver(context)
        if (currentMode == KeepAlivePolicy.MODE_TIMER &&
            KeepAlivePolicy.isExpired(endAt(context), System.currentTimeMillis())) {
            stop(context)
            return
        }
        applyCurrentTimeout(context)
        scheduleNext(context)
        updateWidget(context)
    }

    private fun applyCurrentTimeout(context: Context) {
        val p = prefs(context)
        val original = p.getInt(KEY_ORIGINAL_TIMEOUT, 30_000).coerceAtLeast(1)
        val timeout = when (mode(context)) {
            KeepAlivePolicy.MODE_ALWAYS -> Int.MAX_VALUE
            KeepAlivePolicy.MODE_TIMER -> {
                val remaining = (endAt(context) - System.currentTimeMillis()).coerceAtLeast(1L)
                KeepAlivePolicy.timerTimeoutMillis(original, remaining)
            }
            else -> original
        }
        Settings.System.putInt(
            context.contentResolver,
            Settings.System.SCREEN_OFF_TIMEOUT,
            timeout
        )
    }

    private fun scheduleNext(context: Context) {
        val currentMode = mode(context)
        if (currentMode == KeepAlivePolicy.MODE_OFF) return
        val whenAt = if (currentMode == KeepAlivePolicy.MODE_TIMER) {
            endAt(context)
        } else {
            KeepAlivePolicy.nextAlwaysRefreshAt(System.currentTimeMillis())
        }
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = alarmIntent(context)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pending)
            } else {
                alarm.setExact(AlarmManager.RTC_WAKEUP, whenAt, pending)
            }
        } catch (_: SecurityException) {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenAt, pending)
        }
    }

    private fun cancelAlarm(context: Context) {
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarm.cancel(alarmIntent(context))
    }

    private fun alarmIntent(context: Context): PendingIntent {
        val intent = Intent(context, KeepAliveReceiver::class.java).setAction(ACTION_REFRESH)
        return PendingIntent.getBroadcast(
            context, REQUEST_ALARM, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun updateWidget(context: Context) {
        val manager = AppWidgetManager.getInstance(context)
        val component = ComponentName(context, KeepAliveWidgetProvider::class.java)
        val ids = manager.getAppWidgetIds(component)
        if (ids.isNotEmpty()) KeepAliveWidgetProvider.update(context, manager, ids)
    }
}