package com.fastorderpro.feature.owner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class OwnerTab(val label: String) {
    OVERVIEW("Overview"),
    PAYMENTS("Payments"),
    CAPTAINS("Captains"),
    MEMBERSHIPS("Memberships"),
    SUPPORT("Support"),
    AUDIT("Audit Logs"),
    SETTINGS("Settings")
}

data class OwnerConsoleUiState(
    val session: OwnerSessionState = OwnerSessionState.Locked,
    val activeTab: OwnerTab = OwnerTab.OVERVIEW,
    val stats: OwnerDashboardStats = OwnerDashboardStats(),
    val captains: List<OwnerCaptainItem> = emptyList(),
    val payments: List<OwnerPaymentItem> = emptyList(),
    val paymentRequests: List<OwnerPaymentRequestItem> = emptyList(),
    val previewScreenshotRequestId: String? = null,
    val previewScreenshotBytes: ByteArray? = null,
    val supportTickets: List<OwnerSupportTicket> = emptyList(),
    val faqs: List<OwnerFaqItem> = emptyList(),
    val auditLogs: List<AuditLogItem> = emptyList(),
    val isLoading: Boolean = false,
    val message: String? = null,
    val exportedCsv: String? = null
)

@HiltViewModel
class OwnerViewModel @Inject constructor(
    private val authProvider: OwnerAuthProvider,
    private val backendClient: OwnerBackendClient
) : ViewModel() {

    private val _uiState = MutableStateFlow(OwnerConsoleUiState())
    val uiState: StateFlow<OwnerConsoleUiState> = _uiState.asStateFlow()

    fun verifyExistingSession() {
        viewModelScope.launch {
            _uiState.update { it.copy(session = OwnerSessionState.Verifying, message = null) }
            val user = authProvider.currentIdToken(forceRefresh = true).getOrElse {
                _uiState.update { it.copy(session = OwnerSessionState.Locked) }
                return@launch
            }
            verifyAgainstBackend(user)
        }
    }

    fun signInAsOwner(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            _uiState.update { it.copy(message = "Enter owner email and password.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(session = OwnerSessionState.Verifying, message = null) }
            val user = authProvider.signInAndFetchToken(email, password).getOrElse { err ->
                _uiState.update {
                    it.copy(
                        session = OwnerSessionState.Denied(err.message ?: "Owner sign-in failed."),
                        message = err.message ?: "Owner sign-in failed."
                    )
                }
                return@launch
            }
            verifyAgainstBackend(user)
        }
    }

    private suspend fun verifyAgainstBackend(user: AuthenticatedOwnerUser) {
        backendClient.verifyOwner(user.idToken).fold(
            onSuccess = { stats ->
                _uiState.update {
                    it.copy(
                        session = OwnerSessionState.Authorized(user.uid, user.email),
                        stats = stats,
                        message = null
                    )
                }
                refreshTabData(_uiState.value.activeTab)
            },
            onFailure = { err ->
                _uiState.update {
                    it.copy(
                        session = OwnerSessionState.Denied(
                            err.message ?: "Access denied: not the authorized owner account."
                        )
                    )
                }
            }
        )
    }

    fun selectTab(tab: OwnerTab) {
        _uiState.update { it.copy(activeTab = tab, message = null) }
        refreshTabData(tab)
    }

    fun refreshTabData(tab: OwnerTab = _uiState.value.activeTab) {
        if (_uiState.value.session !is OwnerSessionState.Authorized) return
        viewModelScope.launch {
            val token = authProvider.currentIdToken().getOrNull()?.idToken ?: return@launch
            when (tab) {
                OwnerTab.OVERVIEW -> backendClient.verifyOwner(token).onSuccess { s ->
                    _uiState.update { it.copy(stats = s) }
                }
                OwnerTab.CAPTAINS -> searchCaptains("")
                OwnerTab.PAYMENTS -> {
                    searchPaymentRequests("", "SUBMITTED")
                    searchPayments("", "")
                }
                OwnerTab.MEMBERSHIPS -> searchCaptains("")
                OwnerTab.SUPPORT -> {
                    backendClient.listSupportTickets(token).onSuccess { list ->
                        _uiState.update { it.copy(supportTickets = list) }
                    }
                    backendClient.listOwnerFaqs(token).onSuccess { list ->
                        _uiState.update { it.copy(faqs = list) }
                    }
                }
                OwnerTab.AUDIT -> backendClient.listAuditLogs(token).onSuccess { logs ->
                    _uiState.update { it.copy(auditLogs = logs) }
                }
                OwnerTab.SETTINGS -> backendClient.verifyOwner(token).onSuccess { s ->
                    _uiState.update { it.copy(stats = s) }
                }
            }
        }
    }

    fun searchCaptains(query: String) {
        if (_uiState.value.session !is OwnerSessionState.Authorized) return
        viewModelScope.launch {
            val token = authProvider.currentIdToken().getOrNull()?.idToken ?: return@launch
            backendClient.searchCaptains(token, query).fold(
                onSuccess = { list -> _uiState.update { it.copy(captains = list) } },
                onFailure = { err -> _uiState.update { it.copy(message = err.message) } }
            )
        }
    }

    fun setCaptainStatus(captainId: String, status: String, reason: String, reauthPassword: String? = null) {
        if (_uiState.value.session !is OwnerSessionState.Authorized) return
        viewModelScope.launch {
            val token = obtainSensitiveToken(reauthPassword).getOrElse { err ->
                _uiState.update { it.copy(message = err.message) }
                return@launch
            }
            backendClient.setCaptainStatus(token, captainId, status, reason).fold(
                onSuccess = {
                    _uiState.update { it.copy(message = "Captain $captainId marked $status.") }
                    searchCaptains("")
                    refreshTabData(OwnerTab.OVERVIEW)
                },
                onFailure = { err -> _uiState.update { it.copy(message = err.message) } }
            )
        }
    }

    fun manageMembership(
        captainId: String,
        operation: String,
        durationHours: Int,
        reason: String,
        internalNote: String,
        reauthPassword: String? = null
    ) {
        if (_uiState.value.session !is OwnerSessionState.Authorized) return
        viewModelScope.launch {
            val token = obtainSensitiveToken(reauthPassword).getOrElse { err ->
                _uiState.update { it.copy(message = err.message) }
                return@launch
            }
            backendClient.manageMembership(
                idToken = token,
                captainId = captainId,
                operation = operation,
                durationHours = durationHours,
                planId = if (operation == "GRANT_COMPLIMENTARY") "complimentary" else "owner_managed",
                reason = reason,
                internalNote = internalNote
            ).fold(
                onSuccess = {
                    _uiState.update { it.copy(message = "Membership $operation completed for $captainId.") }
                    searchCaptains("")
                },
                onFailure = { err -> _uiState.update { it.copy(message = err.message) } }
            )
        }
    }

    fun savePlan(
        planId: String,
        name: String,
        priceInr: Int,
        durationHours: Int,
        enabled: Boolean,
        promotional: Boolean,
        reason: String,
        reauthPassword: String? = null
    ) {
        if (_uiState.value.session !is OwnerSessionState.Authorized) return
        viewModelScope.launch {
            val token = obtainSensitiveToken(reauthPassword).getOrElse { err ->
                _uiState.update { it.copy(message = err.message) }
                return@launch
            }
            backendClient.savePlan(token, planId, name, priceInr, durationHours, enabled, promotional, reason).fold(
                onSuccess = { _uiState.update { it.copy(message = "Plan '$name' saved.") } },
                onFailure = { err -> _uiState.update { it.copy(message = err.message) } }
            )
        }
    }

    fun searchPaymentRequests(query: String, status: String) {
        if (_uiState.value.session !is OwnerSessionState.Authorized) return
        viewModelScope.launch {
            val token = authProvider.currentIdToken().getOrNull()?.idToken ?: return@launch
            backendClient.listPaymentRequests(token, query, status).fold(
                onSuccess = { list -> _uiState.update { it.copy(paymentRequests = list) } },
                onFailure = { err -> _uiState.update { it.copy(message = err.message) } }
            )
        }
    }

    fun viewPaymentScreenshot(paymentRequestId: String) {
        if (_uiState.value.session !is OwnerSessionState.Authorized) return
        viewModelScope.launch {
            val token = authProvider.currentIdToken().getOrNull()?.idToken ?: return@launch
            backendClient.fetchPaymentScreenshot(token, paymentRequestId).fold(
                onSuccess = { bytes ->
                    _uiState.update {
                        it.copy(
                            previewScreenshotRequestId = paymentRequestId,
                            previewScreenshotBytes = bytes
                        )
                    }
                },
                onFailure = { err -> _uiState.update { it.copy(message = err.message ?: "Failed to load screenshot.") } }
            )
        }
    }

    fun dismissScreenshotPreview() {
        _uiState.update { it.copy(previewScreenshotRequestId = null, previewScreenshotBytes = null) }
    }

    fun approvePaymentRequest(paymentRequestId: String, note: String = "") {
        if (_uiState.value.session !is OwnerSessionState.Authorized) return
        viewModelScope.launch {
            val token = authProvider.currentIdToken(forceRefresh = true).getOrNull()?.idToken ?: return@launch
            backendClient.approvePaymentRequest(token, paymentRequestId, note).fold(
                onSuccess = {
                    _uiState.update { it.copy(message = "Payment $paymentRequestId approved and membership activated.") }
                    searchPaymentRequests("", "")
                    searchPayments("", "")
                },
                onFailure = { err -> _uiState.update { it.copy(message = err.message) } }
            )
        }
    }

    fun rejectPaymentRequest(paymentRequestId: String, reason: String) {
        if (_uiState.value.session !is OwnerSessionState.Authorized) return
        if (reason.isBlank()) {
            _uiState.update { it.copy(message = "Rejection reason is required.") }
            return
        }
        viewModelScope.launch {
            val token = authProvider.currentIdToken(forceRefresh = true).getOrNull()?.idToken ?: return@launch
            backendClient.rejectPaymentRequest(token, paymentRequestId, reason).fold(
                onSuccess = {
                    _uiState.update { it.copy(message = "Payment $paymentRequestId rejected.") }
                    searchPaymentRequests("", "")
                },
                onFailure = { err -> _uiState.update { it.copy(message = err.message) } }
            )
        }
    }

    fun searchPayments(query: String, status: String) {
        if (_uiState.value.session !is OwnerSessionState.Authorized) return
        viewModelScope.launch {
            val token = authProvider.currentIdToken().getOrNull()?.idToken ?: return@launch
            backendClient.searchPayments(token, query, status).fold(
                onSuccess = { list -> _uiState.update { it.copy(payments = list) } },
                onFailure = { err -> _uiState.update { it.copy(message = err.message) } }
            )
        }
    }

    fun exportPaymentsCsv() {
        val header = "orderId,paymentId,captainId,planId,amountInr,status,complimentary,createdAtMillis"
        val rows = _uiState.value.payments.joinToString("\n") { p ->
            "${p.orderId},${p.paymentId.orEmpty()},${p.captainId},${p.planId},${p.amountInr},${p.status},${p.complimentary},${p.createdAtMillis}"
        }
        _uiState.update { it.copy(exportedCsv = "$header\n$rows") }
    }

    fun searchSupportTickets(query: String, status: String, category: String) {
        if (_uiState.value.session !is OwnerSessionState.Authorized) return
        viewModelScope.launch {
            val token = authProvider.currentIdToken().getOrNull()?.idToken ?: return@launch
            backendClient.listSupportTickets(token, query, status, category).onSuccess { list ->
                _uiState.update { it.copy(supportTickets = list) }
            }
        }
    }

    fun saveFaq(id: String?, category: String, question: String, answer: String, published: Boolean, orderIndex: Int) {
        if (_uiState.value.session !is OwnerSessionState.Authorized) return
        viewModelScope.launch {
            val token = authProvider.currentIdToken().getOrNull()?.idToken ?: return@launch
            backendClient.saveOwnerFaq(token, id, category, question, answer, published, orderIndex).fold(
                onSuccess = {
                    _uiState.update { it.copy(message = "FAQ saved.") }
                    refreshTabData(OwnerTab.SUPPORT)
                },
                onFailure = { err -> _uiState.update { it.copy(message = err.message) } }
            )
        }
    }

    fun deleteFaq(faqId: String) {
        if (_uiState.value.session !is OwnerSessionState.Authorized) return
        viewModelScope.launch {
            val token = authProvider.currentIdToken().getOrNull()?.idToken ?: return@launch
            backendClient.deleteOwnerFaq(token, faqId).onSuccess {
                _uiState.update { it.copy(message = "FAQ deleted.") }
                refreshTabData(OwnerTab.SUPPORT)
            }
        }
    }

    fun replyTicket(ticketId: String, reply: String, status: String, privateNote: String) {
        if (_uiState.value.session !is OwnerSessionState.Authorized) return
        viewModelScope.launch {
            val token = authProvider.currentIdToken().getOrNull()?.idToken ?: return@launch
            backendClient.replySupportTicket(token, ticketId, reply, status, privateNote).fold(
                onSuccess = {
                    _uiState.update { it.copy(message = "Ticket $ticketId updated.") }
                    refreshTabData(OwnerTab.SUPPORT)
                },
                onFailure = { err -> _uiState.update { it.copy(message = err.message) } }
            )
        }
    }

    fun publishAnnouncement(title: String, body: String) {
        if (_uiState.value.session !is OwnerSessionState.Authorized) return
        viewModelScope.launch {
            val token = authProvider.currentIdToken().getOrNull()?.idToken ?: return@launch
            backendClient.publishAnnouncement(token, title, body).fold(
                onSuccess = { _uiState.update { it.copy(message = "Announcement published.") } },
                onFailure = { err -> _uiState.update { it.copy(message = err.message) } }
            )
        }
    }

    fun lockOwnerPanel() {
        _uiState.value = OwnerConsoleUiState(session = OwnerSessionState.Locked)
    }

    private suspend fun obtainSensitiveToken(reauthPassword: String?): Result<String> {
        return if (!reauthPassword.isNullOrBlank()) {
            authProvider.reauthenticate(reauthPassword).map { it.idToken }
        } else {
            authProvider.currentIdToken(forceRefresh = true).map { it.idToken }
        }
    }
}
