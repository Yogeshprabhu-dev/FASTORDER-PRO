package com.fastorderpro.core.permissions

import com.fastorderpro.core.common.DriverPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportedPackageRegistryTest {

    @Test
    fun `resolves all five supported driver platforms`() {
        assertEquals(DriverPlatform.RAPIDO, SupportedPackageRegistry.resolvePlatform("com.rapido.rider"))
        assertEquals(DriverPlatform.UBER, SupportedPackageRegistry.resolvePlatform("com.ubercab.driver"))
        assertEquals(DriverPlatform.OLA, SupportedPackageRegistry.resolvePlatform("com.olacabs.oladriver"))
        assertEquals(DriverPlatform.NAMMA_YATRI, SupportedPackageRegistry.resolvePlatform("in.juspay.nammayatripartner"))
        assertEquals(DriverPlatform.PORTER, SupportedPackageRegistry.resolvePlatform("com.theporter.android.driverapp"))
    }

    @Test
    fun `explicitly rejects Blinkit, Zepto, and unknown packages`() {
        assertFalse(SupportedPackageRegistry.isSupportedPackage("com.grofers.customerapp"))
        assertFalse(SupportedPackageRegistry.isSupportedPackage("com.zepto.rider"))
        assertNull(SupportedPackageRegistry.resolvePlatform("com.whatsapp"))
        assertNull(SupportedPackageRegistry.resolvePlatform(null))
        assertNull(SupportedPackageRegistry.resolvePlatform(""))
    }
}
