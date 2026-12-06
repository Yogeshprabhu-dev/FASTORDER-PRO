package com.fastorderpro.engine.extraction

import com.fastorderpro.core.common.DriverPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderTextExtractorTest {

    private val extractor = OrderTextExtractor()

    @Test
    fun `extracts full Rapido order details from structured lines`() {
        val event = extractor.extract(
            platform = DriverPlatform.RAPIDO,
            lines = listOf(
                "New Rapido Captain Ride",
                "Order ID: RPD-98412",
                "Fare: ₹145.50",
                "Pickup: Indiranagar Metro",
                "Drop: Koramangala 4th Block",
                "Pickup: 1.2 km",
                "Trip: 7.4 km",
                "22 mins"
            ),
            source = DetectionSource.NOTIFICATION,
            timestampMillis = 10_000L
        )

        assertEquals(DriverPlatform.RAPIDO, event.platform)
        assertEquals(145.50, event.fareInr!!, 0.01)
        assertEquals("Indiranagar Metro", event.pickupLocation)
        assertEquals("Koramangala 4th Block", event.destination)
        assertEquals(1.2, event.pickupDistanceKm!!, 0.01)
        assertEquals(7.4, event.tripDistanceKm!!, 0.01)
        assertEquals(22, event.estimatedDurationMinutes)
        assertEquals("RPD-98412", event.orderIdentifier)
        assertTrue(event.confidenceScore >= 0.85f)
    }

    @Test
    fun `extracts arrow route and meter-based pickup distance for Uber`() {
        val event = extractor.extract(
            platform = DriverPlatform.UBER,
            lines = listOf(
                "UberX Trip Request",
                "Rs. 280",
                "MG Road -> Whitefield",
                "Pickup: 650 m",
                "Trip: 14.5 km",
                "1 hr 5 mins"
            ),
            source = DetectionSource.ACCESSIBILITY,
            timestampMillis = 20_000L
        )

        assertEquals(280.0, event.fareInr!!, 0.01)
        assertEquals("MG Road", event.pickupLocation)
        assertEquals("Whitefield", event.destination)
        assertEquals(0.65, event.pickupDistanceKm!!, 0.01)
        assertEquals(14.5, event.tripDistanceKm!!, 0.01)
        assertEquals(65, event.estimatedDurationMinutes)
    }

    @Test
    fun `missing fields remain null and are never fabricated`() {
        val event = extractor.extract(
            platform = DriverPlatform.NAMMA_YATRI,
            lines = listOf("Namma Yatri Auto", "New ride available", "INR 90"),
            source = DetectionSource.NOTIFICATION,
            timestampMillis = 30_000L
        )

        assertEquals(90.0, event.fareInr!!, 0.01)
        assertNull(event.pickupLocation)
        assertNull(event.destination)
        assertNull(event.pickupDistanceKm)
        assertNull(event.tripDistanceKm)
        assertNull(event.estimatedDurationMinutes)
        assertNull(event.orderIdentifier)
    }

    @Test
    fun `scrubs OTP and PIN codes from raw summary`() {
        val event = extractor.extract(
            platform = DriverPlatform.RAPIDO,
            lines = listOf("Rapido Captain", "OTP: 4829", "Fare: ₹120"),
            source = DetectionSource.NOTIFICATION,
            timestampMillis = 40_000L
        )
        org.junit.Assert.assertFalse(event.rawSummary.contains("4829"))
        assertTrue(event.rawSummary.contains("[REDACTED]"))
    }
}
