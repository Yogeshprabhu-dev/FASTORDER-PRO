package com.fastorderpro.core.database

import com.fastorderpro.core.common.MembershipStatus
import com.fastorderpro.core.database.model.AccountStatus
import com.fastorderpro.core.database.model.CaptainProfile
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptainProfileValidationTest {

    @Test
    fun `automation is denied when membership is not active`() {
        val profile = CaptainProfile(
            uid = "cap-1",
            accountStatus = AccountStatus.ACTIVE,
            membershipStatus = MembershipStatus.NONE
        )
        assertFalse(profile.isAutomationAllowed)
    }

    @Test
    fun `automation is denied when account is blocked or deletion requested`() {
        val blocked = CaptainProfile(
            uid = "cap-1",
            accountStatus = AccountStatus.BLOCKED,
            membershipStatus = MembershipStatus.ACTIVE
        )
        val deleting = CaptainProfile(
            uid = "cap-1",
            accountStatus = AccountStatus.ACTIVE,
            membershipStatus = MembershipStatus.ACTIVE,
            deletionRequested = true
        )
        assertFalse(blocked.isAutomationAllowed)
        assertFalse(deleting.isAutomationAllowed)
    }

    @Test
    fun `automation is allowed only when active, not deleting, and membership active`() {
        val active = CaptainProfile(
            uid = "cap-1",
            accountStatus = AccountStatus.ACTIVE,
            membershipStatus = MembershipStatus.ACTIVE,
            deletionRequested = false
        )
        assertTrue(active.isAutomationAllowed)
    }
}
