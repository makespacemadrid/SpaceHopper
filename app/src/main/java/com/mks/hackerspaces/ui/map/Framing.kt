package com.mks.hackerspaces.ui.map

import com.mks.hackerspaces.data.catalog.Coordinates
import com.mks.hackerspaces.data.catalog.distanceKm

sealed interface Framing {
    data class Camera(val lat: Double, val lon: Double, val zoom: Double) : Framing
    data class Bounds(val south: Double, val west: Double, val north: Double, val east: Double) : Framing

    companion object {
        val EUROPE = Bounds(south = 36.0, west = -11.0, north = 66.0, east = 31.0)
        const val CITY_ZOOM = 10.0
    }
}

/** Where the map opens: where it was left; else around the favorites; else Europe. */
fun initialFraming(saved: Framing.Camera?, favorites: List<Coordinates>): Framing {
    if (saved != null) return saved
    if (favorites.isEmpty()) return Framing.EUROPE
    return framingOf(favorites)
}

/**
 * Frames a chosen country or city. Points far from where most are (overseas territories, badly
 * placed entries) are left out so that they don't zoom the map out to half the world.
 */
fun placeFraming(points: List<Coordinates>): Framing? {
    if (points.isEmpty()) return null
    fun median(values: List<Double>) = values.sorted()[values.size / 2]
    val center = Coordinates(median(points.map { it.lat }), median(points.map { it.lon }))
    val distances = points.map { distanceKm(center, it) }.sorted()
    val reach = maxOf(3 * distances[(distances.size - 1) * 9 / 10], 20.0)
    return framingOf(points.filter { distanceKm(center, it) <= reach })
}

internal fun framingOf(points: List<Coordinates>): Framing {
    val south = points.minOf { it.lat }
    val north = points.maxOf { it.lat }
    val west = points.minOf { it.lon }
    val east = points.maxOf { it.lon }
    // Bounds need some extent
    return if (north - south < 0.01 && east - west < 0.01) Framing.Camera(south, west, Framing.CITY_ZOOM)
    else Framing.Bounds(south, west, north, east)
}
