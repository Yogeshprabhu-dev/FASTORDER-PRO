package com.fastorderpro.core.database.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "order_history",
    indices = [
        Index(value = ["captainId", "timestampMillis"]),
        Index(value = ["dedupKey"], unique = true),
        Index(value = ["platformId", "acceptanceState"])
    ]
)
data class OrderHistoryEntity(
    @PrimaryKey val id: String,
    val dedupKey: String,
    val captainId: String,
    val platformId: String,
    val timestampMillis: Long,
    val fareInr: Double?,
    val pickupLocation: String?,
    val destination: String?,
    val pickupDistanceKm: Double?,
    val tripDistanceKm: Double?,
    val orderIdentifier: String?,
    val filterDecision: String,
    val decisionReason: String,
    val actionAttempted: Boolean,
    val acceptanceState: String,
    val syncedToFirestore: Boolean = false
)

@Entity(
    tableName = "manual_earnings",
    indices = [
        Index(value = ["captainId", "timestampMillis"])
    ]
)
data class ManualEarningsEntity(
    @PrimaryKey val id: String,
    val captainId: String,
    val platformId: String,
    val amountInr: Double,
    val note: String,
    val timestampMillis: Long
)

data class DashboardMetricsTuple(
    val detectedCount: Int,
    val matchedCount: Int,
    val acceptedConfirmedCount: Int,
    val failedCount: Int
)
