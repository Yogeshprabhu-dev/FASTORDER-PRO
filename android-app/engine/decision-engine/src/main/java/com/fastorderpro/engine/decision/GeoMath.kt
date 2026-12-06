package com.fastorderpro.engine.decision

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

object GeoMath {
    private const val EARTH_RADIUS_KM = 6371.0
    private const val KM_PER_MILE = 1.60934

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_KM * c
    }

    fun isReliableCoordinate(point: GeoPoint?, maxAccuracyMeters: Float): Boolean {
        if (point == null) return false
        if (point.latitude !in -90.0..90.0 || point.longitude !in -180.0..180.0) return false
        val accuracy = point.accuracyMeters ?: return true
        return accuracy <= maxAccuracyMeters
    }

    fun isInsideArea(
        point: GeoPoint,
        area: SavedArea,
        toleranceKm: Double
    ): Boolean {
        val dist = distanceKm(point.latitude, point.longitude, area.centerLatitude, area.centerLongitude)
        return dist <= (area.radiusKm + toleranceKm.coerceAtLeast(0.0))
    }

    fun kmToUnit(km: Double, unit: DistanceUnit): Double = when (unit) {
        DistanceUnit.KM -> km
        DistanceUnit.MILES -> km / KM_PER_MILE
    }
}
