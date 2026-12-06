package com.fastorderpro.engine.acceptance

import com.fastorderpro.core.common.DriverPlatform
import kotlinx.serialization.Serializable

enum class PlatformCapability {
    OBSERVE_NOTIFICATIONS,
    OBSERVE_ACCESSIBILITY,
    ASSISTED_ACCEPT_ACTION,
    MANUAL_FALLBACK
}

enum class CompatibilityStatus {
    OBSERVATION_READY_PENDING_DEVICE_TEST,
    MANUAL_FALLBACK_ONLY,
    VERIFIED_SUPPORTED,
    UNSUPPORTED
}

/**
 * Independent compatibility profile contract for each supported driver platform.
 */
interface PlatformCompatibilityProfile {
    val platform: DriverPlatform
    val packageId: String
    val deviceVerified: Boolean
    val compatibilityStatus: CompatibilityStatus
    val supportedCapabilities: Set<PlatformCapability>
    val unsupportedCapabilities: Set<PlatformCapability>
    val acceptActionButtonLabels: List<String>
    val notes: String

    fun canAttemptAssistedAccept(): Boolean =
        deviceVerified &&
            compatibilityStatus == CompatibilityStatus.VERIFIED_SUPPORTED &&
            PlatformCapability.ASSISTED_ACCEPT_ACTION in supportedCapabilities
}

@Serializable
data class PlatformConnectionConfig(
    val platform: DriverPlatform,
    val monitoringEnabled: Boolean = false,
    val autoAcceptEnabled: Boolean = false,
    val actionDelayMs: Long = 350L,
    val fastAcceptPreferred: Boolean = false
)

@Serializable
data class AutoAcceptorConfig(
    val masterAutoAcceptEnabled: Boolean = false,
    val actionTimeoutMs: Long = 2_000L,
    val platformConfigs: Map<DriverPlatform, PlatformConnectionConfig> =
        DriverPlatform.entries.associateWith { PlatformConnectionConfig(platform = it) }
)

data class AcceptanceGuards(
    val permissionsGranted: Boolean,
    val servicesHealthy: Boolean,
    val membershipActive: Boolean
) {
    fun failureReason(): String? = when {
        !membershipActive -> "Membership inactive or expired."
        !permissionsGranted -> "Required Android permissions missing or revoked."
        !servicesHealthy -> "Accessibility or Notification service disconnected."
        else -> null
    }
}
