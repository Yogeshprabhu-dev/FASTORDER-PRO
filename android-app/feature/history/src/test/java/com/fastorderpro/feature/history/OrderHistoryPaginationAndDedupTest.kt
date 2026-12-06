package com.fastorderpro.feature.history

import com.fastorderpro.core.common.AcceptanceState
import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.core.database.local.DashboardMetricsTuple
import com.fastorderpro.core.database.local.ManualEarningsEntity
import com.fastorderpro.core.database.local.OrderHistoryDao
import com.fastorderpro.core.database.local.OrderHistoryEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderHistoryPaginationAndDedupTest {

    private class InMemoryOrderHistoryDao : OrderHistoryDao {
        private val orders = MutableStateFlow<List<OrderHistoryEntity>>(emptyList())
        private val manuals = MutableStateFlow<List<ManualEarningsEntity>>(emptyList())

        override suspend fun insertOrderIfNew(entity: OrderHistoryEntity): Long {
            if (orders.value.any { it.dedupKey == entity.dedupKey }) return -1L
            orders.value = orders.value + entity
            return 1L
        }

        override suspend fun insertManualEarning(entity: ManualEarningsEntity) {
            manuals.value = manuals.value + entity
        }

        override suspend fun queryPagedOrders(
            captainId: String,
            platformId: String?,
            acceptanceState: String?,
            fromMillis: Long?,
            toMillis: Long?,
            searchQuery: String?,
            limit: Int,
            offset: Int
        ): List<OrderHistoryEntity> {
            return orders.value
                .filter { it.captainId == captainId }
                .filter { platformId == null || it.platformId == platformId }
                .filter { acceptanceState == null || it.acceptanceState == acceptanceState }
                .filter { fromMillis == null || it.timestampMillis >= fromMillis }
                .filter { toMillis == null || it.timestampMillis <= toMillis }
                .filter {
                    searchQuery == null ||
                        it.pickupLocation?.contains(searchQuery, ignoreCase = true) == true ||
                        it.destination?.contains(searchQuery, ignoreCase = true) == true ||
                        it.orderIdentifier?.contains(searchQuery, ignoreCase = true) == true
                }
                .sortedByDescending { it.timestampMillis }
                .drop(offset)
                .take(limit)
        }

        override fun observeAllOrders(captainId: String): Flow<List<OrderHistoryEntity>> =
            orders.map { list -> list.filter { it.captainId == captainId } }

        override fun observeManualEarnings(captainId: String): Flow<List<ManualEarningsEntity>> =
            manuals.map { list -> list.filter { it.captainId == captainId } }

        override fun observeDashboardMetrics(captainId: String): Flow<DashboardMetricsTuple> =
            orders.map { list ->
                val mine = list.filter { it.captainId == captainId }
                DashboardMetricsTuple(
                    detectedCount = mine.size,
                    matchedCount = mine.count { it.filterDecision == "ELIGIBLE" },
                    acceptedConfirmedCount = mine.count { it.acceptanceState == AcceptanceState.ACCEPTED_CONFIRMED.name },
                    failedCount = mine.count { it.acceptanceState == AcceptanceState.ACTION_FAILED.name }
                )
            }

        override suspend fun getUnsyncedOrders(captainId: String): List<OrderHistoryEntity> =
            orders.value.filter { it.captainId == captainId && !it.syncedToFirestore }

        override suspend fun markOrderSynced(id: String) {
            orders.value = orders.value.map { if (it.id == id) it.copy(syncedToFirestore = true) else it }
        }
    }

    @Test
    fun `prevents duplicate records and supports pagination and state filtering`() = runTest {
        val dao = InMemoryOrderHistoryDao()
        val states = listOf(
            AcceptanceState.DETECTED,
            AcceptanceState.ELIGIBLE,
            AcceptanceState.ACTION_REQUESTED,
            AcceptanceState.ACCEPTED_CONFIRMED,
            AcceptanceState.REJECTED_CONFIRMED,
            AcceptanceState.IGNORED,
            AcceptanceState.ACTION_FAILED,
            AcceptanceState.UNKNOWN
        )

        states.forEachIndexed { idx, st ->
            val entity = OrderHistoryEntity(
                id = "id-$idx",
                dedupKey = "dedup-$idx",
                captainId = "cap-1",
                platformId = if (idx % 2 == 0) DriverPlatform.RAPIDO.id else DriverPlatform.UBER.id,
                timestampMillis = 10_000L + idx,
                fareInr = 120.0 + idx,
                pickupLocation = "Zone $idx",
                destination = "Dest $idx",
                pickupDistanceKm = 1.0,
                tripDistanceKm = 5.0,
                orderIdentifier = "ORD-$idx",
                filterDecision = "ELIGIBLE",
                decisionReason = "OK",
                actionAttempted = st == AcceptanceState.ACTION_REQUESTED,
                acceptanceState = st.name
            )
            assertTrue(dao.insertOrderIfNew(entity) > 0)
        }

        // Duplicate dedupKey must be ignored
        val duplicate = OrderHistoryEntity(
            id = "id-dup",
            dedupKey = "dedup-0",
            captainId = "cap-1",
            platformId = DriverPlatform.RAPIDO.id,
            timestampMillis = 99_999L,
            fareInr = 120.0,
            pickupLocation = "Zone 0",
            destination = "Dest 0",
            pickupDistanceKm = 1.0,
            tripDistanceKm = 5.0,
            orderIdentifier = "ORD-0",
            filterDecision = "ELIGIBLE",
            decisionReason = "OK",
            actionAttempted = false,
            acceptanceState = AcceptanceState.DETECTED.name
        )
        assertFalse(dao.insertOrderIfNew(duplicate) > 0)

        // Pagination check
        val page1 = dao.queryPagedOrders("cap-1", null, null, null, null, null, limit = 3, offset = 0)
        val page2 = dao.queryPagedOrders("cap-1", null, null, null, null, null, limit = 3, offset = 3)
        assertEquals(3, page1.size)
        assertEquals(3, page2.size)

        // Captain isolation check
        val otherCaptain = dao.queryPagedOrders("cap-2", null, null, null, null, null, limit = 20, offset = 0)
        assertEquals(0, otherCaptain.size)

        // Filter by ACCEPTED_CONFIRMED
        val confirmed = dao.queryPagedOrders(
            "cap-1", null, AcceptanceState.ACCEPTED_CONFIRMED.name, null, null, null, 20, 0
        )
        assertEquals(1, confirmed.size)
    }
}
