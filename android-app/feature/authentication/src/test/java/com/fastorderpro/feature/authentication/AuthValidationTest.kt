package com.fastorderpro.feature.authentication

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class AuthValidationTest {

    @Test
    fun `valid email returns null`() {
        assertNull(AuthInputValidator.validateEmail("captain@fastorderpro.in"))
    }

    @Test
    fun `invalid or blank email returns error`() {
        assertNotNull(AuthInputValidator.validateEmail(""))
        assertNotNull(AuthInputValidator.validateEmail("not-an-email"))
    }

    @Test
    fun `short password returns error and 8 char password passes`() {
        assertNotNull(AuthInputValidator.validatePassword("1234567"))
        assertNull(AuthInputValidator.validatePassword("12345678"))
    }

    @Test
    fun `short display name returns error`() {
        assertNotNull(AuthInputValidator.validateDisplayName("A"))
        assertNull(AuthInputValidator.validateDisplayName("Ravi Kumar"))
    }
}
