package com.fastorderpro.core.permissions

import com.fastorderpro.core.common.DriverPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceHealthRegistryTest {

    @Test
    fun `tracks connection, event observation, and disconnection lifecycle`() {
        val registry = ServiceHealthRegistry()
        assertFalse(registry.healthState.value.accessibilityConnected)

        registry.onAccessibilityConnected()
        assertTrue(registry.healthState.value.accessibilityConnected)
        assertNull(registry.healthState.value.lastDisconnectionReason)

        registry.onAccessibilityEventObserved(DriverPlatform.RAPIDO, 12345L)
        assertEquals(DriverPlatform.RAPIDO, registry.healthState.value.lastObservedPlatform)
        assertEquals(12345L, registry.healthState.value.lastAccessibilityEventAtMillis)

        registry.onAccessibilityDisconnected("Service unbound by system")
        assertFalse(registry.healthState.value.accessibilityConnected)
        assertEquals("Service unbound by system", registry.healthState.value.lastDisconnectionReason)
    }

    @Test
    fun `permission snapshot requires all core permissions`() {
        val missingNotif = PermissionSnapshot(
            accessibilityEnabled = true,
            notificationListenerEnabled = false,
            postNotificationsGranted = true
        )
        assertFalse(missingNotif.allCorePermissionsGranted)

        val allGranted = PermissionSnapshot(
            accessibilityEnabled = true,
            notificationListenerEnabled = true,
            postNotificationsGranted = true
        )
        assertTrue(allGranted.allCorePermissionsGranted)
    }
}
