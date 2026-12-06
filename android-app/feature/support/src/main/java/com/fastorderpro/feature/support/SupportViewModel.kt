package com.fastorderpro.feature.support

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

enum class SupportTab(val label: String) {
    CONTACT_AND_NEW("Support"),
    MY_TICKETS("My Tickets"),
    FAQS("FAQs")
}

data class SupportUiState(
    val activeTab: SupportTab = SupportTab.CONTACT_AND_NEW,
    val captainId: String = "",
    val supportConfig: SupportConfig = SupportConfig(),
    val selectedWhatsAppCategory: SupportCategory = SupportCategory.TECHNICAL_PROBLEM,
    val draft: TicketDraft = TicketDraft(clientRequestId = UUID.randomUUID().toString()),
    val submissionState: TicketSubmissionState = TicketSubmissionState.Idle,
    val tickets: List<SupportTicket> = emptyList(),
    val selectedTicket: SupportTicket? = null,
    val selectedTicketMessages: List<SupportMessage> = emptyList(),
    val faqs: List<FaqEntry> = emptyList(),
    val faqSearchQuery: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null
) {
    val filteredFaqs: List<FaqEntry>
        get() {
            val q = faqSearchQuery.trim()
            if (q.isEmpty()) return faqs
            return faqs.filter {
                it.question.contains(q, ignoreCase = true) ||
                    it.answer.contains(q, ignoreCase = true) ||
                    it.category.contains(q, ignoreCase = true)
            }
        }
}

@HiltViewModel
class SupportViewModel @Inject constructor(
    private val authProvider: SupportAuthProvider,
    private val backendClient: SupportBackendClient
) : ViewModel() {

    private val _uiState = MutableStateFlow(SupportUiState())
    val uiState: StateFlow<SupportUiState> = _uiState.asStateFlow()

    fun loadInitial() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val session = authProvider.currentSession().getOrElse { err ->
                _uiState.update { it.copy(isLoading = false, errorMessage = err.message) }
                return@launch
            }
            _uiState.update { it.copy(captainId = session.uid) }

            backendClient.getSupportConfig(session.idToken).onSuccess { cfg ->
                _uiState.update { it.copy(supportConfig = cfg) }
            }
            backendClient.listMyTickets(session.idToken).onSuccess { list ->
                _uiState.update { it.copy(tickets = list) }
            }
            backendClient.listPublishedFaqs(session.idToken).onSuccess { list ->
                _uiState.update { it.copy(faqs = list) }
            }
            _uiState.update { it.copy(isLoading = false) }
        }
    }

    fun selectTab(tab: SupportTab) = _uiState.update { it.copy(activeTab = tab, errorMessage = null) }
    fun selectWhatsAppCategory(cat: SupportCategory) = _uiState.update { it.copy(selectedWhatsAppCategory = cat) }
    fun onFaqSearchChange(query: String) = _uiState.update { it.copy(faqSearchQuery = query) }

    fun updateDraft(transform: (TicketDraft) -> TicketDraft) {
        _uiState.update { it.copy(draft = transform(it.draft), errorMessage = null) }
    }

    fun submitTicket() {
        val currentDraft = _uiState.value.draft
        val draftWithReqId = if (currentDraft.clientRequestId.isBlank()) {
            currentDraft.copy(clientRequestId = UUID.randomUUID().toString())
        } else {
            currentDraft
        }

        if (draftWithReqId.subject.trim().length < 3) {
            _uiState.update { it.copy(errorMessage = "Subject must be at least 3 characters.") }
            return
        }
        if (draftWithReqId.description.trim().length < 5) {
            _uiState.update { it.copy(errorMessage = "Description must be at least 5 characters.") }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    draft = draftWithReqId,
                    submissionState = TicketSubmissionState.Submitting,
                    errorMessage = null
                )
            }
            val session = authProvider.currentSession().getOrElse { err ->
                _uiState.update {
                    it.copy(
                        submissionState = TicketSubmissionState.FailedUnsent(
                            err.message ?: "Authentication expired.",
                            draftWithReqId
                        )
                    )
                }
                return@launch
            }
            backendClient.createTicket(session.idToken, draftWithReqId).fold(
                onSuccess = { created ->
                    _uiState.update {
                        it.copy(
                            submissionState = TicketSubmissionState.Submitted(created.id),
                            draft = TicketDraft(clientRequestId = UUID.randomUUID().toString()),
                            tickets = listOf(created) + it.tickets.filterNot { t -> t.id == created.id }
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            submissionState = TicketSubmissionState.FailedUnsent(
                                err.message ?: "Network error; ticket not submitted.",
                                draftWithReqId
                            )
                        )
                    }
                }
            )
        }
    }

    fun retryFailedSubmission() {
        val failed = _uiState.value.submissionState as? TicketSubmissionState.FailedUnsent ?: return
        _uiState.update { it.copy(draft = failed.draft) }
        submitTicket()
    }

    fun openTicket(ticketId: String) {
        viewModelScope.launch {
            val session = authProvider.currentSession().getOrElse { err ->
                _uiState.update { it.copy(errorMessage = err.message) }
                return@launch
            }
            backendClient.getTicketDetail(session.idToken, ticketId).fold(
                onSuccess = { (ticket, messages) ->
                    _uiState.update {
                        it.copy(selectedTicket = ticket, selectedTicketMessages = messages)
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message) }
                }
            )
        }
    }

    fun closeDetail() = _uiState.update { it.copy(selectedTicket = null, selectedTicketMessages = emptyList()) }

    fun replyToSelectedTicket(message: String) {
        val ticket = _uiState.value.selectedTicket ?: return
        if (message.isBlank()) return
        viewModelScope.launch {
            val session = authProvider.currentSession().getOrElse { return@launch }
            backendClient.replyToTicket(session.idToken, ticket.id, message).onSuccess {
                openTicket(ticket.id)
            }
        }
    }

    fun closeSelectedTicket() {
        val ticket = _uiState.value.selectedTicket ?: return
        viewModelScope.launch {
            val session = authProvider.currentSession().getOrElse { return@launch }
            backendClient.closeTicket(session.idToken, ticket.id).onSuccess {
                openTicket(ticket.id)
                loadInitial()
            }
        }
    }
}
