package com.fastorderpro.feature.membership

import com.fastorderpro.core.common.MembershipStatus
import com.fastorderpro.core.database.model.AccountStatus
import com.fastorderpro.core.database.model.CaptainProfile

enum class MembershipPlan(
    val id: String,
    val title: String,
    val priceInr: Int,
    val validityLabel: String,
    val durationHours: Long
) {
    DAILY("daily", "Daily", 19, "24 hours", 24L),
    WEEKLY("weekly", "Weekly", 99, "7 days", 24L * 7L),
    MONTHLY("monthly", "Monthly", 299, "30 days", 24L * 30L)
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
