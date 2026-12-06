package com.fastorderpro.engine.decision

import com.fastorderpro.core.common.DriverPlatform
import com.fastorderpro.engine.extraction.DetectionSource
import com.fastorderpro.engine.extraction.IncomingOrderEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OrderFilterEvaluatorTest {

    private val evaluator = OrderFilterEvaluator()

    private fun sampleEvent(
        platform: DriverPlatform = DriverPlatform.RAPIDO,
        fare: Double? = 150.0,
        pickup: String? = "Indiranagar",
        drop: String? = "Koramangala",
        pickupKm: Double? = 1.5,
        tripKm: Double? = 6.0
    ) = IncomingOrderEvent(
        eventId = "e-1",
        platform = platform,
        fareInr = fare,
        pickupLocation = pickup,
        destination = drop,
        pickupDistanceKm = pickupKm,
        tripDistanceKm = tripKm,
        estimatedDurationMinutes = 20,
        orderIdentifier = "ORD-1",
        timestampMillis = 1_000L,
        expiresAtMillis = 31_000L,
        detectionSource = DetectionSource.NOTIFICATION,
        confidenceScore = 0.9f
    )

    @Test
    fun `fare speed validates min, max, fare per km, and missing fare policy`() {
        val config = PlatformFilterConfig(
            platform = DriverPlatform.RAPIDO,
            fareFilter = FareFilterConfig(
                enabled = true,
                minFareInr = 100.0,
                maxFareInr = 300.0,
                minFarePerKm = 20.0,
                missingFarePolicy = MissingDataPolicy.REJECT
            )
        )

        assertTrue(evaluator.evaluate(sampleEvent(fare = 150.0, tripKm = 6.0), config).eligible)
        assertFalse(evaluator.evaluate(sampleEvent(fare = 80.0, tripKm = 6.0), config).eligible)
        assertFalse(evaluator.evaluate(sampleEvent(fare = 350.0, tripKm = 6.0), config).eligible)
        // 120 / 10 = 12/km < 20/km
        assertFalse(evaluator.evaluate(sampleEvent(fare = 120.0, tripKm = 10.0), config).eligible)
        assertFalse(evaluator.evaluate(sampleEvent(fare = null), config).eligible)

        val allowMissing = config.copy(
            fareFilter = config.fareFilter.copy(missingFarePolicy = MissingDataPolicy.ALLOW)
        )
        assertTrue(evaluator.evaluate(sampleEvent(fare = null), allowMissing).eligible)
    }

    @Test
    fun `distance filter supports km, miles conversion, and missing distance policy`() {
        val configMiles = PlatformFilterConfig(
            platform = DriverPlatform.UBER,
            distanceFilter = DistanceFilterConfig(
                enabled = true,
                maxPickupDistance = 1.0, // 1 mile ~ 1.609 km
                maxTripDistance = 5.0,   // 5 miles ~ 8.046 km
                unit = DistanceUnit.MILES,
                missingDistancePolicy = MissingDataPolicy.REJECT
            )
        )

        assertTrue(evaluator.evaluate(sampleEvent(pickupKm = 1.5, tripKm = 7.0), configMiles).eligible)
        assertFalse(evaluator.evaluate(sampleEvent(pickupKm = 2.0, tripKm = 7.0), configMiles).eligible)
        assertFalse(evaluator.evaluate(sampleEvent(pickupKm = null, tripKm = 7.0), configMiles).eligible)
    }

    @Test
    fun `go home checks reliable destination coordinates within corridor`() {
        val home = GeoPoint(12.9716, 77.5946, "Home")
        val config = PlatformFilterConfig(
            platform = DriverPlatform.OLA,
            goHome = GoHomeConfig(
                enabled = true,
                homeLocation = home,
                corridorRadiusKm = 3.0,
                maxLocationAccuracyMeters = 100f,
                missingLocationPolicy = MissingDataPolicy.REJECT
            )
        )

        // ~1.1 km away, accurate
        val nearHome = OrderCoordinates(destination = GeoPoint(12.9800, 77.6000, accuracyMeters = 25f))
        assertTrue(evaluator.evaluate(sampleEvent(), config, nearHome).eligible)

        // ~15 km away
        val farFromHome = OrderCoordinates(destination = GeoPoint(13.1000, 77.7000, accuracyMeters = 25f))
        assertFalse(evaluator.evaluate(sampleEvent(), config, farFromHome).eligible)

        // Low accuracy rejected
        val lowAccuracy = OrderCoordinates(destination = GeoPoint(12.9800, 77.6000, accuracyMeters = 500f))
        assertFalse(evaluator.evaluate(sampleEvent(), config, lowAccuracy).eligible)
    }

    @Test
    fun `avoid routing blocks blacklisted locations and avoided route pairs`() {
        val config = PlatformFilterConfig(
            platform = DriverPlatform.NAMMA_YATRI,
            avoidRouting = AvoidRoutingConfig(
                enabled = true,
                avoidedLocations = listOf("Silk Board"),
                avoidedRoutes = listOf(AvoidedRoute("Indiranagar", "Whitefield")),
                missingLocationPolicy = MissingDataPolicy.ALLOW
            )
        )

        assertFalse(evaluator.evaluate(sampleEvent(drop = "Silk Board Junction"), config).eligible)
        assertFalse(evaluator.evaluate(sampleEvent(pickup = "Indiranagar", drop = "Whitefield"), config).eligible)
        assertTrue(evaluator.evaluate(sampleEvent(pickup = "Indiranagar", drop = "Koramangala"), config).eligible)
    }

    @Test
    fun `extended filters support AND and OR combination logic`() {
        val base = PlatformFilterConfig(
            platform = DriverPlatform.PORTER,
            combinationLogic = FilterCombinationLogic.AND,
            fareFilter = FareFilterConfig(enabled = true, minFareInr = 200.0),
            distanceFilter = DistanceFilterConfig(enabled = true, maxPickupDistance = 2.0)
        )

        // Fare fails (150 < 200), distance passes (1.5 <= 2.0)
        val event = sampleEvent(platform = DriverPlatform.PORTER, fare = 150.0, pickupKm = 1.5)
        assertFalse(evaluator.evaluate(event, base).eligible)

        val orConfig = base.copy(combinationLogic = FilterCombinationLogic.OR)
        val orResult = evaluator.evaluate(event, orConfig)
        assertTrue(orResult.eligible)
        assertEquals(2, orResult.checks.size)
    }
}
