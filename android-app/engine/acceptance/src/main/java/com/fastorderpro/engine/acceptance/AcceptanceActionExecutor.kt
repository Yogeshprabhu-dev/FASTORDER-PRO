package com.fastorderpro.engine.acceptance

import com.fastorderpro.core.common.AcceptanceState
import com.fastorderpro.engine.decision.OrderCoordinates
import com.fastorderpro.engine.decision.OrderFilterEvaluator
import com.fastorderpro.engine.decision.PlatformFilterConfig
import com.fastorderpro.engine.extraction.IncomingOrderEvent
import com.fastorderpro.engine.verification.AcceptanceStateMachine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

sealed interface AcceptanceActionResult {
    data class ActionExecuted(val evidence: String?) : AcceptanceActionResult
    data class ManualFallbackRequired(val reason: String) : AcceptanceActionResult
    data class Failed(val reason: String) : AcceptanceActionResult
}

interface AcceptanceActionExecutor {
    suspend fun executeAccept(
        profile: PlatformCompatibilityProfile,
        event: IncomingOrderEvent
    ): AcceptanceActionResult
}

/**
 * Default safe executor: refuses blind coordinate clicks and requires both
 * real-device verification and an identifiable, permitted Accessibility control.
 */
@Singleton
class SafeAccessibilityActionExecutor @Inject constructor() : AcceptanceActionExecutor {
    override suspend fun executeAccept(
        profile: PlatformCompatibilityProfile,
        event: IncomingOrderEvent
    ): AcceptanceActionResult {
        if (!profile.canAttemptAssistedAccept()) {
            return AcceptanceActionResult.ManualFallbackRequired(
                "${profile.platform.displayName} assisted acceptance is not verified on this device; use manual acceptance."
            )
        }
        return AcceptanceActionResult.ManualFallbackRequired(
            "No live Accessibility node matcher bound for ${profile.platform.displayName}; use manual acceptance."
        )
    }
}

data class CoordinationOutcome(
    val finalState: AcceptanceState,
    val reason: String,
    val manualFallbackRecommended: Boolean = false
)

