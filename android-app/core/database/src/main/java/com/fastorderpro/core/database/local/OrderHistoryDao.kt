package com.fastorderpro.core.database.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OrderHistoryDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertOrderIfNew(entity: OrderHistoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertManualEarning(entity: ManualEarningsEntity)

    @Query(
        """
        SELECT * FROM order_history
        WHERE captainId = :captainId
          AND (:platformId IS NULL OR platformId = :platformId)
          AND (:acceptanceState IS NULL OR acceptanceState = :acceptanceState)
          AND (:fromMillis IS NULL OR timestampMillis >= :fromMillis)
          AND (:toMillis IS NULL OR timestampMillis <= :toMillis)
          AND (:searchQuery IS NULL OR pickupLocation LIKE '%' || :searchQuery || '%' OR destination LIKE '%' || :searchQuery || '%' OR orderIdentifier LIKE '%' || :searchQuery || '%')
        ORDER BY timestampMillis DESC
        LIMIT :limit OFFSET :offset
        """
    )
    suspend fun queryPagedOrders(
        captainId: String,
        platformId: String?,
        acceptanceState: String?,
        fromMillis: Long?,
        toMillis: Long?,
        searchQuery: String?,
        limit: Int,
        offset: Int
    ): List<OrderHistoryEntity>

    @Query(
        """
        SELECT * FROM order_history
        WHERE captainId = :captainId
        ORDER BY timestampMillis DESC
        """
    )
    fun observeAllOrders(captainId: String): Flow<List<OrderHistoryEntity>>

    @Query(
        """
        SELECT * FROM manual_earnings
        WHERE captainId = :captainId
        ORDER BY timestampMillis DESC
        """
    )
    fun observeManualEarnings(captainId: String): Flow<List<ManualEarningsEntity>>

    @Query(
        """
        SELECT
            COUNT(*) AS detectedCount,
            SUM(CASE WHEN filterDecision = 'ELIGIBLE' THEN 1 ELSE 0 END) AS matchedCount,
            SUM(CASE WHEN acceptanceState = 'ACCEPTED_CONFIRMED' THEN 1 ELSE 0 END) AS acceptedConfirmedCount,
            SUM(CASE WHEN acceptanceState = 'ACTION_FAILED' THEN 1 ELSE 0 END) AS failedCount
        FROM order_history
        WHERE captainId = :captainId
        """
    )
    fun observeDashboardMetrics(captainId: String): Flow<DashboardMetricsTuple>

    @Query("SELECT * FROM order_history WHERE captainId = :captainId AND syncedToFirestore = 0 LIMIT 50")
    suspend fun getUnsyncedOrders(captainId: String): List<OrderHistoryEntity>

    @Query("UPDATE order_history SET syncedToFirestore = 1 WHERE id = :id")
    suspend fun markOrderSynced(id: String)
}
