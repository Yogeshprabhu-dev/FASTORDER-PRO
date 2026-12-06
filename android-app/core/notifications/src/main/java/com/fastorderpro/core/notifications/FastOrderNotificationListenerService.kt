package com.fastorderpro.core.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.fastorderpro.core.permissions.ServiceHealthRegistry
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

/**
 * Local NotificationListenerService for FASTORDER PRO.
 *
 * Observes notifications strictly from the five supported driver applications.
 */
class FastOrderNotificationListenerService : NotificationListenerService() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface NotificationEntryPoint {
        fun serviceHealthRegistry(): ServiceHealthRegistry
        fun notificationObserver(): NotificationEventObserver
    }

    private val entryPoint: NotificationEntryPoint by lazy {
        EntryPointAccessors.fromApplication(applicationContext, NotificationEntryPoint::class.java)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        entryPoint.serviceHealthRegistry().onNotificationListenerConnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val extras = sbn.notification?.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        val bigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
        val hasText = !title.isNullOrBlank() || !text.isNullOrBlank() || !bigText.isNullOrBlank()

        val observed = entryPoint.notificationObserver().onNotificationObserved(
            packageName = sbn.packageName,
            postTimeMillis = sbn.postTime,
            hasText = hasText,
            title = title,
            body = text,
            bigText = bigText
        )
        if (observed != null) {
            entryPoint.serviceHealthRegistry().onNotificationEventObserved(
                platform = observed.platform,
                timestampMillis = System.currentTimeMillis()
            )
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        entryPoint.serviceHealthRegistry()
            .onNotificationListenerDisconnected("Notification listener disconnected or permission revoked")
    }

    override fun onDestroy() {
        entryPoint.serviceHealthRegistry()
            .onNotificationListenerDisconnected("Notification listener destroyed")
        super.onDestroy()
    }
}
