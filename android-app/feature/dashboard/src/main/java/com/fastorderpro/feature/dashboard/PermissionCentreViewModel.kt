package com.fastorderpro.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fastorderpro.core.permissions.PermissionSnapshot
import com.fastorderpro.core.permissions.ServiceHealthState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import javax.inject.Inject

data class PermissionCentreUiState(
    val snapshot: PermissionSnapshot = PermissionSnapshot(),
    val health: ServiceHealthState = ServiceHealthState(),
    val statusMessage: String? = null
)

@HiltViewModel
class PermissionCentreViewModel @Inject constructor(
    private val permissionGateway: PermissionGateway
) : ViewModel() {

    private val _snapshot = MutableStateFlow(PermissionSnapshot())
    private val _statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<PermissionCentreUiState> = combine(
        _snapshot,
        permissionGateway.healthState,
        _statusMessage
    ) { snapshot, health, message ->
        PermissionCentreUiState(
            snapshot = snapshot,
            health = health,
            statusMessage = message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PermissionCentreUiState()
    )

    fun refresh() {
        val latest = permissionGateway.refreshPermissions()
        _snapshot.value = latest
        if (!latest.accessibilityEnabled || !latest.notificationListenerEnabled) {
            if (permissionGateway.healthState.value.foregroundServiceRunning) {
                permissionGateway.stopMonitorService()
                _statusMessage.update {
                    "Monitoring stopped because required permissions were revoked."
                }
            }
        }
    }

    fun startMonitorService() {
        val latest = permissionGateway.refreshPermissions()
        _snapshot.value = latest
        if (!latest.allCorePermissionsGranted) {
            _statusMessage.value =
                "Grant Accessibility, Notification Access, and Notification permission first."
            return
        }
        permissionGateway.startMonitorService()
        _statusMessage.value = "Foreground monitoring service started (observation only)."
    }

    fun stopMonitorService() {
        permissionGateway.stopMonitorService()
        _statusMessage.value = "Foreground monitoring service stopped."
    }

    fun clearMessage() {
        _statusMessage.value = null
    }
}
