package com.fastorderpro.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.fastorderpro.app.navigation.FastOrderNavHost
import com.fastorderpro.core.designsystem.theme.FastOrderTheme
import com.fastorderpro.feature.membership.RazorpayCheckoutBus
import com.fastorderpro.feature.membership.RazorpayLaunchRequest
import com.razorpay.Checkout
import com.razorpay.PaymentData
import com.razorpay.PaymentResultWithDataListener
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import org.json.JSONObject
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity(), PaymentResultWithDataListener {

    @Inject
    lateinit var razorpayCheckoutBus: RazorpayCheckoutBus

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Checkout.preload(applicationContext)

        razorpayCheckoutBus.launchRequests
            .onEach { request -> openRazorpayCheckout(request) }
            .launchIn(lifecycleScope)

        setContent {
            FastOrderTheme {
                FastOrderNavHost()
            }
        }
    }

    private fun openRazorpayCheckout(request: RazorpayLaunchRequest) {
        val checkout = Checkout()
        checkout.setKeyID(request.keyId)
        val options = JSONObject().apply {
            put("name", "FASTORDER PRO")
            put("description", "${request.plan.title} Membership (${request.plan.validityLabel})")
            put("order_id", request.orderId)
            put("currency", request.currency)
            put("amount", request.amountPaise)
            put(
                "prefill",
                JSONObject().apply {
                    put("email", request.email)
                }
            )
        }
        checkout.open(this, options)
    }

    override fun onPaymentSuccess(razorpayPaymentId: String?, paymentData: PaymentData?) {
        val orderId = paymentData?.orderId.orEmpty()
        val paymentId = razorpayPaymentId ?: paymentData?.paymentId.orEmpty()
        val signature = paymentData?.signature.orEmpty()
        razorpayCheckoutBus.onPaymentSuccess(orderId, paymentId, signature)
    }

    override fun onPaymentError(code: Int, response: String?, paymentData: PaymentData?) {
        razorpayCheckoutBus.onPaymentError(code, response ?: "Payment failed or cancelled")
    }
}
