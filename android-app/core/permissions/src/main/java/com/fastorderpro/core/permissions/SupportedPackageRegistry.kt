package com.fastorderpro.core.permissions

import com.fastorderpro.core.common.DriverPlatform

enum class PackageVerificationStatus {
    /** Standard Play Store package ID; must still be verified on a physical device. */
    PENDING_DEVICE_VERIFICATION,
    /** Confirmed on a real Android device with the target driver app installed. */
    VERIFIED_ON_DEVICE
}

data class PlatformPackageProfile(
    val platform: DriverPlatform,
    val primaryPackageId: String,
    val verificationStatus: PackageVerificationStatus,
    val compatibilityNote: String
)

/**
 * Central registry of supported driver application package IDs.
 * Blinkit and Zepto are explicitly excluded and rejected.
 */
object SupportedPackageRegistry {

    val profiles: List<PlatformPackageProfile> = listOf(
        PlatformPackageProfile(
            platform = DriverPlatform.RAPIDO,
            primaryPackageId = "com.rapido.rider",
            verificationStatus = PackageVerificationStatus.PENDING_DEVICE_VERIFICATION,
            compatibilityNote = "Rapido Captain — observation only; verify package on device."
        ),
        PlatformPackageProfile(
            platform = DriverPlatform.UBER,
            primaryPackageId = "com.ubercab.driver",
            verificationStatus = PackageVerificationStatus.PENDING_DEVICE_VERIFICATION,
            compatibilityNote = "Uber Driver — observation only; verify package on device."
        ),
        PlatformPackageProfile(
            platform = DriverPlatform.OLA,
            primaryPackageId = "com.olacabs.oladriver",
            verificationStatus = PackageVerificationStatus.PENDING_DEVICE_VERIFICATION,
            compatibilityNote = "Ola Driver — observation only; verify package on device."
        ),
        PlatformPackageProfile(
            platform = DriverPlatform.NAMMA_YATRI,
            primaryPackageId = "in.juspay.nammayatripartner",
            verificationStatus = PackageVerificationStatus.PENDING_DEVICE_VERIFICATION,
            compatibilityNote = "Namma Yatri Partner — observation only; verify package on device."
        ),
        PlatformPackageProfile(
            platform = DriverPlatform.PORTER,
            primaryPackageId = "com.theporter.android.driverapp",
            verificationStatus = PackageVerificationStatus.PENDING_DEVICE_VERIFICATION,
            compatibilityNote = "Porter Partner — observation only; verify package on device."
        )
    )

    private val packageToPlatformMap: Map<String, DriverPlatform> =
        profiles.associate { it.primaryPackageId to it.platform }

    val allPackageIds: List<String> = profiles.map { it.primaryPackageId }

    fun resolvePlatform(packageName: String?): DriverPlatform? {
        if (packageName.isNullOrBlank()) return null
        return packageToPlatformMap[packageName]
    }

    fun isSupportedPackage(packageName: String?): Boolean =
        resolvePlatform(packageName) != null

    fun profileFor(platform: DriverPlatform): PlatformPackageProfile =
        profiles.first { it.platform == platform }
}
