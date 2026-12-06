package com.fastorderpro.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.core.common.MembershipStatus
import com.fastorderpro.core.database.repository.ProfileLoadState
import com.fastorderpro.core.permissions.SupportedPackageRegistry
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val permissionGateway: PermissionGateway
) : ViewModel() {

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()
    private val profileRetryTrigger = MutableStateFlow(0)

    init {
        permissionGateway.healthState
            .onEach { health ->
                _uiState.update { current ->
                    val revoked = current.masterSwitchEnabled &&
                        (!health.accessibilityConnected || !health.notificationListenerConnected)
                    if (revoked) {
                        permissionGateway.stopMonitorService()
                    }
                    current.copy(
                        foregroundServiceRunning = health.foregroundServiceRunning,
                        masterSwitchEnabled = if (revoked) false else current.masterSwitchEnabled,
                        statusNotice = if (revoked) {
                            health.lastDisconnectionReason
                                ?: "Automation stopped because a required service disconnected."
                        } else {
                            current.statusNotice
                        }
                    )
                }
            }
            .launchIn(viewModelScope)

        permissionGateway.observeStoredMetrics()
            .catch { /* Keep previous/zero metrics safely if local query fails */ }
            .onEach { metrics ->
                _uiState.update { current ->
                    current.copy(
                        ordersDetectedCount = metrics.detectedCount,
                        ordersMatchedCount = metrics.matchedCount,
                        ordersAcceptedCount = metrics.acceptedConfirmedCount,
                        ordersFailedCount = metrics.failedCount
                    )
                }
            }
            .launchIn(viewModelScope)

        profileRetryTrigger
            .flatMapLatest {
                permissionGateway.observeCaptainProfileState()
                    .catch {
                        emit(
                            ProfileLoadState.Error(
                                "Your account could not be loaded. Please try again or contact support."
                            )
                        )
                    }
            }
            .onEach { loadState ->
                when (loadState) {
                    ProfileLoadState.Loading -> {
                        _uiState.update { it.copy(isProfileLoading = true, profileLoadError = null) }
                    }
                    is ProfileLoadState.Loaded -> {
                        val profile = loadState.profile
                        val active = profile?.isAutomationAllowedAt() == true
                        val status = when {
                            profile == null -> MembershipStatus.NONE
                            active -> MembershipStatus.ACTIVE
                            profile.membershipStatus == MembershipStatus.NONE -> MembershipStatus.NONE
                            else -> MembershipStatus.EXPIRED
                        }
                        if (!active && _uiState.value.masterSwitchEnabled) {
                            permissionGateway.stopMonitorService()
                        }
                        _uiState.update { current ->
                            current.copy(
                                isProfileLoading = false,
                                profileLoadError = null,
                                membershipStatus = status,
                                masterSwitchEnabled = if (!active) false else current.masterSwitchEnabled
                            )
                        }
                    }
                    is ProfileLoadState.PermissionDenied -> {
                        if (_uiState.value.masterSwitchEnabled) {
                            permissionGateway.stopMonitorService()
                        }
                        _uiState.update { current ->
                            current.copy(
                                isProfileLoading = false,
                                profileLoadError = loadState.message,
                                membershipStatus = MembershipStatus.NONE,
                                masterSwitchEnabled = false
                            )
                        }
                    }
                    is ProfileLoadState.Error -> {
                        if (_uiState.value.masterSwitchEnabled) {
                            permissionGateway.stopMonitorService()
                        }
                        _uiState.update { current ->
                            current.copy(
                                isProfileLoading = false,
                                profileLoadError = loadState.message,
                                membershipStatus = MembershipStatus.NONE,
                                masterSwitchEnabled = false
                            )
                        }
                    }
                }
            }
            .launchIn(viewModelScope)
    }

    fun retryProfileLoad() {
        profileRetryTrigger.value += 1
    }

    fun refreshPermissions() {
        val snapshot = permissionGateway.refreshPermissions()
        _uiState.update { current ->
            val missingWhileActive = current.masterSwitchEnabled && !snapshot.allCorePermissionsGranted
            if (missingWhileActive) {
                permissionGateway.stopMonitorService()
            }
            current.copy(
                accessibilityGranted = snapshot.accessibilityEnabled,
                notificationListenerGranted = snapshot.notificationListenerEnabled,
                foregroundServiceRunning = snapshot.foregroundServiceRunning,
                masterSwitchEnabled = if (missingWhileActive) false else current.masterSwitchEnabled,
                statusNotice = if (missingWhileActive) {
                    "Automation stopped because required Android permissions were revoked."
                } else {
                    current.statusNotice
                },
                platforms = DriverPlatform.entries.map { platform ->
                    val profile = SupportedPackageRegistry.profileFor(platform)
                    PlatformStatusSummary(
                        platform = platform,
                        isInstalled = snapshot.installedPlatforms[platform] == true,
                        isMonitoringEnabled = false,
                        compatibilityNote = profile.compatibilityNote
                    )
                }
            )
        }
    }

    fun onMasterSwitchToggleRequested(requestedEnabled: Boolean) {
        if (!requestedEnabled) {
            permissionGateway.stopMonitorService()
            _uiState.update {
                it.copy(
                    masterSwitchEnabled = false,
                    statusNotice = "Master automation is OFF."
                )
            }
            return
        }

        val snapshot = permissionGateway.refreshPermissions()
        val missingRequirements = buildList {
            if (_uiState.value.membershipStatus != MembershipStatus.ACTIVE) add("Active Membership")
            if (!snapshot.accessibilityEnabled) add("Accessibility Service")
            if (!snapshot.notificationListenerEnabled) add("Notification Access")
            if (!snapshot.postNotificationsGranted) add("Notification Permission")
        }

        if (missingRequirements.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    accessibilityGranted = snapshot.accessibilityEnabled,
                    notificationListenerGranted = snapshot.notificationListenerEnabled,
                    masterSwitchEnabled = false,
                    statusNotice = "Cannot enable monitoring: missing ${missingRequirements.joinToString(", ")}."
                )
            }
        } else {
            permissionGateway.startMonitorService()
            _uiState.update {
                it.copy(
                    accessibilityGranted = true,
                    notificationListenerGranted = true,
                    masterSwitchEnabled = true,
                    statusNotice = "Observation service enabled (no auto-acceptance in Milestone 3)."
                )
            }
        }
    }

    fun dismissNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }
}
