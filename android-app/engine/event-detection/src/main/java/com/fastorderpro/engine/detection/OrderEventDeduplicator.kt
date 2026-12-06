package com.fastorderpro.engine.detection

import com.fastorderpro.engine.extraction.IncomingOrderEvent
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Prevents duplicate order events and debounces rapid repeated accessibility/notification
 * triggers for the same order within [debounceWindowMillis].
 */
@Singleton
class OrderEventDeduplicator @Inject constructor() {

    private val seenFingerprints = LinkedHashMap<String, Long>()
    private val seenOrderIds = LinkedHashMap<String, Long>()

    @Synchronized
    fun isDuplicate(
        event: IncomingOrderEvent,
        nowMillis: Long = event.timestampMillis,
        debounceWindowMillis: Long = DEFAULT_DEBOUNCE_WINDOW_MILLIS
    ): Boolean {
        pruneExpired(nowMillis, debounceWindowMillis)

        val orderKey = event.orderIdentifier?.let { "${event.platform.id}:$it" }
        if (orderKey != null) {
            val lastSeen = seenOrderIds[orderKey]
            if (lastSeen != null && (nowMillis - lastSeen) <= debounceWindowMillis) {
                return true
            }
        }

        val fingerprint = event.contentFingerprint()
        val lastFingerprintSeen = seenFingerprints[fingerprint]
        if (lastFingerprintSeen != null && (nowMillis - lastFingerprintSeen) <= debounceWindowMillis) {
            return true
        }

        if (orderKey != null) {
            seenOrderIds[orderKey] = nowMillis
        }
        seenFingerprints[fingerprint] = nowMillis
        return false
    }

    @Synchronized
    fun clear() {
        seenFingerprints.clear()
        seenOrderIds.clear()
    }

    private fun pruneExpired(nowMillis: Long, windowMillis: Long) {
        seenFingerprints.entries.removeIf { (_, ts) -> (nowMillis - ts) > windowMillis }
        seenOrderIds.entries.removeIf { (_, ts) -> (nowMillis - ts) > windowMillis }
        if (seenFingerprints.size > MAX_CACHE_ENTRIES) seenFingerprints.clear()
        if (seenOrderIds.size > MAX_CACHE_ENTRIES) seenOrderIds.clear()
    }

    companion object {
        const val DEFAULT_DEBOUNCE_WINDOW_MILLIS = 8_000L
        const val MAX_CACHE_ENTRIES = 500
    }
}
