package com.fastorderpro.engine.decision

import com.fastorderpro.core.common.DriverPlatform
import kotlinx.serialization.Serializable

@Serializable
enum class MissingDataPolicy {
    REJECT,
    ALLOW
}

@Serializable
enum class DistanceUnit {
    KM,
    MILES
}

@Serializable
enum class FilterCombinationLogic {
    AND,
    OR
}

@Serializable
enum class StayInAreaMode {
    PICKUP_INSIDE,
    DESTINATION_INSIDE,
    BOTH_INSIDE,
    PICKUP_OR_DESTINATION_INSIDE,
    EXCLUDE_ENTIRELY_OUTSIDE
}

@Serializable
data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
    val label: String = "",
    val accuracyMeters: Float? = null
)

@Serializable
data class SavedArea(
    val id: String,
    val name: String,
    val centerLatitude: Double,
    val centerLongitude: Double,
    val radiusKm: Double
)

@Serializable
data class FareFilterConfig(
    val enabled: Boolean = false,
    val minFareInr: Double = 50.0,
    val maxFareInr: Double? = null,
    val minFarePerKm: Double? = null,
    val missingFarePolicy: MissingDataPolicy = MissingDataPolicy.REJECT
)

@Serializable
data class DistanceFilterConfig(
    val enabled: Boolean = false,
    val maxPickupDistance: Double = 3.0,
    val maxTripDistance: Double? = null,
    val unit: DistanceUnit = DistanceUnit.KM,
    val missingDistancePolicy: MissingDataPolicy = MissingDataPolicy.REJECT
)

@Serializable
data class GoHomeConfig(
    val enabled: Boolean = false,
    val homeLocation: GeoPoint? = null,
    val corridorRadiusKm: Double = 5.0,
    val maxLocationAccuracyMeters: Float = 150f,
    val missingLocationPolicy: MissingDataPolicy = MissingDataPolicy.REJECT
)

@Serializable
data class AvoidedRoute(
    val fromKeyword: String,
    val toKeyword: String
)

@Serializable
data class AvoidRoutingConfig(
    val enabled: Boolean = false,
    val avoidedLocations: List<String> = emptyList(),
    val avoidedRoutes: List<AvoidedRoute> = emptyList(),
    val missingLocationPolicy: MissingDataPolicy = MissingDataPolicy.ALLOW
)

@Serializable
data class StayInAreaConfig(
    val enabled: Boolean = false,
    val savedAreas: List<SavedArea> = emptyList(),
    val mode: StayInAreaMode = StayInAreaMode.PICKUP_INSIDE,
    val boundaryToleranceKm: Double = 0.2,
    val maxLocationAccuracyMeters: Float = 150f,
    val missingCoordinatePolicy: MissingDataPolicy = MissingDataPolicy.REJECT
)

@Serializable
data class PlatformFilterConfig(
    val platform: DriverPlatform,
    val combinationLogic: FilterCombinationLogic = FilterCombinationLogic.AND,
    val fareFilter: FareFilterConfig = FareFilterConfig(),
    val distanceFilter: DistanceFilterConfig = DistanceFilterConfig(),
    val goHome: GoHomeConfig = GoHomeConfig(),
    val avoidRouting: AvoidRoutingConfig = AvoidRoutingConfig(),
    val stayInArea: StayInAreaConfig = StayInAreaConfig()
)

data class OrderCoordinates(
    val pickup: GeoPoint? = null,
    val destination: GeoPoint? = null
)

data class FilterCheckResult(
    val filterName: String,
    val passed: Boolean,
    val reason: String
)

data class FilterEvaluationResult(
    val eligible: Boolean,
    val summaryReason: String,
    val checks: List<FilterCheckResult>
)
