package com.fastorderpro.feature.membership

import com.fastorderpro.core.common.MembershipStatus
import com.fastorderpro.core.database.model.AccountStatus
import com.fastorderpro.core.database.model.CaptainProfile
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class MembershipPlan(
    val id: String,
    val title: String,
    val priceInr: Int,
    val validityLabel: String,
    val durationHours: Long
) {
    DAILY("daily", "Daily", 19, "24 hours", 24L),
    WEEKLY("weekly", "Weekly", 99, "7 days", 24L * 7L),
    MONTHLY("monthly", "Monthly", 299, "30 days", 24L * 30L);

    companion object {
        fun fromId(id: String?): MembershipPlan? =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
}

enum class PaymentStatus {
    CREATED,
    CAPTURED_VERIFIED,
    FAILED,
    REFUNDED,
    DISPUTED;

    companion object {
        fun fromString(raw: String?): PaymentStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CREATED
    }
}

enum class PaymentRequestStatus {
    CREATED,
    AWAITING_PAYMENT,
    SUBMITTED,
    UNDER_REVIEW,
    APPROVED,
    REJECTED,
    EXPIRED;

    fun isPendingVerification(): Boolean = this == SUBMITTED || this == UNDER_REVIEW

    companion object {
        fun fromString(raw: String?): PaymentRequestStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CREATED
    }
}

data class PaymentRequestItem(
    val paymentRequestId: String,
    val captainId: String,
    val planId: String,
    val planName: String,
    val amountInr: Int,
    val amountPaise: Int,
    val paymentProvider: String,
    val utrReference: String?,
    val screenshotStoragePath: String?,
    val status: PaymentRequestStatus,
    val createdAtMillis: Long,
    val submittedAtMillis: Long? = null,
    val reviewedAtMillis: Long? = null,
    val rejectionReason: String? = null
)

data class UpiPaymentConfig(
    val activePaymentProvider: String = "MANUAL_UPI",
    val razorpayEnabled: Boolean = false,
    val upiId: String = "",
    val upiConfigured: Boolean = false,
    val upiPayeeName: String = "FASTORDER PRO",
    val paymentInstructions: String = "",
    val storageConfigured: Boolean = false,
    val supportWhatsappNumber: String = "",
    val plans: List<MembershipPlan> = MembershipPlan.entries
)

data class PaymentHistoryItem(
    val orderId: String,
    val paymentId: String?,
    val planId: String,
    val planName: String,
    val amountInr: Int,
    val status: PaymentStatus,
    val complimentary: Boolean,
    val createdAtMillis: Long,
    val failureReason: String? = null
)

object WhatsAppPaymentMessageFormatter {

    fun formatVerificationMessage(
        captainId: String,
        paymentRequestId: String,
        planName: String,
        amountInr: Int,
        utrReference: String,
        submittedAtMillis: Long
    ): String {
        val formatter = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
        val formattedDate = formatter.format(Date(submittedAtMillis))
        return buildString {
            appendLine("FASTORDER PRO PAYMENT VERIFICATION")
            appendLine()
            appendLine("Captain ID: $captainId")
            appendLine("Payment Request ID: $paymentRequestId")
            appendLine("Selected Plan: $planName")
            appendLine("Amount: ₹$amountInr")
            appendLine("UPI Transaction Reference: $utrReference")
            append("Submission Date: $formattedDate")
        }
    }

    fun buildWhatsAppUrl(phoneNumber: String, message: String): String {
        val digits = phoneNumber.filter { it.isDigit() }
        val encoded = URLEncoder.encode(message, "UTF-8")
        return if (digits.isNotEmpty()) {
            "https://wa.me/$digits?text=$encoded"
        } else {
            "https://api.whatsapp.com/send?text=$encoded"
        }
    }
}

object MembershipEvaluator {

    fun effectiveStatus(profile: CaptainProfile?, nowMillis: Long = System.currentTimeMillis()): MembershipStatus {
        if (profile == null) return MembershipStatus.NONE
        if (profile.membershipStatus == MembershipStatus.NONE) return MembershipStatus.NONE
        val expiry = profile.membershipExpiryEpochMillis ?: return MembershipStatus.EXPIRED
        return if (expiry > nowMillis && profile.membershipStatus == MembershipStatus.ACTIVE) {
            MembershipStatus.ACTIVE
        } else {
            MembershipStatus.EXPIRED
        }
    }

    fun formatRemainingDuration(expiryMillis: Long?, nowMillis: Long = System.currentTimeMillis()): String {
        if (expiryMillis == null || expiryMillis <= nowMillis) return "Expired"
        val remainingMs = expiryMillis - nowMillis
        val totalHours = remainingMs / (60 * 60 * 1000)
        val days = totalHours / 24
        val hours = totalHours % 24
        return when {
            days > 0 -> "${days}d ${hours}h remaining"
            hours > 0 -> "${hours}h remaining"
            else -> "< 1h remaining"
        }
    }

    fun canUsePremiumAutomation(profile: CaptainProfile?, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (profile == null) return false
        return profile.accountStatus == AccountStatus.ACTIVE &&
            !profile.deletionRequested &&
            effectiveStatus(profile, nowMillis) == MembershipStatus.ACTIVE
    }

    fun canAccessProfileHistoryAndSupport(profile: CaptainProfile?): Boolean =
        profile != null && profile.accountStatus != AccountStatus.BLOCKED
}
