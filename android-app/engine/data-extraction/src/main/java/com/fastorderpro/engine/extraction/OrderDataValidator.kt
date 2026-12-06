package com.fastorderpro.engine.extraction

import javax.inject.Inject
import javax.inject.Singleton

data class ValidationResult(
    val isValid: Boolean,
    val status: ValidationStatus,
    val reasons: List<String>
)

@Singleton
class OrderDataValidator @Inject constructor() {

    fun validate(
        event: IncomingOrderEvent,
        nowMillis: Long = System.currentTimeMillis(),
        minConfidence: Float = DEFAULT_MIN_CONFIDENCE
    ): ValidationResult {
        if (event.isExpired(nowMillis)) {
            return ValidationResult(
                isValid = false,
                status = ValidationStatus.EXPIRED,
                reasons = listOf("Order event expired before processing.")
            )
        }

        val reasons = mutableListOf<String>()

        if (event.confidenceScore < minConfidence) {
            reasons.add("Confidence ${"%.2f".format(event.confidenceScore)} below threshold $minConfidence.")
        }

        event.fareInr?.let { fare ->
            if (fare <= 0.0 || fare > MAX_REALISTIC_FARE_INR) {
                reasons.add("Fare ₹$fare outside valid bounds.")
            }
        }

        event.pickupDistanceKm?.let { dist ->
            if (dist < 0.0 || dist > MAX_PICKUP_DISTANCE_KM) {
                reasons.add("Pickup distance $dist km outside valid bounds.")
            }
        }

        event.tripDistanceKm?.let { dist ->
            if (dist < 0.0 || dist > MAX_TRIP_DISTANCE_KM) {
                reasons.add("Trip distance $dist km outside valid bounds.")
            }
        }

        event.estimatedDurationMinutes?.let { mins ->
            if (mins <= 0 || mins > MAX_DURATION_MINUTES) {
                reasons.add("Estimated duration $mins min outside valid bounds.")
            }
        }

        val hasActionableField = event.fareInr != null ||
            event.pickupLocation != null ||
            event.destination != null ||
            event.tripDistanceKm != null

        if (!hasActionableField) {
            reasons.add("No actionable order fields (fare, location, or distance) extracted.")
        }

        val status = when {
            reasons.isEmpty() -> ValidationStatus.VALID
            event.confidenceScore < minConfidence -> ValidationStatus.LOW_CONFIDENCE
            else -> ValidationStatus.INVALID
        }

        return ValidationResult(
            isValid = reasons.isEmpty(),
            status = status,
            reasons = reasons
        )
    }

    companion object {
        const val DEFAULT_MIN_CONFIDENCE = 0.35f
        const val MAX_REALISTIC_FARE_INR = 100_000.0
        const val MAX_PICKUP_DISTANCE_KM = 200.0
        const val MAX_TRIP_DISTANCE_KM = 1_000.0
        const val MAX_DURATION_MINUTES = 1_440
    }
}
