package com.fastorderpro.engine.extraction

import com.fastorderpro.core.common.DriverPlatform
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Extracts structured order fields from raw notification or accessibility text lines.
 * Missing fields remain null (UNKNOWN) and are never fabricated.
 */
@Singleton
class OrderTextExtractor @Inject constructor() {

    fun extract(
        platform: DriverPlatform,
        lines: List<String>,
        source: DetectionSource,
        timestampMillis: Long,
        ttlMillis: Long = DEFAULT_EVENT_TTL_MILLIS
    ): IncomingOrderEvent {
        val cleanedLines = lines.map { it.trim() }.filter { it.isNotEmpty() }
        val joined = cleanedLines.joinToString("\n")

        val fareInr = extractFare(joined)
        val (pickup, destination) = extractLocations(cleanedLines, joined)
        val (pickupDistKm, tripDistKm) = extractDistances(cleanedLines, joined)
        val durationMin = extractDurationMinutes(joined)
        val orderId = extractOrderIdentifier(joined)
        val confidence = computeConfidence(
            platform = platform,
            joinedText = joined,
            fareInr = fareInr,
            pickup = pickup,
            destination = destination,
            pickupDistKm = pickupDistKm,
            tripDistKm = tripDistKm,
            orderId = orderId
        )

        return IncomingOrderEvent(
            eventId = UUID.randomUUID().toString(),
            platform = platform,
            fareInr = fareInr,
            pickupLocation = pickup,
            destination = destination,
            pickupDistanceKm = pickupDistKm,
            tripDistanceKm = tripDistKm,
            estimatedDurationMinutes = durationMin,
            orderIdentifier = orderId,
            timestampMillis = timestampMillis,
            expiresAtMillis = timestampMillis + ttlMillis,
            detectionSource = source,
            confidenceScore = confidence,
            rawSummary = sanitizeSummary(cleanedLines.take(4).joinToString(" | "))
        )
    }

    private fun sanitizeSummary(raw: String): String =
        OTP_SCRUB_REGEX.replace(raw, "$1 [REDACTED]").take(180)

    private fun extractFare(text: String): Double? {
        val match = FARE_REGEX.find(text) ?: return null
        val numeric = match.groupValues[1].replace(",", "")
        return numeric.toDoubleOrNull()
    }

    private fun extractLocations(
        lines: List<String>,
        joined: String
    ): Pair<String?, String?> {
        var pickup: String? = null
        var drop: String? = null

        for (line in lines) {
            if (pickup == null) {
                PICKUP_LABEL_REGEX.find(line)?.let {
                    pickup = sanitizeLocation(it.groupValues[1])
                }
            }
            if (drop == null) {
                DROP_LABEL_REGEX.find(line)?.let {
                    drop = sanitizeLocation(it.groupValues[1])
                }
            }
        }

        if (pickup == null && drop == null) {
            ARROW_ROUTE_REGEX.find(joined)?.let { match ->
                pickup = sanitizeLocation(match.groupValues[1])
                drop = sanitizeLocation(match.groupValues[2])
            }
        }

        return pickup to drop
    }

    private fun sanitizeLocation(raw: String): String? {
        val cleaned = raw.trim().trimEnd('.', ',', ';')
        if (cleaned.length < 2) return null
        if (PURE_DISTANCE_REGEX.matches(cleaned)) return null
        return cleaned
    }

    private fun extractDistances(
        lines: List<String>,
        joined: String
    ): Pair<Double?, Double?> {
        var pickupKm: Double? = null
        var tripKm: Double? = null

        for (line in lines) {
            if (pickupKm == null && PICKUP_DIST_HINT_REGEX.containsMatchIn(line)) {
                pickupKm = parseDistanceKm(line)
            }
            if (tripKm == null && TRIP_DIST_HINT_REGEX.containsMatchIn(line)) {
                tripKm = parseDistanceKm(line)
            }
        }

        if (pickupKm == null && tripKm == null) {
            val allMatches = DISTANCE_REGEX.findAll(joined).toList()
            if (allMatches.isNotEmpty()) {
                val first = toKilometres(allMatches[0])
                if (allMatches.size >= 2) {
                    pickupKm = first
                    tripKm = toKilometres(allMatches[1])
                } else {
                    tripKm = first
                }
            }
        }

        return pickupKm to tripKm
    }

    private fun parseDistanceKm(line: String): Double? {
        val match = DISTANCE_REGEX.find(line) ?: return null
        return toKilometres(match)
    }

    private fun toKilometres(match: MatchResult): Double? {
        val value = match.groupValues[1].toDoubleOrNull() ?: return null
        val unit = match.groupValues[2].lowercase()
        return if (unit == "m" || unit == "meter" || unit == "meters") {
            value / 1000.0
        } else {
            value
        }
    }

