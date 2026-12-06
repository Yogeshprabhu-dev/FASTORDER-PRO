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

        val result = client.createPaymentRequest(MembershipPlan.DAILY.id, "token-123")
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
    fun `production render https url passes validation`() {
        val normalized = BackendUrlValidator.normalizeAndValidateHttpsUrl(
            "https://fastorder-pro-backend.onrender.com/"
        )
        assertEquals("https://fastorder-pro-backend.onrender.com", normalized)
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
            val res = client.createPaymentRequest(MembershipPlan.WEEKLY.id, "token-123")
            assertTrue(res.isFailure)
            assertTrue(res.exceptionOrNull() is BackendNotConfiguredException)
        }
    }

    @Test
    fun `backend unavailable surfaces clean message and keeps membership inactive`() = runTest {
        val client = HttpPaymentBackendClient(baseUrl = "https://api.fastorderpro.in") { _ ->
            throw UnknownHostException("api.fastorderpro.in")
        }
        assertTrue(client.isBackendConfigured())

        val requestResult = client.createPaymentRequest(MembershipPlan.DAILY.id, "token-123")
        assertTrue(requestResult.isFailure)
        assertTrue(requestResult.exceptionOrNull() is BackendUnavailableException)
        assertEquals(
            BackendUrlValidator.PAYMENT_SERVICE_UNAVAILABLE_MESSAGE,
            requestResult.exceptionOrNull()?.message
        )

        val vm = createViewModel(
            isBackendConfigured = true,
            createRequestResult = requestResult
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
        assertNull(state.activeRequest)
        uiJob.cancel()
    }

    @Test
    fun `manual upi payment request creation and UTR submission transitions to pending verification without activating membership`() = runTest {
        val recordedPaths = mutableListOf<String>()
        val createdJson = """{"paymentRequest":{"paymentRequestId":"pr_abc123","captainUid":"cap-1","captainId":"cap-1","planId":"monthly","planName":"Monthly","amountInr":299,"amountPaise":29900,"paymentProvider":"MANUAL_UPI","status":"AWAITING_PAYMENT","createdAtMillis":1700000000000}}"""
        val submittedJson = """{"paymentRequest":{"paymentRequestId":"pr_abc123","captainUid":"cap-1","captainId":"cap-1","planId":"monthly","planName":"Monthly","amountInr":299,"amountPaise":29900,"paymentProvider":"MANUAL_UPI","utrReference":"412345678901","status":"SUBMITTED","createdAtMillis":1700000000000,"submittedAtMillis":1700000005000}}"""
        val configJson = """{"activePaymentProvider":"MANUAL_UPI","razorpayEnabled":false,"upiId":"fastorder@icici","upiConfigured":true,"upiPayeeName":"FASTORDER PRO","paymentInstructions":"Pay exact amount","storageConfigured":false,"supportWhatsappNumber":"919999999999","plans":[{"id":"daily"},{"id":"weekly"},{"id":"monthly"}]}"""
        val listJson = """{"requests":[]}"""

        val client = HttpPaymentBackendClient(baseUrl = "https://api.fastorderpro.in") { url ->
            recordedPaths.add(url.path)
            when (url.path) {
                "/api/payments/config" -> FakeHttpURLConnection(url, 200, configJson)
                "/api/payments/requests" -> if (recordedPaths.count { it == "/api/payments/requests" } == 1) {
                    FakeHttpURLConnection(url, 200, listJson)
                } else {
                    FakeHttpURLConnection(url, 201, createdJson)
                }
                "/api/payments/requests/pr_abc123/submit" -> FakeHttpURLConnection(url, 200, submittedJson)
                else -> FakeHttpURLConnection(url, 404, """{"error":"not found"}""")
            }
        }

        val configRes = client.getPaymentConfig("token-123")
        assertTrue(configRes.isSuccess)
        assertEquals("MANUAL_UPI", configRes.getOrThrow().activePaymentProvider)
        assertFalse(configRes.getOrThrow().razorpayEnabled)
        assertEquals("fastorder@icici", configRes.getOrThrow().upiId)

        assertTrue(client.listPaymentRequests("token-123").isSuccess)

        val createdRes = client.createPaymentRequest(MembershipPlan.MONTHLY.id, "token-123")
        assertTrue(createdRes.isSuccess)
        assertEquals(PaymentRequestStatus.AWAITING_PAYMENT, createdRes.getOrThrow().status)
        assertEquals(299, createdRes.getOrThrow().amountInr)

        val submittedRes = client.submitPaymentDetails("pr_abc123", "412345678901", null, "token-123")
        assertTrue(submittedRes.isSuccess)
        assertEquals(PaymentRequestStatus.SUBMITTED, submittedRes.getOrThrow().status)
        assertTrue(submittedRes.getOrThrow().status.isPendingVerification())

        val vm = createViewModel(
            isBackendConfigured = true,
            configResult = configRes,
            createRequestResult = createdRes,
            submitResult = submittedRes
        )
        val uiJob = backgroundScope.launch { vm.uiState.collect {} }
        vm.startManualPurchase(MembershipPlan.MONTHLY)
        advanceUntilIdle()
        assertEquals(PaymentRequestStatus.AWAITING_PAYMENT, vm.uiState.value.activeRequest?.status)

        vm.onUtrChanged("412345678901")
        vm.submitUpiPayment()
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(PaymentRequestStatus.SUBMITTED, state.activeRequest?.status)
        assertEquals(MembershipStatus.NONE, state.effectiveStatus)
        assertTrue(state.statusMessage?.contains("PAYMENT_PENDING_VERIFICATION") == true)
        uiJob.cancel()
    }

    @Test
    fun `whatsapp payment verification message contains all required fields`() {
        val msg = WhatsAppPaymentMessageFormatter.formatVerificationMessage(
            captainId = "cap-1",
            paymentRequestId = "pr_abc123",
            planName = "Monthly",
            amountInr = 299,
            utrReference = "412345678901",
            submittedAtMillis = 1_700_000_000_000L
        )
        assertTrue(msg.contains("FASTORDER PRO PAYMENT VERIFICATION"))
        assertTrue(msg.contains("Captain ID: cap-1"))
        assertTrue(msg.contains("Payment Request ID: pr_abc123"))
        assertTrue(msg.contains("Selected Plan: Monthly"))
        assertTrue(msg.contains("Amount: ₹299"))
        assertTrue(msg.contains("UPI Transaction Reference: 412345678901"))
        assertTrue(msg.contains("Submission Date:"))
    }

    @Test
    fun `configuration succeeds and history succeeds keeps buttons enabled and loads requests`() = runTest {
        val sampleReq = PaymentRequestItem(
            paymentRequestId = "pr_hist_1",
            captainId = "cap-1",
            planId = "daily",
            planName = "Daily",
            amountInr = 19,
            amountPaise = 1900,
            paymentProvider = "MANUAL_UPI",
            utrReference = "123456789012",
            screenshotStoragePath = null,
            status = PaymentRequestStatus.SUBMITTED,
            createdAtMillis = 1_700_000_000_000L
        )
        val vm = createViewModel(
            isBackendConfigured = true,
            configResult = Result.success(UpiPaymentConfig(upiId = "fastorder@icici", upiConfigured = true)),
            listRequestsResult = Result.success(listOf(sampleReq))
        )
        val uiJob = backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.isBackendAvailable)
        assertNull(state.backendUnavailableMessage)
        assertNull(state.requestsErrorMessage)
        assertEquals(1, state.paymentRequests.size)
        uiJob.cancel()
    }

    @Test
    fun `configuration succeeds and history fails keeps plan buttons enabled and shows history error`() = runTest {
        val vm = createViewModel(
            isBackendConfigured = true,
            configResult = Result.success(UpiPaymentConfig(upiId = "fastorder@icici", upiConfigured = true)),
            listRequestsResult = Result.failure(IllegalStateException("PAYMENT_REQUESTS_FETCH_FAILED"))
        )
        val uiJob = backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val state = vm.uiState.value
        assertTrue(state.isBackendAvailable)
        assertNull(state.backendUnavailableMessage)
        assertEquals("PAYMENT_REQUESTS_FETCH_FAILED", state.requestsErrorMessage)
        uiJob.cancel()
    }

    @Test
    fun `configuration fails disables plan purchase buttons`() = runTest {
        val vm = createViewModel(
            isBackendConfigured = true,
            configResult = Result.failure(BackendUnavailableException()),
            listRequestsResult = Result.success(emptyList())
        )
        val uiJob = backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isBackendAvailable)
        assertEquals(
            BackendUrlValidator.PAYMENT_SERVICE_UNAVAILABLE_MESSAGE,
            state.backendUnavailableMessage
        )
        uiJob.cancel()
    }

    @Test
    fun `upi not configured disables plan purchase buttons`() = runTest {
        val vm = createViewModel(
            isBackendConfigured = true,
            configResult = Result.success(UpiPaymentConfig(upiId = "", upiConfigured = false)),
            listRequestsResult = Result.success(emptyList())
        )
        val uiJob = backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isBackendAvailable)
        assertEquals(
            "Manual UPI is not configured on the payment service yet. Please try again later.",
            state.backendUnavailableMessage
        )
        uiJob.cancel()
    }

    private fun createViewModel(
        isBackendConfigured: Boolean,
        configResult: Result<UpiPaymentConfig> = Result.success(UpiPaymentConfig(upiId = "fastorder@icici", upiConfigured = true)),
        listRequestsResult: Result<List<PaymentRequestItem>> = Result.success(emptyList()),
        createRequestResult: Result<PaymentRequestItem> = Result.failure(BackendNotConfiguredException()),
        submitResult: Result<PaymentRequestItem> = Result.failure(BackendNotConfiguredException())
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
            override suspend fun getPaymentConfig(): Result<UpiPaymentConfig> = configResult
            override suspend fun listPaymentRequests(): Result<List<PaymentRequestItem>> = listRequestsResult
            override suspend fun createPaymentRequest(plan: MembershipPlan): Result<PaymentRequestItem> = createRequestResult
            override suspend fun uploadScreenshot(
                paymentRequestId: String,
                mimeType: String,
                bytes: ByteArray
            ): Result<PaymentRequestItem> = Result.failure(IllegalStateException("Not configured"))
            override suspend fun submitPaymentDetails(
                paymentRequestId: String,
                utrReference: String,
                screenshotStoragePath: String?
            ): Result<PaymentRequestItem> = submitResult
        }
        return MembershipViewModel(
            sessionProvider = sessionProvider,
            profileRepository = profileRepo,
            membershipRepository = membershipRepo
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
