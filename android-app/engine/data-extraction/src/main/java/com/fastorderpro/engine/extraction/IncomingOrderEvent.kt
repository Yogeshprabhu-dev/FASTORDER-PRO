package com.fastorderpro.engine.extraction

import com.fastorderpro.core.common.DriverPlatform

enum class DetectionSource {
    NOTIFICATION,
    ACCESSIBILITY,
    OCR_FALLBACK
}

enum class ValidationStatus {
    VALID,
    INVALID,
    LOW_CONFIDENCE,
    EXPIRED
}

/**
 * Unified incoming order event model.
 * Nullable fields represent UNKNOWN values and are never fabricated.
 */
data class IncomingOrderEvent(
    val eventId: String,
    val platform: DriverPlatform,
    val fareInr: Double?,
    val pickupLocation: String?,
    val destination: String?,
    val pickupDistanceKm: Double?,
    val tripDistanceKm: Double?,
    val estimatedDurationMinutes: Int?,
    val orderIdentifier: String?,
    val timestampMillis: Long,
    val expiresAtMillis: Long,
    val detectionSource: DetectionSource,
    val confidenceScore: Float,
    val validationStatus: ValidationStatus = ValidationStatus.VALID,
    val validationReasons: List<String> = emptyList(),
    val rawSummary: String = ""
) {
    fun isExpired(nowMillis: Long): Boolean = nowMillis > expiresAtMillis

    fun contentFingerprint(): String = buildString {
        append(platform.id)
        append('|')
        append(orderIdentifier?.lowercase().orEmpty())
        append('|')
        append(fareInr?.toString() ?: "UNKNOWN")
        append('|')
        append(pickupLocation?.lowercase().orEmpty())
        append('|')
        append(destination?.lowercase().orEmpty())
    }
}
