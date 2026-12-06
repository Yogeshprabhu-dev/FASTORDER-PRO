package com.fastorderpro.feature.history

import com.fastorderpro.core.common.AcceptanceState
import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.core.database.local.ManualEarningsEntity
import com.fastorderpro.core.database.local.OrderHistoryEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class EarningsCalculatorTest {

    private val calculator = EarningsCalculator()

    private fun order(
        id: String,
        platform: DriverPlatform,
        state: AcceptanceState,
        fare: Double?,
        ts: Long
    ) = OrderHistoryEntity(
        id = id,
        dedupKey = "k-$id",
        captainId = "cap-1",
        platformId = platform.id,
        timestampMillis = ts,
        fareInr = fare,
        pickupLocation = "A",
        destination = "B",
        pickupDistanceKm = 1.0,
        tripDistanceKm = 5.0,
        orderIdentifier = "ORD-$id",
        filterDecision = "ELIGIBLE",
        decisionReason = "Eligible",
        actionAttempted = state == AcceptanceState.ACTION_REQUESTED || state == AcceptanceState.ACCEPTED_CONFIRMED,
        acceptanceState = state.name
    )

    @Test
    fun `separates verified, manual, and estimated earnings and never counts unconfirmed as accepted`() {
        val now = 1_700_000_000_000L
        val orders = listOf(
            order("1", DriverPlatform.RAPIDO, AcceptanceState.ACCEPTED_CONFIRMED, 150.0, now - 10_000L),
            order("2", DriverPlatform.UBER, AcceptanceState.ACTION_REQUESTED, 250.0, now - 20_000L),
            order("3", DriverPlatform.OLA, AcceptanceState.UNKNOWN, 180.0, now - 30_000L),
            order("4", DriverPlatform.PORTER, AcceptanceState.ACTION_FAILED, 300.0, now - 40_000L),
            order("5", DriverPlatform.NAMMA_YATRI, AcceptanceState.ACCEPTED_CONFIRMED, null, now - 50_000L)
        )
        val manuals = listOf(
            ManualEarningsEntity("m1", "cap-1", DriverPlatform.UBER.id, 400.0, "Cash", now - 5_000L)
        )

        val summary = calculator.calculate(orders, manuals, EarningsPeriod.DAILY, nowMillis = now)

        assertEquals(150.0, summary.verifiedTotalInr, 0.01)
        assertEquals(400.0, summary.manualTotalInr, 0.01)
        assertEquals(430.0, summary.estimatedTotalInr, 0.01) // 250 + 180
        assertEquals(2, summary.confirmedOrdersCount) // Rapido (150) + Namma Yatri (null fare)
        assertEquals(2, summary.unconfirmedWithFareCount)

        val rapidoBreakdown = summary.platformBreakdowns.first { it.platform == DriverPlatform.RAPIDO }
        assertEquals(150.0, rapidoBreakdown.verifiedInr, 0.01)
        val uberBreakdown = summary.platformBreakdowns.first { it.platform == DriverPlatform.UBER }
        assertEquals(0.0, uberBreakdown.verifiedInr, 0.01)
        assertEquals(400.0, uberBreakdown.manualInr, 0.01)
        assertEquals(250.0, uberBreakdown.estimatedInr, 0.01)
    }

    @Test
    fun `respects daily vs weekly date boundaries`() {
        val now = 1_700_000_000_000L
        val threeDaysAgo = now - (3L * 24 * 60 * 60 * 1000)
        val orders = listOf(
            order("1", DriverPlatform.RAPIDO, AcceptanceState.ACCEPTED_CONFIRMED, 100.0, now - 1_000L),
            order("2", DriverPlatform.RAPIDO, AcceptanceState.ACCEPTED_CONFIRMED, 200.0, threeDaysAgo)
        )

        val daily = calculator.calculate(orders, emptyList(), EarningsPeriod.DAILY, nowMillis = now)
        val weekly = calculator.calculate(orders, emptyList(), EarningsPeriod.WEEKLY, nowMillis = now)

        assertEquals(100.0, daily.verifiedTotalInr, 0.01)
        assertEquals(300.0, weekly.verifiedTotalInr, 0.01)
    }
}
