package com.fastorderpro.engine.verification

import com.fastorderpro.core.common.AcceptanceState
import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.engine.extraction.DetectionSource
import com.fastorderpro.engine.extraction.IncomingOrderEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AcceptanceStateMachineTest {

    private fun sampleEvent(id: String = "ev-1", orderId: String? = "RPD-1") = IncomingOrderEvent(
        eventId = id,
        platform = DriverPlatform.RAPIDO,
        fareInr = 150.0,
        pickupLocation = "Indiranagar",
        destination = "Koramangala",
        pickupDistanceKm = 1.0,
        tripDistanceKm = 6.0,
        estimatedDurationMinutes = 18,
        orderIdentifier = orderId,
        timestampMillis = 1_000L,
        expiresAtMillis = 31_000L,
        detectionSource = DetectionSource.NOTIFICATION,
        confidenceScore = 0.9f
    )

    @Test
    fun `never records ACCEPTED_CONFIRMED without reliable confirmation evidence`() {
        val sm = AcceptanceStateMachine()
        val ev = sampleEvent()
        sm.onDetected(ev, 1_000L)
        sm.transitionToValidating(ev.eventId, 1_010L)
        sm.transitionToEligible(ev.eventId, "Eligible", 1_020L)
        sm.markActionRequested(ev, "Clicked accept button", 1_030L)

        val noEvidence = sm.recordOutcome(
            eventId = ev.eventId,
            acceptedConfirmed = true,
            evidence = null,
            reason = "Attempted click",
            nowMillis = 1_500L
        )
        assertEquals(AcceptanceState.UNKNOWN, noEvidence?.state)

        val withEvidence = sm.recordOutcome(
            eventId = ev.eventId,
            acceptedConfirmed = true,
            evidence = "Screen transitioned to Navigation / Pickup",
            reason = "Confirmed accepted",
            nowMillis = 2_000L
        )
        assertEquals(AcceptanceState.ACCEPTED_CONFIRMED, withEvidence?.state)
    }

    @Test
    fun `prevents duplicate action requests for same order`() {
        val sm = AcceptanceStateMachine()
        val ev1 = sampleEvent(id = "ev-1", orderId = "ORD-99")
        val ev2 = sampleEvent(id = "ev-2", orderId = "ORD-99")

        sm.onDetected(ev1)
        assertFalse(sm.hasAttemptedAction(ev1))
        val first = sm.markActionRequested(ev1, "Attempting action")
        assertEquals(AcceptanceState.ACTION_REQUESTED, first?.state)
        assertTrue(sm.hasAttemptedAction(ev2))

        sm.onDetected(ev2)
        val second = sm.markActionRequested(ev2, "Duplicate attempt")
        assertEquals(AcceptanceState.IGNORED, second?.state)
    }

    @Test
    fun `records ACTION_FAILED and REJECTED_CONFIRMED and IGNORED transitions`() {
        val sm = AcceptanceStateMachine()
        val e1 = sampleEvent(id = "1", orderId = "O1")
        val e2 = sampleEvent(id = "2", orderId = "O2")
        val e3 = sampleEvent(id = "3", orderId = "O3")

        sm.onDetected(e1)
        assertEquals(
            AcceptanceState.ACTION_FAILED,
            sm.recordOutcome(e1.eventId, actionFailed = true, evidence = null, reason = "Timeout")?.state
        )

        sm.onDetected(e2)
        assertEquals(
            AcceptanceState.REJECTED_CONFIRMED,
            sm.recordOutcome(e2.eventId, rejectedConfirmed = true, evidence = "Order expired screen", reason = "Missed")?.state
        )

        sm.onDetected(e3)
        assertEquals(
            AcceptanceState.IGNORED,
            sm.transitionToIgnored(e3.eventId, "Fare below minimum")?.state
        )
    }
}
