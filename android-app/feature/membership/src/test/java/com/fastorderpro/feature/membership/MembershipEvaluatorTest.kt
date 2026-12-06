package com.fastorderpro.feature.membership

import com.fastorderpro.core.common.MembershipStatus
import com.fastorderpro.core.database.model.AccountStatus
import com.fastorderpro.core.database.model.CaptainProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MembershipEvaluatorTest {

    @Test
    fun `plans match required pricing and durations`() {
        assertEquals(19, MembershipPlan.DAILY.priceInr)
        assertEquals(24L, MembershipPlan.DAILY.durationHours)
        assertEquals(99, MembershipPlan.WEEKLY.priceInr)
        assertEquals(168L, MembershipPlan.WEEKLY.durationHours)
        assertEquals(299, MembershipPlan.MONTHLY.priceInr)
        assertEquals(720L, MembershipPlan.MONTHLY.durationHours)
    }

    @Test
    fun `expired captain can access profile and support but cannot run automation`() {
        val now = 1_700_000_000_000L
        val expiredProfile = CaptainProfile(
            uid = "cap-1",
            accountStatus = AccountStatus.ACTIVE,
            membershipStatus = MembershipStatus.ACTIVE,
            membershipExpiryEpochMillis = now - 1_000L
        )

        assertEquals(MembershipStatus.EXPIRED, MembershipEvaluator.effectiveStatus(expiredProfile, now))
        assertFalse(MembershipEvaluator.canUsePremiumAutomation(expiredProfile, now))
        assertTrue(MembershipEvaluator.canAccessProfileHistoryAndSupport(expiredProfile))
    }

    @Test
    fun `active complimentary or paid membership allows automation until expiry`() {
        val now = 1_700_000_000_000L
        val activeComp = CaptainProfile(
            uid = "cap-1",
            accountStatus = AccountStatus.ACTIVE,
            membershipStatus = MembershipStatus.ACTIVE,
            membershipExpiryEpochMillis = now + 26 * 60 * 60 * 1000L,
            complimentary = true
        )

        assertEquals(MembershipStatus.ACTIVE, MembershipEvaluator.effectiveStatus(activeComp, now))
        assertTrue(MembershipEvaluator.canUsePremiumAutomation(activeComp, now))
        assertEquals("1d 2h remaining", MembershipEvaluator.formatRemainingDuration(activeComp.membershipExpiryEpochMillis, now))
    }
}
