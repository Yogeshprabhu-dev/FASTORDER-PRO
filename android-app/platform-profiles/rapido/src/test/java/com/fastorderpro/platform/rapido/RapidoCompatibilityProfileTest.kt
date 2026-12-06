package com.fastorderpro.platform.rapido

import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.engine.acceptance.CompatibilityStatus
import com.fastorderpro.engine.acceptance.PlatformCapability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RapidoCompatibilityProfileTest {
    @Test
    fun `profile starts unverified for assisted acceptance with manual fallback supported`() {
        val profile = RapidoCompatibilityProfile()
        assertEquals(DriverPlatform.RAPIDO, profile.platform)
        assertEquals("com.rapido.rider", profile.packageId)
        assertFalse(profile.deviceVerified)
        assertFalse(profile.canAttemptAssistedAccept())
        assertEquals(CompatibilityStatus.OBSERVATION_READY_PENDING_DEVICE_TEST, profile.compatibilityStatus)
        assertTrue(PlatformCapability.MANUAL_FALLBACK in profile.supportedCapabilities)
    }
}
