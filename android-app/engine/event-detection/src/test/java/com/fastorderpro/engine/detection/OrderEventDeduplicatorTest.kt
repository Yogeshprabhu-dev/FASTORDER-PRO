package com.fastorderpro.engine.detection

import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.engine.extraction.DetectionSource
import com.fastorderpro.engine.extraction.IncomingOrderEvent
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderEventDeduplicatorTest {

    @Test
    fun `suppresses duplicate order IDs within debounce window and allows after expiry`() {
        val deduplicator = OrderEventDeduplicator()
        val event = IncomingOrderEvent(
            eventId = "1",
            platform = DriverPlatform.RAPIDO,
            fareInr = 120.0,
            pickupLocation = "A",
            destination = "B",
            pickupDistanceKm = 1.0,
            tripDistanceKm = 5.0,
            estimatedDurationMinutes = 15,
            orderIdentifier = "RPD-100",
            timestampMillis = 1_000L,
            expiresAtMillis = 31_000L,
            detectionSource = DetectionSource.NOTIFICATION,
            confidenceScore = 0.9f
        )

        assertFalse(deduplicator.isDuplicate(event, nowMillis = 1_000L, debounceWindowMillis = 5_000L))
        assertTrue(deduplicator.isDuplicate(event, nowMillis = 3_000L, debounceWindowMillis = 5_000L))
        assertFalse(deduplicator.isDuplicate(event, nowMillis = 7_000L, debounceWindowMillis = 5_000L))
    }

    @Test
    fun `allows distinct orders from same platform`() {
        val deduplicator = OrderEventDeduplicator()
        val e1 = IncomingOrderEvent(
            eventId = "1",
            platform = DriverPlatform.UBER,
            fareInr = 200.0,
            pickupLocation = "MG Road",
            destination = "Indiranagar",
            pickupDistanceKm = null,
            tripDistanceKm = null,
            estimatedDurationMinutes = null,
            orderIdentifier = "U1",
            timestampMillis = 1_000L,
            expiresAtMillis = 31_000L,
            detectionSource = DetectionSource.ACCESSIBILITY,
            confidenceScore = 0.8f
        )
        val e2 = e1.copy(eventId = "2", orderIdentifier = "U2", fareInr = 250.0)

        assertFalse(deduplicator.isDuplicate(e1, nowMillis = 1_000L))
        assertFalse(deduplicator.isDuplicate(e2, nowMillis = 2_000L))
    }
}
