package com.fastorderpro.feature.membership

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fastorderpro.core.common.BackendUrlValidator
import com.fastorderpro.core.common.MembershipStatus
import com.fastorderpro.core.database.model.CaptainProfile
import com.fastorderpro.core.database.repository.CaptainProfileRepository
import com.fastorderpro.core.database.repository.ProfileLoadState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private val UTR_CLIENT_REGEX = Regex("^[A-Za-z0-9]{6,36}$")

data class MembershipUiState(
    val profile: CaptainProfile? = null,
    val effectiveStatus: MembershipStatus = MembershipStatus.NONE,
    val remainingDuration: String = "Not activated",
    val paymentHistory: List<PaymentHistoryItem> = emptyList(),
    val paymentConfig: UpiPaymentConfig = UpiPaymentConfig(),
    val paymentRequests: List<PaymentRequestItem> = emptyList(),
    val requestsErrorMessage: String? = null,
    val activeRequest: PaymentRequestItem? = null,
    val utrInput: String = "",
    val isUploadingScreenshot: Boolean = false,
    val isProcessing: Boolean = false,
    val statusMessage: String? = null,
    val isBackendConfigured: Boolean = false,
    val isBackendAvailable: Boolean = false,
    val backendUnavailableMessage: String? = null
)

private data class ManualUpiFlowState(
    val config: UpiPaymentConfig = UpiPaymentConfig(),
    val requests: List<PaymentRequestItem> = emptyList(),
    val requestsErrorMessage: String? = null,
    val activeRequest: PaymentRequestItem? = null,
    val utrInput: String = "",
    val isUploadingScreenshot: Boolean = false,
    val isProcessing: Boolean = false,
    val statusMessage: String? = null
)

