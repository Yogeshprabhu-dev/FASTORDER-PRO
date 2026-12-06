package com.fastorderpro.core.permissions

import com.fastorderpro.core.common.DriverPlatform

data class PermissionSnapshot(
    val accessibilityEnabled: Boolean = false,
    val notificationListenerEnabled: Boolean = false,
    val postNotificationsGranted: Boolean = false,
    val batteryOptimizationIgnored: Boolean = false,
    val foregroundServiceRunning: Boolean = false,
    val installedPlatforms: Map<DriverPlatform, Boolean> = DriverPlatform.entries.associateWith { false },
    val lastCheckedAtMillis: Long = 0L
) {
    val allCorePermissionsGranted: Boolean
        get() = accessibilityEnabled && notificationListenerEnabled && postNotificationsGranted
}

data class ServiceHealthState(
    val accessibilityConnected: Boolean = false,
    val notificationListenerConnected: Boolean = false,
    val foregroundServiceRunning: Boolean = false,
    val lastAccessibilityEventAtMillis: Long? = null,
    val lastNotificationEventAtMillis: Long? = null,
    val lastObservedPlatform: DriverPlatform? = null,
    val lastDisconnectionReason: String? = null
)
