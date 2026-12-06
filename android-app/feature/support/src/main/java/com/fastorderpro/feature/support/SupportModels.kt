package com.fastorderpro.feature.support

import android.net.Uri
import java.net.URLEncoder

enum class SupportCategory(val label: String) {
    LOGIN_ACCOUNT("Login and Account"),
    MEMBERSHIP_PAYMENT("Membership and Payment"),
    ORDER_DETECTION("Order Detection"),
    AUTOMATIC_ACCEPTANCE("Automatic Acceptance"),
    APP_PERMISSIONS("App Permissions"),
    TECHNICAL_PROBLEM("Technical Problem"),
    OTHER("Other")
}

enum class SupportTicketStatus {
    OPEN,
    IN_PROGRESS,
    WAITING_FOR_CAPTAIN,
    RESOLVED,
    CLOSED;

    companion object {
        fun fromString(raw: String?): SupportTicketStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OPEN
    }
}

data class SupportConfig(
    val whatsappNumber: String = "",
    val supportPhoneNumber: String = "",
    val defaultWhatsappMessage: String = "Hello FASTORDER PRO Support, I need assistance."
)

data class SupportTicket(
    val id: String,
    val captainId: String,
    val category: String,
    val subject: String,
    val description: String,
    val orderReference: String,
    val status: SupportTicketStatus,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

data class SupportMessage(
    val id: String,
    val ticketId: String,
    val senderRole: String,
    val message: String,
    val createdAtMillis: Long
)

data class FaqEntry(
    val id: String,
    val category: String,
    val question: String,
    val answer: String,
    val orderIndex: Int
)

data class TicketDraft(
    val category: SupportCategory = SupportCategory.TECHNICAL_PROBLEM,
    val subject: String = "",
    val description: String = "",
    val orderReference: String = "",
    val clientRequestId: String = ""
)

sealed interface TicketSubmissionState {
    data object Idle : TicketSubmissionState
    data object Submitting : TicketSubmissionState
    data class Submitted(val ticketId: String) : TicketSubmissionState
    data class FailedUnsent(val error: String, val draft: TicketDraft) : TicketSubmissionState
}

object SupportIntentHelper {
    fun buildWhatsAppUrl(
        whatsappNumber: String,
        captainId: String,
        category: SupportCategory,
        defaultMessage: String
    ): String? {
        val digits = whatsappNumber.filter { it.isDigit() }
        if (digits.length < 8) return null
        val prefill = "$defaultMessage\nCaptain ID: $captainId\nCategory: ${category.label}"
        val encoded = URLEncoder.encode(prefill, "UTF-8")
        return "https://wa.me/$digits?text=$encoded"
    }

    fun buildDialUri(phoneNumber: String): Uri? {
        val cleaned = phoneNumber.filter { it.isDigit() || it == '+' }
        if (cleaned.count { it.isDigit() } < 7) return null
        return Uri.parse("tel:$cleaned")
    }
}
