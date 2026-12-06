package com.fastorderpro.core.notifications

import com.fastorderpro.core.common.DriverPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationEventObserverTest {

    @Test
    fun `accepts notifications from supported driver packages`() {
        val observer = NotificationEventObserver()
        val event = observer.onNotificationObserved(
            packageName = "com.theporter.android.driverapp",
            postTimeMillis = 5000L,
            hasText = true
        )
        assertNotNull(event)
        assertEquals(DriverPlatform.PORTER, event?.platform)
    }

    @Test
    fun `rejects Blinkit, Zepto, and unrelated packages`() {
        val observer = NotificationEventObserver()
        assertNull(observer.onNotificationObserved("com.grofers.customerapp", 5000L, true))
        assertNull(observer.onNotificationObserved("com.zepto.rider", 5000L, true))
        assertNull(observer.onNotificationObserved("com.google.android.gm", 5000L, true))
    }
}
