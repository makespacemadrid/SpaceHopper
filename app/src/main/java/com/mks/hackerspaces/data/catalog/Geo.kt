package com.mks.hackerspaces.data.catalog

import com.mks.hackerspaces.data.model.Space
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class Coordinates(val lat: Double, val lon: Double)

val Space.coordinates: Coordinates?
    get() {
        val lat = data?.location?.lat ?: return null
        val lon = data.location.lon ?: return null
        // (0, 0) is what an unfilled form publishes, not a hackerspace in the Gulf of Guinea
        return if (lat == 0.0 && lon == 0.0) null else Coordinates(lat, lon)
    }

fun distanceKm(a: Coordinates, b: Coordinates): Double {
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLon = Math.toRadians(b.lon - a.lon)
    val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).pow(2)
    return 2 * 6371.0 * asin(min(1.0, sqrt(h)))
}