@Singleton
class AssistedAcceptanceCoordinator @Inject constructor(
    private val filterEvaluator: OrderFilterEvaluator,
    private val stateMachine: AcceptanceStateMachine
) {
    suspend fun processOrder(
        event: IncomingOrderEvent,
        profile: PlatformCompatibilityProfile,
        autoAcceptorConfig: AutoAcceptorConfig,
        filterConfig: PlatformFilterConfig,
        guards: AcceptanceGuards,
        actionExecutor: AcceptanceActionExecutor,
        coordinates: OrderCoordinates = OrderCoordinates(),
        nowMillis: Long = System.currentTimeMillis()
    ): CoordinationOutcome {
        stateMachine.onDetected(event, nowMillis)
        stateMachine.transitionToValidating(event.eventId, nowMillis)

        if (event.isExpired(nowMillis)) {
            stateMachine.transitionToIgnored(event.eventId, "Order event expired.", nowMillis)
            return CoordinationOutcome(AcceptanceState.IGNORED, "Order event expired.")
        }

        val guardError = guards.failureReason()
        if (guardError != null) {
            stateMachine.transitionToIgnored(event.eventId, guardError, nowMillis)
            return CoordinationOutcome(AcceptanceState.IGNORED, guardError)
        }

        val platformConn = autoAcceptorConfig.platformConfigs[event.platform]
            ?: PlatformConnectionConfig(event.platform)

        if (!platformConn.monitoringEnabled) {
            val msg = "${event.platform.displayName} monitoring is disabled."
            stateMachine.transitionToIgnored(event.eventId, msg, nowMillis)
            return CoordinationOutcome(AcceptanceState.IGNORED, msg)
        }

        val filterResult = filterEvaluator.evaluate(event, filterConfig, coordinates)
        if (!filterResult.eligible) {
            stateMachine.transitionToIgnored(event.eventId, filterResult.summaryReason, nowMillis)
            return CoordinationOutcome(AcceptanceState.IGNORED, filterResult.summaryReason)
        }

        stateMachine.transitionToEligible(event.eventId, filterResult.summaryReason, nowMillis)

        if (!autoAcceptorConfig.masterAutoAcceptEnabled || !platformConn.autoAcceptEnabled) {
            return CoordinationOutcome(
                finalState = AcceptanceState.ELIGIBLE,
                reason = "Order eligible; Auto Acceptor is OFF (manual acceptance).",
                manualFallbackRecommended = true
            )
        }

        if (!profile.canAttemptAssistedAccept()) {
            val reason = "${profile.platform.displayName}: ${profile.notes}"
            stateMachine.recordOutcome(
                eventId = event.eventId,
                evidence = null,
                reason = reason,
                nowMillis = nowMillis
            )
            return CoordinationOutcome(
                finalState = AcceptanceState.UNKNOWN,
                reason = reason,
                manualFallbackRecommended = true
            )
        }

        if (stateMachine.hasAttemptedAction(event)) {
            stateMachine.transitionToIgnored(event.eventId, "Duplicate action prevented.", nowMillis)
            return CoordinationOutcome(AcceptanceState.IGNORED, "Duplicate action prevented.")
        }

        stateMachine.markActionRequested(
            event = event,
            reason = "Assisted acceptance requested for ${event.platform.displayName}.",
            nowMillis = nowMillis
        )

        val delayMs = if (platformConn.fastAcceptPreferred) 0L else platformConn.actionDelayMs.coerceAtLeast(0L)

        val result = try {
            withTimeoutOrNull(autoAcceptorConfig.actionTimeoutMs) {
                if (delayMs > 0L) delay(delayMs)
                actionExecutor.executeAccept(profile, event)
            }
        } catch (ce: CancellationException) {
            throw ce
        }

        if (result == null) {
            stateMachine.recordOutcome(
                eventId = event.eventId,
                actionFailed = true,
                evidence = null,
                reason = "Assisted acceptance timed out after ${autoAcceptorConfig.actionTimeoutMs} ms.",
                nowMillis = nowMillis
            )
            return CoordinationOutcome(
                finalState = AcceptanceState.ACTION_FAILED,
                reason = "Assisted acceptance timed out.",
                manualFallbackRecommended = true
            )
        }

        return when (result) {
            is AcceptanceActionResult.ActionExecuted -> {
                val updated = stateMachine.recordOutcome(
                    eventId = event.eventId,
                    acceptedConfirmed = true,
                    evidence = result.evidence,
                    reason = if (!result.evidence.isNullOrBlank()) {
                        "Accepted confirmed: ${result.evidence}"
                    } else {
                        "Action executed without confirmation evidence; retained UNKNOWN."
                    },
                    nowMillis = nowMillis
                )
                CoordinationOutcome(
                    finalState = updated?.state ?: AcceptanceState.UNKNOWN,
                    reason = updated?.reason.orEmpty(),
                    manualFallbackRecommended = updated?.state != AcceptanceState.ACCEPTED_CONFIRMED
                )
            }

            is AcceptanceActionResult.ManualFallbackRequired -> {
                stateMachine.recordOutcome(
                    eventId = event.eventId,
                    evidence = null,
                    reason = result.reason,
                    nowMillis = nowMillis
                )
                CoordinationOutcome(
                    finalState = AcceptanceState.UNKNOWN,
                    reason = result.reason,
                    manualFallbackRecommended = true
                )
            }

            is AcceptanceActionResult.Failed -> {
                stateMachine.recordOutcome(
                    eventId = event.eventId,
                    actionFailed = true,
                    evidence = null,
                    reason = result.reason,
                    nowMillis = nowMillis
                )
                CoordinationOutcome(
                    finalState = AcceptanceState.ACTION_FAILED,
                    reason = result.reason,
                    manualFallbackRecommended = true
                )
            }
        }
    }
}
