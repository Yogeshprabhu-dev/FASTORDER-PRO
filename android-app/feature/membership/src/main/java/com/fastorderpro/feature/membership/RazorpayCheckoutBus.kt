package com.fastorderpro.feature.membership

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

data class RazorpayLaunchRequest(
    val orderId: String,
    val amountPaise: Int,
    val currency: String,
    val keyId: String,
    val plan: MembershipPlan,
    val email: String
)

sealed interface RazorpayCallbackEvent {
    data class Success(val orderId: String, val paymentId: String, val signature: String) : RazorpayCallbackEvent
    data class Error(val code: Int, val message: String) : RazorpayCallbackEvent
}

@Singleton
class RazorpayCheckoutBus @Inject constructor() {
    private val _launchRequests = MutableSharedFlow<RazorpayLaunchRequest>(extraBufferCapacity = 4)
    val launchRequests: SharedFlow<RazorpayLaunchRequest> = _launchRequests.asSharedFlow()

    private val _callbacks = MutableSharedFlow<RazorpayCallbackEvent>(extraBufferCapacity = 4)
    val callbacks: SharedFlow<RazorpayCallbackEvent> = _callbacks.asSharedFlow()

    fun requestLaunch(request: RazorpayLaunchRequest) {
        _launchRequests.tryEmit(request)
    }

    fun onPaymentSuccess(orderId: String, paymentId: String, signature: String) {
        _callbacks.tryEmit(RazorpayCallbackEvent.Success(orderId, paymentId, signature))
    }

    fun onPaymentError(code: Int, message: String) {
        _callbacks.tryEmit(RazorpayCallbackEvent.Error(code, message))
    }
}
