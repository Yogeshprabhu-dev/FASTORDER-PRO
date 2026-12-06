package com.fastorderpro.core.accessibility

import com.fastorderpro.core.common.DriverPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AccessibilityEventObserverTest {

    @Test
    fun `accepts supported driver app non-password events`() {
        val observer = AccessibilityEventObserver()
        val observed = observer.onEventObserved(
            packageName = "com.ubercab.driver",
            eventType = 32,
            isPasswordField = false,
            timestampMillis = 1000L
        )
        assertNotNull(observed)
        assertEquals(DriverPlatform.UBER, observed?.platform)
    }

    @Test
    fun `ignores password fields even on supported apps`() {
        val observer = AccessibilityEventObserver()
        val observed = observer.onEventObserved(
            packageName = "com.rapido.rider",
            eventType = 32,
            isPasswordField = true,
            timestampMillis = 1000L
        )
        assertNull(observed)
    }

    @Test
    fun `ignores Blinkit, Zepto, and unrelated apps`() {
        val observer = AccessibilityEventObserver()
        assertNull(observer.onEventObserved("com.grofers.customerapp", 32, false, 1000L))
        assertNull(observer.onEventObserved("com.zepto.rider", 32, false, 1000L))
        assertNull(observer.onEventObserved("com.android.systemui", 32, false, 1000L))
    }
}
