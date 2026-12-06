package com.fastorderpro.engine.verification

import com.fastorderpro.core.common.AcceptanceState
import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.engine.extraction.IncomingOrderEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

data class OrderAcceptanceRecord(
    val eventId: String,
    val platform: DriverPlatform,
    val orderIdentifier: String?,
    val fareInr: Double?,
    val pickupLocation: String?,
    val destination: String?,
    val state: AcceptanceState,
    val reason: String,
    val actionAttempted: Boolean = false,
    val confirmationEvidence: String? = null,
    val updatedAtMillis: Long
)

@Singleton
class AcceptanceStateMachine @Inject constructor() {

    private val _records = MutableStateFlow<List<OrderAcceptanceRecord>>(emptyList())
    val records: StateFlow<List<OrderAcceptanceRecord>> = _records.asStateFlow()

    private val attemptedKeys = HashSet<String>()

    @Synchronized
    fun onDetected(event: IncomingOrderEvent, nowMillis: Long = System.currentTimeMillis()): OrderAcceptanceRecord {
        val record = OrderAcceptanceRecord(
            eventId = event.eventId,
            platform = event.platform,
            orderIdentifier = event.orderIdentifier,
            fareInr = event.fareInr,
            pickupLocation = event.pickupLocation,
            destination = event.destination,
            state = AcceptanceState.DETECTED,
            reason = "Order event detected via ${event.detectionSource.name}.",
            updatedAtMillis = nowMillis
        )
        upsert(record)
        return record
    }

    @Synchronized
    fun transitionToValidating(eventId: String, nowMillis: Long = System.currentTimeMillis()): OrderAcceptanceRecord? =
        updateState(eventId, AcceptanceState.VALIDATING, "Validating extracted order fields and filters.", nowMillis)

    @Synchronized
    fun transitionToEligible(
        eventId: String,
        reason: String,
        nowMillis: Long = System.currentTimeMillis()
    ): OrderAcceptanceRecord? =
        updateState(eventId, AcceptanceState.ELIGIBLE, reason, nowMillis)

    @Synchronized
    fun transitionToIgnored(
        eventId: String,
        reason: String,
        nowMillis: Long = System.currentTimeMillis()
    ): OrderAcceptanceRecord? =
        updateState(eventId, AcceptanceState.IGNORED, reason, nowMillis)

    @Synchronized
    fun hasAttemptedAction(event: IncomingOrderEvent): Boolean {
        val key = actionKey(event)
        return attemptedKeys.contains(key)
    }

    @Synchronized
    fun markActionRequested(
        event: IncomingOrderEvent,
        reason: String,
        nowMillis: Long = System.currentTimeMillis()
    ): OrderAcceptanceRecord? {
        val key = actionKey(event)
        if (attemptedKeys.contains(key)) {
            return updateState(
                event.eventId,
                AcceptanceState.IGNORED,
                "Duplicate action prevented for order.",
                nowMillis
            )
        }
        attemptedKeys.add(key)
        return updateState(
            eventId = event.eventId,
            newState = AcceptanceState.ACTION_REQUESTED,
            reason = reason,
            nowMillis = nowMillis,
            actionAttempted = true
        )
    }

    /**
     * Records ACCEPTED_CONFIRMED ONLY when reliable confirmation evidence is provided.
     * Otherwise retains UNKNOWN.
     */
    @Synchronized
    fun recordOutcome(
        eventId: String,
        acceptedConfirmed: Boolean = false,
        rejectedConfirmed: Boolean = false,
        actionFailed: Boolean = false,
        evidence: String?,
        reason: String,
        nowMillis: Long = System.currentTimeMillis()
    ): OrderAcceptanceRecord? {
        val nextState = when {
            acceptedConfirmed && !evidence.isNullOrBlank() -> AcceptanceState.ACCEPTED_CONFIRMED
            rejectedConfirmed && !evidence.isNullOrBlank() -> AcceptanceState.REJECTED_CONFIRMED
            actionFailed -> AcceptanceState.ACTION_FAILED
            else -> AcceptanceState.UNKNOWN
        }
        val effectiveReason = if (acceptedConfirmed && evidence.isNullOrBlank()) {
            "Click attempted without reliable confirmation evidence; retained UNKNOWN."
        } else {
            reason
        }
        return updateState(
            eventId = eventId,
            newState = nextState,
            reason = effectiveReason,
            nowMillis = nowMillis,
            confirmationEvidence = evidence
        )
    }

    @Synchronized
    fun clear() {
        attemptedKeys.clear()
        _records.value = emptyList()
    }

    private fun actionKey(event: IncomingOrderEvent): String =
        "${event.platform.id}:${event.orderIdentifier ?: event.contentFingerprint()}"

    private fun updateState(
        eventId: String,
        newState: AcceptanceState,
        reason: String,
        nowMillis: Long,
        actionAttempted: Boolean? = null,
        confirmationEvidence: String? = null
    ): OrderAcceptanceRecord? {
        val existing = _records.value.firstOrNull { it.eventId == eventId } ?: return null
        val updated = existing.copy(
            state = newState,
            reason = reason,
            actionAttempted = actionAttempted ?: existing.actionAttempted,
            confirmationEvidence = confirmationEvidence ?: existing.confirmationEvidence,
            updatedAtMillis = nowMillis
        )
        upsert(updated)
        return updated
    }

    private fun upsert(record: OrderAcceptanceRecord) {
        _records.update { list ->
            val filtered = list.filterNot { it.eventId == record.eventId }
            (listOf(record) + filtered).take(MAX_RECORDS)
        }
    }

    companion object {
        private const val MAX_RECORDS = 100
    }
}
