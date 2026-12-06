package com.fastorderpro.feature.history

import com.fastorderpro.core.common.AcceptanceState
import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.core.database.FirestoreCollections
import com.fastorderpro.core.database.local.DashboardMetricsTuple
import com.fastorderpro.core.database.local.ManualEarningsEntity
import com.fastorderpro.core.database.local.OrderHistoryDao
import com.fastorderpro.core.database.local.OrderHistoryEntity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class OrderHistoryQuery(
    val platform: DriverPlatform? = null,
    val acceptanceState: AcceptanceState? = null,
    val fromMillis: Long? = null,
    val toMillis: Long? = null,
    val searchQuery: String? = null,
    val pageSize: Int = 20,
    val offset: Int = 0
)

interface OrderHistoryRepository {
    fun observeAllOrdersForCurrentCaptain(): Flow<List<OrderHistoryEntity>>
    fun observeManualEarningsForCurrentCaptain(): Flow<List<ManualEarningsEntity>>
    fun observeDashboardMetricsForCurrentCaptain(): Flow<DashboardMetricsTuple>
    suspend fun queryPaged(query: OrderHistoryQuery): List<OrderHistoryEntity>
    suspend fun recordOrder(entity: OrderHistoryEntity): Boolean
    suspend fun addManualEarning(platform: DriverPlatform, amountInr: Double, note: String, timestampMillis: Long = System.currentTimeMillis())
    suspend fun syncPendingToFirestore(): Result<Int>
}

@Singleton
class OfflineFirstOrderHistoryRepository @Inject constructor(
    private val dao: OrderHistoryDao,
    private val firebaseAuth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : OrderHistoryRepository {

    private fun currentCaptainId(): String? = firebaseAuth.currentUser?.uid

    override fun observeAllOrdersForCurrentCaptain(): Flow<List<OrderHistoryEntity>> {
        val uid = currentCaptainId() ?: return flowOf(emptyList())
        return dao.observeAllOrders(uid)
    }

    override fun observeManualEarningsForCurrentCaptain(): Flow<List<ManualEarningsEntity>> {
        val uid = currentCaptainId() ?: return flowOf(emptyList())
        return dao.observeManualEarnings(uid)
    }

    override fun observeDashboardMetricsForCurrentCaptain(): Flow<DashboardMetricsTuple> {
        val uid = currentCaptainId() ?: return flowOf(DashboardMetricsTuple(0, 0, 0, 0))
        return dao.observeDashboardMetrics(uid)
    }

    override suspend fun queryPaged(query: OrderHistoryQuery): List<OrderHistoryEntity> {
        val uid = currentCaptainId() ?: return emptyList()
        return dao.queryPagedOrders(
            captainId = uid,
            platformId = query.platform?.id,
            acceptanceState = query.acceptanceState?.name,
            fromMillis = query.fromMillis,
            toMillis = query.toMillis,
            searchQuery = query.searchQuery?.trim()?.takeIf { it.isNotEmpty() },
            limit = query.pageSize,
            offset = query.offset
        )
    }

    override suspend fun recordOrder(entity: OrderHistoryEntity): Boolean {
        val uid = currentCaptainId() ?: return false
        if (entity.captainId != uid) return false
        val insertedId = dao.insertOrderIfNew(entity)
        return insertedId != -1L
    }

    override suspend fun addManualEarning(
        platform: DriverPlatform,
        amountInr: Double,
        note: String,
        timestampMillis: Long
    ) {
        val uid = currentCaptainId() ?: return
        if (amountInr <= 0.0) return
        dao.insertManualEarning(
            ManualEarningsEntity(
                id = UUID.randomUUID().toString(),
                captainId = uid,
                platformId = platform.id,
                amountInr = amountInr,
                note = note.trim(),
                timestampMillis = timestampMillis
            )
        )
    }

    override suspend fun syncPendingToFirestore(): Result<Int> = runCatching {
        val uid = currentCaptainId() ?: return@runCatching 0
        val pending = dao.getUnsyncedOrders(uid)
        var syncedCount = 0
        for (item in pending) {
            // Strictly scope to the authenticated captain's own captainId
            if (item.captainId != uid) continue
            val payload = hashMapOf<String, Any?>(
                "id" to item.id,
                "dedupKey" to item.dedupKey,
                "captainId" to uid,
                "platformId" to item.platformId,
                "timestamp" to item.timestampMillis,
                "fareInr" to item.fareInr,
                "pickupLocation" to item.pickupLocation,
                "destination" to item.destination,
                "pickupDistanceKm" to item.pickupDistanceKm,
                "tripDistanceKm" to item.tripDistanceKm,
                "orderIdentifier" to item.orderIdentifier,
                "filterDecision" to item.filterDecision,
                "decisionReason" to item.decisionReason,
                "actionAttempted" to item.actionAttempted,
                "acceptanceState" to item.acceptanceState
            )
            firestore.collection(FirestoreCollections.ORDER_HISTORY)
                .document(item.id)
                .set(payload)
                .await()
            dao.markOrderSynced(item.id)
            syncedCount++
        }
        syncedCount
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class HistoryModule {
    @Binds
    @Singleton
    abstract fun bindOrderHistoryRepository(
        impl: OfflineFirstOrderHistoryRepository
    ): OrderHistoryRepository
}
