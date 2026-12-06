package com.fastorderpro.engine.detection

import com.fastorderpro.core.accessibility.AccessibilityEventObserver
import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.core.notifications.NotificationEventObserver
import com.fastorderpro.engine.extraction.OcrFallbackExtractor
import com.fastorderpro.engine.extraction.OcrTextRecognizer
import com.fastorderpro.engine.extraction.OrderDataValidator
import com.fastorderpro.engine.extraction.OrderTextExtractor
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderDetectionPipelineTest {

    private fun createPipeline(): OrderDetectionPipeline {
        val extractor = OrderTextExtractor()
        val recognizer = object : OcrTextRecognizer {
            override suspend fun recognizeLines(bitmap: android.graphics.Bitmap) =
                Result.success(emptyList<String>())
        }
        return OrderDetectionPipeline(
            textExtractor = extractor,
            ocrFallbackExtractor = OcrFallbackExtractor(recognizer, extractor),
            validator = OrderDataValidator(),
            deduplicator = OrderEventDeduplicator(),
            notificationObserver = NotificationEventObserver(),
            accessibilityObserver = AccessibilityEventObserver()
        )
    }

    @Test
    fun `processes all five synthetic platform orders and deduplicates repeats`() = runTest {
        val pipeline = createPipeline()
        val now = 100_000L

        DriverPlatform.entries.forEach { platform ->
            val sample = SyntheticOrderFactory.sampleFor(platform, timestampMillis = now)
            val outcome = pipeline.process(sample, nowMillis = now)
            assertTrue("Expected Validated for $platform", outcome is DetectionOutcome.Validated)
        }

        // Repeat Rapido sample within debounce window -> Duplicate
        val duplicateOutcome = pipeline.process(
            SyntheticOrderFactory.sampleFor(DriverPlatform.RAPIDO, timestampMillis = now + 500L),
            nowMillis = now + 500L
        )
        assertTrue(duplicateOutcome is DetectionOutcome.Duplicate)
        assertEquals(5, pipeline.diagnostics.value.validCount)
        assertEquals(1, pipeline.diagnostics.value.deduplicatedCount)
    }

    @Test
    fun `rejects expired synthetic event`() = runTest {
        val pipeline = createPipeline()
        val oldSample = SyntheticOrderFactory.sampleFor(DriverPlatform.OLA, timestampMillis = 1_000L)
        val outcome = pipeline.process(oldSample, nowMillis = 100_000L)
        assertTrue(outcome is DetectionOutcome.Rejected)
        assertEquals(1, pipeline.diagnostics.value.invalidOrLowConfidenceCount)
    }

    @Test
    fun `handles processing timeout cleanly`() = runTest {
        val pipeline = createPipeline()
        val lowConfidenceSample = RawDetectionInput(
            platform = DriverPlatform.RAPIDO,
            lines = listOf("Rapido"),
            source = com.fastorderpro.engine.extraction.DetectionSource.ACCESSIBILITY,
            timestampMillis = 1_000L,
            ocrPermitted = true
        )
        val outcome = pipeline.process(
            input = lowConfidenceSample,
            nowMillis = 1_000L,
            processingTimeoutMillis = 50L,
            bitmapProvider = {
                delay(200L)
                null
            }
        )
        assertTrue(outcome is DetectionOutcome.TimedOut)
        assertEquals(1, pipeline.diagnostics.value.timeoutCount)
    }
}
