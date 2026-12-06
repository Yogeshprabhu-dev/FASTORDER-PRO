package com.fastorderpro.engine.detection

import android.graphics.Bitmap
import com.fastorderpro.core.accessibility.AccessibilityEventObserver
import com.fastorderpro.core.notifications.NotificationEventObserver
import com.fastorderpro.engine.extraction.DetectionSource
import com.fastorderpro.engine.extraction.IncomingOrderEvent
import com.fastorderpro.engine.extraction.OcrFallbackExtractor
import com.fastorderpro.engine.extraction.OrderDataValidator
import com.fastorderpro.engine.extraction.OrderTextExtractor
import com.fastorderpro.engine.extraction.ValidationStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

data class DetectionDiagnosticsState(
    val isObserving: Boolean = false,
    val processingEnabled: Boolean = false,
    val totalReceived: Int = 0,
    val validCount: Int = 0,
    val deduplicatedCount: Int = 0,
    val invalidOrLowConfidenceCount: Int = 0,
    val timeoutCount: Int = 0,
    val recentEvents: List<IncomingOrderEvent> = emptyList()
)

sealed interface DetectionOutcome {
    data class Validated(val event: IncomingOrderEvent) : DetectionOutcome
    data class Rejected(val event: IncomingOrderEvent) : DetectionOutcome
    data class Duplicate(val event: IncomingOrderEvent) : DetectionOutcome
    data object TimedOut : DetectionOutcome
}

@Singleton
class OrderDetectionPipeline @Inject constructor(
    private val textExtractor: OrderTextExtractor,
    private val ocrFallbackExtractor: OcrFallbackExtractor,
    private val validator: OrderDataValidator,
    private val deduplicator: OrderEventDeduplicator,
    private val notificationObserver: NotificationEventObserver,
    private val accessibilityObserver: AccessibilityEventObserver
) {
    private val _diagnostics = MutableStateFlow(DetectionDiagnosticsState())
    val diagnostics: StateFlow<DetectionDiagnosticsState> = _diagnostics.asStateFlow()

    private var observationJob: Job? = null
    @Volatile
    private var processingEnabled: Boolean = false

    fun setProcessingEnabled(enabled: Boolean) {
        processingEnabled = enabled
        _diagnostics.update { it.copy(processingEnabled = enabled) }
    }

    fun startObservingServices(scope: CoroutineScope) {
        if (observationJob?.isActive == true) return
        _diagnostics.update { it.copy(isObserving = true) }

        val parentJob = Job()
        val scoped = CoroutineScope(scope.coroutineContext + parentJob)

        notificationObserver.events
            .onEach { notif ->
                if (!processingEnabled) return@onEach
                val lines = listOfNotNull(notif.title, notif.body, notif.bigText)
                if (lines.isNotEmpty()) {
                    process(
                        RawDetectionInput(
                            platform = notif.platform,
                            lines = lines,
                            source = DetectionSource.NOTIFICATION,
                            timestampMillis = notif.postTimeMillis
                        )
                    )
                }
            }
            .launchIn(scoped)

        accessibilityObserver.events
            .onEach { acc ->
                if (!processingEnabled) return@onEach
                if (acc.visibleTextLines.isNotEmpty()) {
                    process(
                        RawDetectionInput(
                            platform = acc.platform,
                            lines = acc.visibleTextLines,
                            source = DetectionSource.ACCESSIBILITY,
                            timestampMillis = acc.timestampMillis
                        )
                    )
                }
            }
            .launchIn(scoped)

        observationJob = parentJob
    }

    fun stopObservingServices() {
        observationJob?.cancel()
        observationJob = null
        _diagnostics.update { it.copy(isObserving = false) }
    }

    suspend fun process(
        input: RawDetectionInput,
        nowMillis: Long = System.currentTimeMillis(),
        processingTimeoutMillis: Long = DEFAULT_PROCESSING_TIMEOUT_MILLIS,
        bitmapProvider: suspend () -> Bitmap? = { null }
    ): DetectionOutcome {
        _diagnostics.update { it.copy(totalReceived = it.totalReceived + 1) }

        val result = try {
            withTimeoutOrNull(processingTimeoutMillis) {
                val primary = textExtractor.extract(
                    platform = input.platform,
                    lines = input.lines,
                    source = input.source,
                    timestampMillis = input.timestampMillis
                )
                val enriched = ocrFallbackExtractor.extractWithFallback(
                    platform = input.platform,
                    primaryEvent = primary,
                    bitmapProvider = bitmapProvider,
                    ocrPermitted = input.ocrPermitted,
                    timestampMillis = input.timestampMillis
                )
                val validation = validator.validate(enriched, nowMillis = nowMillis)
                enriched.copy(
                    validationStatus = validation.status,
                    validationReasons = validation.reasons
                )
            }
        } catch (ce: CancellationException) {
            throw ce
        }

        if (result == null) {
            _diagnostics.update { it.copy(timeoutCount = it.timeoutCount + 1) }
            return DetectionOutcome.TimedOut
        }

        if (result.validationStatus != ValidationStatus.VALID) {
            recordEvent(result, isValid = false)
            return DetectionOutcome.Rejected(result)
        }

        if (deduplicator.isDuplicate(result, nowMillis = nowMillis)) {
            _diagnostics.update { it.copy(deduplicatedCount = it.deduplicatedCount + 1) }
            return DetectionOutcome.Duplicate(result)
        }

        recordEvent(result, isValid = true)
        return DetectionOutcome.Validated(result)
    }

    fun clearDiagnostics() {
        deduplicator.clear()
        _diagnostics.update {
            DetectionDiagnosticsState(isObserving = it.isObserving)
        }
    }

    private fun recordEvent(event: IncomingOrderEvent, isValid: Boolean) {
        _diagnostics.update { state ->
            state.copy(
                validCount = if (isValid) state.validCount + 1 else state.validCount,
                invalidOrLowConfidenceCount = if (!isValid) {
                    state.invalidOrLowConfidenceCount + 1
                } else {
                    state.invalidOrLowConfidenceCount
                },
                recentEvents = (listOf(event) + state.recentEvents).take(MAX_RECENT_EVENTS)
            )
        }
    }

    companion object {
        const val DEFAULT_PROCESSING_TIMEOUT_MILLIS = 1_500L
        const val MAX_RECENT_EVENTS = 30
    }
}
