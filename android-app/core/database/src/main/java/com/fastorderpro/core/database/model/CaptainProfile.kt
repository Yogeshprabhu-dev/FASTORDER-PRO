package com.fastorderpro.core.database.model

import com.fastorderpro.core.common.MembershipStatus

enum class AccountStatus {
    ACTIVE,
    BLOCKED,
    DELETION_REQUESTED;

    companion object {
        fun fromString(value: String?): AccountStatus =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) } ?: ACTIVE
    }
}

data class CaptainProfile(
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val phone: String = "",
    val city: String = "",
    val role: String = "captain",
    val accountStatus: AccountStatus = AccountStatus.ACTIVE,
    val membershipStatus: MembershipStatus = MembershipStatus.NONE,
    val activePlanId: String? = null,
    val membershipActivatedEpochMillis: Long? = null,
    val membershipExpiryEpochMillis: Long? = null,
    val complimentary: Boolean = false,
    val deletionRequested: Boolean = false,
    val createdAtEpochMillis: Long? = null
) {
    fun isMembershipCurrentlyActive(nowMillis: Long = System.currentTimeMillis()): Boolean =
        membershipStatus == MembershipStatus.ACTIVE &&
            (membershipExpiryEpochMillis ?: 0L) > nowMillis

    fun isAutomationAllowedAt(nowMillis: Long = System.currentTimeMillis()): Boolean =
        accountStatus == AccountStatus.ACTIVE &&
            !deletionRequested &&
            isMembershipCurrentlyActive(nowMillis)

    val isAutomationAllowed: Boolean
        get() = accountStatus == AccountStatus.ACTIVE &&
            !deletionRequested &&
            membershipStatus == MembershipStatus.ACTIVE
}