    private fun extractDurationMinutes(text: String): Int? {
        val hrMin = HOUR_MIN_REGEX.find(text)
        if (hrMin != null) {
            val hours = hrMin.groupValues[1].toIntOrNull() ?: 0
            val mins = hrMin.groupValues[2].toIntOrNull() ?: 0
            return (hours * 60) + mins
        }
        val minOnly = MIN_ONLY_REGEX.find(text) ?: return null
        return minOnly.groupValues[1].toIntOrNull()
    }

    private fun extractOrderIdentifier(text: String): String? {
        val match = ORDER_ID_REGEX.find(text) ?: return null
        return match.groupValues[1].trim().takeIf { it.isNotEmpty() }
    }

    private fun computeConfidence(
        platform: DriverPlatform,
        joinedText: String,
        fareInr: Double?,
        pickup: String?,
        destination: String?,
        pickupDistKm: Double?,
        tripDistKm: Double?,
        orderId: String?
    ): Float {
        val lower = joinedText.lowercase()
        var score = 0f

        val platformKeywords = when (platform) {
            DriverPlatform.RAPIDO -> listOf("rapido", "captain", "bike", "auto", "parcel", "accept")
            DriverPlatform.UBER -> listOf("uber", "trip", "uberx", "premier", "accept", "rider")
            DriverPlatform.OLA -> listOf("ola", "booking", "mini", "prime", "auto", "accept")
            DriverPlatform.NAMMA_YATRI -> listOf("namma yatri", "yatri", "auto", "ride", "accept")
            DriverPlatform.PORTER -> listOf("porter", "truck", "2 wheeler", "delivery", "order", "accept")
        }
        val genericOrderCue = GENERIC_ORDER_CUES.any { lower.contains(it) }
        val platformCue = platformKeywords.any { lower.contains(it) }

        if (genericOrderCue) score += 0.20f
        if (platformCue) score += 0.10f
        if (fareInr != null) score += 0.25f
        if (pickup != null) score += 0.15f
        if (destination != null) score += 0.15f
        if (pickupDistKm != null || tripDistKm != null) score += 0.10f
        if (orderId != null) score += 0.05f

        return score.coerceIn(0f, 1f)
    }

    companion object {
        const val DEFAULT_EVENT_TTL_MILLIS = 30_000L

        private val FARE_REGEX = Regex(
            pattern = """(?:₹|Rs\.?|INR)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
            option = RegexOption.IGNORE_CASE
        )
        private val PICKUP_LABEL_REGEX = Regex(
            pattern = """^(?:pickup|from|pick\s*up)\s*[:\-]\s*(.+)$""",
            option = RegexOption.IGNORE_CASE
        )
        private val DROP_LABEL_REGEX = Regex(
            pattern = """^(?:drop|to|destination|drop\s*off)\s*[:\-]\s*(.+)$""",
            option = RegexOption.IGNORE_CASE
        )
        private val ARROW_ROUTE_REGEX = Regex(
            pattern = """([A-Za-z0-9 ,.-]{3,50})\s*(?:->|→)\s*([A-Za-z0-9 ,.-]{3,50})"""
        )
        private val PICKUP_DIST_HINT_REGEX = Regex(
            pattern = """\b(?:pickup|away|to\s*pickup)\b""",
            option = RegexOption.IGNORE_CASE
        )
        private val TRIP_DIST_HINT_REGEX = Regex(
            pattern = """\b(?:trip|drop|ride|delivery|total)\b""",
            option = RegexOption.IGNORE_CASE
        )
        private val DISTANCE_REGEX = Regex(
            pattern = """(\d+(?:\.\d+)?)\s*(km|kms|m|meter|meters)\b""",
            option = RegexOption.IGNORE_CASE
        )
        private val PURE_DISTANCE_REGEX = Regex(
            pattern = """^\d+(?:\.\d+)?\s*(?:km|kms|m|meter|meters)$""",
            option = RegexOption.IGNORE_CASE
        )
        private val HOUR_MIN_REGEX = Regex(
            pattern = """(\d+)\s*(?:hr|hrs|hour|hours)\s*(\d+)\s*(?:min|mins|minute|minutes)\b""",
            option = RegexOption.IGNORE_CASE
        )
        private val MIN_ONLY_REGEX = Regex(
            pattern = """(\d+)\s*(?:min|mins|minute|minutes)\b""",
            option = RegexOption.IGNORE_CASE
        )
        private val ORDER_ID_REGEX = Regex(
            pattern = """(?:order|trip|booking|crn)\s*(?:id|#)?\s*[:#\-]?\s*([A-Z0-9\-]{4,20})""",
            option = RegexOption.IGNORE_CASE
        )
        private val GENERIC_ORDER_CUES = listOf(
            "new ride", "new order", "new trip", "incoming", "pickup", "drop", "fare", "accept"
        )
        private val OTP_SCRUB_REGEX = Regex(
            pattern = """\b(otp|pin|code|password)\s*[:#\-]?\s*[0-9]{4,8}\b""",
            option = RegexOption.IGNORE_CASE
        )
    }
}
