package com.fastorderpro.feature.dashboard

import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.core.common.MembershipStatus

data class PlatformStatusSummary(
    val platform: DriverPlatform,
    val isInstalled: Boolean = false,
    val isMonitoringEnabled: Boolean = false,
    val compatibilityNote: String = "Pending Milestone 3 & 6 verification"
)

data class DashboardUiState(
    val masterSwitchEnabled: Boolean = false,
    val accessibilityGranted: Boolean = false,
    val notificationListenerGranted: Boolean = false,
    val foregroundServiceRunning: Boolean = false,
    val membershipStatus: MembershipStatus = MembershipStatus.NONE,
    val membershipExpiryLabel: String = "Not activated",
    val isProfileLoading: Boolean = false,
    val profileLoadError: String? = null,
    val ordersDetectedCount: Int = 0,
    val ordersMatchedCount: Int = 0,
    val ordersAcceptedCount: Int = 0,
    val ordersFailedCount: Int = 0,
    val platforms: List<PlatformStatusSummary> = DriverPlatform.entries.map {
        PlatformStatusSummary(platform = it)
    },
    val statusNotice: String? = null
)
