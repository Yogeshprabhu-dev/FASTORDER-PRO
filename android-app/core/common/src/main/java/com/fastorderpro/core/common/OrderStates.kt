package com.fastorderpro.core.common

/**
 * Represents the explicit acceptance verification lifecycle for an order event.
 */
enum class AcceptanceState {
    DETECTED,
    VALIDATING,
    ELIGIBLE,
    ACTION_REQUESTED,
    ACCEPTED_CONFIRMED,
    REJECTED_CONFIRMED,
    IGNORED,
    ACTION_FAILED,
    UNKNOWN
}

/**
 * Represents the current membership status of a captain account.
 */
enum class MembershipStatus {
    ACTIVE,
    EXPIRED,
    NONE
}