@HiltViewModel
class MembershipViewModel @Inject constructor(
    private val sessionProvider: MembershipSessionProvider,
    private val profileRepository: CaptainProfileRepository,
    private val membershipRepository: MembershipRepository
) : ViewModel() {

    private val backendConfigured: Boolean = membershipRepository.isBackendConfigured()
    private val _manualState = MutableStateFlow(ManualUpiFlowState())
    private val _isBackendAvailable = MutableStateFlow(backendConfigured)
    private val _backendUnavailableMessage = MutableStateFlow<String?>(
        if (backendConfigured) null else BackendUrlValidator.PAYMENT_SERVICE_NOT_CONFIGURED_MESSAGE
    )

    private val profileStateFlow = sessionProvider.currentSession()?.uid?.let { uid ->
        profileRepository.observeProfileState(uid)
            .catch { emit(ProfileLoadState.Error("Your account could not be loaded. Please try again or contact support.")) }
    } ?: flowOf(ProfileLoadState.Loaded(null))

    private val backendStateFlow = combine(
        _isBackendAvailable,
        _backendUnavailableMessage
    ) { available, unavailableMessage ->
        available to unavailableMessage
    }

    val uiState: StateFlow<MembershipUiState> = combine(
        profileStateFlow,
        membershipRepository.observePaymentHistory()
            .catch { emit(emptyList()) },
        _manualState,
        backendStateFlow
    ) { profileState, payments, manual, backendState ->
        val (backendAvailable, unavailableMessage) = backendState
        val profile = (profileState as? ProfileLoadState.Loaded)?.profile
        val loadError = when (profileState) {
            is ProfileLoadState.PermissionDenied -> profileState.message
            is ProfileLoadState.Error -> profileState.message
            else -> null
        }
        val status = MembershipEvaluator.effectiveStatus(profile)
        MembershipUiState(
            profile = profile,
            effectiveStatus = status,
            remainingDuration = if (status == MembershipStatus.NONE) {
                "Not activated"
            } else {
                MembershipEvaluator.formatRemainingDuration(profile?.membershipExpiryEpochMillis)
            },
            paymentHistory = payments,
            paymentConfig = manual.config,
            paymentRequests = manual.requests,
            requestsErrorMessage = manual.requestsErrorMessage,
            activeRequest = manual.activeRequest,
            utrInput = manual.utrInput,
            isUploadingScreenshot = manual.isUploadingScreenshot,
            isProcessing = manual.isProcessing,
            statusMessage = manual.statusMessage ?: loadError,
            isBackendConfigured = backendConfigured,
            isBackendAvailable = backendAvailable,
            backendUnavailableMessage = unavailableMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MembershipUiState(
            isBackendConfigured = backendConfigured,
            isBackendAvailable = backendConfigured,
            backendUnavailableMessage = if (backendConfigured) {
                null
            } else {
                BackendUrlValidator.PAYMENT_SERVICE_NOT_CONFIGURED_MESSAGE
            }
        )
    )

    init {
        if (backendConfigured) {
            refreshBackendData()
        }
    }

    fun retryBackendAvailability() {
        if (!backendConfigured) {
            _isBackendAvailable.value = false
            _backendUnavailableMessage.value = BackendUrlValidator.PAYMENT_SERVICE_NOT_CONFIGURED_MESSAGE
            return
        }
        _isBackendAvailable.value = true
        _backendUnavailableMessage.value = null
        _manualState.update { it.copy(statusMessage = null) }
        refreshBackendData()
    }

    fun refreshBackendData() {
        if (!backendConfigured) return
        viewModelScope.launch {
            membershipRepository.getPaymentConfig().fold(
                onSuccess = { cfg ->
                    _manualState.update { it.copy(config = cfg) }
                    if (cfg.upiConfigured) {
                        _isBackendAvailable.value = true
                        _backendUnavailableMessage.value = null
                    } else {
                        _isBackendAvailable.value = false
                        _backendUnavailableMessage.value =
                            "Manual UPI is not configured on the payment service yet. Please try again later."
                    }
                },
                onFailure = ::handleBackendFailure
            )
            loadPaymentRequests()
        }
    }

    fun retryPaymentRequests() {
        if (!backendConfigured) return
        viewModelScope.launch {
            loadPaymentRequests()
        }
    }

    private suspend fun loadPaymentRequests() {
        membershipRepository.listPaymentRequests().fold(
            onSuccess = { requests ->
                _manualState.update { state ->
                    val updatedActive = state.activeRequest?.let { active ->
                        requests.firstOrNull { it.paymentRequestId == active.paymentRequestId } ?: active
                    }
                    state.copy(
                        requests = requests,
                        requestsErrorMessage = null,
                        activeRequest = updatedActive
                    )
                }
            },
            onFailure = { err ->
                _manualState.update {
                    it.copy(requestsErrorMessage = err.message ?: "Unable to load payment request history.")
                }
            }
        )
    }

    fun startManualPurchase(plan: MembershipPlan) {
        if (!backendConfigured) {
            _isBackendAvailable.value = false
            _backendUnavailableMessage.value = BackendUrlValidator.PAYMENT_SERVICE_NOT_CONFIGURED_MESSAGE
            return
        }
        if (!_isBackendAvailable.value) return

        viewModelScope.launch {
            _manualState.update { it.copy(isProcessing = true, statusMessage = null) }
            membershipRepository.createPaymentRequest(plan).fold(
                onSuccess = { created ->
                    _isBackendAvailable.value = true
                    _backendUnavailableMessage.value = null
                    _manualState.update { state ->
                        state.copy(
                            isProcessing = false,
                            activeRequest = created,
                            utrInput = "",
                            requests = listOf(created) + state.requests.filterNot {
                                it.paymentRequestId == created.paymentRequestId
                            },
                            statusMessage = "Payment request ${created.paymentRequestId} created. Complete UPI payment and enter UTR."
                        )
                    }
                },
                onFailure = { err ->
                    _manualState.update { it.copy(isProcessing = false) }
                    handleBackendFailure(err)
                }
            )
        }
    }

    fun onUtrChanged(value: String) {
        _manualState.update { it.copy(utrInput = value) }
    }

    fun attachScreenshot(mimeType: String, bytes: ByteArray) {
        val active = _manualState.value.activeRequest ?: return
        if (bytes.isEmpty()) {
            _manualState.update { it.copy(statusMessage = "Selected screenshot is empty.") }
            return
        }
        if (bytes.size > 5 * 1024 * 1024) {
            _manualState.update { it.copy(statusMessage = "Screenshot must be 5 MB or smaller.") }
            return
        }
        viewModelScope.launch {
            _manualState.update { it.copy(isUploadingScreenshot = true, statusMessage = null) }
            membershipRepository.uploadScreenshot(active.paymentRequestId, mimeType, bytes).fold(
                onSuccess = { updated ->
                    _manualState.update { state ->
                        state.copy(
                            isUploadingScreenshot = false,
                            activeRequest = updated,
                            requests = state.requests.map {
                                if (it.paymentRequestId == updated.paymentRequestId) updated else it
                            },
                            statusMessage = "Payment screenshot uploaded privately."
                        )
                    }
                },
                onFailure = { err ->
                    _manualState.update { it.copy(isUploadingScreenshot = false) }
                    handleBackendFailure(err)
                }
            )
        }
    }

    fun submitUpiPayment() {
        val active = _manualState.value.activeRequest ?: return
        val normalizedUtr = _manualState.value.utrInput.trim().replace(" ", "").uppercase()
        if (!UTR_CLIENT_REGEX.matches(normalizedUtr)) {
            _manualState.update {
                it.copy(statusMessage = "Enter a valid alphanumeric UPI/UTR reference (6–36 characters).")
            }
            return
        }

        viewModelScope.launch {
            _manualState.update { it.copy(isProcessing = true, statusMessage = null) }
            membershipRepository.submitPaymentDetails(
                paymentRequestId = active.paymentRequestId,
                utrReference = normalizedUtr,
                screenshotStoragePath = active.screenshotStoragePath
            ).fold(
                onSuccess = { updated ->
                    _manualState.update { state ->
                        state.copy(
                            isProcessing = false,
                            activeRequest = updated,
                            utrInput = normalizedUtr,
                            requests = state.requests.map {
                                if (it.paymentRequestId == updated.paymentRequestId) updated else it
                            },
                            statusMessage = "PAYMENT_PENDING_VERIFICATION: Your payment details are submitted for admin review."
                        )
                    }
                },
                onFailure = { err ->
                    _manualState.update { it.copy(isProcessing = false) }
                    handleBackendFailure(err)
                }
            )
        }
    }

    fun selectExistingRequest(item: PaymentRequestItem) {
        _manualState.update {
            it.copy(
                activeRequest = item,
                utrInput = item.utrReference.orEmpty(),
                statusMessage = null
            )
        }
    }

    fun clearActiveRequest() {
        _manualState.update { it.copy(activeRequest = null, utrInput = "", statusMessage = null) }
    }

    private fun handleBackendFailure(err: Throwable) {
        when (err) {
            is BackendNotConfiguredException -> {
                _isBackendAvailable.value = false
                _backendUnavailableMessage.value = BackendUrlValidator.PAYMENT_SERVICE_NOT_CONFIGURED_MESSAGE
            }
            is BackendUnavailableException -> {
                _isBackendAvailable.value = false
                _backendUnavailableMessage.value =
                    err.message ?: BackendUrlValidator.PAYMENT_SERVICE_UNAVAILABLE_MESSAGE
            }
            else -> {
                _manualState.update {
                    it.copy(statusMessage = err.message ?: "Unable to complete payment request.")
                }
            }
        }
    }
}
