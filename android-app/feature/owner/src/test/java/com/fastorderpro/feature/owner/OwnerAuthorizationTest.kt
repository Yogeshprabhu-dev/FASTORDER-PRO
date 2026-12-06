package com.fastorderpro.feature.owner

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OwnerAuthorizationTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeOwnerAuthProvider(
        private val uid: String,
        private val email: String
    ) : OwnerAuthProvider {
        override suspend fun signInAndFetchToken(email: String, password: String) =
            Result.success(AuthenticatedOwnerUser(uid, email, "token-$uid"))

        override suspend fun currentIdToken(forceRefresh: Boolean) =
            Result.success(AuthenticatedOwnerUser(uid, email, "token-$uid"))

        override suspend fun reauthenticate(password: String) =
            Result.success(AuthenticatedOwnerUser(uid, email, "fresh-token-$uid"))

        override fun signOut() = Unit
    }

    private class FakeOwnerBackendClient : OwnerBackendClient {
        val logs = mutableListOf<AuditLogItem>()
        val captains = mutableListOf(
            OwnerCaptainItem("cap-1", "ravi@example.com", "Ravi", "999", "ACTIVE", "NONE", null, false)
        )
        val payments = listOf(
            OwnerPaymentItem("ord_1", "pay_1", "cap-1", "monthly", 299, "CAPTURED_VERIFIED", false, 1000L)
        )

        private fun isOwnerToken(token: String) = token.contains("owner-1")

        override suspend fun verifyOwner(idToken: String) =
            if (isOwnerToken(idToken)) Result.success(OwnerDashboardStats(totalCaptains = 1, activeCaptains = 1))
            else Result.failure(IllegalStateException("403 OWNER_ACCESS_DENIED"))

        override suspend fun searchCaptains(idToken: String, query: String) =
            if (isOwnerToken(idToken)) Result.success(captains.filter { it.displayName.contains(query, true) || query.isEmpty() })
            else Result.failure(IllegalStateException("403 OWNER_ACCESS_DENIED"))

        override suspend fun setCaptainStatus(idToken: String, captainId: String, status: String, reason: String): Result<Unit> {
            if (!isOwnerToken(idToken)) return Result.failure(IllegalStateException("403"))
            logs.add(AuditLogItem("l1", "owner-1", "CAPTAIN_$status", captainId, reason, 2000L))
            return Result.success(Unit)
        }

        override suspend fun manageMembership(
            idToken: String,
            captainId: String,
            operation: String,
            durationHours: Int,
            planId: String,
            reason: String,
            internalNote: String
        ): Result<Unit> {
            if (!isOwnerToken(idToken)) return Result.failure(IllegalStateException("403"))
            logs.add(AuditLogItem("l2", "owner-1", "MEMBERSHIP_$operation", captainId, reason, 3000L))
            return Result.success(Unit)
        }

        override suspend fun savePlan(idToken: String, planId: String, name: String, priceInr: Int, durationHours: Int, enabled: Boolean, promotional: Boolean, reason: String) =
            Result.success(Unit)

        override suspend fun searchPayments(idToken: String, query: String, status: String) =
            if (isOwnerToken(idToken)) Result.success(payments)
            else Result.failure(IllegalStateException("403"))

        override suspend fun listPaymentRequests(idToken: String, query: String, status: String) =
            if (isOwnerToken(idToken)) Result.success(emptyList<OwnerPaymentRequestItem>())
            else Result.failure(IllegalStateException("403"))

        override suspend fun fetchPaymentScreenshot(idToken: String, paymentRequestId: String) =
            if (isOwnerToken(idToken)) Result.success(byteArrayOf(1, 2, 3))
            else Result.failure(IllegalStateException("403"))

        override suspend fun approvePaymentRequest(idToken: String, paymentRequestId: String, note: String) =
            if (isOwnerToken(idToken)) Result.success(Unit)
            else Result.failure(IllegalStateException("403"))

        override suspend fun rejectPaymentRequest(idToken: String, paymentRequestId: String, reason: String) =
            if (isOwnerToken(idToken)) Result.success(Unit)
            else Result.failure(IllegalStateException("403"))

        override suspend fun listSupportTickets(idToken: String, query: String, status: String, category: String) =
            Result.success(emptyList<OwnerSupportTicket>())
        override suspend fun replySupportTicket(idToken: String, ticketId: String, reply: String, status: String, privateNote: String) = Result.success(Unit)
        override suspend fun listOwnerFaqs(idToken: String) = Result.success(emptyList<OwnerFaqItem>())
        override suspend fun saveOwnerFaq(idToken: String, id: String?, category: String, question: String, answer: String, published: Boolean, orderIndex: Int) = Result.success(Unit)
        override suspend fun deleteOwnerFaq(idToken: String, faqId: String) = Result.success(Unit)
        override suspend fun publishAnnouncement(idToken: String, title: String, body: String) = Result.success(Unit)
        override suspend fun listAuditLogs(idToken: String) = Result.success(logs.toList())
    }

    @Test
    fun `captain is denied owner access and cannot invoke owner operations`() = runTest {
        val backend = FakeOwnerBackendClient()
        val vm = OwnerViewModel(FakeOwnerAuthProvider("cap-1", "ravi@example.com"), backend)

        vm.signInAsOwner("ravi@example.com", "password123")
        assertTrue(vm.uiState.value.session is OwnerSessionState.Denied)

        vm.setCaptainStatus("cap-1", "BLOCKED", "Attempted bypass")
        assertTrue(backend.logs.isEmpty())
    }

    @Test
    fun `authorized owner can search captains, block, grant membership, inspect payments, and view audit logs`() = runTest {
        val backend = FakeOwnerBackendClient()
        val vm = OwnerViewModel(FakeOwnerAuthProvider("owner-1", "owner@fastorderpro.in"), backend)

        vm.signInAsOwner("owner@fastorderpro.in", "secret")
        assertTrue(vm.uiState.value.session is OwnerSessionState.Authorized)

        vm.searchCaptains("Ravi")
        assertEquals(1, vm.uiState.value.captains.size)

        vm.setCaptainStatus("cap-1", "BLOCKED", "Abuse check", "secret")
        vm.manageMembership("cap-1", "GRANT_COMPLIMENTARY", 24, "Goodwill", "note", "secret")

        vm.searchPayments("pay_1", "")
        assertEquals(1, vm.uiState.value.payments.size)

        vm.selectTab(OwnerTab.AUDIT)
        assertEquals(2, vm.uiState.value.auditLogs.size)
    }
}
