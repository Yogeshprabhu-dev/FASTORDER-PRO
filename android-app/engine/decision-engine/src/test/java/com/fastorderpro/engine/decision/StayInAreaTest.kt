package com.fastorderpro.engine.decision

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StayInAreaTest {

    private val evaluator = OrderFilterEvaluator()

    private val areaCentral = SavedArea("a1", "Central", 12.9716, 77.5946, radiusKm = 2.0)
    private val areaSouth = SavedArea("a2", "South", 12.9279, 77.6271, radiusKm = 2.0)

    private val insideCentral = GeoPoint(12.9720, 77.5950, accuracyMeters = 20f)
    private val insideSouth = GeoPoint(12.9285, 77.6280, accuracyMeters = 20f)
    private val outsideAll = GeoPoint(13.1000, 77.7500, accuracyMeters = 20f)

    @Test
    fun `evaluates all five stay in area matching modes across multiple saved areas`() {
        val base = StayInAreaConfig(
            enabled = true,
            savedAreas = listOf(areaCentral, areaSouth),
            boundaryToleranceKm = 0.2,
            missingCoordinatePolicy = MissingDataPolicy.REJECT
        )

        assertTrue(
            evaluator.evaluateStayInArea(
                OrderCoordinates(pickup = insideCentral, destination = outsideAll),
                base.copy(mode = StayInAreaMode.PICKUP_INSIDE)
            ).passed
        )
        assertFalse(
            evaluator.evaluateStayInArea(
                OrderCoordinates(pickup = insideCentral, destination = outsideAll),
                base.copy(mode = StayInAreaMode.DESTINATION_INSIDE)
            ).passed
        )
        assertTrue(
            evaluator.evaluateStayInArea(
                OrderCoordinates(pickup = insideCentral, destination = insideSouth),
                base.copy(mode = StayInAreaMode.BOTH_INSIDE)
            ).passed
        )
        assertTrue(
            evaluator.evaluateStayInArea(
                OrderCoordinates(pickup = outsideAll, destination = insideSouth),
                base.copy(mode = StayInAreaMode.PICKUP_OR_DESTINATION_INSIDE)
            ).passed
        )
        assertFalse(
            evaluator.evaluateStayInArea(
                OrderCoordinates(pickup = outsideAll, destination = outsideAll),
                base.copy(mode = StayInAreaMode.EXCLUDE_ENTIRELY_OUTSIDE)
            ).passed
        )
    }

    @Test
    fun `boundary tolerance allows point just outside nominal radius`() {
        // ~2.12 km north of Central (0.0191 deg lat ~ 2.12 km)
        val nearBoundary = GeoPoint(12.9907, 77.5946, accuracyMeters = 15f)
        val strict = StayInAreaConfig(
            enabled = true,
            savedAreas = listOf(areaCentral),
            mode = StayInAreaMode.PICKUP_INSIDE,
            boundaryToleranceKm = 0.0
        )
        val tolerant = strict.copy(boundaryToleranceKm = 0.25)

        assertFalse(evaluator.evaluateStayInArea(OrderCoordinates(pickup = nearBoundary), strict).passed)
        assertTrue(evaluator.evaluateStayInArea(OrderCoordinates(pickup = nearBoundary), tolerant).passed)
    }
}
