package com.fastorderpro.feature.membership

import com.fastorderpro.core.common.BackendUrlValidator
import com.fastorderpro.core.common.MembershipStatus
import com.fastorderpro.core.database.model.AccountStatus
import com.fastorderpro.core.database.model.CaptainProfile
import com.fastorderpro.core.database.repository.CaptainProfileRepository
import com.fastorderpro.core.database.repository.ProfileLoadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException

@OptIn(ExperimentalCoroutinesApi::class)
class PaymentBackendConfigurationTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `missing backend url is rejected and displays not configured message`() = runTest {
        val client = HttpPaymentBackendClient(baseUrl = "") { _ ->
            error("Network should not be called when backend URL is missing")
        }
        assertFalse(client.isBackendConfigured())

        val result = client.createOrder(MembershipPlan.DAILY.id, "token-123")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is BackendNotConfiguredException)
        assertEquals(
            BackendUrlValidator.PAYMENT_SERVICE_NOT_CONFIGURED_MESSAGE,
            result.exceptionOrNull()?.message
        )

        val vm = createViewModel(isBackendConfigured = client.isBackendConfigured())
        val state = vm.uiState.first { !it.isBackendConfigured }
        assertFalse(state.isBackendConfigured)
        assertFalse(state.isBackendAvailable)
        assertEquals(
            BackendUrlValidator.PAYMENT_SERVICE_NOT_CONFIGURED_MESSAGE,
            state.backendUnavailableMessage
        )
    }

    @Test
    fun `invalid and placeholder backend urls are rejected without network calls`() = runTest {
        val invalidUrls = listOf(
            "   ",
            "http://api.fastorderpro.com",
            "https://api.fastorderpro.example.com",
            "https://localhost",
            "not-a-url",
            "https://user:pass@api.fastorderpro.com"
        )
        invalidUrls.forEach { invalidUrl ->
            assertNull("Expected null for $invalidUrl", BackendUrlValidator.normalizeAndValidateHttpsUrl(invalidUrl))
            val client = HttpPaymentBackendClient(baseUrl = invalidUrl) { _ ->
                error("Network should not be called for invalid URL: $invalidUrl")
            }
            assertFalse("Expected unconfigured for $invalidUrl", client.isBackendConfigured())
            val res = client.createOrder(MembershipPlan.WEEKLY.id, "token-123")
            assertTrue(res.isFailure)
            assertTrue(res.exceptionOrNull() is BackendNotConfiguredException)
        }
    }

    @Test
    fun `backend unavailable surfaces clean message and disables purchase without simulating success`() = runTest {
        val client = HttpPaymentBackendClient(baseUrl = "https://api.fastorderpro.in") { _ ->
            throw UnknownHostException("api.fastorderpro.in")
        }
        assertTrue(client.isBackendConfigured())

        val orderResult = client.createOrder(MembershipPlan.DAILY.id, "token-123")
        assertTrue(orderResult.isFailure)
        assertTrue(orderResult.exceptionOrNull() is BackendUnavailableException)
        assertEquals(
            BackendUrlValidator.PAYMENT_SERVICE_UNAVAILABLE_MESSAGE,
            orderResult.exceptionOrNull()?.message
        )

        val checkoutBus = RazorpayCheckoutBus()
        val launched = mutableListOf<RazorpayLaunchRequest>()
        val collectJob = backgroundScope.launch {
            checkoutBus.launchRequests.collect { launched.add(it) }
        }

        val vm = createViewModel(
            isBackendConfigured = true,
            createOrderResult = orderResult,
            checkoutBus = checkoutBus
        )
        val uiJob = backgroundScope.launch { vm.uiState.collect {} }
        vm.startManualPurchase(MembershipPlan.DAILY)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.isBackendConfigured)
        assertFalse(state.isBackendAvailable)
        assertEquals(
            BackendUrlValidator.PAYMENT_SERVICE_UNAVAILABLE_MESSAGE,
            state.backendUnavailableMessage
        )
        assertEquals(MembershipStatus.NONE, state.effectiveStatus)
        assertTrue(launched.isEmpty())
        uiJob.cancel()
        collectJob.cancel()
    }

    @Test
    fun `successful backend connectivity creates order launches checkout and verifies server-side`() = runTest {
        val recordedPaths = mutableListOf<String>()
        val client = HttpPaymentBackendClient(baseUrl = "https://api.fastorderpro.in") { url ->
            recordedPaths.add(url.path)
            when (url.path) {
                "/api/payments/create-order" -> FakeHttpURLConnection(
                    url = url,
                    statusCode = 200,
                    responseBody = """{"orderId":"order_real_123","amountPaise":1900,"currency":"INR","keyId":"rzp_test_key"}"""
                )
                "/api/payments/verify" -> FakeHttpURLConnection(
                    url = url,
                    statusCode = 200,
                    responseBody = """{"status":"verified"}"""
                )
                else -> FakeHttpURLConnection(url = url, statusCode = 404, responseBody = """{"error":"not found"}""")
            }
        }
        assertTrue(client.isBackendConfigured())

        val orderResult = client.createOrder(MembershipPlan.DAILY.id, "token-123")
        assertTrue(orderResult.isSuccess)
        val created = orderResult.getOrThrow()
        assertEquals("order_real_123", created.orderId)
        assertEquals(1900, created.amountPaise)
        assertEquals("INR", created.currency)
        assertEquals("rzp_test_key", created.keyId)

        val verifyResult = client.verifyPayment(
            orderId = created.orderId,
            paymentId = "pay_real_456",
            signature = "sig_real_789",
            planId = MembershipPlan.DAILY.id,
            idToken = "token-123"
        )
        assertTrue(verifyResult.isSuccess)
        assertEquals(listOf("/api/payments/create-order", "/api/payments/verify"), recordedPaths)

        val checkoutBus = RazorpayCheckoutBus()
        val launched = mutableListOf<RazorpayLaunchRequest>()
        val collectJob = backgroundScope.launch {
            checkoutBus.launchRequests.collect { launched.add(it) }
        }

        val vm = createViewModel(
            isBackendConfigured = true,
            createOrderResult = orderResult,
            verifyPaymentResult = verifyResult,
            checkoutBus = checkoutBus
        )
        val uiJob = backgroundScope.launch { vm.uiState.collect {} }
        vm.startManualPurchase(MembershipPlan.DAILY)
        advanceUntilIdle()

        assertEquals(1, launched.size)
        assertEquals("order_real_123", launched.first().orderId)

        checkoutBus.onPaymentSuccess("order_real_123", "pay_real_456", "sig_real_789")
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.isBackendAvailable)
        assertEquals("Membership verified and activated (Daily).", state.statusMessage)
        uiJob.cancel()
        collectJob.cancel()
    }

    private fun createViewModel(
        isBackendConfigured: Boolean,
        createOrderResult: Result<CreatedOrderResponse> = Result.failure(BackendNotConfiguredException()),
        verifyPaymentResult: Result<Unit> = Result.success(Unit),
        checkoutBus: RazorpayCheckoutBus = RazorpayCheckoutBus()
    ): MembershipViewModel {
        val sessionProvider = object : MembershipSessionProvider {
            override fun currentSession(): MembershipSession = MembershipSession("cap-1", "cap@example.com")
        }
        val profileRepo = object : CaptainProfileRepository {
            private val profile = CaptainProfile(
                uid = "cap-1",
                accountStatus = AccountStatus.ACTIVE,
                membershipStatus = MembershipStatus.NONE
            )
            override fun observeProfile(uid: String): Flow<CaptainProfile?> = flowOf(profile)
            override fun observeProfileState(uid: String): Flow<ProfileLoadState> =
                flowOf(ProfileLoadState.Loaded(profile))
            override suspend fun getProfile(uid: String): Result<CaptainProfile?> = Result.success(profile)
            override suspend fun createInitialProfile(
                uid: String,
                email: String,
                displayName: String,
                phone: String,
                city: String
            ): Result<Unit> = Result.success(Unit)
            override suspend fun updateEditableProfile(
                uid: String,
                displayName: String,
                phone: String,
                city: String
            ): Result<Unit> = Result.success(Unit)
            override suspend fun requestAccountDeletion(uid: String): Result<Unit> = Result.success(Unit)
        }
        val membershipRepo = object : MembershipRepository {
            override fun isBackendConfigured(): Boolean = isBackendConfigured
            override fun observePaymentHistory(): Flow<List<PaymentHistoryItem>> = MutableStateFlow(emptyList())
            override suspend fun createOrder(plan: MembershipPlan): Result<CreatedOrderResponse> = createOrderResult
            override suspend fun verifyPayment(
                orderId: String,
                paymentId: String,
                signature: String,
                plan: MembershipPlan
            ): Result<Unit> = verifyPaymentResult
        }
        return MembershipViewModel(
            sessionProvider = sessionProvider,
            profileRepository = profileRepo,
            membershipRepository = membershipRepo,
            checkoutBus = checkoutBus
        )
    }

    private class FakeHttpURLConnection(
        url: URL,
        private val statusCode: Int,
        private val responseBody: String
    ) : HttpURLConnection(url) {
        private val requestStream = ByteArrayOutputStream()

        override fun connect() {}
        override fun disconnect() {}
        override fun usingProxy(): Boolean = false
        override fun getResponseCode(): Int = statusCode
        override fun getOutputStream(): OutputStream = requestStream
        override fun getInputStream(): InputStream = ByteArrayInputStream(responseBody.toByteArray(Charsets.UTF_8))
        override fun getErrorStream(): InputStream = ByteArrayInputStream(responseBody.toByteArray(Charsets.UTF_8))
    }
}
