package com.fastorderpro.engine.decision

import com.fastorderpro.engine.extraction.IncomingOrderEvent
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OrderFilterEvaluator @Inject constructor() {

    fun evaluate(
        event: IncomingOrderEvent,
        config: PlatformFilterConfig,
        coordinates: OrderCoordinates = OrderCoordinates()
    ): FilterEvaluationResult {
        val checks = buildList {
            if (config.fareFilter.enabled) {
                add(evaluateFare(event, config.fareFilter))
            }
            if (config.distanceFilter.enabled) {
                add(evaluateDistance(event, config.distanceFilter))
            }
            if (config.goHome.enabled) {
                add(evaluateGoHome(coordinates, config.goHome))
            }
            if (config.avoidRouting.enabled) {
                add(evaluateAvoidRouting(event, config.avoidRouting))
            }
            if (config.stayInArea.enabled) {
                add(evaluateStayInArea(coordinates, config.stayInArea))
            }
        }

        if (checks.isEmpty()) {
            return FilterEvaluationResult(
                eligible = true,
                summaryReason = "Eligible (no active filters enabled).",
                checks = emptyList()
            )
        }

        val eligible = when (config.combinationLogic) {
            FilterCombinationLogic.AND -> checks.all { it.passed }
            FilterCombinationLogic.OR -> checks.any { it.passed }
        }

        val summaryReason = if (eligible) {
            "Eligible (${config.combinationLogic.name} logic satisfied)."
        } else {
            checks.filterNot { it.passed }
                .joinToString("; ") { "${it.filterName}: ${it.reason}" }
                .ifBlank { "Order failed ${config.combinationLogic.name} filter criteria." }
        }

        return FilterEvaluationResult(
            eligible = eligible,
            summaryReason = summaryReason,
            checks = checks
        )
    }

    private fun evaluateFare(
        event: IncomingOrderEvent,
        config: FareFilterConfig
    ): FilterCheckResult {
        val fare = event.fareInr
        if (fare == null) {
            return if (config.missingFarePolicy == MissingDataPolicy.ALLOW) {
                FilterCheckResult("Fare Speed", true, "Fare missing; allowed by policy.")
            } else {
                FilterCheckResult("Fare Speed", false, "Missing required fare information.")
            }
        }

        if (fare < config.minFareInr) {
            return FilterCheckResult("Fare Speed", false, "Fare ₹$fare below minimum ₹${config.minFareInr}.")
        }

        val maxFare = config.maxFareInr
        if (maxFare != null && fare > maxFare) {
            return FilterCheckResult("Fare Speed", false, "Fare ₹$fare above maximum ₹$maxFare.")
        }

        val minPerKm = config.minFarePerKm
        if (minPerKm != null) {
            val tripKm = event.tripDistanceKm
            if (tripKm == null || tripKm <= 0.0) {
                return if (config.missingFarePolicy == MissingDataPolicy.ALLOW) {
                    FilterCheckResult("Fare Speed", true, "Trip distance missing for ₹/km; allowed by policy.")
                } else {
                    FilterCheckResult("Fare Speed", false, "Missing trip distance for minimum ₹/km check.")
                }
            }
            val farePerKm = fare / tripKm
            if (farePerKm < minPerKm) {
                return FilterCheckResult(
                    "Fare Speed",
                    false,
                    "Fare/km ₹${"%.1f".format(farePerKm)} below minimum ₹$minPerKm/km."
                )
            }
        }

        return FilterCheckResult("Fare Speed", true, "Fare ₹$fare meets thresholds.")
    }

    private fun evaluateDistance(
        event: IncomingOrderEvent,
        config: DistanceFilterConfig
    ): FilterCheckResult {
        val unitLabel = if (config.unit == DistanceUnit.KM) "km" else "mi"
        val pickupKm = event.pickupDistanceKm
        val tripKm = event.tripDistanceKm

        if (pickupKm == null) {
            if (config.missingDistancePolicy == MissingDataPolicy.REJECT) {
                return FilterCheckResult("Distance", false, "Missing pickup distance.")
            }
        } else {
            val pickupInUnit = GeoMath.kmToUnit(pickupKm, config.unit)
            if (pickupInUnit > config.maxPickupDistance) {
                return FilterCheckResult(
                    "Distance",
                    false,
                    "Pickup distance ${"%.2f".format(pickupInUnit)} $unitLabel exceeds max ${config.maxPickupDistance} $unitLabel."
                )
            }
        }

        val maxTrip = config.maxTripDistance
        if (maxTrip != null) {
            if (tripKm == null) {
                if (config.missingDistancePolicy == MissingDataPolicy.REJECT) {
                    return FilterCheckResult("Distance", false, "Missing trip distance.")
                }
            } else {
                val tripInUnit = GeoMath.kmToUnit(tripKm, config.unit)
                if (tripInUnit > maxTrip) {
                    return FilterCheckResult(
                        "Distance",
                        false,
                        "Trip distance ${"%.2f".format(tripInUnit)} $unitLabel exceeds max $maxTrip $unitLabel."
                    )
                }
            }
        }

        return FilterCheckResult("Distance", true, "Distance within configured limits.")
    }

    private fun evaluateGoHome(
        coordinates: OrderCoordinates,
        config: GoHomeConfig
    ): FilterCheckResult {
        val home = config.homeLocation
            ?: return FilterCheckResult("Go Home", false, "Home location is not configured.")

        val dest = coordinates.destination
        if (!GeoMath.isReliableCoordinate(dest, config.maxLocationAccuracyMeters)) {
            return if (config.missingLocationPolicy == MissingDataPolicy.ALLOW) {
                FilterCheckResult("Go Home", true, "Reliable destination coordinates unavailable; allowed by policy.")
            } else {
                FilterCheckResult("Go Home", false, "Reliable destination coordinates unavailable for Go Home.")
            }
        }

        val distance = GeoMath.distanceKm(dest!!.latitude, dest.longitude, home.latitude, home.longitude)
        return if (distance <= config.corridorRadiusKm) {
            FilterCheckResult(
                "Go Home",
                true,
                "Destination is ${"%.2f".format(distance)} km from home (within ${config.corridorRadiusKm} km)."
            )
        } else {
            FilterCheckResult(
                "Go Home",
                false,
                "Destination is ${"%.2f".format(distance)} km from home (outside ${config.corridorRadiusKm} km)."
            )
        }
    }

    private fun evaluateAvoidRouting(
        event: IncomingOrderEvent,
        config: AvoidRoutingConfig
    ): FilterCheckResult {
        val pickup = event.pickupLocation?.lowercase()
        val drop = event.destination?.lowercase()

        if (pickup == null && drop == null) {
            return if (config.missingLocationPolicy == MissingDataPolicy.ALLOW) {
                FilterCheckResult("Avoid Routing", true, "Route locations unavailable; allowed by policy.")
            } else {
                FilterCheckResult("Avoid Routing", false, "Insufficient location info for Avoid Routing.")
            }
        }

        for (blocked in config.avoidedLocations) {
            val token = blocked.trim().lowercase()
            if (token.isEmpty()) continue
            if (pickup?.contains(token) == true || drop?.contains(token) == true) {
                return FilterCheckResult("Avoid Routing", false, "Matches blacklisted location '$blocked'.")
            }
        }

        if (pickup != null && drop != null) {
            for (route in config.avoidedRoutes) {
                val from = route.fromKeyword.trim().lowercase()
                val to = route.toKeyword.trim().lowercase()
                if (from.isNotEmpty() && to.isNotEmpty() && pickup.contains(from) && drop.contains(to)) {
                    return FilterCheckResult(
                        "Avoid Routing",
                        false,
                        "Matches avoided route '${route.fromKeyword} -> ${route.toKeyword}'."
                    )
                }
            }
        }

        return FilterCheckResult("Avoid Routing", true, "No blacklisted locations or avoided routes matched.")
    }

    fun evaluateStayInArea(
        coordinates: OrderCoordinates,
        config: StayInAreaConfig
    ): FilterCheckResult {
        if (config.savedAreas.isEmpty()) {
            return FilterCheckResult("Stay in Area", false, "No saved areas configured.")
        }

        val pickupReliable = GeoMath.isReliableCoordinate(coordinates.pickup, config.maxLocationAccuracyMeters)
        val destReliable = GeoMath.isReliableCoordinate(coordinates.destination, config.maxLocationAccuracyMeters)

        val pickupArea = if (pickupReliable) {
            config.savedAreas.firstOrNull {
                GeoMath.isInsideArea(coordinates.pickup!!, it, config.boundaryToleranceKm)
            }
        } else {
            null
        }

        val destArea = if (destReliable) {
            config.savedAreas.firstOrNull {
                GeoMath.isInsideArea(coordinates.destination!!, it, config.boundaryToleranceKm)
            }
        } else {
            null
        }

        val pickupInside = pickupArea != null
        val destInside = destArea != null

        return when (config.mode) {
            StayInAreaMode.PICKUP_INSIDE -> {
                if (!pickupReliable) {
                    missingCoordResult(config.missingCoordinatePolicy, "Pickup coordinates missing or low accuracy.")
                } else if (pickupInside) {
                    FilterCheckResult("Stay in Area", true, "Pickup inside '${pickupArea!!.name}'.")
                } else {
                    FilterCheckResult("Stay in Area", false, "Pickup outside all saved areas.")
                }
            }

            StayInAreaMode.DESTINATION_INSIDE -> {
                if (!destReliable) {
                    missingCoordResult(config.missingCoordinatePolicy, "Destination coordinates missing or low accuracy.")
                } else if (destInside) {
                    FilterCheckResult("Stay in Area", true, "Destination inside '${destArea!!.name}'.")
                } else {
                    FilterCheckResult("Stay in Area", false, "Destination outside all saved areas.")
                }
            }

            StayInAreaMode.BOTH_INSIDE -> {
                if (!pickupReliable || !destReliable) {
                    missingCoordResult(config.missingCoordinatePolicy, "Both pickup and destination coordinates required.")
                } else if (pickupInside && destInside) {
                    FilterCheckResult("Stay in Area", true, "Both pickup and destination inside saved areas.")
                } else {
                    FilterCheckResult("Stay in Area", false, "Trip not entirely inside saved areas.")
                }
            }

            StayInAreaMode.PICKUP_OR_DESTINATION_INSIDE -> {
                if (!pickupReliable && !destReliable) {
                    missingCoordResult(config.missingCoordinatePolicy, "No reliable pickup or destination coordinates.")
                } else if (pickupInside || destInside) {
                    val matched = pickupArea?.name ?: destArea?.name.orEmpty()
                    FilterCheckResult("Stay in Area", true, "Pickup or destination inside '$matched'.")
                } else {
                    FilterCheckResult("Stay in Area", false, "Neither pickup nor destination inside saved areas.")
                }
            }

            StayInAreaMode.EXCLUDE_ENTIRELY_OUTSIDE -> {
                if (!pickupReliable && !destReliable) {
                    missingCoordResult(config.missingCoordinatePolicy, "Coordinates missing to verify area exclusion.")
                } else if (pickupReliable && destReliable && !pickupInside && !destInside) {
                    FilterCheckResult("Stay in Area", false, "Trip is entirely outside all saved areas.")
                } else if ((pickupReliable && !pickupInside && !destReliable) || (!pickupReliable && destReliable && !destInside)) {
                    missingCoordResult(config.missingCoordinatePolicy, "Partial coordinates outside area; other endpoint unknown.")
                } else {
                    FilterCheckResult("Stay in Area", true, "Trip touches at least one saved area.")
                }
            }
        }
    }

    private fun missingCoordResult(policy: MissingDataPolicy, reason: String): FilterCheckResult =
        if (policy == MissingDataPolicy.ALLOW) {
            FilterCheckResult("Stay in Area", true, "$reason Allowed by policy.")
        } else {
            FilterCheckResult("Stay in Area", false, reason)
        }
}
