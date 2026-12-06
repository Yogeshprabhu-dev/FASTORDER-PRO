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
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MembershipUiState(
    val profile: CaptainProfile? = null,
    val effectiveStatus: MembershipStatus = MembershipStatus.NONE,
    val remainingDuration: String = "Not activated",
    val paymentHistory: List<PaymentHistoryItem> = emptyList(),
    val isProcessing: Boolean = false,
    val statusMessage: String? = null,
    val isBackendConfigured: Boolean = false,
    val isBackendAvailable: Boolean = false,
    val backendUnavailableMessage: String? = null
)

@HiltViewModel
class MembershipViewModel @Inject constructor(
    private val sessionProvider: MembershipSessionProvider,
    private val profileRepository: CaptainProfileRepository,
    private val membershipRepository: MembershipRepository,
    private val checkoutBus: RazorpayCheckoutBus
) : ViewModel() {

    private val backendConfigured: Boolean = membershipRepository.isBackendConfigured()
    private val _isProcessing = MutableStateFlow(false)
    private val _statusMessage = MutableStateFlow<String?>(null)
    private val _isBackendAvailable = MutableStateFlow(backendConfigured)
    private val _backendUnavailableMessage = MutableStateFlow<String?>(
        if (backendConfigured) null else BackendUrlValidator.PAYMENT_SERVICE_NOT_CONFIGURED_MESSAGE
    )
    private var pendingPlan: MembershipPlan? = null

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
        _isProcessing,
        _statusMessage,
        backendStateFlow
    ) { profileState, payments, processing, message, backendState ->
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
            isProcessing = processing,
            statusMessage = message ?: loadError,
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
        checkoutBus.callbacks
            .onEach { callback ->
                when (callback) {
                    is RazorpayCallbackEvent.Success -> verifyServerSide(
                        orderId = callback.orderId,
                        paymentId = callback.paymentId,
                        signature = callback.signature
                    )
                    is RazorpayCallbackEvent.Error -> {
                        _isProcessing.value = false
                        _statusMessage.value = "Payment cancelled or failed: ${callback.message}"
                    }
                }
            }
            .launchIn(viewModelScope)
    }

    fun retryBackendAvailability() {
        if (!backendConfigured) {
            _isBackendAvailable.value = false
            _backendUnavailableMessage.value = BackendUrlValidator.PAYMENT_SERVICE_NOT_CONFIGURED_MESSAGE
            return
        }
        _isBackendAvailable.value = true
        _backendUnavailableMessage.value = null
        _statusMessage.value = null
    }

    fun startManualPurchase(plan: MembershipPlan) {
        if (!backendConfigured) {
            _isBackendAvailable.value = false
            _backendUnavailableMessage.value = BackendUrlValidator.PAYMENT_SERVICE_NOT_CONFIGURED_MESSAGE
            return
        }
        if (!_isBackendAvailable.value) {
            return
        }
        viewModelScope.launch {
            _isProcessing.value = true
            _statusMessage.value = null
            pendingPlan = plan
            membershipRepository.createOrder(plan).fold(
                onSuccess = { order ->
                    _isProcessing.value = false
                    _isBackendAvailable.value = true
                    _backendUnavailableMessage.value = null
                    checkoutBus.requestLaunch(
                        RazorpayLaunchRequest(
                            orderId = order.orderId,
                            amountPaise = order.amountPaise,
                            currency = order.currency,
                            keyId = order.keyId,
                            plan = plan,
                            email = sessionProvider.currentSession()?.email.orEmpty()
                        )
                    )
                },
                onFailure = { err ->
                    _isProcessing.value = false
                    when (err) {
                        is BackendNotConfiguredException -> {
                            _isBackendAvailable.value = false
                            _backendUnavailableMessage.value =
                                BackendUrlValidator.PAYMENT_SERVICE_NOT_CONFIGURED_MESSAGE
                        }
                        is BackendUnavailableException -> {
                            _isBackendAvailable.value = false
                            _backendUnavailableMessage.value =
                                err.message ?: BackendUrlValidator.PAYMENT_SERVICE_UNAVAILABLE_MESSAGE
                        }
                        else -> {
                            _statusMessage.value = err.message ?: "Unable to create Razorpay order."
                        }
                    }
                }
            )
        }
    }

    private fun verifyServerSide(orderId: String, paymentId: String, signature: String) {
        val plan = pendingPlan ?: return
        viewModelScope.launch {
            _isProcessing.value = true
            _statusMessage.value = "Verifying payment signature with server..."
            membershipRepository.verifyPayment(orderId, paymentId, signature, plan).fold(
                onSuccess = {
                    _isProcessing.value = false
                    _statusMessage.value = "Membership verified and activated (${plan.title})."
                },
                onFailure = { err ->
                    _isProcessing.value = false
                    _statusMessage.value = "Server verification failed: ${err.message}"
                }
            )
        }
    }
}
