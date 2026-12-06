package com.fastorderpro.engine.extraction

import android.graphics.Bitmap
import com.fastorderpro.core.common.DriverPlatform
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

interface OcrTextRecognizer {
    suspend fun recognizeLines(bitmap: Bitmap): Result<List<String>>
}

@Singleton
class MlKitOcrTextRecognizer @Inject constructor() : OcrTextRecognizer {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    override suspend fun recognizeLines(bitmap: Bitmap): Result<List<String>> = runCatching {
        val image = InputImage.fromBitmap(bitmap, 0)
        val visionText = recognizer.process(image).await()
        visionText.textBlocks
            .flatMap { block -> block.lines }
            .map { line -> line.text.trim() }
            .filter { it.isNotEmpty() }
    }
}

/**
 * Invokes Google ML Kit OCR only when permitted and primary extraction has
 * insufficient confidence or missing critical fare/location fields.
 */
@Singleton
class OcrFallbackExtractor @Inject constructor(
    private val ocrRecognizer: OcrTextRecognizer,
    private val textExtractor: OrderTextExtractor
) {
    fun shouldAttemptOcr(primary: IncomingOrderEvent, ocrPermitted: Boolean): Boolean {
        if (!ocrPermitted) return false
        return primary.confidenceScore < OCR_TRIGGER_CONFIDENCE ||
            (primary.fareInr == null && primary.pickupLocation == null)
    }

    suspend fun extractWithFallback(
        platform: DriverPlatform,
        primaryEvent: IncomingOrderEvent,
        bitmapProvider: suspend () -> Bitmap?,
        ocrPermitted: Boolean,
        timestampMillis: Long
    ): IncomingOrderEvent {
        if (!shouldAttemptOcr(primaryEvent, ocrPermitted)) return primaryEvent
        val bitmap = bitmapProvider() ?: return primaryEvent
        val lines = ocrRecognizer.recognizeLines(bitmap).getOrElse { return primaryEvent }
        if (lines.isEmpty()) return primaryEvent

        val ocrEvent = textExtractor.extract(
            platform = platform,
            lines = lines,
            source = DetectionSource.OCR_FALLBACK,
            timestampMillis = timestampMillis
        )
        return if (ocrEvent.confidenceScore > primaryEvent.confidenceScore) {
            ocrEvent
        } else {
            primaryEvent
        }
    }

    companion object {
        const val OCR_TRIGGER_CONFIDENCE = 0.45f
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ExtractionModule {
    @Binds
    @Singleton
    abstract fun bindOcrTextRecognizer(impl: MlKitOcrTextRecognizer): OcrTextRecognizer
}
