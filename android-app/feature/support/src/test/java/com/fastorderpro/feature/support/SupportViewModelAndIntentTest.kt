package com.fastorderpro.feature.support

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SupportViewModelAndIntentTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `whatsapp url includes digits, captain id, and category`() {
        val url = SupportIntentHelper.buildWhatsAppUrl(
            whatsappNumber = "+91 98765-43210",
            captainId = "cap-99",
            category = SupportCategory.MEMBERSHIP_PAYMENT,
            defaultMessage = "Hi Support"
        )
        assertNotNull(url)
        assertTrue(url!!.startsWith("https://wa.me/919876543210?text="))
        assertTrue(url.contains("cap-99"))
        assertNull(SupportIntentHelper.buildWhatsAppUrl("123", "cap-99", SupportCategory.OTHER, "Hi"))
    }

    @Test
    fun `failed ticket submission preserves clientRequestId for idempotent retry`() = runTest {
        var shouldFail = true
        val capturedRequestIds = mutableListOf<String>()

        val authProvider = object : SupportAuthProvider {
            override suspend fun currentSession() = Result.success(SupportAuthSession("cap-1", "tok"))
        }
        val backend = object : SupportBackendClient {
            override suspend fun getSupportConfig(idToken: String) = Result.success(SupportConfig())
            override suspend fun listPublishedFaqs(idToken: String) = Result.success(emptyList<FaqEntry>())
            override suspend fun listMyTickets(idToken: String, limit: Int, offset: Int) =
                Result.success(emptyList<SupportTicket>())

            override suspend fun createTicket(idToken: String, draft: TicketDraft): Result<SupportTicket> {
                capturedRequestIds.add(draft.clientRequestId)
                return if (shouldFail) {
                    Result.failure(IllegalStateException("Network timeout"))
                } else {
                    Result.success(
                        SupportTicket(
                            id = "tkt-1",
                            captainId = "cap-1",
                            category = draft.category.label,
                            subject = draft.subject,
                            description = draft.description,
                            orderReference = draft.orderReference,
                            status = SupportTicketStatus.OPEN,
                            createdAtMillis = 1000L,
                            updatedAtMillis = 1000L
                        )
                    )
                }
            }

            override suspend fun getTicketDetail(idToken: String, ticketId: String) =
                Result.failure<Pair<SupportTicket, List<SupportMessage>>>(IllegalStateException("unused"))

            override suspend fun replyToTicket(idToken: String, ticketId: String, message: String) =
                Result.success(Unit)

            override suspend fun closeTicket(idToken: String, ticketId: String) = Result.success(Unit)
        }

        val vm = SupportViewModel(authProvider, backend)
        vm.updateDraft { it.copy(subject = "App issue", description = "Cannot detect order") }
        vm.submitTicket()

        assertTrue(vm.uiState.value.submissionState is TicketSubmissionState.FailedUnsent)

        shouldFail = false
        vm.retryFailedSubmission()

        assertTrue(vm.uiState.value.submissionState is TicketSubmissionState.Submitted)
        assertEquals(2, capturedRequestIds.size)
        assertEquals(capturedRequestIds[0], capturedRequestIds[1])
    }
}
