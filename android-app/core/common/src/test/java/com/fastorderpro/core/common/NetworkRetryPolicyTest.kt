package com.fastorderpro.core.common

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkRetryPolicyTest {

    @Test
    fun `retries transient errors up to maxAttempts and succeeds`() = runBlocking {
        var attempts = 0
        val result = NetworkRetryPolicy.execute(maxAttempts = 3, initialDelayMs = 1L) {
            attempts++
            if (attempts < 3) error("Transient timeout")
            "OK"
        }
        assertEquals("OK", result)
        assertEquals(3, attempts)
    }

    @Test
    fun `does not retry 4xx client or auth errors`() = runBlocking {
        var attempts = 0
        val failure = runCatching {
            NetworkRetryPolicy.execute(maxAttempts = 3, initialDelayMs = 1L) {
                attempts++
                throw NonRetryableHttpException(401, "Unauthorized")
            }
        }
        assertTrue(failure.isFailure)
        assertEquals(1, attempts)
    }
}
