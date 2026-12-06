package com.fastorderpro.core.common

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.random.Random

class NonRetryableHttpException(val statusCode: Int, message: String) : IllegalStateException(message)

/**
 * Exponential backoff with jitter for transient network/5xx failures.
 * Never retries 4xx client/authentication errors or coroutine cancellations.
 */
object NetworkRetryPolicy {

    suspend fun <T> execute(
        maxAttempts: Int = 3,
        initialDelayMs: Long = 250L,
        maxDelayMs: Long = 2_000L,
        block: suspend (attempt: Int) -> T
    ): T {
        var currentDelay = initialDelayMs
        var lastError: Throwable? = null

        for (attempt in 1..maxAttempts) {
            try {
                return block(attempt)
            } catch (ce: CancellationException) {
                throw ce
            } catch (nonRetryable: NonRetryableHttpException) {
                throw nonRetryable
            } catch (t: Throwable) {
                lastError = t
                if (attempt == maxAttempts) break
                val jitter = Random.nextLong(0L, (currentDelay / 4).coerceAtLeast(1L))
                delay((currentDelay + jitter).coerceAtMost(maxDelayMs))
                currentDelay = (currentDelay * 2).coerceAtMost(maxDelayMs)
            }
        }
        throw lastError ?: IllegalStateException("Retry policy exhausted.")
    }
}
