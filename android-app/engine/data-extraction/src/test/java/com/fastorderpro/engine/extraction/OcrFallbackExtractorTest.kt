package com.fastorderpro.engine.extraction

import com.fastorderpro.core.common.DriverPlatform
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrFallbackExtractorTest {

    private val extractor = OrderTextExtractor()

    @Test
    fun `triggers OCR only when permitted and primary confidence is low`() {
        val fakeRecognizer = object : OcrTextRecognizer {
            override suspend fun recognizeLines(bitmap: android.graphics.Bitmap) =
                Result.success(emptyList<String>())
        }
        val fallback = OcrFallbackExtractor(fakeRecognizer, extractor)

        val lowConf = IncomingOrderEvent(
            eventId = "1",
            platform = DriverPlatform.RAPIDO,
            fareInr = null,
            pickupLocation = null,
            destination = null,
            pickupDistanceKm = null,
            tripDistanceKm = null,
            estimatedDurationMinutes = null,
            orderIdentifier = null,
            timestampMillis = 1_000L,
            expiresAtMillis = 31_000L,
            detectionSource = DetectionSource.ACCESSIBILITY,
            confidenceScore = 0.2f
        )

        assertTrue(fallback.shouldAttemptOcr(lowConf, ocrPermitted = true))
        assertFalse(fallback.shouldAttemptOcr(lowConf, ocrPermitted = false))
    }

    @Test
    fun `skips OCR when bitmap is unavailable and preserves primary event`() = runTest {
        val fakeRecognizer = object : OcrTextRecognizer {
            override suspend fun recognizeLines(bitmap: android.graphics.Bitmap) =
                Result.success(listOf("Fare: ₹300"))
        }
        val fallback = OcrFallbackExtractor(fakeRecognizer, extractor)
        val primary = extractor.extract(
            platform = DriverPlatform.OLA,
            lines = listOf("Ola booking"),
            source = DetectionSource.NOTIFICATION,
            timestampMillis = 1_000L
        )

        val result = fallback.extractWithFallback(
            platform = DriverPlatform.OLA,
            primaryEvent = primary,
            bitmapProvider = { null },
            ocrPermitted = true,
            timestampMillis = 1_000L
        )
        assertEquals(primary.eventId, result.eventId)
    }
}
