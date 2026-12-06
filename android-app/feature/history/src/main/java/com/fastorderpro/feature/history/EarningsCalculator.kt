package com.fastorderpro.feature.history

import com.fastorderpro.core.common.AcceptanceState
import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.core.database.local.ManualEarningsEntity
import com.fastorderpro.core.database.local.OrderHistoryEntity
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

enum class EarningsPeriod(val label: String) {
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly")
}

data class PlatformEarningsBreakdown(
    val platform: DriverPlatform,
    val verifiedInr: Double,
    val manualInr: Double,
    val estimatedInr: Double,
    val confirmedOrdersCount: Int
)

data class EarningsSummary(
    val period: EarningsPeriod,
    val verifiedTotalInr: Double,
    val manualTotalInr: Double,
    val estimatedTotalInr: Double,
    val confirmedOrdersCount: Int,
    val unconfirmedWithFareCount: Int,
    val platformBreakdowns: List<PlatformEarningsBreakdown>
)

@Singleton
class EarningsCalculator @Inject constructor() {

    fun periodStartMillis(period: EarningsPeriod, nowMillis: Long): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        when (period) {
            EarningsPeriod.DAILY -> Unit
            EarningsPeriod.WEEKLY -> cal.add(Calendar.DAY_OF_YEAR, -6)
            EarningsPeriod.MONTHLY -> cal.add(Calendar.DAY_OF_YEAR, -29)
        }
        return cal.timeInMillis
    }

    fun calculate(
        orders: List<OrderHistoryEntity>,
        manualEarnings: List<ManualEarningsEntity>,
        period: EarningsPeriod,
        nowMillis: Long = System.currentTimeMillis()
    ): EarningsSummary {
        val fromMillis = periodStartMillis(period, nowMillis)
        val windowOrders = orders.filter { it.timestampMillis in fromMillis..nowMillis }
        val windowManual = manualEarnings.filter { it.timestampMillis in fromMillis..nowMillis }

        var verifiedTotal = 0.0
        var manualTotal = 0.0
        var estimatedTotal = 0.0
        var confirmedCount = 0
        var unconfirmedWithFareCount = 0

        val breakdowns = DriverPlatform.entries.map { platform ->
            val pOrders = windowOrders.filter { it.platformId == platform.id }
            val pManual = windowManual.filter { it.platformId == platform.id }

            // ONLY ACCEPTED_CONFIRMED orders count as verified accepted orders & verified earnings
            val pConfirmedOrders = pOrders.filter {
                it.acceptanceState == AcceptanceState.ACCEPTED_CONFIRMED.name
            }
            val pVerified = pConfirmedOrders.sumOf { it.fareInr ?: 0.0 }
            val pManualSum = pManual.sumOf { it.amountInr }

            // Unconfirmed orders with fare (ELIGIBLE, ACTION_REQUESTED, UNKNOWN) are strictly ESTIMATED
            val pEstimatedOrders = pOrders.filter {
                it.fareInr != null && (
                    it.acceptanceState == AcceptanceState.ELIGIBLE.name ||
                        it.acceptanceState == AcceptanceState.ACTION_REQUESTED.name ||
                        it.acceptanceState == AcceptanceState.UNKNOWN.name
                    )
            }
            val pEstimated = pEstimatedOrders.sumOf { it.fareInr ?: 0.0 }

            verifiedTotal += pVerified
            manualTotal += pManualSum
            estimatedTotal += pEstimated
            confirmedCount += pConfirmedOrders.size
            unconfirmedWithFareCount += pEstimatedOrders.size

            PlatformEarningsBreakdown(
                platform = platform,
                verifiedInr = pVerified,
                manualInr = pManualSum,
                estimatedInr = pEstimated,
                confirmedOrdersCount = pConfirmedOrders.size
            )
        }

        return EarningsSummary(
            period = period,
            verifiedTotalInr = verifiedTotal,
            manualTotalInr = manualTotal,
            estimatedTotalInr = estimatedTotal,
            confirmedOrdersCount = confirmedCount,
            unconfirmedWithFareCount = unconfirmedWithFareCount,
            platformBreakdowns = breakdowns
        )
    }
}
