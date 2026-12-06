package com.fastorderpro.core.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.fastorderpro.core.permissions.ServiceHealthRegistry
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Foreground service that keeps order observation active and transparent to the captain
 * via a persistent notification.
 */
class FastOrderMonitorService : Service() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface MonitorEntryPoint {
        fun serviceHealthRegistry(): ServiceHealthRegistry
    }

    private val entryPoint: MonitorEntryPoint by lazy {
        EntryPointAccessors.fromApplication(applicationContext, MonitorEntryPoint::class.java)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopMonitoring()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        entryPoint.serviceHealthRegistry().onForegroundServiceStateChanged(true)
        return START_STICKY
    }

    private fun stopMonitoring() {
        entryPoint.serviceHealthRegistry().onForegroundServiceStateChanged(false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        entryPoint.serviceHealthRegistry().onForegroundServiceStateChanged(false)
        super.onDestroy()
    }

    private fun ensureChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "FASTORDER PRO Monitoring",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows when FASTORDER PRO is actively monitoring supported driver apps."
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val stopIntent = Intent(this, FastOrderMonitorService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            100,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("FASTORDER PRO Active")
            .setContentText("Monitoring supported driver apps locally.")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Stop", stopPendingIntent)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "fastorder_monitor_channel"
        const val NOTIFICATION_ID = 3001
        const val ACTION_STOP = "com.fastorderpro.action.STOP_MONITOR"

        fun start(context: Context) {
            val intent = Intent(context, FastOrderMonitorService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, FastOrderMonitorService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
