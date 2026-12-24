package com.shizi.changliang

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.IBinder
import android.os.PowerManager

class KeepAliveScreenService : Service() {
    companion object {
        const val ACTION_START = "com.shizi.changliang.SCREEN_SERVICE_START"
        private const val CHANNEL_ID = "changliang_screen_keep"
        private const val NOTIFICATION_ID = 7350
    }

    private var receiverRegistered = false
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF &&
                KeepAlivePolicy.mustStopForScreenOff(
                    isInteractive(),
                    KeepAliveController.autoStopOnScreenOff(this@KeepAliveScreenService),
                    KeepAliveController.isActive(this@KeepAliveScreenService)
                )
            ) {
                KeepAliveController.stop(this@KeepAliveScreenService, stopService = false)
                stopForegroundCompat()
                stopSelf()
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!KeepAliveController.isActive(this) || !KeepAliveController.autoStopOnScreenOff(this)) {
            KeepAliveController.markScreenServiceReady(this, false)
            stopSelf()
            return START_NOT_STICKY
        }

        // A sticky service can be recreated after Android kills its process.
        // Do not revive a keep-awake session when the display is already off.
        if (!isInteractive()) {
            KeepAliveController.stop(this, stopService = false)
            stopForegroundCompat()
            stopSelf()
            return START_NOT_STICKY
        }

        return try {
            createNotificationChannel()
            val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, CHANNEL_ID)
                else {
                    @Suppress("DEPRECATION")
                    Notification.Builder(this)
                }
            val notification = builder
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("长亮已开启")
                .setContentText("熄屏时自动关闭长亮")
                .setOngoing(true)
                .build()
            startForeground(NOTIFICATION_ID, notification)

            if (!receiverRegistered) {
                val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
                if (Build.VERSION.SDK_INT >= 33) {
                    registerReceiver(screenOffReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    @Suppress("DEPRECATION")
                    registerReceiver(screenOffReceiver, filter)
                }
                receiverRegistered = true
            }

            // Close the race where screen-off happens between the first
            // interactive check and receiver registration.
            if (!isInteractive()) {
                KeepAliveController.stop(this, stopService = false)
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }

            KeepAliveController.markScreenServiceReady(this, true)
            START_STICKY
        } catch (_: Exception) {
            // Never leave persisted/widget state active if service setup fails.
            KeepAliveController.stop(this, stopService = false)
            stopForegroundCompat()
            stopSelf()
            START_NOT_STICKY
        }
    }

    private fun isInteractive(): Boolean {
        val power = getSystemService(Context.POWER_SERVICE) as PowerManager
        return power.isInteractive
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "长亮运行状态", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= 24) stopForeground(STOP_FOREGROUND_REMOVE)
        else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            receiverRegistered = false
        }
        KeepAliveController.markScreenServiceReady(this, false)
        // If the service is explicitly destroyed while active, fail closed.
        if (KeepAliveController.isActive(this) &&
            KeepAliveController.autoStopOnScreenOff(this)) {
            KeepAliveController.stop(this, stopService = false)
        }
        stopForegroundCompat()
        super.onDestroy()
    }
}
