package com.fastorderpro.feature.owner

data class OwnerDashboardStats(
    val totalCaptains: Int = 0,
    val activeCaptains: Int = 0,
    val blockedCaptains: Int = 0,
    val activeMemberships: Int = 0,
    val expiredMemberships: Int = 0,
    val newRegistrations: Int = 0,
    val dailyRevenueInr: Double = 0.0,
    val weeklyRevenueInr: Double = 0.0,
    val monthlyRevenueInr: Double = 0.0,
    val successfulPayments: Int = 0,
    val failedPayments: Int = 0,
    val refunds: Int = 0,
    val openSupportTickets: Int = 0
)

data class OwnerCaptainItem(
    val uid: String,
    val email: String,
    val displayName: String,
    val phone: String,
    val accountStatus: String,
    val membershipStatus: String,
    val activePlanId: String?,
    val complimentary: Boolean
)

data class OwnerPaymentItem(
    val orderId: String,
    val paymentId: String?,
    val captainId: String,
    val planId: String,
    val amountInr: Int,
    val status: String,
    val complimentary: Boolean,
    val createdAtMillis: Long
)

data class OwnerPaymentRequestItem(
    val paymentRequestId: String,
    val captainUid: String,
    val captainId: String,
    val planId: String,
    val planName: String,
    val amountInr: Int,
    val amountPaise: Int,
    val utrReference: String?,
    val screenshotStoragePath: String?,
    val status: String,
    val createdAtMillis: Long,
    val submittedAtMillis: Long? = null,
    val reviewedAtMillis: Long? = null,
    val rejectionReason: String? = null
)

data class OwnerSupportTicket(
    val id: String,
    val captainId: String,
    val category: String,
    val subject: String,
    val status: String,
    val internalNote: String = "",
    val whatsappPhone: String?
)

data class OwnerFaqItem(
    val id: String,
    val category: String,
    val question: String,
    val answer: String,
    val published: Boolean,
    val orderIndex: Int
)

data class AuditLogItem(
    val id: String,
    val actorUid: String,
    val action: String,
    val targetId: String,
    val reason: String,
    val timestampMillis: Long
)

sealed interface OwnerSessionState {
    data object Locked : OwnerSessionState
    data object Verifying : OwnerSessionState
    data class Authorized(val uid: String, val email: String) : OwnerSessionState
    data class Denied(val reason: String) : OwnerSessionState
}
