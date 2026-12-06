package com.fastorderpro.engine.extraction

import com.fastorderpro.core.common.DriverPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderDataValidatorTest {

    private val validator = OrderDataValidator()

    @Test
    fun `accepts valid order event`() {
        val event = IncomingOrderEvent(
            eventId = "e1",
            platform = DriverPlatform.PORTER,
            fareInr = 420.0,
            pickupLocation = "Peenya",
            destination = "Electronic City",
            pickupDistanceKm = 1.8,
            tripDistanceKm = 24.0,
            estimatedDurationMinutes = 55,
            orderIdentifier = "PRT-102",
            timestampMillis = 1_000L,
            expiresAtMillis = 31_000L,
            detectionSource = DetectionSource.NOTIFICATION,
            confidenceScore = 0.8f
        )

        val result = validator.validate(event, nowMillis = 5_000L)
        assertTrue(result.isValid)
        assertEquals(ValidationStatus.VALID, result.status)
    }

    @Test
    fun `rejects expired event`() {
        val event = IncomingOrderEvent(
            eventId = "e2",
            platform = DriverPlatform.OLA,
            fareInr = 150.0,
            pickupLocation = "HSR",
            destination = null,
            pickupDistanceKm = null,
            tripDistanceKm = null,
            estimatedDurationMinutes = null,
            orderIdentifier = null,
            timestampMillis = 1_000L,
            expiresAtMillis = 10_000L,
            detectionSource = DetectionSource.ACCESSIBILITY,
            confidenceScore = 0.7f
        )

        val result = validator.validate(event, nowMillis = 15_000L)
        assertFalse(result.isValid)
        assertEquals(ValidationStatus.EXPIRED, result.status)
    }

    @Test
    fun `rejects low confidence and unrealistic fare`() {
        val event = IncomingOrderEvent(
            eventId = "e3",
            platform = DriverPlatform.UBER,
            fareInr = -10.0,
            pickupLocation = null,
            destination = null,
            pickupDistanceKm = null,
            tripDistanceKm = null,
            estimatedDurationMinutes = null,
            orderIdentifier = null,
            timestampMillis = 1_000L,
            expiresAtMillis = 31_000L,
            detectionSource = DetectionSource.NOTIFICATION,
            confidenceScore = 0.10f
        )

        val result = validator.validate(event, nowMillis = 2_000L)
        assertFalse(result.isValid)
        assertEquals(ValidationStatus.LOW_CONFIDENCE, result.status)
    }
}
