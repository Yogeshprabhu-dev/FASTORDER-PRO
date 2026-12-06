package com.fastorderpro.platform.rapido

import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.engine.acceptance.CompatibilityStatus
import com.fastorderpro.engine.acceptance.PlatformCapability
import com.fastorderpro.engine.acceptance.PlatformCompatibilityProfile
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class RapidoCompatibilityProfile @Inject constructor() : PlatformCompatibilityProfile {
    override val platform: DriverPlatform = DriverPlatform.RAPIDO
    override val packageId: String = "com.rapido.rider"
    override val deviceVerified: Boolean = false
    override val compatibilityStatus: CompatibilityStatus =
        CompatibilityStatus.OBSERVATION_READY_PENDING_DEVICE_TEST
    override val supportedCapabilities: Set<PlatformCapability> = setOf(
        PlatformCapability.OBSERVE_NOTIFICATIONS,
        PlatformCapability.OBSERVE_ACCESSIBILITY,
        PlatformCapability.MANUAL_FALLBACK
    )
    override val unsupportedCapabilities: Set<PlatformCapability> = setOf(
        PlatformCapability.ASSISTED_ACCEPT_ACTION
    )
    override val acceptActionButtonLabels: List<String> = listOf("Accept", "Accept Ride")
    override val notes: String =
        "Observation & local filtering implemented; assisted UI acceptance requires physical device verification."
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RapidoProfileModule {
    @Binds
    @IntoSet
    abstract fun bindRapidoProfile(impl: RapidoCompatibilityProfile): PlatformCompatibilityProfile
}
