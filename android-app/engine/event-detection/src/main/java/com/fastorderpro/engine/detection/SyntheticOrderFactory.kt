package com.fastorderpro.engine.detection

import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.engine.extraction.DetectionSource

data class RawDetectionInput(
    val platform: DriverPlatform,
    val lines: List<String>,
    val source: DetectionSource,
    val timestampMillis: Long = System.currentTimeMillis(),
    val ocrPermitted: Boolean = false
)

/**
 * Generates synthetic order payloads for automated tests and local pipeline diagnostics.
 */
object SyntheticOrderFactory {

    fun sampleFor(
        platform: DriverPlatform,
        timestampMillis: Long = System.currentTimeMillis()
    ): RawDetectionInput = when (platform) {
        DriverPlatform.RAPIDO -> RawDetectionInput(
            platform = DriverPlatform.RAPIDO,
            lines = listOf(
                "New Rapido Captain Ride",
                "Order ID: RPD-4012",
                "Fare: ₹135",
                "Pickup: Indiranagar 100ft Rd",
                "Drop: Koramangala Sony Signal",
                "Pickup: 1.1 km",
                "Trip: 6.8 km",
                "19 mins"
            ),
            source = DetectionSource.NOTIFICATION,
            timestampMillis = timestampMillis
        )
        DriverPlatform.UBER -> RawDetectionInput(
            platform = DriverPlatform.UBER,
            lines = listOf(
                "UberX Trip Request",
                "Trip ID: UBR8821",
                "Rs. 295",
                "MG Road -> Whitefield ITPL",
                "Pickup: 850 m",
                "Trip: 15.2 km",
                "42 mins"
            ),
            source = DetectionSource.ACCESSIBILITY,
            timestampMillis = timestampMillis
        )
        DriverPlatform.OLA -> RawDetectionInput(
            platform = DriverPlatform.OLA,
            lines = listOf(
                "Ola Mini Booking",
                "CRN77120",
                "₹180",
                "Pickup: HSR Layout Sector 2",
                "Drop: Majestic Bus Stand",
                "Pickup: 1.5 km",
                "Trip: 11.4 km",
                "31 mins"
            ),
            source = DetectionSource.NOTIFICATION,
            timestampMillis = timestampMillis
        )
        DriverPlatform.NAMMA_YATRI -> RawDetectionInput(
            platform = DriverPlatform.NAMMA_YATRI,
            lines = listOf(
                "Namma Yatri Auto Ride",
                "Order #NY9031",
                "INR 110",
                "Pickup: Jayanagar 4th Block",
                "Drop: Lalbagh West Gate",
                "Pickup: 600 m",
                "Trip: 4.1 km",
                "14 mins"
            ),
            source = DetectionSource.ACCESSIBILITY,
            timestampMillis = timestampMillis
        )
        DriverPlatform.PORTER -> RawDetectionInput(
            platform = DriverPlatform.PORTER,
            lines = listOf(
                "Porter 2 Wheeler Delivery",
                "Order ID: PRT-5519",
                "₹240",
                "Pickup: Yeshwanthpur Industrial",
                "Drop: Malleshwaram 8th Cross",
                "Pickup: 1.9 km",
                "Trip: 5.5 km",
                "20 mins"
            ),
            source = DetectionSource.NOTIFICATION,
            timestampMillis = timestampMillis
        )
    }

    fun missingFieldsSample(
        platform: DriverPlatform = DriverPlatform.RAPIDO,
        timestampMillis: Long = System.currentTimeMillis()
    ): RawDetectionInput = RawDetectionInput(
        platform = platform,
        lines = listOf("Rapido Captain", "New ride available", "₹95"),
        source = DetectionSource.NOTIFICATION,
        timestampMillis = timestampMillis
    )
}
