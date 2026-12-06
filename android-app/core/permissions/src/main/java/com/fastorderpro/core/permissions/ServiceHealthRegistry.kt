package com.fastorderpro.core.permissions

import com.fastorderpro.core.common.DriverPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ServiceHealthRegistry @Inject constructor() {

    private val _healthState = MutableStateFlow(ServiceHealthState())
    val healthState: StateFlow<ServiceHealthState> = _healthState.asStateFlow()

    fun onAccessibilityConnected() {
        _healthState.update {
            it.copy(
                accessibilityConnected = true,
                lastDisconnectionReason = null
            )
        }
    }

    fun onAccessibilityDisconnected(reason: String) {
        _healthState.update {
            it.copy(
                accessibilityConnected = false,
                lastDisconnectionReason = reason
            )
        }
    }

    fun onAccessibilityEventObserved(platform: DriverPlatform, timestampMillis: Long) {
        _healthState.update {
            it.copy(
                lastAccessibilityEventAtMillis = timestampMillis,
                lastObservedPlatform = platform
            )
        }
    }

    fun onNotificationListenerConnected() {
        _healthState.update {
            it.copy(
                notificationListenerConnected = true,
                lastDisconnectionReason = null
            )
        }
    }

    fun onNotificationListenerDisconnected(reason: String) {
        _healthState.update {
            it.copy(
                notificationListenerConnected = false,
                lastDisconnectionReason = reason
            )
        }
    }

    fun onNotificationEventObserved(platform: DriverPlatform, timestampMillis: Long) {
        _healthState.update {
            it.copy(
                lastNotificationEventAtMillis = timestampMillis,
                lastObservedPlatform = platform
            )
        }
    }

    fun onForegroundServiceStateChanged(running: Boolean) {
        _healthState.update {
            it.copy(foregroundServiceRunning = running)
        }
    }
}
