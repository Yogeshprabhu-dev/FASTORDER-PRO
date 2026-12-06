package com.fastorderpro.engine.acceptance

import com.fastorderpro.core.common.AcceptanceState
import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.engine.decision.OrderFilterEvaluator
import com.fastorderpro.engine.decision.PlatformFilterConfig
import com.fastorderpro.engine.extraction.DetectionSource
import com.fastorderpro.engine.extraction.IncomingOrderEvent
import com.fastorderpro.engine.verification.AcceptanceStateMachine
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistedAcceptanceCoordinatorTest {

    private fun createEvent(id: String = "ev-1", orderId: String = "ORD-1") = IncomingOrderEvent(
        eventId = id,
        platform = DriverPlatform.RAPIDO,
        fareInr = 160.0,
        pickupLocation = "Indiranagar",
        destination = "Koramangala",
        pickupDistanceKm = 1.2,
        tripDistanceKm = 6.5,
        estimatedDurationMinutes = 18,
        orderIdentifier = orderId,
        timestampMillis = 1_000L,
        expiresAtMillis = 31_000L,
        detectionSource = DetectionSource.NOTIFICATION,
        confidenceScore = 0.9f
    )

    private fun verifiedProfile() = object : PlatformCompatibilityProfile {
        override val platform = DriverPlatform.RAPIDO
        override val packageId = "com.rapido.rider"
        override val deviceVerified = true
        override val compatibilityStatus = CompatibilityStatus.VERIFIED_SUPPORTED
        override val supportedCapabilities = setOf(
            PlatformCapability.OBSERVE_NOTIFICATIONS,
            PlatformCapability.OBSERVE_ACCESSIBILITY,
            PlatformCapability.ASSISTED_ACCEPT_ACTION,
            PlatformCapability.MANUAL_FALLBACK
        )
        override val unsupportedCapabilities = emptySet<PlatformCapability>()
        override val acceptActionButtonLabels = listOf("Accept")
        override val notes = "Test verified profile"
    }

    private fun enabledConfig() = AutoAcceptorConfig(
        masterAutoAcceptEnabled = true,
        actionTimeoutMs = 200L,
        platformConfigs = mapOf(
            DriverPlatform.RAPIDO to PlatformConnectionConfig(
                platform = DriverPlatform.RAPIDO,
                monitoringEnabled = true,
                autoAcceptEnabled = true,
                actionDelayMs = 0L,
                fastAcceptPreferred = true
            )
        )
    )

    @Test
    fun `blocks action when membership or permissions are missing`() = runTest {
        val sm = AcceptanceStateMachine()
        val coordinator = AssistedAcceptanceCoordinator(OrderFilterEvaluator(), sm)

        val outcome = coordinator.processOrder(
            event = createEvent(),
            profile = verifiedProfile(),
            autoAcceptorConfig = enabledConfig(),
            filterConfig = PlatformFilterConfig(DriverPlatform.RAPIDO),
            guards = AcceptanceGuards(permissionsGranted = false, servicesHealthy = true, membershipActive = true),
            actionExecutor = SafeAccessibilityActionExecutor(),
            nowMillis = 2_000L
        )

        assertEquals(AcceptanceState.IGNORED, outcome.finalState)
    }

    @Test
    fun `verified synthetic action confirms only with evidence and handles timeout`() = runTest {
        val sm = AcceptanceStateMachine()
        val coordinator = AssistedAcceptanceCoordinator(OrderFilterEvaluator(), sm)
        val guards = AcceptanceGuards(permissionsGranted = true, servicesHealthy = true, membershipActive = true)

        val noEvidenceExec = object : AcceptanceActionExecutor {
            override suspend fun executeAccept(profile: PlatformCompatibilityProfile, event: IncomingOrderEvent) =
                AcceptanceActionResult.ActionExecuted(evidence = null)
        }
        val unknownOutcome = coordinator.processOrder(
            event = createEvent(id = "e1", orderId = "O1"),
            profile = verifiedProfile(),
            autoAcceptorConfig = enabledConfig(),
            filterConfig = PlatformFilterConfig(DriverPlatform.RAPIDO),
            guards = guards,
            actionExecutor = noEvidenceExec,
            nowMillis = 2_000L
        )
        assertEquals(AcceptanceState.UNKNOWN, unknownOutcome.finalState)

        val confirmedExec = object : AcceptanceActionExecutor {
            override suspend fun executeAccept(profile: PlatformCompatibilityProfile, event: IncomingOrderEvent) =
                AcceptanceActionResult.ActionExecuted(evidence = "Pickup screen visible")
        }
        val confirmedOutcome = coordinator.processOrder(
            event = createEvent(id = "e2", orderId = "O2"),
            profile = verifiedProfile(),
            autoAcceptorConfig = enabledConfig(),
            filterConfig = PlatformFilterConfig(DriverPlatform.RAPIDO),
            guards = guards,
            actionExecutor = confirmedExec,
            nowMillis = 2_000L
        )
        assertEquals(AcceptanceState.ACCEPTED_CONFIRMED, confirmedOutcome.finalState)

        val timeoutExec = object : AcceptanceActionExecutor {
            override suspend fun executeAccept(profile: PlatformCompatibilityProfile, event: IncomingOrderEvent): AcceptanceActionResult {
                delay(500L)
                return AcceptanceActionResult.ActionExecuted("Too late")
            }
        }
        val timeoutOutcome = coordinator.processOrder(
            event = createEvent(id = "e3", orderId = "O3"),
            profile = verifiedProfile(),
            autoAcceptorConfig = enabledConfig(),
            filterConfig = PlatformFilterConfig(DriverPlatform.RAPIDO),
            guards = guards,
            actionExecutor = timeoutExec,
            nowMillis = 2_000L
        )
        assertEquals(AcceptanceState.ACTION_FAILED, timeoutOutcome.finalState)
        assertTrue(timeoutOutcome.manualFallbackRecommended)
    }
}
